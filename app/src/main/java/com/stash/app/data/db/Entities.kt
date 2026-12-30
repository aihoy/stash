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

object EntityStatus {
    /** Waiting for a lookup from an official source. */
    const val PENDING = "pending"
    /** Matched to an official page; details filled in. */
    const val RESOLVED = "resolved"
    /** Several results matched; the user needs to pick one. */
    const val PICK = "pick"
    /** Looked up, nothing found. */
    const val NOT_FOUND = "not_found"
    /** The provider needs an API key (or rejected the saved one). */
    const val NEEDS_KEY = "needs_key"
    /** Official lookup failed with a specific error. */
    const val FAILED = "failed"
    /** No official source for this kind of content; shown with an icon only. */
    const val LOCAL = "local"
}

object EntityProvider {
    const val ANILIST = "anilist"
    const val TMDB = "tmdb"
    const val RAWG = "rawg"
    const val GITHUB = "github"
    /** Official website/store info for software via Gemini web search. */
    const val OFFICIAL = "official"
}

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val coverPath: String? = null,
    val pinned: Boolean = false,
    val createdAt: Long,
    /** Favourite collections are shown first in pickers. */
    val favourite: Boolean = false,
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
    /** Newline-separated local video files kept for playback (Instagram and TikTok). */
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
    /** The source's title/caption line exactly as fetched, before any translation. */
    val originalTitle: String = "",
    /** True when the user edited the title; AI and repair jobs never change it. */
    val titleEdited: Boolean = false,
    /** True when the title still needs an AI translation or a specific title. */
    val titleNeedsAi: Boolean = false,
    /** True once the legacy-title backfill has processed this save. */
    val titlePrepared: Boolean = false,
    /** True until a queued background fetch has tried to get a thumbnail for an imported save. */
    val needsThumbnailFetch: Boolean = false,
    /** Archived saves are hidden from Saves and Library until restored. */
    val archived: Boolean = false,
    /** Starred saves shown in the Favourites filter. */
    val favourite: Boolean = false,
    /** True after the user manually edited this save's entities; AI reanalysis keeps them. */
    val entitiesEdited: Boolean = false,
    /** 0 = active; otherwise the time the save was moved to Trash. */
    val trashedAt: Long = 0L,
)

/** Official cover/info for one thing found in my saves. Keyed by the normalized AI name. */
@Entity(tableName = "entities")
data class EntityEntity(
    @PrimaryKey val entityKey: String,
    /** Display name: the official English name once resolved, otherwise the AI name. */
    val name: String,
    val rawName: String,
    /** Short category, e.g. Anime, Film, Game, Software. */
    val category: String,
    val provider: String = "",
    val providerId: String = "",
    val coverUrl: String = "",
    val year: String = "",
    val genres: String = "",
    val synopsis: String = "",
    val score: String = "",
    val link: String = "",
    val status: String = EntityStatus.PENDING,
    val statusMessage: String = "",
    /** JSON array of alternatives when the match is uncertain. */
    val candidatesJson: String = "[]",
    /** Structured recipe extracted for Recipe entities (ingredients, steps, nutrition). */
    val recipeJson: String = "",
    val updatedAt: Long = 0L,
)

object EntityKeys {
    fun of(name: String): String = name.trim().lowercase().replace(Regex("\\s+"), " ")
}

/** Names the AI found in this save, main entity first, without "unknown". */
fun SaveEntity.foundEntityNames(): List<String> {
    val names = mutableListOf<String>()
    val primary = entityName.trim()
    if (primary.isNotEmpty() && !primary.equals("unknown", ignoreCase = true)) names += primary
    entities.split('\n').forEach { raw ->
        val name = raw.trim()
        if (
            name.isNotEmpty() &&
            !name.equals("unknown", ignoreCase = true) &&
            names.none { it.equals(name, ignoreCase = true) }
        ) {
            names += name
        }
    }
    return names
}

/** Local images attached to this save (shared images), cover first. */
val SaveEntity.images: List<String>
    get() = when {
        imagePaths.isNotBlank() -> imagePaths.split('\n').filter { it.isNotBlank() }
        source == "image" -> listOfNotNull(thumbnailPath).filter { it.isNotBlank() }
        else -> emptyList()
    }

/** Local downloaded videos kept for playback; Instagram and TikTok only. */
val SaveEntity.media: List<String>
    get() = if (mediaPaths.isBlank()) emptyList() else mediaPaths.split('\n').filter { it.isNotBlank() }
