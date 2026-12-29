package com.stash.app.data.entities

import android.util.Base64
import com.stash.app.data.ai.GeminiClient
import com.stash.app.data.ai.SoftwareSearchInfo
import com.stash.app.data.ai.SoftwareSearchOutcome
import com.stash.app.data.fetch.HtmlPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Software lookup: asks Gemini what the software is, then verifies an official website / store
 * page. For GitHub links it searches the official repository by exact name and uses the repo's
 * homepage when there is one. Never sends the user to random forks or unrelated repos.
 */
class SoftwareClient(private val gemini: GeminiClient = GeminiClient()) {
    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    private data class PageInfo(
        val finalUrl: String,
        val title: String = "",
        val description: String = "",
        val imageUrl: String = "",
        val iconUrl: String = "",
    )

    private data class GitHubRepo(
        val fullName: String,
        val htmlUrl: String,
        val homepage: String,
        val description: String,
        val avatarUrl: String,
        val year: String,
    )

    private sealed interface GitHubResult {
        data class Found(val repo: GitHubRepo) : GitHubResult
        data object NotFound : GitHubResult
        data object Retry : GitHubResult
    }

    suspend fun lookup(
        name: String,
        contextText: String,
        apiKey: String,
        model: String,
    ): LookupOutcome {
        var outcome = gemini.searchSoftwareInfo(apiKey, model, name, contextText)
        if (outcome is SoftwareSearchOutcome.AuthOrConfigError) {
            return LookupOutcome.NeedsKey(outcome.message)
        }
        // If Google Search grounding is unavailable or finds nothing, fall back to the
        // model's own knowledge (candidate URLs are still verified below).
        if (outcome !is SoftwareSearchOutcome.Success || outcome.info == null) {
            outcome = gemini.searchSoftwareInfoTextOnly(apiKey, model, name, contextText)
        }
        if (outcome is SoftwareSearchOutcome.AuthOrConfigError) {
            return LookupOutcome.NeedsKey(outcome.message)
        }
        if (outcome is SoftwareSearchOutcome.RateLimited || outcome is SoftwareSearchOutcome.TransientError) {
            return LookupOutcome.Retry
        }
        if (outcome is SoftwareSearchOutcome.PermanentError) {
            return LookupOutcome.Failed(outcome.message)
        }
        val info = (outcome as? SoftwareSearchOutcome.Success)?.info

        // 1. Try the model's own website / store candidates (ignore GitHub candidates here).
        if (info != null) {
            val websiteCandidates = (listOf(info.officialUrl) + info.candidateUrls)
                .mapNotNull { cleanUrl(it) }
                .filter { !isGitHub(it) }
                .distinct()
            for (candidate in websiteCandidates) {
                val page = withContext(Dispatchers.IO) { fetchPage(candidate) } ?: continue
                if (pageMatchesName(name, page) || isTrustedHost(candidate)) {
                    return resolvedFromWebsite(name, info, cleanUrl(page.finalUrl) ?: candidate, page)
                }
            }
        }

        // 2. For an official GitHub project, find the exact-name repo (highest stars) and use its homepage.
        return when (val gh = withContext(Dispatchers.IO) { findOfficialGitHubRepo(name) }) {
            is GitHubResult.Retry -> LookupOutcome.Retry
            GitHubResult.NotFound -> LookupOutcome.NotFound
            is GitHubResult.Found -> resolveFromGitHub(name, info, gh.repo)
        }
    }

