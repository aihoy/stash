package com.stash.app.data.fetch

import com.stash.app.data.share.ShareLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException

/**
 * Fetches a public Instagram post without logging in.
 * Order: public embed page (caption, author, thumbnail and media, including carousels),
 * then the logged-out web page data, then youtubedl-android as the last resort.
 */
class InstagramFetcher(
    private val client: OkHttpClient,
    private val ytDlp: YtDlpFetcher,
) {
    private sealed interface Outcome {
        data class Ok(val content: FetchedContent) : Outcome
        data object NetworkError : Outcome
        data class NoData(val reason: String) : Outcome
    }

    private data class HttpResult(val code: Int, val finalUrl: String, val body: String)

    suspend fun fetch(url: String): FetchOutcome {
        if (ShareLinks.isInstagramShareUrl(url)) return FetchOutcome.NetworkError
        val postUrl = ShareLinks.instagramPostUrl(url)
            ?: return FetchOutcome.Unavailable("Not an Instagram post URL")
        val shortcode = postUrl.trimEnd('/').substringAfterLast('/')
        if (shortcode.isBlank()) return FetchOutcome.Unavailable("Missing Instagram shortcode")

        var networkError = false
        var partial: FetchedContent? = null
        val reasons = mutableListOf<String>()

        when (val embed = withContext(Dispatchers.IO) { fetchEmbed(shortcode) }) {
            is Outcome.Ok -> {
                val content = withContext(Dispatchers.IO) { withInstagramComments(embed.content) }
                if (content.complete) return FetchOutcome.Success(content)
                partial = combinePartial(partial, content)
            }
            Outcome.NetworkError -> networkError = true
            is Outcome.NoData -> reasons += embed.reason
        }

        when (val web = withContext(Dispatchers.IO) { fetchWebData(shortcode) }) {
            is Outcome.Ok -> {
                val content = withContext(Dispatchers.IO) { withInstagramComments(web.content) }
                if (content.complete) {
                    return FetchOutcome.Success(fillFrom(content, partial))
                }
                partial = combinePartial(partial, content)
            }
            Outcome.NetworkError -> networkError = true
            is Outcome.NoData -> reasons += web.reason
        }

        when (val yt = ytDlp.fetch(postUrl)) {
            is FetchOutcome.Success -> {
                if (yt.content.complete) {
                    return FetchOutcome.Success(fillFrom(yt.content, partial))
                }
                partial = combinePartial(partial, yt.content)
            }
            FetchOutcome.NetworkError -> {
                networkError = true
                reasons += "yt-dlp: network error"
            }
            is FetchOutcome.Unavailable -> reasons += yt.reason
        }

        partial?.let {
            return FetchOutcome.Success(
                it.copy(
                    complete = false,
                    failureReason = reasons.distinct().joinToString(" · ").ifBlank { it.failureReason },
                ),
            )
        }
        return if (reasons.isNotEmpty()) {
            FetchOutcome.Unavailable(reasons.distinct().joinToString(" · "))
        } else if (networkError) {
            FetchOutcome.NetworkError
        } else {
            FetchOutcome.Unavailable("Instagram content not available")
        }
    }

    private fun get(url: String, headers: Map<String, String>): HttpResult {
        val builder = Request.Builder().url(url)
        headers.forEach { (name, value) -> builder.header(name, value) }
        client.newCall(builder.build()).execute().use { response ->
            return HttpResult(response.code, response.request.url.toString(), response.body.string())
        }
    }

    // ---------- Method A: public embed page ----------

    private fun fetchEmbed(shortcode: String): Outcome {
        return try {
            val result = get(
                "https://www.instagram.com/p/$shortcode/embed/captioned/",
                mapOf(
                    "User-Agent" to FetchHttp.INSTAGRAM_APP_USER_AGENT,
                    "Accept-Language" to "en-US,en;q=0.9",
                ),
            )
            if (result.code >= 500) return Outcome.NetworkError
            if (result.code != 200) return Outcome.NoData("embed: HTTP ${result.code}")
            val media = extractEmbedMedia(result.body)
                ?: return Outcome.NoData("embed: no public media")
            Outcome.Ok(parseEmbedMedia(media))
        } catch (e: IOException) {
            Outcome.NetworkError
        } catch (e: Exception) {
            Outcome.NoData("embed: failed")
        }
    }

    private fun extractEmbedMedia(html: String): JSONObject? {
        val marker = "\"contextJSON\":\""
        val markerIndex = html.indexOf(marker)
        if (markerIndex < 0) return null
        val start = markerIndex + marker.length - 1
        var end = start + 1
        while (end < html.length) {
            val c = html[end]
            if (c == '\\') {
                end += 2
                continue
            }
            if (c == '"') break
            end++
        }
        if (end >= html.length) return null
        val raw = html.substring(start, end + 1)
        val inner = try {
            JSONTokener(raw).nextValue() as? String
        } catch (e: Exception) {
            null
        } ?: return null
        val ctx = try {
            JSONObject(inner)
        } catch (e: Exception) {
            return null
        }
        return ctx.optJSONObject("gql_data")?.optJSONObject("shortcode_media")
    }

    private fun parseEmbedMedia(media: JSONObject): FetchedContent {
        val headers = mapOf(
            "User-Agent" to FetchHttp.INSTAGRAM_APP_USER_AGENT,
            "Referer" to "https://www.instagram.com/",
        )
        val typename = media.optString("__typename")
        val isVideo = media.optBoolean("is_video", false) || typename == "GraphVideo"
        val username = media.optJSONObject("owner")?.stringOrNull("username")
        val caption = media.optJSONObject("edge_media_to_caption")
            ?.optJSONArray("edges")
            ?.optJSONObject(0)
            ?.optJSONObject("node")
            ?.stringOrNull("text")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val displayUrl = media.stringOrNull("display_url") ?: media.stringOrNull("thumbnail_src")
        val videoUrl = media.stringOrNull("video_url")

        val refs = mutableListOf<MediaRef>()
        val children = media.optJSONObject("edge_sidecar_to_children")?.optJSONArray("edges")
        if (children != null && children.length() > 0) {
            for (index in 0 until children.length()) {
                val node = children.optJSONObject(index)?.optJSONObject("node") ?: continue
                val childVideo = node.stringOrNull("video_url")
                val childIsVideo = node.optBoolean("is_video", false) || node.optString("__typename") == "GraphVideo"
                if (childIsVideo && childVideo != null) {
                    refs += MediaRef(childVideo, headers, isVideo = true)
                } else {
                    node.stringOrNull("display_url")?.let { refs += MediaRef(it, headers, isVideo = false) }
                }
            }
        } else if (isVideo) {
            // A licensed-audio reel has no video_url here; leave media empty so the web page method runs.
            videoUrl?.let { refs += MediaRef(it, headers, isVideo = true) }
        } else {
            displayUrl?.let { refs += MediaRef(it, headers, isVideo = false) }
        }

        return FetchedContent(
            title = cleanTitle(caption),
            author = username,
            description = caption,
            contentText = buildContentText(caption, username),
            thumbnailUrl = displayUrl,
            thumbnailHeaders = headers,
            media = refs,
            platformId = media.stringOrNull("pk") ?: media.stringOrNull("id"),
            platformAuthor = username,
            complete = refs.isNotEmpty(),
        )
    }

    private fun cleanTitle(caption: String?): String? =
        caption?.replace(Regex("""\s+"""), " ")?.trim()?.takeIf { it.isNotEmpty() }

    // ---------- Method B: logged-out web page ----------

    private fun fetchWebData(shortcode: String): Outcome {
        return try {
            val result = get(
                "https://www.instagram.com/p/$shortcode",
                mapOf(
                    "User-Agent" to FetchHttp.INSTAGRAM_WEB_USER_AGENT,
                    "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                    "Accept-Language" to "en-us,en;q=0.5",
                    "Sec-Fetch-Mode" to "navigate",
                ),
            )
            if (result.code >= 500) return Outcome.NetworkError
            if (result.code != 200) return Outcome.NoData("logged-out page: HTTP ${result.code}")
            val info = findProductInfo(result.body)
            val fromData = info?.let { parseWebProduct(it) }
            if (fromData != null) return Outcome.Ok(fromData)
            val meta = parseWebMeta(result.body, result.finalUrl)
            if (meta != null) Outcome.Ok(meta) else Outcome.NoData("logged-out page: no public media")
        } catch (e: IOException) {
            Outcome.NetworkError
        } catch (e: Exception) {
            Outcome.NoData("logged-out page: failed")
        }
    }

    private fun findProductInfo(html: String): JSONObject? {
        for (match in sjsRegex.findAll(html)) {
            val json = try {
                JSONObject(match.groupValues[1])
            } catch (e: Exception) {
                continue
            }
            deepFindProduct(json, 0)?.let { return it }
        }
        return null
    }

    private fun deepFindProduct(node: Any?, depth: Int): JSONObject? {
        if (node == null || depth > 90) return null
        if (node is JSONObject) {
            node.optJSONObject("if_not_gated_logged_out")?.let { return it }
            val keys = node.keys()
            while (keys.hasNext()) {
                val value = node.opt(keys.next())
                if (value is JSONObject || value is JSONArray) {
                    deepFindProduct(value, depth + 1)?.let { return it }
                }
            }
        } else if (node is JSONArray) {
            for (index in 0 until node.length()) {
                deepFindProduct(node.opt(index), depth + 1)?.let { return it }
            }
        }
        return null
    }

    private fun parseWebProduct(info: JSONObject): FetchedContent? {
        val headers = mapOf(
            "User-Agent" to FetchHttp.INSTAGRAM_WEB_USER_AGENT,
            "Referer" to "https://www.instagram.com/",
        )
        val username = info.optJSONObject("user")?.stringOrNull("username")
        val caption = info.optJSONObject("caption")?.stringOrNull("text")?.trim()?.takeIf { it.isNotEmpty() }
        val imageUrl = bestImageUrl(info)
        val refs = mutableListOf<MediaRef>()
        val videos = info.optJSONArray("video_versions")
        val carousel = info.optJSONArray("carousel_media")
        if (videos != null && videos.length() > 0) {
            videos.optJSONObject(0)?.stringOrNull("url")?.let { refs += MediaRef(it, headers, isVideo = true) }
        } else if (carousel != null && carousel.length() > 0) {
            for (index in 0 until carousel.length()) {
                val item = carousel.optJSONObject(index) ?: continue
                val itemVideos = item.optJSONArray("video_versions")
                if (itemVideos != null && itemVideos.length() > 0) {
                    itemVideos.optJSONObject(0)?.stringOrNull("url")?.let { refs += MediaRef(it, headers, isVideo = true) }
                } else {
                    bestImageUrl(item)?.let { refs += MediaRef(it, headers, isVideo = false) }
                }
            }
        } else if (imageUrl != null) {
            refs += MediaRef(imageUrl, headers, isVideo = false)
        }
        if (refs.isEmpty() && caption == null && username == null && imageUrl == null) return null
        return FetchedContent(
            title = cleanTitle(caption),
            author = username,
            description = caption,
            contentText = buildContentText(caption, username),
            thumbnailUrl = imageUrl,
            thumbnailHeaders = headers,
            media = refs,
            platformId = info.stringOrNull("pk") ?: info.stringOrNull("id"),
            platformAuthor = username,
            complete = refs.isNotEmpty(),
        )
    }

    private fun bestImageUrl(info: JSONObject): String? =
        info.optJSONObject("image_versions2")?.optJSONArray("candidates")?.optJSONObject(0)?.stringOrNull("url")

    private fun parseWebMeta(html: String, finalUrl: String): FetchedContent? {
        val meta = HtmlPage.parseMeta(html, finalUrl)
        val username = meta.twitterTitle
            ?.let { Regex("""\(@([A-Za-z0-9._]+)\)""").find(it)?.groupValues?.get(1) }
            ?: meta.url?.let { Regex("""instagram\.com/([A-Za-z0-9._]+)/""").find(it)?.groupValues?.get(1) }
            ?: meta.description?.let { Regex("""\s-\s([A-Za-z0-9._]+)\son\s""").find(it)?.groupValues?.get(1) }
        val caption = meta.title?.let { title ->
            Regex("""on Instagram:\s*"(.*)"\s*$""", RegexOption.DOT_MATCHES_ALL)
                .find(title)?.groupValues?.get(1)
        }?.takeIf { it.isNotBlank() }
        val thumbnail = meta.imageUrl
        if (caption == null && username == null && thumbnail == null) return null
        return FetchedContent(
            title = cleanTitle(caption),
            author = username,
            description = caption,
            contentText = buildContentText(caption, username),
            thumbnailUrl = thumbnail,
            thumbnailHeaders = mapOf(
                "User-Agent" to FetchHttp.INSTAGRAM_WEB_USER_AGENT,
                "Referer" to "https://www.instagram.com/",
            ),
            media = emptyList(),
            complete = false,
        )
    }

    private fun buildContentText(caption: String?, username: String?): String? = buildList {
        caption?.let { add(it) }
        username?.let { add("Author: @$it") }
    }.joinToString("\n").takeIf { it.isNotBlank() }

    private fun combinePartial(current: FetchedContent?, next: FetchedContent): FetchedContent {
        if (current == null) return next
        return current.copy(
            title = current.title ?: next.title,
            author = current.author ?: next.author,
            description = current.description ?: next.description,
            contentText = current.contentText ?: next.contentText,
            thumbnailUrl = current.thumbnailUrl ?: next.thumbnailUrl,
            thumbnailHeaders = current.thumbnailHeaders.ifEmpty { next.thumbnailHeaders },
            media = current.media.ifEmpty { next.media },
            comments = if (current.comments.isNotEmpty()) current.comments else next.comments,
            platformId = current.platformId ?: next.platformId,
            platformAuthor = current.platformAuthor ?: next.platformAuthor,
            complete = false,
        )
    }

    private fun fillFrom(primary: FetchedContent, fallback: FetchedContent?): FetchedContent {
        if (fallback == null) return primary
        return primary.copy(
            title = primary.title ?: fallback.title,
            author = primary.author ?: fallback.author,
            description = primary.description ?: fallback.description,
            contentText = primary.contentText ?: fallback.contentText,
            thumbnailUrl = primary.thumbnailUrl ?: fallback.thumbnailUrl,
            thumbnailHeaders = primary.thumbnailHeaders.ifEmpty { fallback.thumbnailHeaders },
            comments = primary.comments.ifEmpty { fallback.comments },
            platformId = primary.platformId ?: fallback.platformId,
            platformAuthor = primary.platformAuthor ?: fallback.platformAuthor,
        )
    }

    /** Best-effort fetch of public comments; recipes are often posted in the creator's first comment. */
    private fun withInstagramComments(content: FetchedContent): FetchedContent {
        if (content.comments.isNotEmpty()) return content
        val mediaId = content.platformId?.trim()?.takeIf { it.isNotEmpty() } ?: return content
        val comments = fetchPublicComments(mediaId, content.platformAuthor)
        return if (comments.isEmpty()) content else content.copy(comments = comments)
    }

    private fun fetchPublicComments(mediaId: String, author: String?): List<String> {
        return try {
            val cleanId = mediaId.substringBefore('_')
            val result = get(
                "https://www.instagram.com/api/v1/media/$cleanId/comments/?can_support_threading=true&permalink_enabled=false",
                mapOf(
                    "User-Agent" to FetchHttp.INSTAGRAM_WEB_USER_AGENT,
                    "X-IG-App-ID" to "936619743392459",
                    "Accept" to "application/json",
                    "Referer" to "https://www.instagram.com/",
                ),
            )
            if (result.code != 200) return emptyList()
            val array = JSONObject(result.body).optJSONArray("comments") ?: return emptyList()
            val owner = author?.trim()?.removePrefix("@")?.lowercase()
            val ownerComments = mutableListOf<String>()
            val otherComments = mutableListOf<String>()
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val text = item.stringOrNull("text")?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val username = item.optJSONObject("user")?.stringOrNull("username")
                val line = if (username.isNullOrBlank()) text else "@$username: $text"
                val target = if (owner != null && username.equals(owner, ignoreCase = true)) {
                    ownerComments
                } else {
                    otherComments
                }
                if (target.none { it == line }) target += line
                if (ownerComments.size + otherComments.size >= 24) break
            }
            (ownerComments + otherComments).distinct().take(8).map { it.take(2500) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    companion object {
        private val sjsRegex = Regex("""<script[^>]*\bdata-sjs\b[^>]*>([\s\S]*?)</script>""")
    }
}
