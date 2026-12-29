package com.stash.app.data.fetch

import org.json.JSONObject

internal fun JSONObject.stringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

data class MediaRef(
    val url: String = "",
    val headers: Map<String, String> = emptyMap(),
    /** Already downloaded by yt-dlp; no extra HTTP download needed. */
    val localFile: String? = null,
    val isVideo: Boolean = false,
)

data class FetchedContent(
    val title: String? = null,
    val author: String? = null,
    val description: String? = null,
    val contentText: String? = null,
    val thumbnailUrl: String? = null,
    val thumbnailHeaders: Map<String, String> = emptyMap(),
    val media: List<MediaRef> = emptyList(),
    /** False means only partial metadata was found; the save is marked "Needs more info". */
    val complete: Boolean = true,
    /** Why full content couldn't be fetched, used when a video download fails. */
    val failureReason: String? = null,
)

sealed interface FetchOutcome {
    data class Success(val content: FetchedContent) : FetchOutcome
    data object NetworkError : FetchOutcome
    data class Unavailable(val reason: String) : FetchOutcome
}
