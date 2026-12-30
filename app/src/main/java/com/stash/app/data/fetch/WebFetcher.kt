package com.stash.app.data.fetch

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

class WebFetcher(private val client: OkHttpClient) {
    suspend fun fetch(url: String): FetchOutcome = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", FetchHttp.DESKTOP_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            client.newCall(request).execute().use { response ->
                if (response.code >= 500) return@withContext FetchOutcome.NetworkError
                if (!response.isSuccessful) return@withContext FetchOutcome.Unavailable("HTTP ${response.code}")
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.isNotEmpty() &&
                    !contentType.contains("html") &&
                    !contentType.contains("xml") &&
                    !contentType.contains("text/plain")
                ) {
                    return@withContext FetchOutcome.Unavailable("Not a web page")
                }
                val finalUrl = response.request.url.toString()
                val html = response.peekBody(MAX_HTML_BYTES).string()
                val meta = HtmlPage.parseMeta(html, finalUrl)
                val recipeSchema = WebRecipeSchema.extract(html)
                val text = HtmlPage.visibleText(html, 8000)
                val title = meta.title?.takeIf { it.isNotBlank() }
                    ?: recipeSchema?.title?.takeIf { it.isNotBlank() }
                val description = meta.description?.takeIf { it.isNotBlank() }
                    ?: recipeSchema?.description?.takeIf { it.isNotBlank() }
                if (title == null && text.isBlank() && recipeSchema == null) {
                    return@withContext FetchOutcome.Unavailable("No readable content")
                }
                val author = meta.siteName ?: response.request.url.host.removePrefix("www.")
                val contentText = buildList {
                    title?.let { add(it) }
                    description?.let { add(it) }
                    recipeSchema?.text?.takeIf { it.isNotBlank() }?.let { add(it) }
                    if (text.isNotBlank() && text != title) add(text)
                }.joinToString("\n\n").take(MAX_TEXT_CHARS)
                FetchOutcome.Success(
                    FetchedContent(
                        title = title,
                        author = author,
                        description = description ?: recipeSchema?.description ?: text.take(300),
                        contentText = contentText,
                        thumbnailUrl = meta.imageUrl ?: recipeSchema?.imageUrl,
                        thumbnailHeaders = mapOf("Referer" to finalUrl),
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
            FetchOutcome.Unavailable("Web fetch failed")
        }
    }

    companion object {
        private const val MAX_HTML_BYTES = 1_500_000L
        private const val MAX_TEXT_CHARS = 18_000
    }
}
