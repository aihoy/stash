package com.stash.app.data.entities

import com.stash.app.data.ai.KeyTestResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

internal data class ApiResponse(val code: Int, val body: String, val headers: Headers)

/** Shared small HTTP helper for the cover providers. Never logs URLs or API keys. */
internal object ProviderHttp {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS)
        .build()
    private val jsonMedia = "application/json; charset=utf-8".toMediaTypeOrNull()

    fun get(url: String, headers: Map<String, String> = emptyMap()): ApiResponse? {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "Stash/1.0 (Android)")
            .header("Accept", "application/json")
        headers.forEach { (name, value) -> builder.header(name, value) }
        return execute(builder.get().build())
    }

    fun post(url: String, body: String, headers: Map<String, String> = emptyMap()): ApiResponse? {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "Stash/1.0 (Android)")
            .header("Accept", "application/json")
            .post(body.toRequestBody(jsonMedia))
        headers.forEach { (name, value) -> builder.header(name, value) }
        return execute(builder.build())
    }

    private fun execute(request: Request): ApiResponse? {
        return try {
            client.newCall(request).execute().use { response ->
                ApiResponse(response.code, response.body.string(), response.headers)
            }
        } catch (e: IOException) {
            null
        } catch (e: Exception) {
            null
        }
    }
}

private fun Double.positiveOrNull(): Double? = if (isFinite() && this > 0.0) this else null

private fun scoreText(value: Double?, suffix: String): String {
    val clean = value?.positiveOrNull() ?: return ""
    return String.format(Locale.US, "%.1f", clean) + suffix
}

private fun JSONObject.cleanString(key: String): String {
    if (!has(key) || isNull(key)) return ""
    val value = optString(key).trim()
    return value.takeUnless { it.equals("null", ignoreCase = true) || it.equals("undefined", ignoreCase = true) }.orEmpty()
}

private fun JSONArray.cleanString(index: Int): String {
    if (index !in 0 until length() || isNull(index)) return ""
    val value = optString(index).trim()
    return value.takeUnless { it.equals("null", ignoreCase = true) || it.equals("undefined", ignoreCase = true) }.orEmpty()
}

private fun joinGenres(item: JSONObject): String {
    val genres = item.optJSONArray("genres") ?: return ""
    val names = mutableListOf<String>()
    for (index in 0 until genres.length()) {
        val name = genres.optJSONObject(index)?.cleanString("name")?.trim().orEmpty()
        if (name.isNotEmpty()) names += name
    }
    return names.joinToString(", ")
}

/** AniList GraphQL search for anime, manga and manhwa. No API key needed. */
object AniListClient {
    private const val URL = "https://graphql.anilist.co"
    private val QUERY = """
        query (${'$'}search: String, ${'$'}type: MediaType) {
          Page(page: 1, perPage: 8) {
            media(search: ${'$'}search, type: ${'$'}type, sort: SEARCH_MATCH, isAdult: false) {
              id
              title { romaji english native }
              synonyms
              format
              coverImage { extraLarge large }
              startDate { year }
              genres
              description(asHtml: false)
              averageScore
              siteUrl
            }
          }
        }
    """.trimIndent()

    private data class Parsed(
        val candidate: EntityCandidate,
        val titles: List<String>,
    )

