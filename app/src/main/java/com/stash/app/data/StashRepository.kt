package com.stash.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.stash.app.data.db.CollectionEntity
import com.stash.app.data.db.SaveEntity
import com.stash.app.data.db.StashDatabase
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

    val saves: Flow<List<SaveEntity>> = saveDao.observeAll()
    val collections: Flow<List<CollectionEntity>> = collectionDao.observeAll()

    suspend fun createCollection(name: String, coverUri: Uri?): Boolean {
        val coverPath = if (coverUri != null) copyCover(coverUri) ?: return false else null
        collectionDao.upsert(
            CollectionEntity(
                id = UUID.randomUUID().toString(),
                name = name,
                coverPath = coverPath,
                pinned = false,
                createdAt = System.currentTimeMillis(),
            ),
        )
        return true
    }

    suspend fun renameCollection(id: String, name: String) {
        collectionDao.rename(id, name)
    }

    suspend fun setCover(id: String, uri: Uri): Boolean {
        val newPath = copyCover(uri) ?: return false
        val collection = collectionDao.getById(id)
        if (collection == null) {
            deleteOwnedFile(newPath)
            return false
        }
        collectionDao.setCover(id, newPath)
        deleteOwnedFile(collection.coverPath)
        return true
    }

    suspend fun removeCover(id: String) {
        val collection = collectionDao.getById(id) ?: return
        collectionDao.setCover(id, null)
        deleteOwnedFile(collection.coverPath)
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
        deleteOwnedFile(oldCover)
    }

    suspend fun moveSaves(saveIds: List<String>, collectionId: String?) {
        if (saveIds.isEmpty()) return
        saveDao.moveToCollection(saveIds, collectionId)
    }

    suspend fun deleteSaves(saveIds: List<String>) {
        if (saveIds.isEmpty()) return
        saveDao.deleteByIds(saveIds)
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

    private suspend fun deleteOwnedFile(path: String?) {
        if (path == null) return
        withContext(Dispatchers.IO) {
            val coversDir = File(appContext.filesDir, "covers").canonicalFile
            val file = File(path).canonicalFile
            if (file.parentFile == coversDir) file.delete()
        }
    }
}
