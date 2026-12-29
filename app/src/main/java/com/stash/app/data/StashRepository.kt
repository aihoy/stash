package com.stash.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.stash.app.data.ai.AiAnalysis
import com.stash.app.data.ai.AnalysisScheduler
import com.stash.app.data.ai.GeminiClient
import com.stash.app.data.ai.IdentifyOutcome
import com.stash.app.data.ai.TitleOutcome
import com.stash.app.data.ai.isIdentifiableWorkType
import com.stash.app.data.db.CollectionEntity
import com.stash.app.data.db.EntityEntity
import com.stash.app.data.db.EntityKeys
import com.stash.app.data.db.EntityProvider
import com.stash.app.data.db.EntityStatus
import com.stash.app.data.db.SaveEntity
import com.stash.app.data.db.SaveStatus
import com.stash.app.data.db.StashDatabase
import com.stash.app.data.db.foundEntityNames
import com.stash.app.data.db.images
import com.stash.app.data.db.media
import com.stash.app.data.entities.EntityCandidates
import com.stash.app.data.entities.EntityLookupScheduler
import com.stash.app.data.entities.EntityResolver
import com.stash.app.data.entities.LookupOutcome
import com.stash.app.data.entities.providerForCategory
import com.stash.app.data.entities.providerLabel
import com.stash.app.data.entities.providerNeedsKey
import com.stash.app.data.fetch.ContentFetcher
import com.stash.app.data.fetch.FetchOutcome
import com.stash.app.data.fetch.FetchedContent
import com.stash.app.data.fetch.FileDownloader
import com.stash.app.data.fetch.ImageInfo
import com.stash.app.data.settings.AiSettingsStore
import com.stash.app.data.settings.ProviderKeysStore
import com.stash.app.data.share.LinkResolver
import com.stash.app.data.share.PendingNotices
import com.stash.app.data.share.ShareLinks
import com.stash.app.notifications.AnalysisNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class StashRepository(
    context: Context,
    private val database: StashDatabase,
    private val providerKeys: ProviderKeysStore,
    private val aiSettings: AiSettingsStore,
) {
    private val appContext = context.applicationContext
    private val collectionDao = database.collectionDao()
    private val saveDao = database.saveDao()
    private val entityDao = database.entityDao()
    private val linkResolver = LinkResolver()
    private val contentFetcher = ContentFetcher(appContext)
    private val fileDownloader = FileDownloader(appContext)
    private val entityResolver = EntityResolver(providerKeys, aiSettings)
    private val titleClient = GeminiClient()

    val saves: Flow<List<SaveEntity>> = saveDao.observeAll()
    val collections: Flow<List<CollectionEntity>> = collectionDao.observeAll()
    val entities: Flow<List<EntityEntity>> = entityDao.observeAll()

    suspend fun createCollection(name: String, coverUri: Uri?): String? {
        val coverPath = if (coverUri != null) copyCover(coverUri) ?: return null else null
        val id = UUID.randomUUID().toString()
        collectionDao.upsert(
            CollectionEntity(
                id = id,
                name = name,
                coverPath = coverPath,
                pinned = false,
                createdAt = System.currentTimeMillis(),
            ),
        )
        return id
    }

    suspend fun renameCollection(id: String, name: String) {
        collectionDao.rename(id, name)
    }

    suspend fun getCollectionName(id: String): String? = collectionDao.getById(id)?.name

    suspend fun setCover(id: String, uri: Uri): Boolean {
        val newPath = copyCover(uri) ?: return false
        val collection = collectionDao.getById(id)
        if (collection == null) {
            deleteOwnedFile(newPath, "covers")
            return false
        }
        collectionDao.setCover(id, newPath)
        deleteOwnedFile(collection.coverPath, "covers")
        return true
    }

    suspend fun removeCover(id: String) {
        val collection = collectionDao.getById(id) ?: return
        collectionDao.setCover(id, null)
        deleteOwnedFile(collection.coverPath, "covers")
    }

    suspend fun setPinned(id: String, pinned: Boolean) {
        collectionDao.setPinned(id, pinned)
    }

    suspend fun deleteCollection(id: String) {
        val oldCover = database.withTransaction {
            val collection = collectionDao.getById(id)
            saveDao.detachFromCollection(id)
            collectionDao.deleteById(id)
            collection?.coverPath
        }
        deleteOwnedFile(oldCover, "covers")
    }

    suspend fun moveSaves(saveIds: List<String>, collectionId: String?) {
        if (saveIds.isEmpty()) return
        saveDao.moveToCollection(saveIds, collectionId)
    }

    suspend fun updateSave(id: String, title: String, note: String, collectionId: String?) {
        saveDao.updateDetails(id, title, note, collectionId)
    }

    suspend fun deleteSaves(saveIds: List<String>) {
        if (saveIds.isEmpty()) return
        val saves = saveDao.getByIds(saveIds)
        saveDao.deleteByIds(saveIds)
        saves.forEach { save ->
            save.images.forEach { deleteOwnedFile(it, "images") }
            deleteOwnedFile(save.thumbnailPath, "images")
            deleteOwnedFile(save.thumbnailPath, "thumbnails")
            save.media.forEach { deleteOwnedFile(it, "media") }
        }
        pruneOrphanEntities()
    }

    private suspend fun pruneOrphanEntities() {
        val referenced = saveDao.getAll()
            .flatMap { it.foundEntityNames() }
            .map { EntityKeys.of(it) }
            .toSet()
        entityDao.getAll()
            .filter { it.entityKey !in referenced }
            .forEach { entityDao.deleteByKey(it.entityKey) }
    }

    /** Resolves an Instagram `/share/` link to its real post URL. Returns the input for other links. */
    suspend fun resolveLink(url: String): String? = linkResolver.resolve(url)

    suspend fun findDuplicateLink(url: String, excludeId: String? = null): SaveEntity? {
        val key = ShareLinks.normalize(url)
        return saveDao.getAll().firstOrNull { save ->
            if (save.id == excludeId) return@firstOrNull false
            val existing = save.sourceUrl ?: return@firstOrNull false
            ShareLinks.normalize(existing) == key
        }
    }

    /**
     * Saves shared text items as individual saves. [resolvedLinks] may already contain
     * resolved Instagram share URLs from the share sheet's duplicate check.
     */
    suspend fun saveSharedTexts(
        texts: List<String>,
        collectionId: String?,
        resolvedLinks: Map<String, String> = emptyMap(),
    ): Boolean {
        if (texts.isEmpty()) return false
        val now = System.currentTimeMillis()
        val saves = texts.mapIndexed { index, text ->
            val rawUrl = ShareLinks.firstUrl(text)
            val url = rawUrl?.let { resolvedLinks[it] } ?: rawUrl
            val title = if (url != null && rawUrl != null && url != rawUrl && text.trim() == rawUrl) {
                url
            } else {
                ShareLinks.titleFor(text, url)
            }
            SaveEntity(
                id = UUID.randomUUID().toString(),
                title = title,
                type = "",
                originalTitle = if (url == null) title else "",
                source = ShareLinks.sourceFor(url),
                thumbnailPath = null,
                sourceUrl = url,
                collectionId = collectionId,
                createdAt = now - index,
                status = if (url != null) SaveStatus.PENDING_FETCH else SaveStatus.FETCHED,
                titlePrepared = url == null,
            )
        }
        saveDao.upsertAll(saves)
        AnalysisNotifier.markPending(appContext, saves.map { it.id })
        return true
    }

    /** Copies all shared images and stores them as one save holding every image in order. */
    suspend fun saveSharedImages(uris: List<Uri>, collectionId: String?): Boolean {
        if (uris.isEmpty()) return false
        return withContext(Dispatchers.IO) {
            val copied = mutableListOf<String>()
            try {
                for (uri in uris) {
                    val path = copySharedImage(uri)
                    if (path == null) {
                        copied.forEach { deleteOwnedFile(it, "images") }
                        return@withContext false
                    }
                    copied += path
                }
                val aspectRatio = ImageInfo.aspectRatio(copied.first())
                val save = SaveEntity(
                    id = UUID.randomUUID().toString(),
                    title = if (copied.size > 1) "Shared images" else "Shared image",
                    type = "",
                    source = "image",
                    thumbnailPath = copied.first(),
                    sourceUrl = null,
                    collectionId = collectionId,
                    createdAt = System.currentTimeMillis(),
                    imagePaths = copied.joinToString("\n"),
                    status = SaveStatus.FETCHED,
                    aspectRatio = aspectRatio,
                    titlePrepared = true,
                )
                saveDao.upsertAll(listOf(save))
                AnalysisNotifier.markPending(appContext, listOf(save.id))
                true
            } catch (e: CancellationException) {
                copied.forEach { deleteOwnedFile(it, "images") }
                throw e
            } catch (e: Exception) {
                copied.forEach { deleteOwnedFile(it, "images") }
                false
            }
        }
    }

    suspend fun hasPendingContentWork(): Boolean = saveDao.getAll().any { save ->
        save.sourceUrl != null && (save.status.isEmpty() || save.status == SaveStatus.PENDING_FETCH)
    }

    suspend fun hasPendingAnalysis(): Boolean = saveDao.getAll().any { it.status == SaveStatus.FETCHED }

    suspend fun getPendingAnalysis(): List<SaveEntity> = saveDao.getAll()
        .filter { it.status == SaveStatus.FETCHED }
        .sortedBy { it.createdAt }

    suspend fun applyAnalysis(save: SaveEntity, analysis: AiAnalysis) {
        val current = saveDao.getByIds(listOf(save.id)).firstOrNull() ?: save
        val aiTitle = analysis.title.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
        val original = current.originalTitle.trim()
        val title = when {
            current.titleEdited -> current.title
            original.isNotEmpty() -> if (analysis.titleIsEnglish && !containsNonLatinLetters(original)) {
                original
            } else {
                aiTitle ?: original
            }
            else -> aiTitle ?: current.title
        }
        val existingTypes = saveDao.getAll().mapNotNull { it.type.takeIf(String::isNotBlank) }
        val type = normalizeTypeTag(analysis.type, existingTypes)
        val entityNames = analysis.entities
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("unknown", ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .take(8)
            .ifEmpty {
                analysis.entityName.trim()
                    .takeIf { it.isNotEmpty() && !it.equals("unknown", ignoreCase = true) }
                    ?.let { listOf(it) }
                    .orEmpty()
            }
        val description = analysis.description.ifBlank { current.description }
        saveDao.applyAnalysisResult(
            id = save.id,
            title = title,
            type = type,
            description = description,
            tags = analysis.tags.joinToString("\n"),
            takeaways = analysis.keyTakeaways.joinToString("\n"),
            entities = entityNames.joinToString("\n"),
            entityName = analysis.entityName,
            confidence = analysis.confidence,
            status = SaveStatus.ANALYZED,
        )
        ensureEntitiesForSave(
            current.copy(
                title = title,
                type = type,
                entities = entityNames.joinToString("\n"),
                entityName = analysis.entityName,
            ),
        )
        updateEntityFallbackSynopsis(
            entityNames = entityNames,
            description = description,
        )
        if (hasPendingEntityLookups()) EntityLookupScheduler.schedule(appContext)
        AnalysisNotifier.notifyIfPending(appContext, current.id, title, analysis.entityName)
    }

    private suspend fun updateEntityFallbackSynopsis(entityNames: List<String>, description: String) {
        val clean = description.trim()
        if (clean.isEmpty()) return
        for (name in entityNames) {
            val entity = entityDao.getByKey(EntityKeys.of(name)) ?: continue
            val current = entity.synopsis.trim()
            if (current.isBlank() || current.equals("null", true) || current.equals("undefined", true)) {
                entityDao.upsert(entity.copy(synopsis = clean.take(2000)))
            }
        }
    }

    /**
     * One-time cleanup for saves analyzed before the main-subject rules existed. Those old
     * saves could list every company or tool that was merely mentioned, so keep only the
     * primary entity. New saves are left alone because roundups can have several real subjects.
     */
    suspend fun sanitizeLegacyEntitiesOnce() {
        val prefs = appContext.getSharedPreferences("stash_entity_lookup", Context.MODE_PRIVATE)
        if (prefs.getBoolean("legacy_entities_cleaned", false)) return
        val saves = saveDao.getAll()
        for (save in saves) {
            val primary = save.entityName.trim()
            if (primary.isBlank() || primary.equals("unknown", ignoreCase = true)) continue
            val current = save.entities.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            if (current != listOf(primary)) {
                saveDao.updateEntities(save.id, primary)
            }
        }
        pruneOrphanEntities()
        prefs.edit().putBoolean("legacy_entities_cleaned", true).apply()
    }

    /** The Native Dock video is about customizing the dock with Good Lock, not One UI itself. */
    suspend fun repairKnownEntityMistakes() {
        val saves = saveDao.getAll()
        var changed = false
        for (save in saves) {
            val mixed = listOf(save.title, save.contentText, save.description, save.takeaways, save.sourceUrl.orEmpty())
                .joinToString("\n")
            if (mixed.contains("Native Dock on One UI", ignoreCase = true) &&
                mixed.contains("Good Lock", ignoreCase = true)
            ) {
                val updated = save.copy(
                    type = "Software",
                    entityName = "Good Lock",
                    entities = "Good Lock",
                )
                if (updated != save) {
                    saveDao.upsertAll(listOf(updated))
                    changed = true
                }
                continue
            }
            val identifiedManga = when {
                mixed.contains("He Woke Up to a Potato", ignoreCase = true) ||
                    mixed.contains("Dg71YILhMHB", ignoreCase = true) -> "Shadow of the Supreme"
                mixed.contains("DhgHnkAk5kZ", ignoreCase = true) -> "My Sister's Best Friend"
                else -> null
            }
            if (identifiedManga != null && (save.type != "Manga" || save.entityName != identifiedManga || save.entities != identifiedManga)) {
                saveDao.upsertAll(
                    listOf(
                        save.copy(
                            type = "Manga",
                            entityName = identifiedManga,
                            entities = identifiedManga,
                        ),
                    ),
                )
                changed = true
            }
        }
        if (changed) pruneOrphanEntities()
    }

    /** Move existing software entities to the new official-website lookup (no more random GitHub guesses). */
    suspend fun resetSoftwareEntitiesToOfficialLookup() {
        val prefs = appContext.getSharedPreferences("stash_entity_lookup", Context.MODE_PRIVATE)
        val forceAll = prefs.getInt("software_lookup_version", 0) < 9
        val now = System.currentTimeMillis()
        val software = entityDao.getAll().filter {
            providerForCategory(it.category) == EntityProvider.OFFICIAL &&
                (forceAll || it.provider != EntityProvider.OFFICIAL)
        }
        for (entity in software) {
            entityDao.upsert(
                EntityEntity(
                    entityKey = entity.entityKey,
                    name = entity.rawName.ifBlank { entity.name },
                    rawName = entity.rawName.ifBlank { entity.name },
                    category = entity.category,
                    provider = EntityProvider.OFFICIAL,
                    synopsis = if (forceAll) {
                        ""
                    } else {
                        entity.synopsis.takeUnless {
                            it.isBlank() || it.equals("null", true) || it.equals("undefined", true)
                        }.orEmpty()
                    },
                    updatedAt = now,
                ),
            )
        }
        if (forceAll) prefs.edit().putInt("software_lookup_version", 9).apply()
        if (software.isNotEmpty()) backfillEntitySynopses()
    }

    /** Re-run lookups for old official links that pointed at parked/placeholder pages. */
    suspend fun resetBrokenOfficialLinks() {
        val broken = entityDao.getAll().filter { entity ->
            if (entity.provider != EntityProvider.OFFICIAL || entity.status != EntityStatus.RESOLVED) return@filter false
            val host = Uri.parse(entity.link).host?.lowercase().orEmpty()
            entity.coverUrl.contains("wsimg.com/isteam", ignoreCase = true) ||
                host == "rustyard.com" || host == "www.rustyard.com"
        }
        if (broken.isEmpty()) return
        val now = System.currentTimeMillis()
        for (entity in broken) {
            entityDao.upsert(
                EntityEntity(
                    entityKey = entity.entityKey,
                    name = entity.rawName.ifBlank { entity.name },
                    rawName = entity.rawName.ifBlank { entity.name },
                    category = entity.category,
                    provider = EntityProvider.OFFICIAL,
                    synopsis = entity.synopsis,
                    updatedAt = now,
                ),
            )
        }
    }

    /** Give entities a fallback explanation from the AI analysis when the provider had none. */
    suspend fun backfillEntitySynopses() {
        for (save in saveDao.getAll()) {
            val description = save.description.trim()
            if (description.isEmpty()) continue
            for (name in save.foundEntityNames()) {
                val entity = entityDao.getByKey(EntityKeys.of(name)) ?: continue
                val synopsis = entity.synopsis.trim()
                val badSynopsis = synopsis.isBlank() || synopsis.equals("null", true) || synopsis.equals("undefined", true)
                val genres = entity.genres.split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && !it.equals("null", true) && !it.equals("undefined", true) }
                    .joinToString(", ")
                if (badSynopsis || genres != entity.genres) {
                    entityDao.upsert(
                        entity.copy(
                            synopsis = if (badSynopsis) description.take(2000) else entity.synopsis,
                            genres = genres,
                        ),
                    )
                }
            }
        }
    }

    private fun identificationPrefs() = appContext.getSharedPreferences("stash_work_identity", Context.MODE_PRIVATE)

    private fun identificationTriedIds(): Set<String> =
        identificationPrefs().getStringSet("tried_save_ids", emptySet()).orEmpty().toSet()

    /** Analyzed works whose AI analysis left the title as "unknown" and that can be searched for. */
    suspend fun getPendingWorkIdentifications(): List<SaveEntity> {
        val tried = identificationTriedIds()
        return saveDao.getAll()
            .filter { it.status == SaveStatus.ANALYZED }
            .filter {
                val name = it.entityName.trim()
                name.isEmpty() || name.equals("unknown", ignoreCase = true)
            }
            .filter { isIdentifiableWorkType(it.type) }
            .filter { it.id !in tried }
            .sortedBy { it.createdAt }
    }

    suspend fun hasPendingWorkIdentifications(): Boolean = getPendingWorkIdentifications().isNotEmpty()

    suspend fun applyIdentifiedWork(save: SaveEntity, outcome: IdentifyOutcome.Success) {
        val title = outcome.title.trim()
        if (title.isEmpty() || title.equals("unknown", ignoreCase = true)) return
        val current = saveDao.getByIds(listOf(save.id)).firstOrNull() ?: save
        saveDao.updateFoundEntity(current.id, title, title)
        ensureEntitiesForSave(current.copy(entityName = title, entities = title))
        updateEntityFallbackSynopsis(listOf(title), current.description)
        pruneOrphanEntities()
        if (hasPendingEntityLookups()) EntityLookupScheduler.schedule(appContext)
    }

    suspend fun markWorkIdentificationTried(saveId: String) {
        val tried = identificationTriedIds().toMutableSet()
        tried += saveId
        identificationPrefs().edit().putStringSet("tried_save_ids", tried).apply()
    }

    private fun clearWorkIdentificationTried(saveId: String) {
        val prefs = identificationPrefs()
        val tried = identificationTriedIds().toMutableSet()
        if (tried.remove(saveId)) {
            prefs.edit().putStringSet("tried_save_ids", tried).apply()
        }
    }

    /** Creates entity rows for all already-analyzed saves (including saves analyzed before step 7). */
    suspend fun ensureEntitiesForAnalyzedSaves() {
        saveDao.getAll()
            .filter { it.status == SaveStatus.ANALYZED }
            .forEach { ensureEntitiesForSave(it) }
    }

    private suspend fun ensureEntitiesForSave(save: SaveEntity) {
        val names = save.foundEntityNames()
        if (names.isEmpty()) return
        val category = save.type.trim().ifBlank { "Other" }
        val provider = providerForCategory(category)
        val now = System.currentTimeMillis()
        for (name in names) {
            val key = EntityKeys.of(name)
            if (key.isEmpty()) continue
            val existing = entityDao.getByKey(key)
            if (existing == null) {
                entityDao.upsert(
                    EntityEntity(
                        entityKey = key,
                        name = name,
                        rawName = name,
                        category = category,
                        provider = provider,
                        status = if (provider.isBlank()) EntityStatus.LOCAL else EntityStatus.PENDING,
                        updatedAt = now,
                    ),
                )
                continue
            }
            val providerChanged = provider != existing.provider &&
                (provider.isNotBlank() || existing.provider.isNotBlank())
            if (providerChanged) {
                entityDao.upsert(
                    EntityEntity(
                        entityKey = key,
                        name = name,
                        rawName = existing.rawName.ifBlank { name },
                        category = category,
                        provider = provider,
                        status = if (provider.isBlank()) EntityStatus.LOCAL else EntityStatus.PENDING,
                        updatedAt = now,
                    ),
                )
            } else if (existing.category != category) {
                entityDao.upsert(existing.copy(category = category, updatedAt = now))
            }
        }
    }

    suspend fun hasPendingEntityLookups(): Boolean =
        entityDao.getByStatus(EntityStatus.PENDING).isNotEmpty()

    /**
     * Looks up official info for pending entities. Returns true when a temporary failure
     * means the queue should be retried later with backoff.
     */
    suspend fun lookupPendingEntities(): Boolean {
        val pending = entityDao.getByStatus(EntityStatus.PENDING)
        val allSaves = saveDao.getAll()
        for (entity in pending) {
            val provider = entity.provider.ifBlank { providerForCategory(entity.category) }
            if (provider.isBlank()) {
                entityDao.upsert(
                    entity.copy(provider = "", status = EntityStatus.LOCAL, updatedAt = System.currentTimeMillis()),
                )
                continue
            }
            val hasKey = if (provider == EntityProvider.OFFICIAL) {
                aiSettings.geminiKey().isNotBlank()
            } else {
                providerKeys.keyFor(provider).isNotBlank()
            }
            if (providerNeedsKey(provider) && !hasKey) {
                val message = if (provider == EntityProvider.OFFICIAL) {
                    "Add your Gemini API key in Settings to look up official software info."
                } else {
                    "Add your ${providerLabel(provider)} API key in Settings."
                }
                entityDao.upsert(
                    entity.copy(
                        provider = provider,
                        status = EntityStatus.NEEDS_KEY,
                        statusMessage = message,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                continue
            }
            val contextText = if (provider == EntityProvider.OFFICIAL) {
                allSaves.asSequence()
                    .filter { save ->
                        save.foundEntityNames().any { EntityKeys.of(it) == entity.entityKey }
                    }
                    .flatMap { save ->
                        sequenceOf(save.title, save.description, save.takeaways)
                    }
                    .filter { it.isNotBlank() }
                    .joinToString("\n")
                    .take(2200)
            } else {
                ""
            }
            when (val outcome = entityResolver.lookup(entity.copy(provider = provider), contextText)) {
                is LookupOutcome.Resolved -> entityDao.upsert(entity.resolvedWith(outcome, provider))
                is LookupOutcome.Ambiguous -> entityDao.upsert(
                    entity.copy(
                        provider = provider,
                        status = EntityStatus.PICK,
                        statusMessage = "",
                        candidatesJson = EntityCandidates.toJson(outcome.candidates),
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                LookupOutcome.NotFound -> entityDao.upsert(
                    entity.copy(
                        provider = provider,
                        status = EntityStatus.NOT_FOUND,
                        statusMessage = "",
                        candidatesJson = "[]",
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                is LookupOutcome.NeedsKey -> entityDao.upsert(
                    entity.copy(
                        provider = provider,
                        status = EntityStatus.NEEDS_KEY,
                        statusMessage = outcome.message,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                is LookupOutcome.Failed -> entityDao.upsert(
                    entity.copy(
                        provider = provider,
                        status = EntityStatus.FAILED,
                        statusMessage = outcome.message.take(300),
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                LookupOutcome.Retry -> return true
            }
        }
        return false
    }

    private fun EntityEntity.resolvedWith(outcome: LookupOutcome.Resolved, provider: String): EntityEntity {
        val details = outcome.details
        val cleanSynopsis = details.synopsis.trim()
            .takeUnless { it.isBlank() || it.equals("null", true) || it.equals("undefined", true) }
            ?: synopsis
        val cleanGenres = details.genres.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("null", true) && !it.equals("undefined", true) }
            .joinToString(", ")
        return copy(
            provider = provider,
            providerId = details.providerId,
            name = details.name.ifBlank { name },
            coverUrl = details.coverUrl,
            year = details.year,
            genres = cleanGenres,
            synopsis = cleanSynopsis,
            score = details.score,
            link = details.link,
            status = EntityStatus.RESOLVED,
            statusMessage = "",
            candidatesJson = "[]",
            updatedAt = System.currentTimeMillis(),
        )
    }

    /** Applies the user's pick from an uncertain match. Returns false when details couldn't load. */
    suspend fun pickEntityCandidate(entityKey: String, candidateId: String): Boolean {
        val entity = entityDao.getByKey(entityKey) ?: return false
        val candidate = EntityCandidates.fromJson(entity.candidatesJson).firstOrNull { it.id == candidateId }
            ?: return false
        val outcome = entityResolver.resolveCandidate(entity, candidate)
        return when (outcome) {
            is LookupOutcome.Resolved -> {
                entityDao.upsert(entity.resolvedWith(outcome, entity.provider))
                true
            }
            else -> false
        }
    }

    /** Puts an entity back in the lookup queue (used after adding a key or from the entity page). */
    suspend fun retryEntityLookup(entityKey: String): Boolean {
        val entity = entityDao.getByKey(entityKey) ?: return false
        if (entity.status == EntityStatus.RESOLVED) return false
        val provider = providerForCategory(entity.category)
        if (provider.isBlank()) return false
        entityDao.upsert(
            entity.copy(
                provider = provider,
                status = EntityStatus.PENDING,
                statusMessage = "",
                candidatesJson = "[]",
                updatedAt = System.currentTimeMillis(),
            ),
        )
        EntityLookupScheduler.schedule(appContext)
        return true
    }

    /** Retry entities that were waiting for this provider's key after the key changes. */
    suspend fun resetEntitiesForProvider(provider: String) {
        val waiting = entityDao.getAll().filter {
            it.provider == provider && (it.status == EntityStatus.NEEDS_KEY || it.status == EntityStatus.FAILED)
        }
        waiting.forEach { entity ->
            entityDao.upsert(
                entity.copy(
                    status = EntityStatus.PENDING,
                    statusMessage = "",
                    candidatesJson = "[]",
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun markAnalysisFailed(id: String, message: String) {
        saveDao.updateStatusWithMessage(id, SaveStatus.ANALYSIS_FAILED, message.take(MAX_STATUS_MESSAGE))
    }

    suspend fun setWaitingMessageForAllPending(message: String) {
        saveDao.setStatusMessageForStatus(SaveStatus.FETCHED, message.take(MAX_STATUS_MESSAGE))
    }

    suspend fun setWaitingMessageForSave(id: String, message: String) {
        saveDao.updateStatusWithMessage(id, SaveStatus.FETCHED, message.take(MAX_STATUS_MESSAGE))
    }

    /** Retry pending and failed analyses after the user changes the API key or model. */
    suspend fun retryFailedAnalyses() {
        saveDao.resetFailedAnalyses(SaveStatus.FETCHED, SaveStatus.ANALYSIS_FAILED)
        saveDao.clearStatusMessage(SaveStatus.FETCHED)
    }

    /** Puts a save back in the AI queue. The worker waits if no Gemini key is set. */
    suspend fun reanalyzeSave(id: String) {
        val save = saveDao.getByIds(listOf(id)).firstOrNull() ?: return
        clearWorkIdentificationTried(save.id)
        saveDao.updateStatusWithMessage(save.id, SaveStatus.FETCHED, "")
        AnalysisScheduler.schedule(appContext)
    }

    /** Hides a save from Saves and Library, or restores it. */
    suspend fun setArchived(id: String, archived: Boolean) {
        saveDao.setArchived(id, archived)
    }

    suspend fun needsVideoDownload(saveId: String): Boolean {
        val save = saveDao.getByIds(listOf(saveId)).firstOrNull() ?: return false
        return needsVideoDownload(save)
    }

    /** Instagram/TikTok saves analyzed before videos were kept have no local video yet. */
    private fun needsVideoDownload(save: SaveEntity): Boolean {
        if (save.source != "instagram" && save.source != "tiktok") return false
        if (save.sourceUrl.isNullOrBlank()) return false
        if (save.imagePaths.isNotBlank()) return false
        if (save.status != SaveStatus.ANALYZED && save.status != SaveStatus.ANALYSIS_FAILED) return false
        return save.media.none { File(it).isFile }
    }

    /** Downloads the video again for an old Instagram/TikTok save, with the real reason on failure. */
    suspend fun ensureVideoForSave(saveId: String): VideoDownloadResult {
        val save = saveDao.getByIds(listOf(saveId)).firstOrNull()
            ?: return VideoDownloadResult.Failed("This save was removed.")
        if (save.media.any { File(it).isFile }) return VideoDownloadResult.Ready
        if (!needsVideoDownload(save)) return VideoDownloadResult.NotNeeded
        synchronized(videoDownloadLock) {
            if (!videoDownloadsInProgress.add(saveId)) return VideoDownloadResult.NotNeeded
        }
        try {
            val url = save.sourceUrl ?: return VideoDownloadResult.Failed("This save has no source link.")
            val sourceName = if (save.source == "tiktok") "TikTok" else "Instagram"
            return withContext(Dispatchers.IO) {
                when (val outcome = contentFetcher.fetch(url)) {
                    FetchOutcome.NetworkError -> VideoDownloadResult.Failed(
                        "Couldn't reach $sourceName. Check your connection.",
                    )
                    is FetchOutcome.Unavailable -> VideoDownloadResult.Failed(
                        cleanVideoError(outcome.reason),
                    )
                    is FetchOutcome.Success -> {
                        val videos = outcome.content.media.filter { it.isVideo }
                        if (videos.isEmpty()) {
                            val partialReason = outcome.content.failureReason?.takeIf { it.isNotBlank() }
                            val hasImages = outcome.content.media.any { !it.isVideo }
                            return@withContext VideoDownloadResult.Failed(
                                when {
                                    partialReason != null -> cleanVideoError(partialReason)
                                    hasImages -> "This post contains images, not a video."
                                    else -> "$sourceName returned no video for this post."
                                },
                            )
                        }
                        val paths = mutableListOf<String>()
                        for (ref in videos) {
                            val path = ref.localFile?.takeIf { File(it).isFile }
                                ?: fileDownloader.downloadMedia(ref, "media")
                            if (path != null) paths += path
                        }
                        if (paths.isEmpty()) {
                            return@withContext VideoDownloadResult.Failed(
                                "$sourceName returned a video, but the file couldn't be downloaded.",
                            )
                        }
                        val stillExists = saveDao.getByIds(listOf(saveId)).firstOrNull() != null
                        if (!stillExists) {
                            paths.forEach { deleteOwnedFile(it, "media") }
                            return@withContext VideoDownloadResult.Failed("This save was removed.")
                        }
                        saveDao.updateMediaPaths(saveId, paths.joinToString("\n"))
                        VideoDownloadResult.Ready
                    }
                }
            }
        } finally {
            synchronized(videoDownloadLock) { videoDownloadsInProgress.remove(saveId) }
        }
    }

    private fun cleanVideoError(reason: String): String = reason
        .replace(Regex("""\s+"""), " ")
        .trim()
        .take(320)
        .ifBlank { "The video couldn't be fetched." }

    suspend fun videoStorage(): VideoStorage = withContext(Dispatchers.IO) {
        val files = File(appContext.filesDir, "media").listFiles()?.filter { it.isFile }.orEmpty()
        VideoStorage(bytes = files.sumOf { it.length() }, videos = files.size)
    }

    /** Frees all downloaded videos. Old saves download again when opened or reanalyzed. */
    suspend fun deleteAllVideos() {
        withContext(Dispatchers.IO) {
            File(appContext.filesDir, "media").listFiles()?.forEach { it.delete() }
        }
        saveDao.clearAllMediaPaths()
    }

    private val videoDownloadLock = Any()
    private val videoDownloadsInProgress = mutableSetOf<String>()

    suspend fun existingTypeTags(): List<String> = saveDao.getAll()
        .mapNotNull { it.type.takeIf(String::isNotBlank) }
        .distinct()
        .sortedBy { it.lowercase() }

    private fun normalizeTypeTag(raw: String, existing: List<String>): String {
        val clean = raw.trim()
            .replace(Regex("""\s+"""), " ")
            .trim('.', ',', ';', ':', '#')
            .take(32)
        if (clean.isEmpty()) return "Other"
        existing.firstOrNull { it.equals(clean, ignoreCase = true) }?.let { return it }
        val singular = clean.removeSuffix("s")
        if (singular != clean) {
            existing.firstOrNull { it.equals(singular, ignoreCase = true) }?.let { return it }
        }
        return clean.split(' ').joinToString(" ") { word ->
            word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
    }

    /**
     * One-time backfill for saves created before original titles were stored. Restores the source
     * title/caption exactly, keeps user-edited titles, and flags titles that need AI translation
     * or a specific title.
     */
    suspend fun backfillTitles() {
        val unprepared = saveDao.getUnpreparedTitles()
        for (save in unprepared) {
            // Link saves still waiting for their first fetch get their original title from the fetch.
            if (save.sourceUrl != null && (save.status.isEmpty() || save.status == SaveStatus.PENDING_FETCH)) continue
            val derived = deriveOriginalFromStored(save)
            val looksEdited = save.entityName.isNotBlank() &&
                !save.entityName.equals("unknown", ignoreCase = true) &&
                !save.title.trim().equals(save.entityName.trim(), ignoreCase = true)
            when {
                looksEdited -> {
                    saveDao.applyPreparedTitle(
                        id = save.id,
                        originalTitle = derived ?: save.originalTitle,
                        title = save.title,
                        titleEdited = true,
                        titleNeedsAi = false,
                    )
                }
                save.source == "image" -> {
                    saveDao.applyPreparedTitle(save.id, "", save.title, false, false)
                }
                save.source == "instagram" || save.source == "tiktok" -> {
                    val original = derived.orEmpty()
                    if (original.isNotBlank()) {
                        val needsAi = containsNonLatinLetters(original)
                        saveDao.applyPreparedTitle(save.id, original, original, false, needsAi)
                    } else {
                        // No usable caption line: the AI will make a specific title.
                        saveDao.applyPreparedTitle(save.id, "", save.title, false, true)
                    }
                }
                save.source == "web" || save.source == "youtube" -> {
                    val original = derived.orEmpty()
                    if (original.isNotBlank()) {
                        val needsAi = containsNonLatinLetters(original)
                        saveDao.applyPreparedTitle(save.id, original, original, false, needsAi)
                    } else {
                        // Fetch the page/video title again in the title worker.
                        saveDao.applyPreparedTitle(save.id, "", save.title, false, true)
                    }
                }
                else -> {
                    val original = derived?.takeIf { it.isNotBlank() } ?: save.title
                    val needsAi = containsNonLatinLetters(original)
                    saveDao.applyPreparedTitle(save.id, original, original, false, needsAi)
                }
            }
        }
    }

    suspend fun getPendingTitleFixes(): List<SaveEntity> =
        saveDao.getAll().filter { isPendingTitleFix(it) }

    suspend fun hasPendingTitleFixes(): Boolean = saveDao.getAll().any { isPendingTitleFix(it) }

    private fun isPendingTitleFix(save: SaveEntity): Boolean {
        if (!save.titlePrepared || save.titleEdited) return false
        if (save.titleNeedsAi) return true
        return save.originalTitle.isBlank() &&
            (save.source == "web" || save.source == "youtube") &&
            !save.sourceUrl.isNullOrBlank()
    }

    /** Translates or creates the title for one save without re-analyzing its other fields. */
    suspend fun fixPendingTitle(save: SaveEntity, apiKey: String, model: String): TitleOutcome {
        var original = save.originalTitle.trim()
        var captionContext: String? = null

        val needsFetch = original.isBlank() && !save.sourceUrl.isNullOrBlank() &&
            (
                save.source == "web" || save.source == "youtube" ||
                    ((save.source == "instagram" || save.source == "tiktok") && save.contentText.isBlank())
                )
        if (needsFetch) {
            val url = save.sourceUrl.orEmpty()
            when (val fetched = contentFetcher.fetch(url)) {
                FetchOutcome.NetworkError -> return TitleOutcome.TransientError
                is FetchOutcome.Unavailable -> {
                    if (save.source == "web" || save.source == "youtube") {
                        val fallback = save.title.trim().ifBlank { url }
                        saveDao.applyTitleFix(save.id, fallback, fallback, false)
                        return TitleOutcome.Success(fallback, true)
                    }
                }
                is FetchOutcome.Success -> {
                    val derived = originalTitleFromContent(save.source, fetched.content)
                    if (derived.isNotBlank()) {
                        original = derived
                        if (!containsNonLatinLetters(original)) {
                            saveDao.applyTitleFix(save.id, original, original, false)
                            return TitleOutcome.Success(original, true)
                        }
                    } else if (save.source == "instagram" || save.source == "tiktok") {
                        captionContext = listOfNotNull(
                            fetched.content.description?.takeIf { it.isNotBlank() },
                            fetched.content.contentText?.takeIf { it.isNotBlank() },
                        ).joinToString("\n")
                    }
                }
            }
        }

        val context = buildTitleContext(save, captionContext)
        return when (val outcome = titleClient.resolveTitle(apiKey, model, save.source, original, context)) {
            is TitleOutcome.Success -> {
                val display = when {
                    original.isNotBlank() && outcome.originalIsEnglish && !containsNonLatinLetters(original) -> original
                    outcome.title.isNotBlank() -> outcome.title
                    original.isNotBlank() -> original
                    else -> save.title
                }
                saveDao.applyTitleFix(save.id, original, display, false)
                TitleOutcome.Success(display, outcome.originalIsEnglish)
            }
            else -> outcome
        }
    }

    /** AI couldn't produce a title: keep the original (or current) title and stop retrying. */
    suspend fun applyTitleFallback(save: SaveEntity) {
        val original = save.originalTitle.trim()
        val title = original.ifBlank { save.title }
        saveDao.applyTitleFix(save.id, original, title, false)
    }

    private fun buildTitleContext(save: SaveEntity, overrideCaption: String? = null): String = buildList {
        save.author.takeIf { it.isNotBlank() }?.let { add("Author: $it") }
        if (!overrideCaption.isNullOrBlank()) {
            add(overrideCaption)
        } else {
            save.description.takeIf { it.isNotBlank() && it != save.title }?.let { add(it) }
            save.contentText.takeIf { it.isNotBlank() && it != save.title && it != save.description }?.let { add(it) }
            save.title.takeIf { it.isNotBlank() }?.let { add(it) }
        }
    }.joinToString("\n")

    private fun deriveOriginalFromStored(save: SaveEntity): String? = when (save.source) {
        "instagram", "tiktok" -> captionFirstLineTitle(captionFromContentText(save.contentText))
        "youtube", "web" -> firstNonBlankLine(save.contentText)
        "text", "note" -> save.title.trim().takeIf { it.isNotEmpty() }
        else -> null
    }

    private fun originalTitleFromContent(source: String, content: FetchedContent): String = when (source) {
        "instagram", "tiktok" -> {
            val caption = content.description?.takeIf { it.isNotBlank() }
                ?: content.title.orEmpty()
            captionFirstLineTitle(caption)
        }
        else -> content.title?.trim().orEmpty()
    }

    /** Imported saves waiting for a slow background thumbnail fetch. */
    suspend fun hasPendingThumbnailFetches(): Boolean =
        saveDao.getAll().any { it.needsThumbnailFetch && it.thumbnailPath == null }

    suspend fun fetchPendingThumbnails(maxCount: Int): ThumbnailBatchResult = withContext(Dispatchers.IO) {
        val pending = saveDao.getAll()
            .filter { it.needsThumbnailFetch && it.thumbnailPath == null }
            .sortedBy { it.createdAt }
        var processed = 0
        var retry = false
        for (save in pending) {
            if (processed >= maxCount) {
                return@withContext ThumbnailBatchResult(retryNeeded = false, hasMore = true)
            }
            val url = save.sourceUrl?.takeIf { it.isNotBlank() }
            if (url == null) {
                saveDao.clearNeedsThumbnailFetch(save.id)
                processed++
                continue
            }
            when (val outcome = contentFetcher.fetch(url)) {
                FetchOutcome.NetworkError -> {
                    retry = true
                    processed++
                    break
                }
                is FetchOutcome.Unavailable -> {
                    // Post is gone or private: keep the save with a placeholder card.
                    saveDao.clearNeedsThumbnailFetch(save.id)
                }
                is FetchOutcome.Success -> {
                    val thumbUrl = outcome.content.thumbnailUrl
                    val path = if (!thumbUrl.isNullOrBlank()) {
                        fileDownloader.downloadThumbnail(thumbUrl, outcome.content.thumbnailHeaders)
                    } else {
                        null
                    }
                    if (path != null) {
                        val aspect = ImageInfo.aspectRatio(path).takeIf { it > 0f } ?: save.aspectRatio
                        saveDao.applyFetchedThumbnail(save.id, path, aspect)
                    } else {
                        saveDao.clearNeedsThumbnailFetch(save.id)
                    }
                }
            }
            processed++
            if (processed < maxCount) delay(THUMBNAIL_DELAY_MS)
        }
        val remaining = saveDao.getAll().any { it.needsThumbnailFetch && it.thumbnailPath == null }
        ThumbnailBatchResult(retryNeeded = retry, hasMore = remaining)
    }

    /** Fills in aspect ratios for saves created before the staggered grid existed. */
    suspend fun backfillAspectRatios() {
        val missing = saveDao.getAll().filter { it.aspectRatio <= 0f && it.thumbnailPath != null }
        for (save in missing) {
            val aspect = withContext(Dispatchers.IO) { ImageInfo.aspectRatio(save.thumbnailPath) }
            if (aspect > 0f) saveDao.updateAspectRatio(save.id, aspect)
        }
    }

    /** Resolves Instagram `/share/` links saved while offline and warns if one turns out to be a duplicate. */
    suspend fun resolvePendingShareLinks() {
        val pending = saveDao.getAll().filter { save ->
            save.sourceUrl?.let(ShareLinks::isInstagramShareUrl) == true
        }
        for (save in pending) {
            val oldUrl = save.sourceUrl ?: continue
            val resolved = linkResolver.resolve(oldUrl) ?: continue
            val duplicate = findDuplicateLink(resolved, excludeId = save.id)
            saveDao.applyResolvedUrl(save.id, oldUrl, resolved)
            if (duplicate != null) {
                PendingNotices.add(appContext, "You already saved this link: ${duplicate.title}")
            }
        }
    }

    /**
     * Fetches content for link saves that are waiting for it. Returns true when a temporary
     * network failure means the work should be retried later.
     */
    suspend fun fetchPendingContent(): Boolean {
        val pending = saveDao.getAll().filter { save ->
            save.sourceUrl != null && (save.status.isEmpty() || save.status == SaveStatus.PENDING_FETCH)
        }
        var retryNeeded = false
        for (save in pending) {
            val url = save.sourceUrl ?: continue
            when (val outcome = contentFetcher.fetch(url)) {
                FetchOutcome.NetworkError -> retryNeeded = true
                is FetchOutcome.Unavailable -> {
                    saveDao.applyFetchResult(
                        id = save.id,
                        title = save.title,
                        originalTitle = save.originalTitle,
                        author = save.author,
                        description = save.description,
                        contentText = save.contentText,
                        thumbnailPath = save.thumbnailPath,
                        imagePaths = save.imagePaths,
                        mediaPaths = save.mediaPaths,
                        status = SaveStatus.NEEDS_MORE_INFO,
                        aspectRatio = save.aspectRatio,
                    )
                }
                is FetchOutcome.Success -> {
                    val content = outcome.content
                    var complete = content.complete
                    var thumbnailPath = save.thumbnailPath
                    val imagePaths = mutableListOf<String>()
                    val mediaPaths = mutableListOf<String>()
                    withContext(Dispatchers.IO) {
                        val thumbUrl = content.thumbnailUrl
                        if (!thumbUrl.isNullOrBlank()) {
                            fileDownloader.downloadThumbnail(thumbUrl, content.thumbnailHeaders)?.let {
                                thumbnailPath = it
                            }
                        }
                        if (content.media.isNotEmpty()) {
                            content.media.forEach { ref ->
                                if (ref.isVideo) {
                                    val path = ref.localFile ?: fileDownloader.downloadMedia(ref, "media")
                                    if (path != null) mediaPaths += path else complete = false
                                } else {
                                    val path = ref.localFile ?: fileDownloader.downloadMedia(ref, "images")
                                    if (path != null) imagePaths += path else complete = false
                                }
                            }
                        }
                    }
                    val aspectRatio = ImageInfo.aspectRatio(thumbnailPath).takeIf { it > 0f }
                        ?: imagePaths.firstOrNull()?.let { ImageInfo.aspectRatio(it) }?.takeIf { it > 0f }
                        ?: save.aspectRatio
                    val fetchedOriginal = originalTitleFromContent(save.source, content)
                    val originalTitle = fetchedOriginal.ifBlank { save.originalTitle }
                    saveDao.applyFetchResult(
                        id = save.id,
                        title = fetchedOriginal.ifBlank { save.title },
                        originalTitle = originalTitle,
                        author = content.author.orEmpty(),
                        description = content.description.orEmpty(),
                        contentText = content.contentText.orEmpty().take(20_000),
                        thumbnailPath = thumbnailPath,
                        imagePaths = imagePaths.joinToString("\n"),
                        mediaPaths = mediaPaths.joinToString("\n"),
                        status = if (complete) SaveStatus.FETCHED else SaveStatus.NEEDS_MORE_INFO,
                        aspectRatio = aspectRatio,
                    )
                }
            }
        }
        return retryNeeded
    }

    private suspend fun copyCover(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val dir = File(appContext.filesDir, "covers").apply { mkdirs() }
            val dest = File(dir, "${UUID.randomUUID()}.cover")
            val input = appContext.contentResolver.openInputStream(uri) ?: return@withContext null
            input.use { source ->
                dest.outputStream().use { target -> source.copyTo(target) }
            }
            if (dest.length() == 0L) {
                dest.delete()
                null
            } else {
                dest.absolutePath
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private fun copySharedImage(uri: Uri): String? {
        val dir = File(appContext.filesDir, "images").apply { mkdirs() }
        val extension = when (appContext.contentResolver.getType(uri)?.lowercase()) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/heic", "image/heif" -> "heic"
            else -> "jpg"
        }
        val dest = File(dir, "${UUID.randomUUID()}.$extension")
        return try {
            val input = appContext.contentResolver.openInputStream(uri) ?: return null
            input.use { source ->
                dest.outputStream().use { target -> source.copyTo(target) }
            }
            if (dest.length() == 0L) {
                dest.delete()
                null
            } else {
                dest.absolutePath
            }
        } catch (e: Exception) {
            dest.delete()
            null
        }
    }

    private suspend fun deleteOwnedFile(path: String?, dirName: String) {
        if (path == null) return
        withContext(Dispatchers.IO) {
            val dir = File(appContext.filesDir, dirName).canonicalFile
            val file = File(path).canonicalFile
            if (file.parentFile == dir) file.delete()
        }
    }

    companion object {
        private const val MAX_STATUS_MESSAGE = 160
        private const val THUMBNAIL_DELAY_MS = 2500L
    }
}

data class ThumbnailBatchResult(val retryNeeded: Boolean, val hasMore: Boolean)

data class VideoStorage(val bytes: Long, val videos: Int)

sealed interface VideoDownloadResult {
    data object Ready : VideoDownloadResult
    data object NotNeeded : VideoDownloadResult
    data class Failed(val reason: String) : VideoDownloadResult
}

/** Removes the trailing "Author: @name" line that contentText adds after the caption. */
internal fun captionFromContentText(contentText: String): String {
    val lines = contentText.lines().toMutableList()
    while (lines.isNotEmpty()) {
        val last = lines.last().trim()
        if (last.isEmpty()) {
            lines.removeAt(lines.size - 1)
            continue
        }
        if (last.startsWith("Author: @") || last.startsWith("Author:")) {
            lines.removeAt(lines.size - 1)
            continue
        }
        break
    }
    return lines.joinToString("\n").trim()
}

/** First caption line with hashtags removed; blank when nothing useful is left. */
internal fun captionFirstLineTitle(caption: String?): String {
    if (caption.isNullOrBlank()) return ""
    val firstLine = caption.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() }
        ?: return ""
    val noHashtags = firstLine
        .replace(Regex("""(^|\s)#[^\s#]+"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
    val withoutMentions = noHashtags
        .replace(Regex("""(^|\s)@[A-Za-z0-9._]+"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
    val useful = withoutMentions.any { it.isLetterOrDigit() }
    return if (useful) noHashtags else ""
}

internal fun firstNonBlankLine(text: String?): String? =
    text?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() }

internal fun containsNonLatinLetters(text: String): Boolean =
    text.any { it.isLetter() && it.code > 0x024F }
