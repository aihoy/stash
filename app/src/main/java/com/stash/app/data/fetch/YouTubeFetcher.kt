package com.stash.app.data.fetch

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException

object YouTubeFetcher {
    private data class PageDetails(
        val title: String? = null,
        val author: String? = null,
        val description: String? = null,
        val comments: List<String> = emptyList(),
        val thumbnail: String? = null,
    )

    suspend fun fetch(client: OkHttpClient, url: String): FetchOutcome = withContext(Dispatchers.IO) {
        var networkError = false
        val oembed = try {
            fetchOEmbed(client, url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            networkError = true
            null
        } catch (e: Exception) {
            null
        }
        val details = try {
            fetchPageDetails(client, url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            networkError = true
            null
        } catch (e: Exception) {
            null
        }

        val title = details?.title?.takeIf { it.isNotBlank() } ?: oembed?.first?.takeIf { it.isNotBlank() }
        val author = details?.author?.takeIf { it.isNotBlank() } ?: oembed?.second?.takeIf { it.isNotBlank() }
        val description = details?.description?.takeIf { it.isNotBlank() }
        if (title == null && author == null && description == null) {
            return@withContext if (networkError) FetchOutcome.NetworkError
            else FetchOutcome.Unavailable("Empty YouTube metadata")
        }
        val thumbnail = realYouTubeThumbnail(client, url)
            ?: details?.thumbnail?.takeIf { it.isNotBlank() }
            ?: oembed?.third?.takeIf { it.isNotBlank() }
        val contentText = buildList {
            title?.let { add(it) }
            author?.let { add("Channel: $it") }
            description?.takeIf { it != title }?.let { add(it) }
        }.joinToString("\n").takeIf { it.isNotBlank() }
        FetchOutcome.Success(
            FetchedContent(
                title = title ?: description,
                author = author,
                description = description ?: title,
                contentText = contentText,
                thumbnailUrl = thumbnail,
                comments = details?.comments.orEmpty(),
                complete = true,
            ),
        )
    }

    private fun fetchOEmbed(client: OkHttpClient, url: String): Triple<String?, String?, String?>? {
        val request = Request.Builder()
            .url("https://www.youtube.com/oembed?format=json&url=" + Uri.encode(url))
            .header("User-Agent", FetchHttp.DESKTOP_USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val json = JSONObject(response.body.string())
            return Triple(
                json.stringOrNull("title"),
                json.stringOrNull("author_name"),
                json.stringOrNull("thumbnail_url"),
            )
        }
    }

    private fun fetchPageDetails(client: OkHttpClient, url: String): PageDetails? {
        val videoId = videoId(url) ?: return null
        val request = Request.Builder()
            .url("https://www.youtube.com/watch?v=$videoId&hl=en&gl=US")
            .header("User-Agent", FetchHttp.DESKTOP_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val html = response.peekBody(MAX_PAGE_BYTES).string()
            val player = extractAssignedObject(html, "ytInitialPlayerResponse")
            val initialData = extractAssignedObject(html, "ytInitialData")
            val video = player?.optJSONObject("videoDetails")
            val title = video?.stringOrNull("title")?.takeIf { it != "null" }
            val author = video?.stringOrNull("author")?.takeIf { it != "null" }
            val description = video?.stringOrNull("shortDescription")?.trim()?.takeIf { it.isNotEmpty() }
            val thumbnail = video?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                ?.let { thumbs -> if (thumbs.length() > 0) thumbs.optJSONObject(thumbs.length() - 1)?.stringOrNull("url") else null }
            val comments = fetchTopComments(client, html, initialData)
            return PageDetails(title, author, description, comments, thumbnail)
        }
    }

    private fun extractAssignedObject(html: String, name: String): JSONObject? {
        val pattern = Regex("""(?:var\s+|window\.)?""" + Regex.escape(name) + """\s*=\s*\{""")
        val match = pattern.find(html) ?: return null
        val start = html.indexOf('{', match.range.first)
        if (start < 0) return null
        return try {
            JSONTokener(html.substring(start)).nextValue() as? JSONObject
        } catch (e: Exception) {
            null
        }
    }

    private fun fetchTopComments(client: OkHttpClient, html: String, initialData: JSONObject?): List<String> {
        val token = initialData?.let { findCommentContinuation(it) } ?: return emptyList()
        val apiKey = Regex(""""INNERTUBE_API_KEY"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.get(1)
            ?: return emptyList()
        val clientVersion = Regex(""""INNERTUBE_CLIENT_VERSION"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.get(1)
            ?: "2.20261229.00.00"
        return try {
            val body = JSONObject()
                .put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject()
                            .put("clientName", "WEB")
                            .put("clientVersion", clientVersion)
                            .put("hl", "en")
                            .put("gl", "US"),
                    ),
                )
                .put("continuation", token)
                .toString()
            val request = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/next?key=$apiKey&prettyPrint=false")
                .header("Content-Type", "application/json")
                .header("User-Agent", FetchHttp.DESKTOP_USER_AGENT)
                .post(body.toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val json = try {
                    JSONObject(response.body.string())
                } catch (e: Exception) {
                    return emptyList()
                }
                val out = mutableListOf<String>()
                collectComments(json, out)
                out.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(8).map { it.take(2500) }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun findCommentContinuation(root: JSONObject): String? {
        fun walk(node: Any?, inComments: Boolean): String? {
            if (node is JSONObject) {
                val identifiers = listOf("panelIdentifier", "targetId", "sectionIdentifier", "identifier")
                    .mapNotNull { key -> node.optString(key).takeIf { it.isNotBlank() } }
                    .joinToString(" ")
                val commentsContext = inComments || identifiers.contains("comment", ignoreCase = true)
                if (commentsContext) {
                    val token = node.optJSONObject("continuationCommand")?.optString("token")
                    if (!token.isNullOrBlank()) return token
                    val endpointToken = node.optJSONObject("continuationEndpoint")
                        ?.optJSONObject("continuationCommand")?.optString("token")
                    if (!endpointToken.isNullOrBlank()) return endpointToken
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val value = node.opt(keys.next())
                    if (value is JSONObject || value is JSONArray) {
                        walk(value, commentsContext)?.let { return it }
                    }
                }
            } else if (node is JSONArray) {
                for (index in 0 until node.length()) {
                    val value = node.opt(index)
                    if (value is JSONObject || value is JSONArray) {
                        walk(value, inComments)?.let { return it }
                    }
                }
            }
            return null
        }
        return walk(root, false)
    }

    private fun collectComments(node: Any?, out: MutableList<String>) {
        if (out.size >= 8) return
        if (node is JSONObject) {
            node.optJSONObject("commentEntityPayload")?.let { payload ->
                val content = payload.optJSONObject("properties")?.optJSONObject("content")
                val text = content?.optString("content")?.trim().orEmpty()
                if (text.isNotEmpty() && out.none { it == text }) out += text
            }
            node.optJSONObject("commentRenderer")?.let { renderer ->
                val runs = renderer.optJSONObject("contentText")?.optJSONArray("runs")
                if (runs != null) {
                    val text = buildString {
                        for (index in 0 until runs.length()) {
                            append(runs.optJSONObject(index)?.optString("text").orEmpty())
                        }
                    }.trim()
                    if (text.isNotEmpty() && out.none { it == text }) out += text
                }
            }
            val keys = node.keys()
            while (keys.hasNext() && out.size < 8) {
                val value = node.opt(keys.next())
                if (value is JSONObject || value is JSONArray) collectComments(value, out)
            }
        } else if (node is JSONArray) {
            for (index in 0 until node.length()) {
                if (out.size >= 8) break
                val value = node.opt(index)
                if (value is JSONObject || value is JSONArray) collectComments(value, out)
            }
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

    private const val MAX_PAGE_BYTES = 3_000_000L
    private val JSON_MEDIA = "application/json".toMediaType()
}
