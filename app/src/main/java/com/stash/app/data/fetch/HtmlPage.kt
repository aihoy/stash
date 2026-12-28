package com.stash.app.data.fetch

import androidx.core.text.HtmlCompat
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class PageMeta(
    val title: String? = null,
    val description: String? = null,
    val imageUrl: String? = null,
    val siteName: String? = null,
    val twitterTitle: String? = null,
    val url: String? = null,
)

object HtmlPage {
    private val metaTagRegex = Regex("""(?is)<meta\b[^>]*>""")
    private val attrRegex = Regex("""(?is)([a-zA-Z_:][-a-zA-Z0-9_:.]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""")
    private val titleRegex = Regex("""(?is)<title[^>]*>(.*?)</title>""")
    private val stripBlocks = Regex("""(?is)<(script|style|noscript|svg|template|head)[^>]*>.*?</\1\s*>""")
    private val comments = Regex("""(?s)<!--.*?-->""")
    private val tags = Regex("""(?is)<[^>]+>""")
    private val spaces = Regex("""\s+""")

    fun parseMeta(html: String, baseUrl: String): PageMeta {
        val meta = mutableMapOf<String, String>()
        metaTagRegex.findAll(html).forEach { match ->
            val attrs = parseAttrs(match.value)
            val key = (attrs["property"] ?: attrs["name"] ?: attrs["itemprop"])?.lowercase() ?: return@forEach
            val content = attrs["content"] ?: return@forEach
            val decoded = decode(content).trim()
            if (decoded.isNotEmpty() && key !in meta) meta[key] = decoded
        }
        val rawTitle = titleRegex.find(html)?.groupValues?.get(1)?.let(::decode)?.trim()?.takeIf { it.isNotEmpty() }
        val title = meta["og:title"] ?: meta["twitter:title"] ?: rawTitle
        val description = meta["og:description"] ?: meta["description"] ?: meta["twitter:description"]
        val image = meta["og:image"] ?: meta["og:image:secure_url"] ?: meta["twitter:image"] ?: meta["twitter:image:src"]
        val resolvedImage = image?.let { resolveUrl(baseUrl, it) }
        val siteName = meta["og:site_name"] ?: meta["application-name"]
        return PageMeta(
            title = title,
            description = description,
            imageUrl = resolvedImage,
            siteName = siteName,
            twitterTitle = meta["twitter:title"],
            url = meta["og:url"],
        )
    }

    fun visibleText(html: String, maxChars: Int = 8000): String {
        var text = comments.replace(html, " ")
        text = stripBlocks.replace(text, " ")
        text = tags.replace(text, " ")
        text = decode(text)
        text = spaces.replace(text, " ").trim()
        return text.take(maxChars)
    }

    private fun parseAttrs(tag: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        attrRegex.findAll(tag).forEach { match ->
            val name = match.groupValues[1].lowercase()
            val value = match.groupValues[2].ifEmpty {
                match.groupValues[3].ifEmpty { match.groupValues[4] }
            }
            if (name !in result) result[name] = value
        }
        return result
    }

    private fun decode(text: String): String =
        try {
            HtmlCompat.fromHtml(text, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
        } catch (e: Exception) {
            text
        }

    private fun resolveUrl(baseUrl: String, target: String): String? {
        val trimmed = target.trim()
        if (trimmed.isEmpty()) return null
        return baseUrl.toHttpUrlOrNull()?.resolve(trimmed)?.toString()
            ?: trimmed.takeIf { it.startsWith("http") }
    }
}