    /** Manual entity search: returns matching candidates without picking one. */
    suspend fun search(name: String, category: String): List<EntityCandidate> = withContext(Dispatchers.IO) {
        val mediaType = if (category.trim().equals("Anime", ignoreCase = true)) "ANIME" else "MANGA"
        val body = JSONObject()
            .put("query", QUERY)
            .put("variables", JSONObject().put("search", name).put("type", mediaType))
            .toString()
        val response = ProviderHttp.post(URL, body, mapOf("Content-Type" to "application/json; charset=utf-8"))
            ?: return@withContext emptyList()
        if (response.code != 200) return@withContext emptyList()
        val parsed = try {
            val root = JSONObject(response.body)
            val media = root.optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media")
                ?: return@withContext emptyList()
            buildList {
                for (index in 0 until media.length()) {
                    media.optJSONObject(index)?.let { item -> parseItem(item) }?.candidate?.let(::add)
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
        parsed.take(8)
    }

    suspend fun lookup(name: String, category: String): LookupOutcome = withContext(Dispatchers.IO) {
        val mediaType = if (category.trim().equals("Anime", ignoreCase = true)) "ANIME" else "MANGA"
        val body = JSONObject()
            .put("query", QUERY)
            .put("variables", JSONObject().put("search", name).put("type", mediaType))
            .toString()
        val response = ProviderHttp.post(URL, body, mapOf("Content-Type" to "application/json; charset=utf-8"))
            ?: return@withContext LookupOutcome.Retry
        when {
            response.code == 429 || response.code >= 500 -> return@withContext LookupOutcome.Retry
            response.code != 200 -> return@withContext LookupOutcome.NotFound
        }
        val parsed = try {
            val root = JSONObject(response.body)
            val media = root.optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media")
                ?: return@withContext LookupOutcome.NotFound
            buildList {
                for (index in 0 until media.length()) {
                    media.optJSONObject(index)?.let { item -> parseItem(item) }?.let(::add)
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
        if (parsed.isEmpty()) return@withContext LookupOutcome.NotFound
        val queryNorm = normalizeTitle(name)
        val exact = parsed.firstOrNull { candidate ->
            candidate.titles.any { normalizeTitle(it) == queryNorm && queryNorm.isNotEmpty() }
        }
        if (exact != null) LookupOutcome.Resolved(exact.candidate.toDetails())
        else LookupOutcome.Ambiguous(parsed.take(6).map { it.candidate })
    }

    private fun parseItem(item: JSONObject): Parsed? {
        val id = item.optInt("id")
        val title = item.optJSONObject("title")
        val romaji = title?.cleanString("romaji")?.trim().orEmpty()
        val english = title?.cleanString("english")?.trim().orEmpty()
        val native = title?.cleanString("native")?.trim().orEmpty()
        val display = english.ifEmpty { romaji }.ifEmpty { native }
        if (id <= 0 || display.isEmpty()) return null
        val synonyms = mutableListOf<String>()
        item.optJSONArray("synonyms")?.let { array ->
            for (index in 0 until array.length()) {
                array.cleanString(index).trim().takeIf { it.isNotEmpty() }?.let(synonyms::add)
            }
        }
        val titles = listOf(romaji, english, native).filter { it.isNotEmpty() } + synonyms
        val cover = item.optJSONObject("coverImage")
        val coverUrl = cover?.cleanString("extraLarge")?.ifBlank { null }
            ?: cover?.cleanString("large").orEmpty()
        val year = item.optJSONObject("startDate")?.optInt("year", 0)
            ?.takeIf { it > 0 }?.toString().orEmpty()
        val scoreValue = item.optInt("averageScore", 0).takeIf { it > 0 }?.toString().orEmpty()
        val score = if (scoreValue.isNotEmpty()) "$scoreValue/100" else ""
        val format = item.cleanString("format").trim()
        val subtitle = listOf(format, year, score).filter { it.isNotEmpty() }.joinToString(" · ")
        val candidate = EntityCandidate(
            id = id.toString(),
            name = display,
            year = year,
            coverUrl = coverUrl,
            subtitle = subtitle.ifEmpty { "AniList" },
            genres = genresFrom(item.optJSONArray("genres")),
            synopsis = cleanSynopsis(item.cleanString("description")),
            score = score,
            link = item.cleanString("siteUrl").trim(),
        )
        return Parsed(candidate, titles)
    }

    private fun genresFrom(array: JSONArray?): String {
        if (array == null) return ""
        val names = mutableListOf<String>()
        for (index in 0 until array.length()) {
            array.cleanString(index).trim().takeIf { it.isNotEmpty() }?.let(names::add)
        }
        return names.joinToString(", ")
    }
}

/** TMDB for films and series. Accepts a v3 API key or a v4 API Read Access Token. */
object TmdbClient {
    private const val BASE = "https://api.themoviedb.org"
    private const val IMAGE_BASE = "https://image.tmdb.org/t/p/w500"
    private const val WEB_BASE = "https://www.themoviedb.org"

    private fun isBearer(key: String): Boolean =
        key.startsWith("eyJ") && key.count { it == '.' } >= 2

    private fun get(path: String, key: String, params: Map<String, String> = emptyMap()): ApiResponse? {
        val url = buildString {
            append(BASE).append(path)
            val query = params.entries.joinToString("&") { (name, value) ->
                "${encode(name)}=${encode(value)}"
            }
            val apiKeyPart = if (isBearer(key)) query else {
                if (query.isEmpty()) "api_key=${encode(key)}" else "$query&api_key=${encode(key)}"
            }
            if (apiKeyPart.isNotEmpty()) append("?").append(apiKeyPart)
        }
        val headers = if (isBearer(key)) mapOf("Authorization" to "Bearer $key") else emptyMap()
        return ProviderHttp.get(url, headers)
    }

    private fun encode(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")

    suspend fun testKey(key: String): KeyTestResult = withContext(Dispatchers.IO) {
        val response = get("/3/authentication", key.trim())
            ?: return@withContext KeyTestResult.Failure("Couldn't reach TMDB. Check your connection.")
        when {
            response.code == 200 -> {
                val success = try {
                    JSONObject(response.body).optBoolean("success", true)
                } catch (e: Exception) {
                    true
                }
                if (success) KeyTestResult.Success
                else KeyTestResult.Failure("Key was rejected. Check the API key.")
            }
            response.code == 401 || response.code == 403 -> KeyTestResult.Failure("Key was rejected. Check the API key.")
            response.code == 429 -> KeyTestResult.Failure("Rate limit reached. Try again shortly.")
            response.code in 500..599 -> KeyTestResult.Failure("TMDB is having trouble right now. Try again shortly.")
            else -> KeyTestResult.Failure("Test failed (${response.code}). Check the key.")
        }
    }

    private data class Parsed(val candidate: EntityCandidate, val titles: List<String>)

    /** Manual entity search for films/series. */
    suspend fun search(name: String, category: String, key: String): List<EntityCandidate> = withContext(Dispatchers.IO) {
        val tv = category.trim().equals("Series", ignoreCase = true)
        val path = if (tv) "/3/search/tv" else "/3/search/movie"
        val response = get(
            path,
            key,
            mapOf(
                "query" to name,
                "include_adult" to "false",
                "language" to "en-US",
                "page" to "1",
            ),
        ) ?: return@withContext emptyList()
        if (response.code != 200) return@withContext emptyList()
        try {
            val results = JSONObject(response.body).optJSONArray("results") ?: return@withContext emptyList()
            buildList {
                for (index in 0 until results.length()) {
                    results.optJSONObject(index)?.let { parseItem(it, tv) }?.candidate?.let(::add)
                    if (size >= 8) break
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun lookup(name: String, category: String, key: String): LookupOutcome = withContext(Dispatchers.IO) {
        val tv = category.trim().equals("Series", ignoreCase = true)
        val path = if (tv) "/3/search/tv" else "/3/search/movie"
        val response = get(
            path,
            key,
            mapOf(
                "query" to name,
                "include_adult" to "false",
                "language" to "en-US",
                "page" to "1",
            ),
        ) ?: return@withContext LookupOutcome.Retry
        when {
            response.code == 401 || response.code == 403 ->
                return@withContext LookupOutcome.NeedsKey("TMDB rejected the API key. Check it in Settings.")
            response.code == 429 || response.code >= 500 -> return@withContext LookupOutcome.Retry
            response.code != 200 -> return@withContext LookupOutcome.NotFound
        }
        val parsed = try {
            val results = JSONObject(response.body).optJSONArray("results")
                ?: return@withContext LookupOutcome.NotFound
            buildList {
                for (index in 0 until results.length()) {
                    results.optJSONObject(index)?.let { parseItem(it, tv) }?.let(::add)
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
        if (parsed.isEmpty()) return@withContext LookupOutcome.NotFound
        val queryNorm = normalizeTitle(name)
        val exact = parsed.firstOrNull { candidate ->
            candidate.titles.any { normalizeTitle(it) == queryNorm && queryNorm.isNotEmpty() }
        }
        if (exact != null) fetchDetails(tv, exact.candidate.id, key, exact.candidate)
        else LookupOutcome.Ambiguous(parsed.take(6).map { it.candidate })
    }

    suspend fun resolveCandidate(category: String, candidate: EntityCandidate, key: String): LookupOutcome =
        withContext(Dispatchers.IO) {
            val tv = category.trim().equals("Series", ignoreCase = true)
            fetchDetails(tv, candidate.id, key, candidate)
        }

    private fun fetchDetails(
        tv: Boolean,
        id: String,
        key: String,
        fallback: EntityCandidate?,
    ): LookupOutcome {
        val path = if (tv) "/3/tv/$id" else "/3/movie/$id"
        val response = get(path, key, mapOf("language" to "en-US"))
            ?: return LookupOutcome.Retry
        when {
            response.code == 401 || response.code == 403 ->
                return LookupOutcome.NeedsKey("TMDB rejected the API key. Check it in Settings.")
            response.code == 429 || response.code >= 500 -> return LookupOutcome.Retry
            response.code != 200 ->
                return if (fallback != null) LookupOutcome.Resolved(fallback.toDetails()) else LookupOutcome.NotFound
        }
        val details = try {
            val item = JSONObject(response.body)
            val title = item.cleanString("title").trim().ifEmpty { item.cleanString("name").trim() }
            if (title.isEmpty()) null else {
                val date = item.cleanString("release_date").ifEmpty { item.cleanString("first_air_date") }
                val details = EntityDetails(
                    providerId = id,
                    name = title,
                    coverUrl = posterUrl(item.cleanString("poster_path")),
                    year = yearFromDate(date),
                    genres = joinGenres(item),
                    synopsis = cleanSynopsis(item.cleanString("overview")),
                    score = scoreText(item.optDouble("vote_average", 0.0), "/10"),
                    link = webLink(tv, id),
                )
                details
            }
        } catch (e: Exception) {
            null
        }
        return if (details != null) LookupOutcome.Resolved(details)
        else if (fallback != null) LookupOutcome.Resolved(fallback.toDetails())
        else LookupOutcome.NotFound
    }

    private fun parseItem(item: JSONObject, tv: Boolean): Parsed? {
        val id = item.optInt("id")
        if (id <= 0) return null
        val title = item.cleanString("title").trim().ifEmpty { item.cleanString("name").trim() }
        val original = item.cleanString("original_title").trim().ifEmpty { item.cleanString("original_name").trim() }
        val display = title.ifEmpty { original }
        if (display.isEmpty()) return null
        val year = yearFromDate(
            item.cleanString("release_date").ifEmpty { item.cleanString("first_air_date") },
        )
        val score = scoreText(item.optDouble("vote_average", 0.0), "/10")
        val categoryLabel = if (tv) "Series" else "Film"
        val subtitle = listOf(categoryLabel, year, score).filter { it.isNotEmpty() }.joinToString(" · ")
        val candidate = EntityCandidate(
            id = id.toString(),
            name = display,
            year = year,
            coverUrl = posterUrl(item.cleanString("poster_path")),
            subtitle = subtitle,
            synopsis = cleanSynopsis(item.cleanString("overview")),
            score = score,
            link = webLink(tv, id.toString()),
        )
        return Parsed(candidate, listOf(title, original).filter { it.isNotEmpty() })
    }

    private fun posterUrl(path: String): String {
        val clean = path.trim()
        return if (clean.isEmpty()) "" else IMAGE_BASE + clean
    }

    private fun webLink(tv: Boolean, id: String): String =
        "$WEB_BASE/${if (tv) "tv" else "movie"}/$id"
}

/** RAWG for games. Needs a free API key. */
object RawgClient {
    private const val BASE = "https://api.rawg.io/api"
    private const val WEB_BASE = "https://rawg.io/games"

    private fun get(path: String, key: String, params: Map<String, String> = emptyMap()): ApiResponse? {
        val query = buildList {
            add("key" to key)
            params.forEach { add(it.key to it.value) }
        }.joinToString("&") { (name, value) -> "${encode(name)}=${encode(value)}" }
        return ProviderHttp.get("$BASE$path?$query")
    }

    private fun encode(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")

    suspend fun testKey(key: String): KeyTestResult = withContext(Dispatchers.IO) {
        val response = get("/games", key.trim(), mapOf("page_size" to "1"))
            ?: return@withContext KeyTestResult.Failure("Couldn't reach RAWG. Check your connection.")
        when {
            response.code == 200 -> KeyTestResult.Success
            response.code == 401 || response.code == 403 -> KeyTestResult.Failure("Key was rejected. Check the API key.")
            response.code == 429 -> KeyTestResult.Failure("Rate limit reached. Try again shortly.")
            response.code in 500..599 -> KeyTestResult.Failure("RAWG is having trouble right now. Try again shortly.")
            else -> KeyTestResult.Failure("Test failed (${response.code}). Check the key.")
        }
    }

    private data class Parsed(val candidate: EntityCandidate, val titles: List<String>)

    /** Manual entity search for games. */
    suspend fun search(name: String, key: String): List<EntityCandidate> = withContext(Dispatchers.IO) {
        val response = get("/games", key, mapOf("search" to name, "page_size" to "8"))
            ?: return@withContext emptyList()
        if (response.code != 200) return@withContext emptyList()
        try {
            val results = JSONObject(response.body).optJSONArray("results") ?: return@withContext emptyList()
            buildList {
                for (index in 0 until results.length()) {
                    results.optJSONObject(index)?.let(::parseItem)?.candidate?.let(::add)
                    if (size >= 8) break
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun lookup(name: String, key: String): LookupOutcome = withContext(Dispatchers.IO) {
        val response = get("/games", key, mapOf("search" to name, "page_size" to "8"))
            ?: return@withContext LookupOutcome.Retry
        when {
            response.code == 401 || response.code == 403 ->
                return@withContext LookupOutcome.NeedsKey("RAWG rejected the API key. Check it in Settings.")
            response.code == 429 || response.code >= 500 -> return@withContext LookupOutcome.Retry
            response.code != 200 -> return@withContext LookupOutcome.NotFound
        }
        val parsed = try {
            val results = JSONObject(response.body).optJSONArray("results")
                ?: return@withContext LookupOutcome.NotFound
            buildList {
                for (index in 0 until results.length()) {
                    results.optJSONObject(index)?.let(::parseItem)?.let(::add)
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
        if (parsed.isEmpty()) return@withContext LookupOutcome.NotFound
        val queryNorm = normalizeTitle(name)
        val exact = parsed.firstOrNull { candidate ->
            candidate.titles.any { normalizeTitle(it) == queryNorm && queryNorm.isNotEmpty() }
        }
        if (exact != null) fetchDetails(exact.candidate.id, key, exact.candidate)
        else LookupOutcome.Ambiguous(parsed.take(6).map { it.candidate })
    }

    suspend fun resolveCandidate(candidate: EntityCandidate, key: String): LookupOutcome =
        withContext(Dispatchers.IO) { fetchDetails(candidate.id, key, candidate) }

    private fun fetchDetails(id: String, key: String, fallback: EntityCandidate?): LookupOutcome {
        val response = get("/games/$id", key) ?: return LookupOutcome.Retry
        when {
            response.code == 401 || response.code == 403 ->
                return LookupOutcome.NeedsKey("RAWG rejected the API key. Check it in Settings.")
            response.code == 429 || response.code >= 500 -> return LookupOutcome.Retry
            response.code != 200 ->
                return if (fallback != null) LookupOutcome.Resolved(fallback.toDetails()) else LookupOutcome.NotFound
        }
        val details = try {
            val item = JSONObject(response.body)
            val name = item.cleanString("name").trim()
            if (name.isEmpty()) null else {
                val slug = item.cleanString("slug").trim()
                EntityDetails(
                    providerId = id,
                    name = name,
                    coverUrl = item.cleanString("background_image").trim(),
                    year = yearFromDate(item.cleanString("released")),
                    genres = joinGenres(item),
                    synopsis = cleanSynopsis(item.cleanString("description_raw")),
                    score = scoreText(item.optDouble("rating", 0.0), "/5"),
                    link = if (slug.isNotEmpty()) "$WEB_BASE/$slug" else "",
                )
            }
        } catch (e: Exception) {
            null
        }
        return if (details != null) LookupOutcome.Resolved(details)
        else if (fallback != null) LookupOutcome.Resolved(fallback.toDetails())
        else LookupOutcome.NotFound
    }

    private fun parseItem(item: JSONObject): Parsed? {
        val id = item.optInt("id")
        val name = item.cleanString("name").trim()
        if (id <= 0 || name.isEmpty()) return null
        val slug = item.cleanString("slug").trim()
        val year = yearFromDate(item.cleanString("released"))
        val score = scoreText(item.optDouble("rating", 0.0), "/5")
        val ratingCount = item.optInt("ratings_count", 0)
        val subtitle = listOf(
            "Game",
            year,
            score.takeIf { it.isNotEmpty() && ratingCount > 0 }.orEmpty(),
        ).filter { it.isNotEmpty() }.joinToString(" · ")
        val candidate = EntityCandidate(
            id = id.toString(),
            name = name,
            year = year,
            coverUrl = item.cleanString("background_image").trim(),
            subtitle = subtitle,
            genres = joinGenres(item),
            score = score,
            link = if (slug.isNotEmpty()) "$WEB_BASE/$slug" else "",
        )
        return Parsed(candidate, listOf(name))
    }
}

/** GitHub repository search for software. Uses the public API; no key needed. */
object GitHubClient {
    private const val BASE = "https://api.github.com/search/repositories"

    suspend fun lookup(name: String): LookupOutcome = withContext(Dispatchers.IO) {
        val url = BASE.toHttpUrl().newBuilder()
            .addQueryParameter("q", "$name in:name")
            .addQueryParameter("per_page", "6")
            .build()
            .toString()
        val response = ProviderHttp.get(
            url,
            mapOf("Accept" to "application/vnd.github+json", "X-GitHub-Api-Version" to "2022-11-28"),
        ) ?: return@withContext LookupOutcome.Retry
        when {
            response.code == 403 || response.code == 429 || response.code >= 500 ->
                return@withContext LookupOutcome.Retry
            response.code != 200 -> return@withContext LookupOutcome.NotFound
        }
        val parsed = try {
            val items = JSONObject(response.body).optJSONArray("items")
                ?: return@withContext LookupOutcome.NotFound
            buildList {
                for (index in 0 until items.length()) {
                    items.optJSONObject(index)?.let(::parseItem)?.let(::add)
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
        if (parsed.isEmpty()) return@withContext LookupOutcome.NotFound
        val queryNorm = normalizeTitle(name)
        val exact = parsed.firstOrNull { candidate ->
            candidate.titles.any { normalizeTitle(it) == queryNorm && queryNorm.isNotEmpty() }
        }
        if (exact != null) LookupOutcome.Resolved(exact.candidate.toDetails())
        else LookupOutcome.Ambiguous(parsed.take(6).map { it.candidate })
    }

    private data class Parsed(val candidate: EntityCandidate, val titles: List<String>)

    private fun parseItem(item: JSONObject): Parsed? {
        val fullName = item.cleanString("full_name").trim()
        if (fullName.isEmpty()) return null
        val repoName = fullName.substringAfter('/')
        val year = yearFromDate(item.cleanString("created_at"))
        val stars = item.optInt("stargazers_count", 0)
        val score = if (stars > 0) "$stars stars" else ""
        val language = item.cleanString("language").trim().takeIf { it != "null" }.orEmpty()
        val subtitle = listOf("Software", language, score).filter { it.isNotEmpty() }.joinToString(" · ")
        val genres = buildList {
            if (language.isNotEmpty()) add(language)
            item.optJSONArray("topics")?.let { topics ->
                val limit = minOf(topics.length(), 5)
                for (index in 0 until limit) {
                    topics.cleanString(index).trim().takeIf { it.isNotEmpty() }?.let(::add)
                }
            }
        }.distinct().joinToString(", ")
        val candidate = EntityCandidate(
            id = item.optInt("id").toString(),
            name = fullName,
            year = year,
            coverUrl = item.optJSONObject("owner")?.cleanString("avatar_url").orEmpty(),
            subtitle = subtitle,
            genres = genres,
            synopsis = cleanSynopsis(item.cleanString("description")),
            score = score,
            link = item.cleanString("html_url").trim(),
        )
        return Parsed(candidate, listOf(fullName, repoName))
    }
}
