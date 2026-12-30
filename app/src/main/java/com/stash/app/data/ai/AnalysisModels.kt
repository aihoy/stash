package com.stash.app.data.ai

import com.stash.app.data.recipe.RecipeData

data class AiAnalysis(
    val type: String,
    val title: String,
    /** Whether the original title was already English (keep it exactly). */
    val titleIsEnglish: Boolean,
    val description: String,
    val keyTakeaways: List<String>,
    val tags: List<String>,
    val entityName: String,
    val entities: List<String>,
    val confidence: Double,
    val recipe: RecipeData? = null,
)

/** Result of translating/creating a display title without re-analyzing the media. */
sealed interface TitleOutcome {
    data class Success(val title: String, val originalIsEnglish: Boolean) : TitleOutcome
    data class AuthOrConfigError(val message: String) : TitleOutcome
    data class RateLimited(val retryAfterSeconds: Long? = null) : TitleOutcome
    data object TransientError : TitleOutcome
    data class PermanentError(val message: String) : TitleOutcome
}

data class SoftwareSearchInfo(
    val name: String,
    val officialUrl: String,
    val description: String,
    val developer: String,
    val year: String,
    val categories: List<String>,
    val candidateUrls: List<String> = emptyList(),
)

/** Result of finding official website info for a software entity with Google Search grounding. */
sealed interface SoftwareSearchOutcome {
    data class Success(val info: SoftwareSearchInfo?) : SoftwareSearchOutcome
    data class AuthOrConfigError(val message: String) : SoftwareSearchOutcome
    data class RateLimited(val retryAfterSeconds: Long? = null) : SoftwareSearchOutcome
    data object TransientError : SoftwareSearchOutcome
    data class PermanentError(val message: String) : SoftwareSearchOutcome
}

sealed interface AnalysisOutcome {
    data class Success(val analysis: AiAnalysis) : AnalysisOutcome
    /** Key or model problem: stop working until Settings is fixed. */
    data class AuthOrConfigError(val message: String) : AnalysisOutcome
    /** Rate limited / temporary: retry later with backoff. */
    data class RateLimited(val retryAfterSeconds: Long? = null) : AnalysisOutcome
    data object TransientError : AnalysisOutcome
    /** This particular save cannot be analyzed (bad response, content error). */
    data class PermanentError(val message: String) : AnalysisOutcome
}

/** Result of a second-pass search for the name of a work the first analysis could not identify. */
sealed interface IdentifyOutcome {
    data class Success(val title: String, val alternativeTitles: List<String> = emptyList()) : IdentifyOutcome
    data object NotFound : IdentifyOutcome
    data class AuthOrConfigError(val message: String) : IdentifyOutcome
    data class RateLimited(val retryAfterSeconds: Long? = null) : IdentifyOutcome
    data object TransientError : IdentifyOutcome
    data class PermanentError(val message: String) : IdentifyOutcome
}

/** Content types that can be identified by searching for a specific published work. */
fun isIdentifiableWorkType(type: String): Boolean {
    val key = type.trim().lowercase()
    if (key.isEmpty()) return false
    return key in setOf("film", "movie", "series", "tv series", "game", "games", "book") ||
        listOf("anime", "manga", "manhwa", "manhua", "webtoon", "novel", "comic").any { it in key }
}

sealed interface KeyTestResult {
    data object Success : KeyTestResult
    data class Failure(val message: String) : KeyTestResult
}