    private suspend fun resolveFromGitHub(
        rawName: String,
        info: SoftwareSearchInfo?,
        repo: GitHubRepo,
    ): LookupOutcome {
        var link = repo.htmlUrl
        var page: PageInfo? = null
        val homepage = cleanUrl(repo.homepage)
        if (homepage != null && !isGitHub(homepage)) {
            val fetched = withContext(Dispatchers.IO) { fetchPage(homepage) }
            if (fetched != null && pageMatchesName(rawName, fetched)) {
                link = cleanUrl(fetched.finalUrl) ?: homepage
                page = fetched
            }
        }
        if (page == null) {
            page = withContext(Dispatchers.IO) { fetchPage(repo.htmlUrl) }
        }
        val pageDesc = page?.description?.cleanText().orEmpty().takeUnless { isGenericGitHubText(it) }.orEmpty()
        val description = info?.description?.cleanText().orEmpty()
            .ifBlank { repo.description.cleanText().takeUnless { isGenericGitHubText(it) }.orEmpty() }
            .ifBlank { withContext(Dispatchers.IO) { repoReadmeSummary(repo.fullName) } }
            .ifBlank { pageDesc }
        val categories = info?.categories.orEmpty().map { it.cleanText() }.filter { it.isNotEmpty() }
            .ifEmpty { fallbackCategories(description + " " + repo.description + " " + rawName) }
        val pageImage = cleanUrl(page?.imageUrl)?.takeUnless { isAutoGeneratedGitHubCard(it) }
        val cover = pageImage
            ?: cleanUrl(repo.avatarUrl)
            ?: cleanUrl(page?.iconUrl)
            ?: faviconFor(link)
        return LookupOutcome.Resolved(
            EntityDetails(
                providerId = repo.fullName,
                name = info?.name?.cleanText().orEmpty().ifBlank { rawName },
                coverUrl = cover,
                year = repo.year.ifBlank { info?.year?.cleanText().orEmpty() },
                genres = categories.joinToString(", "),
                synopsis = description,
                score = "",
                link = link,
            ),
        )
    }

    private fun resolvedFromWebsite(
        rawName: String,
        info: SoftwareSearchInfo,
        link: String,
        page: PageInfo?,
    ): LookupOutcome {
        val cleanName = info.name.cleanText().ifBlank { rawName }
        val description = info.description.cleanText()
            .ifBlank { page?.description?.cleanText().orEmpty() }
        val categories = info.categories.map { it.cleanText() }.filter { it.isNotEmpty() }
            .ifEmpty { fallbackCategories(description + " " + cleanName) }
        val cover = cleanUrl(page?.imageUrl)
            ?: cleanUrl(page?.iconUrl)
            ?: faviconFor(link)
        return LookupOutcome.Resolved(
            EntityDetails(
                providerId = link.toHttpUrlOrNull()?.host.orEmpty(),
                name = cleanName,
                coverUrl = cover,
                year = info.year.cleanText(),
                genres = categories.joinToString(", "),
                synopsis = description,
                score = "",
                link = link,
            ),
        )
    }

