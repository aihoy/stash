package com.stash.app.data.share

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat

data class SharePayload(
    val texts: List<String>,
    val images: List<Uri>,
) {
    val isEmpty: Boolean get() = texts.isEmpty() && images.isEmpty()
    val isImageShare: Boolean get() = images.isNotEmpty()
    val primaryUrl: String? get() = texts.firstNotNullOfOrNull(ShareLinks::firstUrl)
}

object ShareIntents {
    fun parse(intent: Intent): SharePayload {
        val action = intent.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) {
            return SharePayload(emptyList(), emptyList())
        }
        val type = intent.type.orEmpty().lowercase()
        val texts = textValues(intent, action)
        val images = streamUris(intent, action)
        val preferImage = type.startsWith("image/") ||
            (type == "*/*" && texts.isEmpty() && images.isNotEmpty())
        return if (preferImage) {
            SharePayload(emptyList(), images)
        } else {
            SharePayload(texts, images.takeIf { texts.isEmpty() }.orEmpty())
        }
    }

    @Suppress("DEPRECATION")
    private fun textValues(intent: Intent, action: String): List<String> {
        val raw = intent.extras?.get(Intent.EXTRA_TEXT) ?: return emptyList()
        val values = if (action == Intent.ACTION_SEND_MULTIPLE) {
            when (raw) {
                is Iterable<*> -> raw.mapNotNull { it?.toString() }
                is Array<*> -> raw.mapNotNull { it?.toString() }
                else -> emptyList()
            }
        } else {
            when (raw) {
                is CharSequence -> listOf(raw.toString())
                is Iterable<*> -> raw.mapNotNull { it?.toString() }
                else -> emptyList()
            }
        }
        return values.map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun streamUris(intent: Intent, action: String): List<Uri> {
        return if (action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?.filterNotNull()
                .orEmpty()
        } else {
            listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        }
    }
}

object ShareLinks {
    private val urlPattern = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val trailingPunctuation = Regex("""[).,;:!?\]}]+$""")
    private val whitespace = Regex("""\s+""")

    private val instagramPostKinds = setOf("reel", "reels", "p", "tv")
    private val postUrlPattern = Regex(
        """https?://(?:www\.)?instagram\.com/(reel|reels|p|tv)/([A-Za-z0-9_-]{5,})""",
        RegexOption.IGNORE_CASE,
    )
    private val encodedPostUrlPattern = Regex(
        """instagram\.com(?:/|%2F)(reel|reels|p|tv)(?:/|%2F)([A-Za-z0-9_-]{5,})""",
        RegexOption.IGNORE_CASE,
    )
    private val relativePostPathPattern = Regex(
        """(?<!share)/(reel|reels|p|tv)/([A-Za-z0-9_-]{5,})""",
        RegexOption.IGNORE_CASE,
    )
    private val shortcodePattern = Regex(""""shortcode":"([A-Za-z0-9_-]{5,})"""")

    fun firstUrl(text: String): String? {
        val match = urlPattern.find(text)?.value ?: return null
        val url = match.replace(trailingPunctuation, "")
        return url.takeIf { it.length > "https://".length }
    }

    fun titleFor(text: String, url: String?): String {
        val clean = text.trim().replace(whitespace, " ")
        return clean.ifEmpty { url ?: "Shared link" }
    }

    fun sourceFor(url: String?): String {
        if (url == null) return "text"
        val host = hostOf(url) ?: return "web"
        return when {
            isInstagramHost(host) -> "instagram"
            host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be" -> "youtube"
            host == "tiktok.com" || host.endsWith(".tiktok.com") -> "tiktok"
            else -> "web"
        }
    }

    fun hostOf(url: String?): String? {
        if (url == null) return null
        return Uri.parse(url).host?.lowercase()?.removePrefix("www.")
    }

    private fun isInstagramHost(host: String): Boolean =
        host == "instagram.com" || host.endsWith(".instagram.com") ||
            host == "instagr.am" || host.endsWith(".instagr.am")

    fun isInstagramShareUrl(url: String): Boolean {
        val uri = Uri.parse(url.trim())
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return false
        if (!isInstagramHost(host)) return false
        val first = uri.path.orEmpty().split('/').firstOrNull { it.isNotEmpty() }?.lowercase()
        return first == "share"
    }

    /**
     * Returns the real `https://www.instagram.com/reel/<code>/` (or `/p/`, `/tv/`) address
     * if [url] already points at a post. Share links (`/share/...`) return null because their
     * token still has to be resolved online.
     */
    fun instagramPostUrl(url: String): String? {
        val uri = Uri.parse(url.trim())
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
        if (!isInstagramHost(host)) return null
        val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
        for (index in 0 until segments.size - 1) {
            val kind = segments[index].lowercase()
            if (kind in instagramPostKinds && (index == 0 || segments[index - 1].lowercase() != "share")) {
                return instagramPostUrl(kind, segments[index + 1])
            }
        }
        return null
    }

    private fun instagramPostUrl(kind: String, code: String): String {
        val cleanKind = if (kind.equals("reels", ignoreCase = true)) "reel" else kind.lowercase()
        return "https://www.instagram.com/$cleanKind/$code/"
    }

    /** Pulls the real post URL out of a resolved `/share/` page (meta tags, redirect scripts, etc.). */
    fun findInstagramPostUrl(page: String): String? {
        val normalized = page.replace("\\/", "/")
        postUrlPattern.find(normalized)?.let { match ->
            return instagramPostUrl(match.groupValues[1], match.groupValues[2])
        }
        encodedPostUrlPattern.find(normalized)?.let { match ->
            return instagramPostUrl(match.groupValues[1], match.groupValues[2])
        }
        relativePostPathPattern.find(normalized)?.let { match ->
            return instagramPostUrl(match.groupValues[1], match.groupValues[2])
        }
        shortcodePattern.find(normalized)?.let { match ->
            return instagramPostUrl("p", match.groupValues[1])
        }
        return null
    }

    /**
     * Produces a stable key for a link so the same content shared with different
     * tracking parameters or short-link hosts is recognized as a duplicate.
     */
    fun normalize(url: String): String {
        val trimmed = url.trim()
        val uri = Uri.parse(trimmed)
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return trimmed.lowercase()
        val path = uri.path.orEmpty().trimEnd('/')

        if (host == "youtu.be" || host == "youtube.com" || host == "m.youtube.com") {
            val videoId = when {
                host == "youtu.be" -> path.removePrefix("/").substringBefore('/')
                path == "/watch" -> uri.getQueryParameter("v").orEmpty()
                path.startsWith("/shorts/") -> path.removePrefix("/shorts/").substringBefore('/')
                path.startsWith("/live/") -> path.removePrefix("/live/").substringBefore('/')
                else -> ""
            }
            if (videoId.isNotEmpty()) return "youtube:$videoId"
        }

        if (isInstagramHost(host)) {
            val segments = path.split('/').filter { it.isNotEmpty() }
            for (index in 0 until segments.size - 1) {
                val kind = segments[index].lowercase()
                if (kind in instagramPostKinds && (index == 0 || segments[index - 1].lowercase() != "share")) {
                    return "instagram:${segments[index + 1]}"
                }
            }
        }

        return "$host$path"
    }
}
