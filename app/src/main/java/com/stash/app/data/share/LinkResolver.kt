package com.stash.app.data.share

import com.stash.app.data.fetch.FetchHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Resolves Instagram `/share/` links (which are unique per share and redirect to the real
 * `/reel/` or `/p/` post) into their canonical post address. Other links pass through as-is.
 */
class LinkResolver(
    private val client: OkHttpClient = defaultClient(),
) {
    suspend fun resolve(url: String): String? = withContext(Dispatchers.IO) {
        if (!ShareLinks.isInstagramShareUrl(url)) return@withContext url
        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", FetchHttp.INSTAGRAM_APP_USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            client.newCall(request).execute().use { response ->
                ShareLinks.instagramPostUrl(response.request.url.toString())?.let { return@withContext it }
                response.header("Location")?.let { location ->
                    val target = response.request.url.resolve(location)?.toString() ?: location
                    ShareLinks.instagramPostUrl(target)?.let { return@withContext it }
                }
                val body = response.body.string()
                ShareLinks.findInstagramPostUrl(body)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
    }
}
