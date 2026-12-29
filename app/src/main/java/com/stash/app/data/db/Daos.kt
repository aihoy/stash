package com.stash.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CollectionDao {
    @Query("SELECT * FROM collections ORDER BY pinned DESC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections")
    suspend fun getAll(): List<CollectionEntity>

    @Query("SELECT * FROM collections WHERE id = :id")
    suspend fun getById(id: String): CollectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(collection: CollectionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(collections: List<CollectionEntity>)

    @Query("UPDATE collections SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("UPDATE collections SET coverPath = :coverPath WHERE id = :id")
    suspend fun setCover(id: String, coverPath: String?)

    @Query("UPDATE collections SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE collections SET favourite = :favourite WHERE id = :id")
    suspend fun setFavourite(id: String, favourite: Boolean)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface SaveDao {
    @Query("SELECT * FROM saves ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SaveEntity>>

    @Query("SELECT * FROM saves")
    suspend fun getAll(): List<SaveEntity>

    @Query("SELECT * FROM saves WHERE id IN (:saveIds)")
    suspend fun getByIds(saveIds: List<String>): List<SaveEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(saves: List<SaveEntity>)

    @Query("UPDATE saves SET collectionId = NULL WHERE collectionId = :collectionId")
    suspend fun detachFromCollection(collectionId: String)

    @Query("UPDATE saves SET collectionId = :collectionId WHERE id IN (:saveIds)")
    suspend fun moveToCollection(saveIds: List<String>, collectionId: String?)

    @Query(
        "UPDATE saves SET titleEdited = CASE WHEN title != :title THEN 1 ELSE titleEdited END, " +
            "title = :title, note = :note, collectionId = :collectionId WHERE id = :id",
    )
    suspend fun updateDetails(id: String, title: String, note: String, collectionId: String?)

    @Query("UPDATE saves SET sourceUrl = :resolvedUrl, title = CASE WHEN title = :oldUrl THEN :resolvedUrl ELSE title END WHERE id = :id")
    suspend fun applyResolvedUrl(id: String, oldUrl: String, resolvedUrl: String)

    @Query(
        "UPDATE saves SET " +
            "title = CASE WHEN titleEdited = 1 THEN title WHEN :originalTitle != '' THEN :originalTitle ELSE :title END, " +
            "originalTitle = CASE WHEN :originalTitle != '' THEN :originalTitle ELSE originalTitle END, " +
            "titlePrepared = 1, " +
            "author = :author, description = :description, " +
            "contentText = :contentText, thumbnailPath = :thumbnailPath, imagePaths = :imagePaths, " +
            "mediaPaths = :mediaPaths, status = :status, aspectRatio = :aspectRatio WHERE id = :id",
    )
    suspend fun applyFetchResult(
        id: String,
        title: String,
        originalTitle: String,
        author: String,
        description: String,
        contentText: String,
        thumbnailPath: String?,
        imagePaths: String,
        mediaPaths: String,
        status: String,
        aspectRatio: Float,
    )

    @Query("SELECT * FROM saves WHERE titlePrepared = 0")
    suspend fun getUnpreparedTitles(): List<SaveEntity>

    @Query(
        "UPDATE saves SET originalTitle = :originalTitle, title = :title, titleEdited = :titleEdited, " +
            "titleNeedsAi = :titleNeedsAi, titlePrepared = 1 WHERE id = :id",
    )
    suspend fun applyPreparedTitle(
        id: String,
        originalTitle: String,
        title: String,
        titleEdited: Boolean,
        titleNeedsAi: Boolean,
    )

    @Query(
        "UPDATE saves SET originalTitle = :originalTitle, " +
            "title = CASE WHEN titleEdited = 1 THEN title ELSE :title END, " +
            "titleNeedsAi = :titleNeedsAi WHERE id = :id",
    )
    suspend fun applyTitleFix(
        id: String,
        originalTitle: String,
        title: String,
        titleNeedsAi: Boolean,
    )

    @Query("UPDATE saves SET aspectRatio = :aspectRatio WHERE id = :id")
    suspend fun updateAspectRatio(id: String, aspectRatio: Float)

    @Query("UPDATE saves SET mediaPaths = :mediaPaths WHERE id = :id")
    suspend fun updateMediaPaths(id: String, mediaPaths: String)

    @Query("UPDATE saves SET mediaPaths = '' WHERE mediaPaths != ''")
    suspend fun clearAllMediaPaths()

    @Query(
        "UPDATE saves SET title = :title, type = :type, description = :description, tags = :tags, " +
            "takeaways = :takeaways, entities = :entities, entityName = :entityName, " +
            "confidence = :confidence, status = :status, statusMessage = '', titleNeedsAi = 0 WHERE id = :id",
    )
    suspend fun applyAnalysisResult(
        id: String,
        title: String,
        type: String,
        description: String,
        tags: String,
        takeaways: String,
        entities: String,
        entityName: String,
        confidence: Double,
        status: String,
    )

    @Query("UPDATE saves SET status = :status, statusMessage = :message WHERE id = :id")
    suspend fun updateStatusWithMessage(id: String, status: String, message: String)

    @Query("UPDATE saves SET statusMessage = :message WHERE status = :status")
    suspend fun setStatusMessageForStatus(status: String, message: String)

    @Query("UPDATE saves SET statusMessage = '' WHERE status = :status")
    suspend fun clearStatusMessage(status: String)

    @Query("UPDATE saves SET status = :fetched, statusMessage = '' WHERE status = :failed AND trashedAt = 0")
    suspend fun resetFailedAnalyses(fetched: String, failed: String)

    @Query("UPDATE saves SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("UPDATE saves SET archived = :archived WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean)

    @Query(
        "UPDATE saves SET thumbnailPath = :thumbnailPath, aspectRatio = :aspectRatio, " +
            "needsThumbnailFetch = 0 WHERE id = :id",
    )
    suspend fun applyFetchedThumbnail(id: String, thumbnailPath: String?, aspectRatio: Float)

    @Query("UPDATE saves SET entities = :entities WHERE id = :id")
    suspend fun updateEntities(id: String, entities: String)

    @Query("UPDATE saves SET entityName = :entityName, entities = :entities WHERE id = :id")
    suspend fun updateFoundEntity(id: String, entityName: String, entities: String)

    @Query("UPDATE saves SET entityName = :entityName, entities = :entities, entitiesEdited = 1 WHERE id = :id")
    suspend fun updateManualEntities(id: String, entityName: String, entities: String)

    @Query("UPDATE saves SET favourite = :favourite WHERE id = :id")
    suspend fun setFavourite(id: String, favourite: Boolean)

    @Query("UPDATE saves SET tags = :tags WHERE id = :id")
    suspend fun updateTags(id: String, tags: String)

    @Query("UPDATE saves SET type = :newType WHERE id = :id")
    suspend fun setType(id: String, newType: String)

    @Query("UPDATE saves SET type = :newType WHERE type = :oldType COLLATE NOCASE")
    suspend fun renameType(oldType: String, newType: String)

    @Query("UPDATE saves SET trashedAt = :timestamp WHERE id IN (:saveIds)")
    suspend fun setTrashed(saveIds: List<String>, timestamp: Long)

    @Query("UPDATE saves SET trashedAt = 0, archived = 0 WHERE id IN (:saveIds)")
    suspend fun restoreFromTrash(saveIds: List<String>)

    @Query("UPDATE saves SET titleNeedsAi = 1 WHERE id = :id")
    suspend fun markTitleNeedsAi(id: String)

    @Query("DELETE FROM saves WHERE trashedAt > 0 AND trashedAt <= :cutoff")
    suspend fun deleteTrashOlderThan(cutoff: Long)

    @Query("UPDATE saves SET needsThumbnailFetch = 0 WHERE id = :id")
    suspend fun clearNeedsThumbnailFetch(id: String)

    @Query("DELETE FROM saves WHERE id IN (:saveIds)")
    suspend fun deleteByIds(saveIds: List<String>)
}

@Dao
interface EntityDao {
    @Query("SELECT * FROM entities")
    fun observeAll(): Flow<List<EntityEntity>>

    @Query("SELECT * FROM entities")
    suspend fun getAll(): List<EntityEntity>

    @Query("SELECT * FROM entities WHERE entityKey = :key")
    suspend fun getByKey(key: String): EntityEntity?

    @Query("SELECT * FROM entities WHERE status = :status ORDER BY updatedAt ASC")
    suspend fun getByStatus(status: String): List<EntityEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EntityEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<EntityEntity>)

    @Query("DELETE FROM entities WHERE entityKey = :key")
    suspend fun deleteByKey(key: String)

    @Query("UPDATE entities SET category = :newCategory WHERE category = :oldCategory COLLATE NOCASE")
    suspend fun renameCategory(oldCategory: String, newCategory: String)
}
