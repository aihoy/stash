package com.stash.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.stash.app.data.ai.AiAnalysis
import com.stash.app.data.ai.AnalysisScheduler
import com.stash.app.data.db.CollectionEntity
import com.stash.app.data.db.EntityEntity
import com.stash.app.data.db.EntityKeys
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
import com.stash.app.data.fetch.FileDownloader
import com.stash.app.data.fetch.ImageInfo
import com.stash.app.data.settings.ProviderKeysStore
import com.stash.app.data.share.LinkResolver
import com.stash.app.data.share.PendingNotices
import com.stash.app.data.share.ShareLinks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class StashRepository(
    context: Context,
    private val database: StashDatabase,
    private val providerKeys: ProviderKeysStore,
) {
    private val appContext = context.applicationContext
    private val collectionDao = database.collectionDao()
    private val saveDao = database.saveDao()
    private val entityDao = database.entityDao()
    private val linkResolver = LinkResolver()
    private val contentFetcher = ContentFetcher(appContext)
    private val fileDownloader = FileDownloader(appContext)
    private val entityResolver = EntityResolver(providerKeys)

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
                source = ShareLinks.sourceFor(url),
                thumbnailPath = null,
                sourceUrl = url,
                collectionId = collectionId,
                createdAt = now - index,
                status = if (url != null) SaveStatus.PENDING_FETCH else SaveStatus.FETCHED,
            )
        }
        saveDao.upsertAll(saves)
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
                saveDao.upsertAll(
                    listOf(
                        SaveEntity(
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
                        ),
                    ),
                )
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
        val title = analysis.title
            .takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
            ?: save.title
        val existingTypes = saveDao.getAll().mapNotNull { it.type.takeIf(String::isNotBlank) }
        val type = normalizeTypeTag(analysis.type, existingTypes)
        saveDao.applyAnalysisResult(
            id = save.id,
            title = title,
            type = type,
            description = analysis.description.ifBlank { save.description },
            tags = analysis.tags.joinToString("\n"),
            takeaways = analysis.keyTakeaways.joinToString("\n"),
            entities = analysis.entities.joinToString("\n"),
            entityName = analysis.entityName,
            confidence = analysis.confidence,
            status = SaveStatus.ANALYZED,
        )
        deleteMediaFiles(save)
        ensureEntitiesForSave(
            save.copy(
                type = type,
                entities = analysis.entities.joinToString("\n"),
                entityName = analysis.entityName,
            ),
        )
        if (hasPendingEntityLookups()) EntityLookupScheduler.schedule(appContext)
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
        for (entity in pending) {
            val provider = entity.provider.ifBlank { providerForCategory(entity.category) }
            if (provider.isBlank()) {
                entityDao.upsert(
                    entity.copy(provider = "", status = EntityStatus.LOCAL, updatedAt = System.currentTimeMillis()),
                )
                continue
            }
            if (providerNeedsKey(provider) && providerKeys.keyFor(provider).isBlank()) {
                entityDao.upsert(
                    entity.copy(
                        provider = provider,
                        status = EntityStatus.NEEDS_KEY,
                        statusMessage = "Add your ${providerLabel(provider)} API key in Settings.",
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                continue
            }
            when (val outcome = entityResolver.lookup(entity.copy(provider = provider))) {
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
                LookupOutcome.Retry -> return true
            }
        }
        return false
    }

    private fun EntityEntity.resolvedWith(outcome: LookupOutcome.Resolved, provider: String): EntityEntity {
        val details = outcome.details
        return copy(
            provider = provider,
            providerId = details.providerId,
            name = details.name.ifBlank { name },
            coverUrl = details.coverUrl,
            year = details.year,
            genres = details.genres,
            synopsis = details.synopsis,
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
            it.provider == provider && it.status == EntityStatus.NEEDS_KEY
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
        val save = saveDao.getByIds(listOf(id)).firstOrNull()
        saveDao.updateStatusWithMessage(id, SaveStatus.ANALYSIS_FAILED, message.take(MAX_STATUS_MESSAGE))
        if (save != null) deleteMediaFiles(save)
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
        saveDao.updateStatusWithMessage(save.id, SaveStatus.FETCHED, "")
        AnalysisScheduler.schedule(appContext)
    }

    /** Hides a save from Saves and Library, or restores it. */
    suspend fun setArchived(id: String, archived: Boolean) {
        saveDao.setArchived(id, archived)
    }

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

    private suspend fun deleteMediaFiles(save: SaveEntity) {
        save.media.forEach { deleteOwnedFile(it, "media") }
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
                    saveDao.applyFetchResult(
                        id = save.id,
                        title = content.title?.takeIf { it.isNotBlank() } ?: save.title,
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
    }
}
