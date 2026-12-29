package com.stash.app.data.entities

import com.stash.app.data.db.EntityProvider
import org.json.JSONArray
import org.json.JSONObject

sealed interface LookupOutcome {
    data class Resolved(val details: EntityDetails) : LookupOutcome
    data class Ambiguous(val candidates: List<EntityCandidate>) : LookupOutcome
    data object NotFound : LookupOutcome
    data class NeedsKey(val message: String) : LookupOutcome
    /** Lookup failed with a permanent error for this entity. */
    data class Failed(val message: String) : LookupOutcome
    /** Network problem, rate limit or server error: try again later. */
    data object Retry : LookupOutcome
}

data class EntityDetails(
    val providerId: String,
    val name: String,
    val coverUrl: String,
    val year: String,
    val genres: String,
    val synopsis: String,
    val score: String,
    val link: String,
)

data class EntityCandidate(
    val id: String,
    val name: String,
    val year: String,
    val coverUrl: String,
    val subtitle: String,
    val genres: String = "",
    val synopsis: String = "",
    val score: String = "",
    val link: String = "",
) {
    fun toDetails(): EntityDetails = EntityDetails(
        providerId = id,
        name = name,
        coverUrl = coverUrl,
        year = year,
        genres = genres,
        synopsis = synopsis,
        score = score,
        link = link,
    )
}

object EntityCandidates {
    fun toJson(candidates: List<EntityCandidate>): String {
        val array = JSONArray()
        candidates.forEach { candidate ->
            array.put(
                JSONObject()
                    .put("id", candidate.id)
                    .put("name", candidate.name)
                    .put("year", candidate.year)
                    .put("coverUrl", candidate.coverUrl)
                    .put("subtitle", candidate.subtitle)
                    .put("genres", candidate.genres)
                    .put("synopsis", candidate.synopsis)
                    .put("score", candidate.score)
                    .put("link", candidate.link),
            )
        }
        return array.toString()
    }

    fun fromJson(raw: String): List<EntityCandidate> {
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optString("id")
                    val name = item.optString("name")
                    if (id.isBlank() || name.isBlank()) continue
                    add(
                        EntityCandidate(
                            id = id,
                            name = name,
                            year = item.optString("year"),
                            coverUrl = item.optString("coverUrl"),
                            subtitle = item.optString("subtitle"),
                            genres = item.optString("genres"),
                            synopsis = item.optString("synopsis"),
                            score = item.optString("score"),
                            link = item.optString("link"),
                        ),
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}

fun providerForCategory(category: String): String = when (category.trim().lowercase()) {
    "anime", "manga", "manhwa" -> EntityProvider.ANILIST
    "film", "series" -> EntityProvider.TMDB
    "game", "games" -> EntityProvider.RAWG
    "software", "coding", "app", "apps", "application", "applications", "saas",
    "programming language", "developer tool", "developer tools", "ai tool",
    "operating system" -> EntityProvider.OFFICIAL
    else -> ""
}

fun providerLabel(provider: String): String = when (provider) {
    EntityProvider.ANILIST -> "AniList"
    EntityProvider.TMDB -> "TMDB"
    EntityProvider.RAWG -> "RAWG"
    EntityProvider.GITHUB -> "GitHub"
    EntityProvider.OFFICIAL -> "Official source"
    else -> provider.replaceFirstChar { it.uppercase() }
}

fun providerNeedsKey(provider: String): Boolean =
    provider == EntityProvider.TMDB || provider == EntityProvider.RAWG || provider == EntityProvider.OFFICIAL

/** Optional attribution link shown wherever a provider's data appears. */
fun providerAttribution(provider: String): Pair<String, String>? = when (provider) {
    EntityProvider.RAWG -> "Data from RAWG" to "https://rawg.io"
    EntityProvider.TMDB -> "Data from TMDB" to "https://www.themoviedb.org"
    else -> null
}

/** Lowercase, punctuation-free title used to compare AI names with official titles. */
fun normalizeTitle(value: String): String = value
    .lowercase()
    .replace("&", " and ")
    .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
    .trim()
    .replace(Regex("\\s+"), " ")

/** Turns provider HTML-ish descriptions into plain text. */
fun cleanSynopsis(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    var text = raw
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</p>"), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&#39;", "'")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
    text = text.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n").trim()
    return text.take(2500)
}

fun yearFromDate(date: String?): String {
    val clean = date?.trim().orEmpty()
    return if (clean.length >= 4 && clean.take(4).all(Char::isDigit)) clean.take(4) else ""
}
