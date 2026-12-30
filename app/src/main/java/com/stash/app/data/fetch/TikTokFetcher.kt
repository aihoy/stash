package com.stash.app.data.fetch

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

object TikTokFetcher {
    suspend fun fetch(client: OkHttpClient, ytDlp: YtDlpFetcher, url: String): FetchOutcome {
        val ytOutcome = ytDlp.fetch(url)
        if (ytOutcome is FetchOutcome.Success && ytOutcome.content.complete) return ytOutcome
        val oembed = fetchOEmbed(client, url)
        val ytContent = (ytOutcome as? FetchOutcome.Success)?.content
        val oembedContent = (oembed as? FetchOutcome.Success)?.content
        val combined = when {
            ytContent != null -> combine(ytContent, oembedContent)
            oembedContent != null -> oembedContent
            else -> null
        }
        if (combined != null) {
            val comments = fetchComments(client, url)
            val enriched = if (comments.isEmpty()) combined else combined.copy(comments = comments)
            return FetchOutcome.Success(enriched)
        }
        val ytReason = (ytOutcome as? FetchOutcome.Unavailable)?.reason
        return when {
            ytOutcome is FetchOutcome.NetworkError || oembed is FetchOutcome.NetworkError -> FetchOutcome.NetworkError
            else -> FetchOutcome.Unavailable(ytReason ?: "TikTok content not available")
        }
    }

    private fun combine(primary: FetchedContent, fallback: FetchedContent?): FetchedContent {
        if (fallback == null) return primary
        return primary.copy(
            title = primary.title ?: fallback.title,
            author = primary.author ?: fallback.author,
            description = primary.description ?: fallback.description,
            contentText = primary.contentText ?: fallback.contentText,
            thumbnailUrl = primary.thumbnailUrl ?: fallback.thumbnailUrl,
            complete = false,
        )
    }

    /** Best-effort public top comments; a recipe may be in the first or pinned comment. */
    private suspend fun fetchComments(client: OkHttpClient, url: String): List<String> = withContext(Dispatchers.IO) {
        val videoId = Regex("/video/(\\d+)").find(url)?.groupValues?.get(1)
            ?: Regex("[?&](?:item_id|aweme_id)=(\\d+)").find(url)?.groupValues?.get(1)
            ?: return@withContext emptyList()
        try {
            val request = Request.Builder()
                .url("https://www.tiktok.com/api/comment/list/?aweme_id=$videoId&count=20&cursor=0&aid=1988")
                .header("User-Agent", FetchHttp.MOBILE_USER_AGENT)
                .header("Accept", "application/json")
                .header("Referer", "https://www.tiktok.com/")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val json = JSONObject(response.body.string())
                val comments = json.optJSONArray("comments") ?: return@withContext emptyList()
                val result = mutableListOf<String>()
                for (index in 0 until comments.length()) {
                    val item = comments.optJSONObject(index) ?: continue
                    val text = item.stringOrNull("text")?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                    val user = item.optJSONObject("user")?.stringOrNull("nickname")
                        ?: item.optJSONObject("user")?.stringOrNull("unique_id")
                    result += if (user.isNullOrBlank()) text else "$user: $text"
                    if (result.size >= 8) break
                }
                result.map { it.take(2500) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun fetchOEmbed(client: OkHttpClient, url: String): FetchOutcome = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://www.tiktok.com/oembed?url=" + Uri.encode(url))
                .header("User-Agent", FetchHttp.MOBILE_USER_AGENT)
                .build()
            client.newCall(request).execute().use { response ->
                if (response.code >= 500) return@withContext FetchOutcome.NetworkError
                if (!response.isSuccessful) return@withContext FetchOutcome.Unavailable("TikTok oEmbed ${response.code}")
                val json = JSONObject(response.body.string())
                val title = json.stringOrNull("title")
                val author = json.stringOrNull("author_name") ?: json.stringOrNull("author_unique_id")
                val thumbnail = json.stringOrNull("thumbnail_url")
                val contentText = buildList {
                    title?.let { add(it) }
                    author?.let { add("Author: @$it") }
                }.joinToString("\n").takeIf { it.isNotBlank() }
                if (title == null && author == null && thumbnail == null) {
                    return@withContext FetchOutcome.Unavailable("Empty TikTok metadata")
                }
                FetchOutcome.Success(
                    FetchedContent(
                        title = title,
                        author = author,
                        description = title,
                        contentText = contentText,
                        thumbnailUrl = thumbnail,
                        media = emptyList(),
                        complete = false,
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            FetchOutcome.NetworkError
        } catch (e: Exception) {
            FetchOutcome.Unavailable("TikTok oEmbed failed")
        }
    }
}