    private fun findOfficialGitHubRepo(name: String): GitHubResult {
        val compact = name.lowercase().filter { it.isLetterOrDigit() }
        if (compact.length < 3) return GitHubResult.NotFound
        val url = "https://api.github.com/search/repositories".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("q", "$name in:name")
            ?.addQueryParameter("sort", "stars")
            ?.addQueryParameter("order", "desc")
            ?.addQueryParameter("per_page", "10")
            ?.build()
            ?.toString() ?: return GitHubResult.NotFound
        val response = apiGet(url) ?: return GitHubResult.Retry
        if (response.first == 403 || response.first == 429 || response.first >= 500) return GitHubResult.Retry
        if (response.first != 200) return GitHubResult.NotFound
        return try {
            val items = JSONObject(response.second).optJSONArray("items") ?: return GitHubResult.NotFound
            var best: JSONObject? = null
            var bestStars = -1
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                if (item.optBoolean("fork", false)) continue
                val repoName = item.optString("name")
                val repoCompact = repoName.lowercase().filter { it.isLetterOrDigit() }
                if (repoCompact != compact) continue
                val stars = item.optInt("stargazers_count", 0)
                if (stars > bestStars) {
                    best = item
                    bestStars = stars
                }
            }
            val item = best ?: return GitHubResult.NotFound
            val fullName = item.optString("full_name").trim()
            val htmlUrl = item.optString("html_url").trim()
            if (fullName.isBlank() || !htmlUrl.startsWith("https://github.com/")) return GitHubResult.NotFound
            GitHubResult.Found(
                GitHubRepo(
                    fullName = fullName,
                    htmlUrl = htmlUrl,
                    homepage = item.optString("homepage").trim(),
                    description = item.optString("description").trim(),
                    avatarUrl = item.optJSONObject("owner")?.optString("avatar_url").orEmpty(),
                    year = item.optString("created_at").take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }.orEmpty(),
                ),
            )
        } catch (e: Exception) {
            GitHubResult.NotFound
        }
    }

    private fun repoReadmeSummary(fullName: String): String {
        val response = apiGet("https://api.github.com/repos/$fullName/readme") ?: return ""
        if (response.first != 200) return ""
        return try {
            val content = JSONObject(response.second).optString("content").replace("\n", "")
            if (content.isBlank()) return ""
            val markdown = String(Base64.decode(content, Base64.DEFAULT), Charsets.UTF_8)
            extractReadmeParagraph(markdown)
        } catch (e: Exception) {
            ""
        }
    }

    private fun extractReadmeParagraph(markdown: String): String {
        val paragraphs = mutableListOf<String>()
        val current = mutableListOf<String>()
        fun flush() {
            if (current.isNotEmpty()) {
                paragraphs += current.joinToString(" ").replace(Regex("""\s+"""), " ").trim()
                current.clear()
            }
        }
        for (raw in markdown.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) {
                flush()
                continue
            }
            if (
                line.startsWith("#") || line.startsWith(">") || line.startsWith("|") ||
                line.startsWith("```") || line.startsWith("![") || line.startsWith("<") ||
                line.matches(Regex("^[-=]{3,}$"))
            ) {
                continue
            }
            val withoutBullet = line.removePrefix("- ").removePrefix("* ").trim()
            val cleaned = withoutBullet
                .replace(Regex("""!\[[^\]]*]\([^)]*\)"""), "")
                .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
                .replace(Regex("""[*_`]"""), "")
                .trim()
            if (cleaned.length >= 3) current += cleaned
        }
        flush()
        val firstIndex = paragraphs.indexOfFirst { it.length >= 70 }
        if (firstIndex < 0) {
            return paragraphs.firstOrNull { it.isNotBlank() }.orEmpty().let { truncateAtSentence(it, 700) }
        }
        var summary = paragraphs[firstIndex]
        val next = paragraphs.getOrNull(firstIndex + 1)
        if (summary.endsWith(":") && next != null && next.length >= 40) {
            summary = "$summary $next"
        }
        return truncateAtSentence(summary, 700)
    }

    private fun truncateAtSentence(text: String, maxLength: Int): String {
        if (text.length <= maxLength) return text
        val head = text.substring(0, maxLength)
        val sentenceEnd = listOf(head.lastIndexOf(". "), head.lastIndexOf("! "), head.lastIndexOf("? "))
            .maxOrNull() ?: -1
        if (sentenceEnd >= maxLength / 2) return head.substring(0, sentenceEnd + 1).trim()
        val period = head.lastIndexOf('.')
        if (period >= maxLength / 2) return head.substring(0, period + 1).trim()
        val space = head.lastIndexOf(' ')
        val cut = if (space > 0) space else maxLength
        return head.substring(0, cut).trimEnd() + "…"
    }

    private fun fallbackCategories(text: String): List<String> {
        val lower = text.lowercase()
        return when {
            lower.contains("programming language") || lower.contains("rust-like") ||
                (lower.contains("compiler") && lower.contains("language")) -> listOf("Programming language")
            lower.contains("wallpaper") -> listOf("Desktop customization")
            lower.contains("coding agent") || lower.contains("ai coding") -> listOf("Coding agent")
            lower.contains("galaxy") || lower.contains("one ui") -> listOf("Android app")
            lower.contains("browser") -> listOf("Web browser")
            lower.contains("game") -> listOf("Game")
            else -> listOf("Software")
        }
    }

    private fun isGenericGitHubText(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase()
        return lower.startsWith("contribute to ") && lower.contains("development by creating an account on github")
    }

    private fun apiGet(url: String): Pair<Int, String>? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Stash/1.0 (Android)")
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .build()
            client.newCall(request).execute().use { response ->
                response.code to response.body.string()
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun fetchPage(url: String): PageInfo? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val finalUrl = response.request.url.toString()
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.isNotEmpty() && !contentType.contains("html") && !contentType.contains("xml")) {
                    return PageInfo(finalUrl)
                }
                val html = response.peekBody(MAX_HTML_BYTES).string()
                val lower = html.lowercase()
                if (parkedMarkers.any { lower.contains(it) }) return null
                val meta = HtmlPage.parseMeta(html, finalUrl)
                PageInfo(
                    finalUrl = finalUrl,
                    title = meta.title.orEmpty(),
                    description = meta.description.orEmpty(),
                    imageUrl = meta.imageUrl.orEmpty(),
                    iconUrl = findIcon(html, finalUrl).orEmpty(),
                )
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun pageMatchesName(name: String, page: PageInfo): Boolean {
        val probe = name.lowercase().filter { it.isLetterOrDigit() }
        if (probe.length < 3) return false
        val text = (page.title + " " + page.description).lowercase().filter { it.isLetterOrDigit() }
        return text.contains(probe)
    }

    private fun findIcon(html: String, baseUrl: String): String? {
        var best: String? = null
        var bestScore = 0
        linkTagRegex.findAll(html).forEach { match ->
            val tag = match.value
            val rel = attr("rel", tag)?.lowercase() ?: return@forEach
            if (!rel.contains("icon")) return@forEach
            val href = attr("href", tag) ?: return@forEach
            val resolved = baseUrl.toHttpUrlOrNull()?.resolve(href)?.toString() ?: return@forEach
            val score = when {
                rel.contains("apple-touch-icon") -> 3
                rel.contains("icon") -> 2
                else -> 1
            }
            if (score > bestScore) {
                best = resolved
                bestScore = score
            }
        }
        return best
    }

    private fun attr(name: String, tag: String): String? {
        val regex = Regex("""(?is)\b$name\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""")
        val m = regex.find(tag) ?: return null
        return m.groupValues[1].ifEmpty { m.groupValues[2].ifEmpty { m.groupValues[3] } }.takeIf { it.isNotBlank() }
    }

    private fun isAutoGeneratedGitHubCard(url: String): Boolean {
        val host = url.toHttpUrlOrNull()?.host?.lowercase() ?: return false
        return host == "opengraph.githubassets.com"
    }

    private fun isGitHub(url: String): Boolean {
        val host = url.toHttpUrlOrNull()?.host?.lowercase() ?: return false
        return host == "github.com" || host == "www.github.com" || host == "gist.github.com"
    }

    private fun isTrustedHost(url: String): Boolean {
        val host = url.toHttpUrlOrNull()?.host?.lowercase() ?: return false
        return host == "samsung.com" || host.endsWith(".samsung.com") ||
            host == "play.google.com" || host == "apps.apple.com" ||
            host == "t3.codes" || host.endsWith(".t3.codes")
    }

    private fun faviconFor(url: String): String {
        val host = url.toHttpUrlOrNull()?.host ?: return ""
        return "https://www.google.com/s2/favicons?domain=$host&sz=128"
    }

    private fun cleanUrl(url: String?): String? {
        val clean = url?.trim().orEmpty()
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) return null
        if (clean.contains(" ", ignoreCase = true)) return null
        if (clean.contains("wsimg.com/isteam/stock", ignoreCase = true)) return null
        return clean
    }

    private fun String.cleanText(): String {
        val clean = replace(Regex("""\s+"""), " ").trim()
        return if (clean.equals("null", ignoreCase = true) || clean.equals("undefined", ignoreCase = true)) "" else clean
    }

    companion object {
        private const val MAX_HTML_BYTES = 400_000L
        private val linkTagRegex = Regex("""(?is)<link\b[^>]*>""")
        private val parkedMarkers = listOf(
            "domain is for sale",
            "domain for sale",
            "porkbun marketplace",
            "buy this domain",
            "hugedomains",
            "afternic",
            "sedo.com",
            "may be for sale",
            "make an offer on this domain",
            "godaddy website builder",
            "go daddy website builder",
            "starfield technologies; go daddy",
            "img1.wsimg.com/isteam",
            "wsimg.com/isteam/stock",
            "powered by godaddy",
            "website coming soon",
            "site coming soon",
            "site under construction",
            "website under construction",
            "welcome to nginx",
            "apache2 ubuntu default page",
            "default web site page",
        )
    }
}
