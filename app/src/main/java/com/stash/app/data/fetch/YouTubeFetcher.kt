package com.stash.app.data.fetch

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

object YouTubeFetcher {
    suspend fun fetch(client: OkHttpClient, url: String): FetchOutcome = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://www.youtube.com/oembed?format=json&url=" + Uri.encode(url))
                .header("User-Agent", FetchHttp.DESKTOP_USER_AGENT)
                .build()
            client.newCall(request).execute().use { response ->
                if (response.code >= 500) return@withContext FetchOutcome.NetworkError
                if (!response.isSuccessful) return@withContext FetchOutcome.Unavailable("YouTube oEmbed ${response.code}")
                val json = JSONObject(response.body.string())
                val title = json.stringOrNull("title")
                val author = json.stringOrNull("author_name")
                if (title == null && author == null) {
                    return@withContext FetchOutcome.Unavailable("Empty YouTube metadata")
                }
                val thumbnail = realYouTubeThumbnail(client, url) ?: json.stringOrNull("thumbnail_url")
                val contentText = buildList {
                    title?.let { add(it) }
                    author?.let { add("Channel: $it") }
                }.joinToString("\n").takeIf { it.isNotBlank() }
                FetchOutcome.Success(
                    FetchedContent(
                        title = title,
                        author = author,
                        description = null,
                        contentText = contentText,
                        thumbnailUrl = thumbnail,
                        media = emptyList(),
                        complete = true,
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            FetchOutcome.NetworkError
        } catch (e: Exception) {
            FetchOutcome.Unavailable("YouTube fetch failed")
        }
    }

    /**
     * YouTube's oEmbed thumbnail is a 4:3 image with black bars. Use the real 16:9 frames
     * (maxresdefault, hq720, then mqdefault) instead.
     */
    private fun realYouTubeThumbnail(client: OkHttpClient, url: String): String? {
        val videoId = videoId(url) ?: return null
        val candidates = listOf("maxresdefault", "hq720", "mqdefault").map { name ->
            "https://i.ytimg.com/vi/$videoId/$name.jpg"
        }
        for (candidate in candidates) {
            try {
                val request = Request.Builder()
                    .url(candidate)
                    .head()
                    .header("User-Agent", FetchHttp.DESKTOP_USER_AGENT)
                    .build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) return candidate
                }
            } catch (e: Exception) {
                // Try the next size.
            }
        }
        return "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"
    }

    private fun videoId(url: String): String? {
        val uri = Uri.parse(url)
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
        if (host == "youtu.be") {
            return uri.pathSegments.firstOrNull { it.isNotBlank() }
        }
        if (!host.endsWith("youtube.com") && !host.endsWith("youtube-nocookie.com")) return null
        uri.getQueryParameter("v")?.takeIf { it.isNotBlank() }?.let { return it }
        val first = uri.pathSegments.firstOrNull()
        if (first in listOf("shorts", "embed", "live", "v")) {
            return uri.pathSegments.getOrNull(1)?.takeIf { it.isNotBlank() }
        }
        return null
    }
}
