package com.stash.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.stash.app.data.db.CollectionEntity
import com.stash.app.data.db.SaveEntity
import com.stash.app.data.db.StashDatabase
import com.stash.app.data.db.images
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
) {
    private val appContext = context.applicationContext
    private val collectionDao = database.collectionDao()
    private val saveDao = database.saveDao()
    private val linkResolver = LinkResolver()

    val saves: Flow<List<SaveEntity>> = saveDao.observeAll()
    val collections: Flow<List<CollectionEntity>> = collectionDao.observeAll()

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
        }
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

    suspend fun hasPendingShareLinks(): Boolean =
        saveDao.getAll().any { it.sourceUrl?.let(ShareLinks::isInstagramShareUrl) == true }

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
}
