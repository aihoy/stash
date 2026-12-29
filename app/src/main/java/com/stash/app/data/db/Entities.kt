package com.stash.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object SaveStatus {
    /** Link saved and waiting for its content to be fetched. */
    const val PENDING_FETCH = "pending_fetch"
    /** Content fetched (or local content ready) and ready for analysis. */
    const val FETCHED = "fetched"
    /** Fetching failed; caption/thumbnail may still be partially present. */
    const val NEEDS_MORE_INFO = "needs_more_info"
    /** Content ready and waiting for AI analysis (or analyzed already). */
    const val ANALYZED = "analyzed"
    /** AI analysis finished with a permanent error; content is kept. */
    const val ANALYSIS_FAILED = "analysis_failed"
}

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val coverPath: String? = null,
    val pinned: Boolean = false,
    val createdAt: Long,
)

@Entity(
    tableName = "saves",
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("collectionId")],
)
data class SaveEntity(
    @PrimaryKey val id: String,
    val title: String,
    val type: String,
    val source: String,
    val thumbnailPath: String? = null,
    val sourceUrl: String? = null,
    val collectionId: String? = null,
    val createdAt: Long,
    val note: String = "",
    /** Newline-separated image paths; the first one matches [thumbnailPath]. */
    val imagePaths: String = "",
    val author: String = "",
    val description: String = "",
    val contentText: String = "",
    /** Newline-separated temporary media files (video/images) waiting for AI analysis. */
    val mediaPaths: String = "",
    val status: String = "",
    /** Short reason shown on the card while waiting or after an analysis failure. */
    val statusMessage: String = "",
    /** Width / height of the cover image so cards keep its real shape. 0 = unknown. */
    val aspectRatio: Float = 0f,
    /** Newline-separated AI tags, key takeaways and named entities. */
    val tags: String = "",
    val takeaways: String = "",
    val entities: String = "",
    val entityName: String = "",
    val confidence: Double = 0.0,
)

/** Local images attached to this save (shared images), cover first. */
val SaveEntity.images: List<String>
    get() = when {
        imagePaths.isNotBlank() -> imagePaths.split('\n').filter { it.isNotBlank() }
        source == "image" -> listOfNotNull(thumbnailPath).filter { it.isNotBlank() }
        else -> emptyList()
    }

/** Temporary fetched media waiting for AI analysis; deleted after analysis. */
val SaveEntity.media: List<String>
    get() = if (mediaPaths.isBlank()) emptyList() else mediaPaths.split('\n').filter { it.isNotBlank() }
