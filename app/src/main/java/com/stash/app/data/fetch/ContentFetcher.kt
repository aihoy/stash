package com.stash.app.data.fetch

import android.content.Context
import com.stash.app.data.share.ShareLinks

class ContentFetcher(context: Context) {
    private val client = FetchHttp.client
    private val ytDlp = YtDlpFetcher(context)
    private val instagram = InstagramFetcher(client, ytDlp)
    private val web = WebFetcher(client)

    suspend fun fetch(url: String): FetchOutcome = when (ShareLinks.sourceFor(url)) {
        "instagram" -> instagram.fetch(url)
        "tiktok" -> TikTokFetcher.fetch(client, ytDlp, url)
        "youtube" -> YouTubeFetcher.fetch(client, url)
        else -> web.fetch(url)
    }
}
