package com.stash.app.data.ai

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
)

/** Result of translating/creating a display title without re-analyzing the media. */
sealed interface TitleOutcome {
    data class Success(val title: String, val originalIsEnglish: Boolean) : TitleOutcome
    data class AuthOrConfigError(val message: String) : TitleOutcome
    data class RateLimited(val retryAfterSeconds: Long? = null) : TitleOutcome
    data object TransientError : TitleOutcome
    data class PermanentError(val message: String) : TitleOutcome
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

sealed interface KeyTestResult {
    data object Success : KeyTestResult
    data class Failure(val message: String) : KeyTestResult
}
