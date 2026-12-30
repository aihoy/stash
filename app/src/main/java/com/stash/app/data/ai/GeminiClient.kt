package com.stash.app.data.ai

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import com.stash.app.data.recipe.RecipeData
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Minimal Google Gemini client using the Interactions API (v1beta) with structured JSON output,
 * the Files API for videos / large images, and direct YouTube URLs.
 * The API key is only ever sent in the x-goog-api-key header and is never logged.
 */
class GeminiClient {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(360, TimeUnit.SECONDS)
        .build()

    private val testClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun testKey(apiKey: String, model: String): KeyTestResult = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject()
                .put("model", model)
                .put("store", false)
                .put("input", "Reply with the single word OK.")
            val request = Request.Builder()
                .url("$BASE/interactions")
                .header("x-goog-api-key", apiKey)
                .header("Content-Type", "application/json")
                .header("Api-Revision", API_REVISION)
                .post(body.toString().toRequestBody(JSON_MEDIA))
                .build()
            testClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) return@withContext KeyTestResult.Success
                val message = extractErrorMessage(response.body.string()).replace(apiKey, "***")
                when (response.code) {
                    400 -> if (message.contains("API key", ignoreCase = true) || message.contains("API_KEY")) {
                        KeyTestResult.Failure("Key was rejected. Check the API key.")
                    } else {
                        KeyTestResult.Failure(
                            "Test failed (400)" + if (message.isNotBlank()) ": $message" else "",
                        )
                    }
                    401, 403 -> KeyTestResult.Failure("Key was rejected. Check the API key.")
                    404 -> KeyTestResult.Failure("Model \"$model\" was not found.")
                    429 -> KeyTestResult.Failure("Rate limit reached. Try again shortly.")
                    in 500..599 -> KeyTestResult.Failure("Gemini is having trouble right now. Try again shortly.")
                    else -> KeyTestResult.Failure(
                        "Test failed (${response.code})" + if (message.isNotBlank()) ": $message" else "",
                    )
                }
            }
        } catch (e: IOException) {
            KeyTestResult.Failure("Couldn't reach Gemini. Check your connection.")
        } catch (e: Exception) {
            KeyTestResult.Failure("Test failed. Check the key and connection.")
        }
    }

    /** Text-only title translation / creation, used to restore titles on existing saves. */
    suspend fun resolveTitle(
        apiKey: String,
        model: String,
        source: String,
        originalTitle: String,
        contextText: String,
    ): TitleOutcome = withContext(Dispatchers.IO) {
        val prompt = buildString {
            appendLine("You only handle the display title of a saved item. Return one JSON object.")
            appendLine("- If original_title is not empty and is already in English: return it EXACTLY unchanged in \"title\" and set \"original_is_english\" true. Never rewrite, shorten or clean it.")
            appendLine("- If original_title is not empty and is NOT in English: translate it into English as literally as possible in \"title\" and set \"original_is_english\" false. Do not summarize.")
            appendLine("- If original_title is empty: the source had no usable caption line. Write a short, specific English title saying what the content shows, using the context below. Set \"original_is_english\" false. Never output generic titles like Video, Post or Instagram video.")
            appendLine("Source: $source")
            appendLine("original_title: ${originalTitle.ifBlank { "(none)" }}")
            appendLine("Context: ${contextText.replace(Regex("""\s+"""), " ").trim().take(1800)}")
            append("Return only JSON.")
        }
        val body = JSONObject()
            .put("model", model)
            .put("store", false)
            .put(
                "input",
                JSONArray().put(JSONObject().put("type", "text").put("text", prompt)),
            )
            .put(
                "response_format",
                JSONObject()
                    .put("type", "text")
                    .put("mime_type", "application/json")
                    .put("schema", titleSchema()),
            )
        try {
            postTitleWithRetry(apiKey, body)
        } catch (e: IOException) {
            TitleOutcome.TransientError
        } catch (e: Exception) {
            TitleOutcome.PermanentError("Couldn't prepare the title request")
        }
    }

    private suspend fun postTitleWithRetry(apiKey: String, body: JSONObject): TitleOutcome {
        var attempt = 0
        while (true) {
            val outcome = postTitleOnce(apiKey, body)
            val retryable = outcome is TitleOutcome.RateLimited || outcome is TitleOutcome.TransientError
            if (!retryable || attempt >= MAX_INLINE_RETRIES) return outcome
            val waitSeconds = when (outcome) {
                is TitleOutcome.RateLimited -> outcome.retryAfterSeconds ?: (2L shl attempt)
                else -> 2L shl attempt
            }
            if (waitSeconds > 25L) return outcome
            delay(waitSeconds * 1000L + (0..400).random())
            attempt++
        }
    }

    private fun postTitleOnce(apiKey: String, body: JSONObject): TitleOutcome {
        val request = Request.Builder()
            .url("$BASE/interactions")
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .header("Api-Revision", API_REVISION)
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                val text = response.body.string()
                if (!response.isSuccessful) {
                    return when (val outcome = mapTitleError(classifyError(response.code, text, response.header("Retry-After"), apiKey))) {
                        is AnalysisOutcome.AuthOrConfigError -> TitleOutcome.AuthOrConfigError(outcome.message)
                        is AnalysisOutcome.RateLimited -> TitleOutcome.RateLimited(outcome.retryAfterSeconds)
                        AnalysisOutcome.TransientError -> TitleOutcome.TransientError
                        is AnalysisOutcome.PermanentError -> TitleOutcome.PermanentError(outcome.message)
                        else -> TitleOutcome.PermanentError("Request failed (${response.code})")
                    }
                }
                val parsed = parseTitleResponse(extractOutputText(text))
                    ?: return TitleOutcome.PermanentError("Couldn't read the AI title response")
                parsed
            }
        } catch (e: IOException) {
            TitleOutcome.TransientError
        } catch (e: Exception) {
            TitleOutcome.PermanentError("Unexpected error")
        }
    }

    private fun mapTitleError(outcome: AnalysisOutcome): AnalysisOutcome = outcome

    private fun parseTitleResponse(raw: String): TitleOutcome.Success? {
        var text = raw.trim()
        if (text.startsWith("```")) {
            text = text.removePrefix("```json").removePrefix("```").trim()
            if (text.endsWith("```")) text = text.dropLast(3).trim()
        }
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try {
            val obj = JSONObject(text.substring(start, end + 1))
            val title = obj.optString("title").trim()
            if (title.isEmpty()) return null
            TitleOutcome.Success(
                title = title,
                originalIsEnglish = obj.optBoolean("original_is_english", false),
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun titleSchema(): JSONObject = JSONObject()
        .put("type", "object")
        .put(
            "properties",
            JSONObject()
                .put("title", JSONObject().put("type", "string"))
                .put("original_is_english", JSONObject().put("type", "boolean")),
        )
        .put("required", JSONArray(listOf("title", "original_is_english")))

    /** Finds the official website and plain-English description for a software app via Google Search. */
    suspend fun searchSoftwareInfo(
        apiKey: String,
        model: String,
        name: String,
        contextText: String,
    ): SoftwareSearchOutcome {
        val first = searchSoftwareInfoOnce(apiKey, model, name, contextText)
        if (first is SoftwareSearchOutcome.PermanentError &&
            model != SOFTWARE_SEARCH_FALLBACK_MODEL &&
            (first.message.contains("tool", ignoreCase = true) ||
                first.message.contains("google_search", ignoreCase = true) ||
                first.message.contains("not supported", ignoreCase = true))
        ) {
            return searchSoftwareInfoOnce(apiKey, SOFTWARE_SEARCH_FALLBACK_MODEL, name, contextText)
        }
        return first
    }

    private suspend fun searchSoftwareInfoOnce(
        apiKey: String,
        model: String,
        name: String,
        contextText: String,
    ): SoftwareSearchOutcome = withContext(Dispatchers.IO) {
        val prompt = buildString {
            appendLine("Find the OFFICIAL product page for the software/app called \"$name\".")
            appendLine("Use Google Search to verify it. The saved post was about it; use this context to identify the right product: ${contextText.replace(Regex("""\s+"""), " ").trim().take(1200)}")
            appendLine("Rules:")
            appendLine("- official_url must be the official product website, official app store listing (Samsung Galaxy Store, Google Play, App Store) or the official GitHub repository if there is no separate website. Prefer the official website over GitHub.")
            appendLine("- Never return a fork, unrelated repository, fan site, tutorial or wiki.")
            appendLine("- If you cannot verify an official result, set found=false and leave the fields empty.")
            appendLine("- description: 2-4 plain English sentences explaining what the software/app is and what it does, using facts from the official result.")
            appendLine("- categories: 1-3 short category labels describing the kind of software (e.g. \"Coding agent control plane\", \"Programming language\", \"Android customization app\"). Do not list programming languages or GitHub topics.")
            appendLine("- year: first release year if known, else empty string.")
            appendLine("Return only JSON.")
        }
        val body = JSONObject()
            .put("model", model)
            .put("store", false)
            .put("input", JSONArray().put(JSONObject().put("type", "text").put("text", prompt)))
            .put("tools", JSONArray().put(JSONObject().put("type", "google_search")))
            .put(
                "response_format",
                JSONObject()
                    .put("type", "text")
                    .put("mime_type", "application/json")
                    .put("schema", softwareSchema()),
            )
        try {
            postSoftwareWithRetry(apiKey, body)
        } catch (e: IOException) {
            SoftwareSearchOutcome.TransientError
        } catch (e: Exception) {
            SoftwareSearchOutcome.PermanentError("Couldn't prepare the software search")
        }
    }

    /** Fallback using the model's own knowledge when search grounding has no quota. URLs are verified afterwards. */
    suspend fun searchSoftwareInfoTextOnly(
        apiKey: String,
        model: String,
        name: String,
        contextText: String,
    ): SoftwareSearchOutcome = withContext(Dispatchers.IO) {
        val prompt = buildString {
            appendLine("Identify the software/app called \"$name\" and return its official website info.")
            appendLine("Context from the saved post: ${contextText.replace(Regex("""\s+"""), " ").trim().take(1200)}")
            appendLine("Rules:")
            appendLine("- Use your knowledge; do not invent URLs you are not confident exist.")
            appendLine("- official_url: the official product website. If there is no separate official website, use the official app store listing (Samsung Galaxy Store, Google Play, App Store) or the official GitHub repository.")
            appendLine("- other_urls: up to 3 alternative official URLs (official GitHub repo, official store page, official docs). They are verified by the app.")
            appendLine("- Never return forks, unrelated repos, fan sites, tutorials or wikis.")
            appendLine("- If you don't know the software, set found=false.")
            appendLine("- description: 2-4 plain English sentences explaining what it is and what it does.")
            appendLine("- categories: 1-3 short category labels (e.g. \"Coding agent control plane\", \"Programming language\", \"Android customization app\"). Never list programming languages as categories.")
            appendLine("- year: first release year if known, else empty.")
            appendLine("Return only JSON.")
        }
        val body = JSONObject()
            .put("model", model)
            .put("store", false)
            .put("input", JSONArray().put(JSONObject().put("type", "text").put("text", prompt)))
            .put(
                "response_format",
                JSONObject()
                    .put("type", "text")
                    .put("mime_type", "application/json")
                    .put("schema", softwareSchema()),
            )
        try {
            postSoftwareWithRetry(apiKey, body)
        } catch (e: IOException) {
            SoftwareSearchOutcome.TransientError
        } catch (e: Exception) {
            SoftwareSearchOutcome.PermanentError("Couldn't prepare the software info request")
        }
    }

    private suspend fun postSoftwareWithRetry(apiKey: String, body: JSONObject): SoftwareSearchOutcome {
        var attempt = 0
        while (true) {
            val outcome = postSoftwareOnce(apiKey, body)
            val retryable = outcome is SoftwareSearchOutcome.RateLimited || outcome is SoftwareSearchOutcome.TransientError
            if (!retryable || attempt >= MAX_INLINE_RETRIES) return outcome
            val waitSeconds = when (outcome) {
                is SoftwareSearchOutcome.RateLimited -> outcome.retryAfterSeconds ?: (2L shl attempt)
                else -> 2L shl attempt
            }
            if (waitSeconds > 25L) return outcome
            delay(waitSeconds * 1000L + (0..400).random())
            attempt++
        }
    }

    private fun postSoftwareOnce(apiKey: String, body: JSONObject): SoftwareSearchOutcome {
        val request = Request.Builder()
            .url("$BASE/interactions")
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .header("Api-Revision", API_REVISION)
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                val text = response.body.string()
                if (!response.isSuccessful) {
                    return when (val outcome = classifyError(response.code, text, response.header("Retry-After"), apiKey)) {
                        is AnalysisOutcome.AuthOrConfigError -> SoftwareSearchOutcome.AuthOrConfigError(outcome.message)
                        is AnalysisOutcome.RateLimited -> SoftwareSearchOutcome.RateLimited(outcome.retryAfterSeconds)
                        AnalysisOutcome.TransientError -> SoftwareSearchOutcome.TransientError
                        is AnalysisOutcome.PermanentError -> SoftwareSearchOutcome.PermanentError(outcome.message)
                        else -> SoftwareSearchOutcome.PermanentError("Search failed (${response.code})")
                    }
                }
                parseSoftwareResponse(extractOutputText(text))
                    ?: SoftwareSearchOutcome.PermanentError("Couldn't read the software search response")
            }
        } catch (e: IOException) {
            SoftwareSearchOutcome.TransientError
        } catch (e: Exception) {
            SoftwareSearchOutcome.PermanentError("Unexpected search error")
        }
    }

    private fun parseSoftwareResponse(raw: String): SoftwareSearchOutcome? {
        var text = raw.trim()
        if (text.startsWith("```")) {
            text = text.removePrefix("```json").removePrefix("```").trim()
            if (text.endsWith("```")) text = text.dropLast(3).trim()
        }
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try {
            val obj = JSONObject(text.substring(start, end + 1))
            if (!obj.optBoolean("found", false)) return SoftwareSearchOutcome.Success(null)
            val url = obj.optString("official_url").trim()
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                return SoftwareSearchOutcome.Success(null)
            }
            val categories = mutableListOf<String>()
            obj.optJSONArray("categories")?.let { array ->
                for (i in 0 until array.length()) {
                    val value = array.optString(i).trim()
                    if (value.isNotEmpty() && !value.equals("null", ignoreCase = true)) categories += value
                }
            }
            val extraUrls = mutableListOf<String>()
            obj.optJSONArray("other_urls")?.let { array ->
                for (i in 0 until array.length()) {
                    val value = array.optString(i).trim()
                    if (value.startsWith("http://") || value.startsWith("https://")) extraUrls += value
                }
            }
            SoftwareSearchOutcome.Success(
                SoftwareSearchInfo(
                    name = obj.optString("name").trim().takeIf { it.isNotEmpty() && !it.equals("null", true) }.orEmpty(),
                    officialUrl = url,
                    description = obj.optString("description").trim().takeIf { it.isNotEmpty() && !it.equals("null", true) }.orEmpty(),
                    developer = obj.optString("developer").trim().takeIf { it.isNotEmpty() && !it.equals("null", true) }.orEmpty(),
                    year = obj.optString("year").trim().takeIf { it.isNotEmpty() && !it.equals("null", true) }.orEmpty(),
                    categories = categories.take(3),
                    candidateUrls = extraUrls.take(3),
                ),
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun identifySchema(): JSONObject = JSONObject()
        .put("type", "object")
        .put(
            "properties",
            JSONObject()
                .put("found", JSONObject().put("type", "boolean"))
                .put("title", JSONObject().put("type", "string"))
                .put(
                    "alternative_titles",
                    JSONObject()
                        .put("type", "array")
                        .put("items", JSONObject().put("type", "string")),
                ),
        )
        .put("required", JSONArray(listOf("found", "title", "alternative_titles")))

    private fun softwareSchema(): JSONObject = JSONObject()
        .put("type", "object")
        .put(
            "properties",
            JSONObject()
                .put("found", JSONObject().put("type", "boolean"))
                .put("name", JSONObject().put("type", "string"))
                .put("official_url", JSONObject().put("type", "string"))
                .put("description", JSONObject().put("type", "string"))
                .put("developer", JSONObject().put("type", "string"))
                .put("year", JSONObject().put("type", "string"))
                .put(
                    "categories",
                    JSONObject()
                        .put("type", "array")
                        .put("items", JSONObject().put("type", "string")),
                )
                .put(
                    "other_urls",
                    JSONObject()
                        .put("type", "array")
                        .put("items", JSONObject().put("type", "string")),
                ),
        )
        .put(
            "required",
            JSONArray(
                listOf("found", "name", "official_url", "description", "developer", "year", "categories", "other_urls"),
            ),
        )

    suspend fun analyze(
        apiKey: String,
        model: String,
        promptText: String,
        imagePaths: List<String>,
        videoPaths: List<String>,
        youtubeUrl: String?,
        identifyContext: String? = null,
    ): AnalysisOutcome = withContext(Dispatchers.IO) {
        var uploaded = emptyList<String>()
        try {
            val built = buildMediaParts(apiKey, imagePaths, videoPaths, youtubeUrl)
            if (built is MediaPartsOutcome.Error) return@withContext built.outcome
            val ready = built as MediaPartsOutcome.Ready
            uploaded = ready.uploaded
            val parts = ready.parts
            parts.put(JSONObject().put("type", "text").put("text", promptText))

            val body = JSONObject()
                .put("model", model)
                .put("store", false)
                .put("input", parts)
                .put(
                    "response_format",
                    JSONObject()
                        .put("type", "text")
                        .put("mime_type", "application/json")
                        .put("schema", responseSchema()),
                )
            val outcome = postInteractionWithRetry(apiKey, body)
            if (outcome is AnalysisOutcome.Success && identifyContext != null) {
                val analysis = outcome.analysis
                if (
                    analysis.entityName.equals(UNKNOWN, ignoreCase = true) &&
                    isIdentifiableWorkType(analysis.type)
                ) {
                    val identified = requestIdentification(apiKey, model, parts, identifyContext, analysis)
                    if (identified is IdentifyOutcome.Success) {
                        return@withContext AnalysisOutcome.Success(
                            analysis.copy(
                                entityName = identified.title,
                                entities = listOf(identified.title),
                            ),
                        )
                    }
                }
            }
            outcome
        } catch (e: IOException) {
            AnalysisOutcome.TransientError
        } catch (e: Exception) {
            AnalysisOutcome.PermanentError("Couldn't prepare the request")
        } finally {
            uploaded.forEach { name -> deleteFile(apiKey, name) }
        }
    }

    /** Second pass for saves whose first analysis did not identify the work. */
    suspend fun identifyWork(
        apiKey: String,
        model: String,
        contextText: String,
        imagePaths: List<String>,
        videoPaths: List<String>,
        youtubeUrl: String?,
    ): IdentifyOutcome = withContext(Dispatchers.IO) {
        var uploaded = emptyList<String>()
        try {
            when (val built = buildMediaParts(apiKey, imagePaths, videoPaths, youtubeUrl)) {
                is MediaPartsOutcome.Error -> analysisToIdentifyOutcome(built.outcome)
                is MediaPartsOutcome.Ready -> {
                    uploaded = built.uploaded
                    requestIdentification(apiKey, model, built.parts, contextText, null)
                }
            }
        } catch (e: IOException) {
            IdentifyOutcome.TransientError
        } catch (e: Exception) {
            IdentifyOutcome.PermanentError("Couldn't prepare the identification request")
        } finally {
            uploaded.forEach { name -> deleteFile(apiKey, name) }
        }
    }

    private fun analysisToIdentifyOutcome(outcome: AnalysisOutcome): IdentifyOutcome = when (outcome) {
        is AnalysisOutcome.AuthOrConfigError -> IdentifyOutcome.AuthOrConfigError(outcome.message)
        is AnalysisOutcome.RateLimited -> IdentifyOutcome.RateLimited(outcome.retryAfterSeconds)
        AnalysisOutcome.TransientError -> IdentifyOutcome.TransientError
        is AnalysisOutcome.PermanentError -> IdentifyOutcome.PermanentError(outcome.message)
        is AnalysisOutcome.Success -> IdentifyOutcome.Success(outcome.analysis.entityName)
    }

    private sealed interface MediaPartsOutcome {
        data class Ready(val parts: JSONArray, val uploaded: List<String>) : MediaPartsOutcome
        data class Error(val outcome: AnalysisOutcome) : MediaPartsOutcome
    }

    private suspend fun buildMediaParts(
        apiKey: String,
        imagePaths: List<String>,
        videoPaths: List<String>,
        youtubeUrl: String?,
    ): MediaPartsOutcome {
        val parts = JSONArray()
        val uploaded = mutableListOf<String>()
        fun cleanup() {
            uploaded.forEach { name -> deleteFile(apiKey, name) }
        }
        return try {
            val totalImageBytes = imagePaths.sumOf { File(it).length().coerceAtLeast(0L) }
            if (totalImageBytes <= MAX_INLINE_IMAGE_BYTES) {
                for (path in imagePaths) {
                    val file = File(path)
                    if (!file.isFile) continue
                    parts.put(
                        JSONObject()
                            .put("type", "image")
                            .put("data", Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
                            .put("mime_type", mimeTypeFor(path)),
                    )
                }
            } else {
                for (path in imagePaths) {
                    val file = File(path)
                    if (!file.isFile) continue
                    val mime = mimeTypeFor(path)
                    when (val result = uploadFile(apiKey, file, mime)) {
                        is UploadOutcome.Ready -> {
                            uploaded += result.file.name
                            parts.put(
                                JSONObject()
                                    .put("type", "image")
                                    .put("uri", result.file.uri)
                                    .put("mime_type", mime),
                            )
                        }
                        is UploadOutcome.Error -> {
                            cleanup()
                            return MediaPartsOutcome.Error(result.outcome)
                        }
                    }
                }
            }
            for (path in videoPaths) {
                val file = File(path)
                if (!file.isFile) continue
                val mime = mimeTypeFor(path)
                when (val result = uploadFile(apiKey, file, mime)) {
                    is UploadOutcome.Ready -> {
                        uploaded += result.file.name
                        parts.put(
                            JSONObject()
                                .put("type", "video")
                                .put("uri", result.file.uri)
                                .put("mime_type", mime),
                        )
                    }
                    is UploadOutcome.Error -> {
                        cleanup()
                        return MediaPartsOutcome.Error(result.outcome)
                    }
                }
            }
            if (!youtubeUrl.isNullOrBlank()) {
                parts.put(JSONObject().put("type", "video").put("uri", youtubeUrl))
            }
            MediaPartsOutcome.Ready(parts, uploaded)
        } catch (e: IOException) {
            cleanup()
            MediaPartsOutcome.Error(AnalysisOutcome.TransientError)
        } catch (e: Exception) {
            cleanup()
            MediaPartsOutcome.Error(AnalysisOutcome.PermanentError("Couldn't prepare the media"))
        }
    }

    private suspend fun requestIdentification(
        apiKey: String,
        model: String,
        mediaParts: JSONArray,
        contextText: String,
        analysis: AiAnalysis?,
    ): IdentifyOutcome {
        val media = JSONArray()
        for (index in 0 until mediaParts.length()) {
            val part = mediaParts.optJSONObject(index) ?: continue
            if (part.optString("type") != "text") media.put(part)
        }
        val prompt = buildIdentifyPrompt(contextText, analysis)
        return postIdentifyWithRetry(apiKey, model, media, prompt)
    }

    private fun buildIdentifyPrompt(contextText: String, analysis: AiAnalysis?): String = buildString {
        appendLine("Identify the exact published work shown in the attached media and saved post.")
        appendLine()
        appendLine("Saved post details:")
        appendLine(contextText.trim().take(3000))
        if (analysis != null) {
            appendLine()
            appendLine("First-pass analysis:")
            appendLine("Type: ${analysis.type}")
            if (analysis.description.isNotBlank()) appendLine("Description: ${analysis.description}")
            if (analysis.keyTakeaways.isNotEmpty()) appendLine("Key points: ${analysis.keyTakeaways.joinToString(" | ")}")
        }
        appendLine()
        appendLine("Rules:")
        appendLine("- Use Google Search to verify the exact work. Look carefully at names, dialogue, characters, art style and plot in the media.")
        appendLine("- title: the official English release title if one exists, otherwise the commonly used English or romanized title.")
        appendLine("- alternative_titles: up to 5 other commonly used names (romaji, native, scanlation title).")
        appendLine("- Only set found=true when you are confident this is the exact same work; never guess a different series.")
        appendLine("- If you genuinely cannot identify it, set found=false and title=\"\".")
        appendLine("Return only JSON.")
    }

    private suspend fun postIdentifyWithRetry(
        apiKey: String,
        model: String,
        media: JSONArray,
        prompt: String,
    ): IdentifyOutcome {
        val input = JSONArray()
        for (index in 0 until media.length()) {
            media.optJSONObject(index)?.let(input::put)
        }
        input.put(JSONObject().put("type", "text").put("text", prompt))
        val body = JSONObject()
            .put("model", model)
            .put("store", false)
            .put("input", input)
            .put("tools", JSONArray().put(JSONObject().put("type", "google_search")))
            .put(
                "response_format",
                JSONObject()
                    .put("type", "text")
                    .put("mime_type", "application/json")
                    .put("schema", identifySchema()),
            )
        var attempt = 0
        while (true) {
            val outcome = postIdentifyOnce(apiKey, body)
            val retryable = outcome is IdentifyOutcome.RateLimited || outcome is IdentifyOutcome.TransientError
            if (!retryable || attempt >= MAX_INLINE_RETRIES) return outcome
            val waitSeconds = when (outcome) {
                is IdentifyOutcome.RateLimited -> outcome.retryAfterSeconds ?: (2L shl attempt)
                else -> 2L shl attempt
            }
            if (waitSeconds > 25L) return outcome
            delay(waitSeconds * 1000L + (0..400).random())
            attempt++
        }
    }

    private fun postIdentifyOnce(apiKey: String, body: JSONObject): IdentifyOutcome {
        val request = Request.Builder()
            .url("$BASE/interactions")
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .header("Api-Revision", API_REVISION)
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                val text = response.body.string()
                if (!response.isSuccessful) {
                    return when (val outcome = classifyError(response.code, text, response.header("Retry-After"), apiKey)) {
                        is AnalysisOutcome.AuthOrConfigError -> IdentifyOutcome.AuthOrConfigError(outcome.message)
                        is AnalysisOutcome.RateLimited -> IdentifyOutcome.RateLimited(outcome.retryAfterSeconds)
                        AnalysisOutcome.TransientError -> IdentifyOutcome.TransientError
                        is AnalysisOutcome.PermanentError -> IdentifyOutcome.PermanentError(outcome.message)
                        is AnalysisOutcome.Success -> IdentifyOutcome.PermanentError("Identification failed")
                    }
                }
                parseIdentifyResponse(extractOutputText(text))
                    ?: IdentifyOutcome.PermanentError("Couldn't read the identification response")
            }
        } catch (e: IOException) {
            IdentifyOutcome.TransientError
        } catch (e: Exception) {
            IdentifyOutcome.PermanentError("Unexpected identification error")
        }
    }

    private fun parseIdentifyResponse(raw: String): IdentifyOutcome? {
        var text = raw.trim()
        if (text.startsWith("```")) {
            text = text.removePrefix("```json").removePrefix("```").trim()
            if (text.endsWith("```")) text = text.dropLast(3).trim()
        }
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try {
            val obj = JSONObject(text.substring(start, end + 1))
            if (!obj.optBoolean("found", false)) return IdentifyOutcome.NotFound
            val title = obj.optString("title").trim()
            if (title.isEmpty() || title.equals(UNKNOWN, ignoreCase = true)) return IdentifyOutcome.NotFound
            val alternatives = stringList(obj.optJSONArray("alternative_titles"))
                .filter { !it.equals(title, ignoreCase = true) && !it.equals(UNKNOWN, ignoreCase = true) }
                .take(5)
            IdentifyOutcome.Success(title, alternatives)
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun postInteractionWithRetry(apiKey: String, body: JSONObject): AnalysisOutcome {
        var attempt = 0
        while (true) {
            val outcome = postInteractionOnce(apiKey, body)
            val retryable = outcome is AnalysisOutcome.RateLimited || outcome is AnalysisOutcome.TransientError
            if (!retryable || attempt >= MAX_INLINE_RETRIES) return outcome
            val waitSeconds = when (outcome) {
                is AnalysisOutcome.RateLimited -> outcome.retryAfterSeconds ?: (2L shl attempt)
                else -> 2L shl attempt
            }
            if (waitSeconds > 25L) return outcome
            delay(waitSeconds * 1000L + (0..400).random())
            attempt++
        }
    }

    private fun postInteractionOnce(apiKey: String, body: JSONObject): AnalysisOutcome {
        val request = Request.Builder()
            .url("$BASE/interactions")
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .header("Api-Revision", API_REVISION)
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                val text = response.body.string()
                if (!response.isSuccessful) {
                    return classifyError(response.code, text, response.header("Retry-After"), apiKey)
                }
                val analysis = parseInteractionResponse(text)
                    ?: return AnalysisOutcome.PermanentError("Couldn't read the AI response")
                AnalysisOutcome.Success(analysis)
            }
        } catch (e: IOException) {
            AnalysisOutcome.TransientError
        } catch (e: Exception) {
            AnalysisOutcome.PermanentError("Unexpected error")
        }
    }

    private data class UploadedFile(val name: String, val uri: String)

    private sealed interface UploadOutcome {
        data class Ready(val file: UploadedFile) : UploadOutcome
        data class Error(val outcome: AnalysisOutcome) : UploadOutcome
    }

    private suspend fun uploadFile(apiKey: String, file: File, mimeType: String): UploadOutcome {
        val size = file.length()
        val startRequest = Request.Builder()
            .url("$UPLOAD_BASE/files")
            .header("x-goog-api-key", apiKey)
            .header("X-Goog-Upload-Protocol", "resumable")
            .header("X-Goog-Upload-Command", "start")
            .header("X-Goog-Upload-Header-Content-Length", size.toString())
            .header("X-Goog-Upload-Header-Content-Type", mimeType)
            .header("Content-Type", "application/json")
            .post("{\"file\":{\"display_name\":\"stash-media\"}}".toRequestBody(JSON_MEDIA))
            .build()
        val uploadUrl = try {
            client.newCall(startRequest).execute().use { response ->
                val text = response.body.string()
                if (!response.isSuccessful) return UploadOutcome.Error(classifyError(response.code, text, response.header("Retry-After"), apiKey))
                response.header("x-goog-upload-url") ?: return UploadOutcome.Error(AnalysisOutcome.PermanentError("Upload URL missing"))
            }
        } catch (e: IOException) {
            return UploadOutcome.Error(AnalysisOutcome.TransientError)
        } catch (e: Exception) {
            return UploadOutcome.Error(AnalysisOutcome.PermanentError("Upload failed"))
        }

        val uploadRequest = Request.Builder()
            .url(uploadUrl)
            .header("Content-Length", size.toString())
            .header("X-Goog-Upload-Offset", "0")
            .header("X-Goog-Upload-Command", "upload, finalize")
            .post(file.asRequestBody(mimeType.toMediaTypeOrNull()))
            .build()
        val uploaded = try {
            client.newCall(uploadRequest).execute().use { response ->
                val text = response.body.string()
                if (!response.isSuccessful) return UploadOutcome.Error(classifyError(response.code, text, response.header("Retry-After"), apiKey))
                val fileJson = JSONObject(text).optJSONObject("file")
                    ?: return UploadOutcome.Error(AnalysisOutcome.PermanentError("Upload response incomplete"))
                val name = fileJson.optString("name")
                val uri = fileJson.optString("uri")
                if (name.isBlank() || uri.isBlank()) {
                    return UploadOutcome.Error(AnalysisOutcome.PermanentError("Upload response incomplete"))
                }
                UploadedFile(name, uri)
            }
        } catch (e: IOException) {
            return UploadOutcome.Error(AnalysisOutcome.TransientError)
        } catch (e: Exception) {
            return UploadOutcome.Error(AnalysisOutcome.PermanentError("Upload failed"))
        }

        var polls = 0
        while (polls < MAX_UPLOAD_POLLS) {
            val statusRequest = Request.Builder()
                .url("$BASE/${uploaded.name}")
                .header("x-goog-api-key", apiKey)
                .header("Api-Revision", API_REVISION)
                .get()
                .build()
            try {
                client.newCall(statusRequest).execute().use { response ->
                    val text = response.body.string()
                    if (!response.isSuccessful) return UploadOutcome.Error(classifyError(response.code, text, response.header("Retry-After"), apiKey))
                    when (JSONObject(text).optString("state").uppercase()) {
                        "ACTIVE" -> return UploadOutcome.Ready(uploaded)
                        "FAILED" -> return UploadOutcome.Error(AnalysisOutcome.PermanentError("Media processing failed"))
                    }
                }
            } catch (e: IOException) {
                return UploadOutcome.Error(AnalysisOutcome.TransientError)
            } catch (e: Exception) {
                return UploadOutcome.Error(AnalysisOutcome.PermanentError("Media status failed"))
            }
            polls++
            delay(2000)
        }
        return UploadOutcome.Error(AnalysisOutcome.PermanentError("Media processing timed out"))
    }

    private fun deleteFile(apiKey: String, name: String) {
        try {
            val request = Request.Builder()
                .url("$BASE/$name")
                .header("x-goog-api-key", apiKey)
                .delete()
                .build()
            client.newCall(request).execute().close()
        } catch (e: Exception) {
            // Best effort cleanup; files also expire on their own.
        }
    }

    private fun classifyError(code: Int, body: String, retryAfter: String?, apiKey: String): AnalysisOutcome {
        val message = extractErrorMessage(body).replace(apiKey, "***")
        return when {
            code == 429 -> AnalysisOutcome.RateLimited(retryAfter?.trim()?.toLongOrNull())
            code == 401 || code == 403 -> AnalysisOutcome.AuthOrConfigError(message.ifBlank { "API key rejected" })
            code == 404 -> AnalysisOutcome.AuthOrConfigError(message.ifBlank { "Model not found" })
            code >= 500 -> AnalysisOutcome.TransientError
            code == 400 && (message.contains("API key", ignoreCase = true) || message.contains("API_KEY", ignoreCase = true)) ->
                AnalysisOutcome.AuthOrConfigError(message)
            code == 400 && message.contains("model", ignoreCase = true) ->
                AnalysisOutcome.AuthOrConfigError(message)
            else -> AnalysisOutcome.PermanentError(message.ifBlank { "Request failed ($code)" })
        }
    }

    private fun extractErrorMessage(body: String): String {
        return try {
            val error = JSONObject(body).optJSONObject("error")
            error?.optString("message")?.takeIf { it.isNotBlank() }
                ?: body.trim().take(200)
        } catch (e: Exception) {
            body.trim().take(200)
        }
    }

    private fun extractOutputText(body: String): String {
        val root = JSONObject(body)
        val pieces = mutableListOf<String>()
        val steps = root.optJSONArray("steps")
        if (steps != null) {
            for (index in 0 until steps.length()) {
                val step = steps.optJSONObject(index) ?: continue
                if (step.optString("type") != "model_output") continue
                val content = step.optJSONArray("content") ?: continue
                for (partIndex in 0 until content.length()) {
                    val part = content.optJSONObject(partIndex) ?: continue
                    if (part.optString("type") == "text") {
                        part.optString("text").takeIf { it.isNotBlank() }?.let(pieces::add)
                    }
                }
            }
        }
        if (pieces.isEmpty()) {
            root.optString("output_text").takeIf { it.isNotBlank() }?.let(pieces::add)
        }
        return pieces.joinToString("")
    }

    private fun parseInteractionResponse(body: String): AiAnalysis? {
        return try {
            parseAnalysis(extractOutputText(body))
        } catch (e: Exception) {
            null
        }
    }

    private fun parseAnalysis(raw: String): AiAnalysis? {
        var text = raw.trim()
        if (text.startsWith("```")) {
            text = text.removePrefix("```json").removePrefix("```").trim()
            if (text.endsWith("```")) text = text.dropLast(3).trim()
        }
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val obj = try {
            JSONObject(text.substring(start, end + 1))
        } catch (e: Exception) {
            return null
        }
        val type = obj.optString("type").trim()
        val title = obj.optString("title").trim()
        val titleIsEnglish = obj.optBoolean("title_is_english", true)
        val description = obj.optString("description").trim()
        val takeaways = stringList(obj.optJSONArray("key_takeaways"))
        val tags = stringList(obj.optJSONArray("tags")).map { it.trimStart('#') }.filter { it.isNotEmpty() }.distinct()
        var entityName = obj.optString("entity_name").trim().ifEmpty { UNKNOWN }
        val rawEntities = stringList(obj.optJSONArray("entities"))
            .filter { !it.equals(UNKNOWN, ignoreCase = true) }
            .distinctBy { it.lowercase() }
        if (entityName.equals(UNKNOWN, ignoreCase = true) && rawEntities.isNotEmpty()) {
            entityName = rawEntities.first()
        }
        val entities = mutableListOf<String>()
        if (!entityName.equals(UNKNOWN, ignoreCase = true)) entities += entityName
        for (name in rawEntities) {
            if (entities.none { it.equals(name, ignoreCase = true) }) entities += name
            if (entities.size >= 8) break
        }
        val confidence = obj.optDouble("confidence", 0.0).let { if (it.isNaN()) 0.0 else it.coerceIn(0.0, 1.0) }
        val recipe = parseRecipe(obj.optJSONObject("recipe"))
        if (title.isEmpty() && description.isEmpty() && takeaways.isEmpty()) return null
        return AiAnalysis(
            type = type,
            title = title.ifEmpty { UNKNOWN },
            titleIsEnglish = titleIsEnglish,
            description = description,
            keyTakeaways = takeaways,
            tags = tags,
            entityName = entityName,
            entities = entities,
            confidence = confidence,
            recipe = recipe,
        )
    }

    private fun parseRecipe(obj: JSONObject?): RecipeData? {
        if (obj == null || !obj.optBoolean("is_recipe", false)) return null
        return RecipeData.fromJson(obj)?.takeIf { it.hasDetails }
    }

    private fun stringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val result = mutableListOf<String>()
        for (index in 0 until array.length()) {
            val value = array.optString(index).trim()
            if (value.isNotEmpty()) result += value
            if (result.size >= 30) break
        }
        return result
    }

    private fun responseSchema(): JSONObject {
        val properties = JSONObject()
            .put(
                "type",
                JSONObject()
                    .put("type", "string")
                    .put(
                        "description",
                        "One short, singular, Title Case tag for what this content is about, e.g. Anime, Manga, " +
                            "Novel, Game, Coding. Prefer Anime, Manga, Series, Film, Game or Software for those kinds " +
                            "of content. Never use generic words like Video, Image, Post or Link. In English.",
                    ),
            )
            .put(
                "title",
                JSONObject()
                    .put("type", "string")
                    .put(
                        "description",
                        "If the original title is already in English, copy it EXACTLY unchanged, never " +
                            "rewritten or shortened. If the original title is not in English, translate it " +
                            "into English as literally as possible. If there is no original title " +
                            "(an Instagram/TikTok caption with no usable first line), write a short specific " +
                            "English title saying what the content shows (never generic like Video or Post).",
                    ),
            )
            .put(
                "title_is_english",
                JSONObject()
                    .put("type", "boolean")
                    .put(
                        "description",
                        "True when the original title was already English; false when the title was " +
                            "translated or newly created.",
                    ),
            )
            .put(
                "description",
                JSONObject()
                    .put("type", "string")
                    .put("description", "1-3 plain English sentences describing what this item is and what the content shows."),
            )
            .put(
                "key_takeaways",
                JSONObject()
                    .put("type", "array")
                    .put("items", JSONObject().put("type", "string"))
                    .put("description", "Short list of useful concrete points from the content, in English."),
            )
            .put(
                "tags",
                JSONObject()
                    .put("type", "array")
                    .put("items", JSONObject().put("type", "string"))
                    .put("description", "Short lowercase English topical keywords."),
            )
            .put(
                "entity_name",
                JSONObject()
                    .put("type", "string")
                    .put("description", "The primary main named work, product, place or subject (official English name), or \"unknown\". Must be the first item in entities."),
            )
            .put(
                "entities",
                JSONObject()
                    .put("type", "array")
                    .put("items", JSONObject().put("type", "string"))
                    .put(
                        "description",
                        "All genuinely main named works/products the content is actually about, entity_name first, at most 8. " +
                            "Single-subject content returns only that one; a roundup/comparison featuring several named works returns each featured work. " +
                            "Never include companies, platforms, programming languages, sponsors, people or tools merely mentioned or shown in passing " +
                            "(e.g. a video about Rattle lists only Rattle, not Anthropic, Discord, Rust, C, Python, Google or GitHub).",
                    ),
            )
            .put("recipe", recipeSchema())
            .put(
                "confidence",
                JSONObject()
                    .put("type", "number")
                    .put("description", "Confidence from 0 to 1 in the identified title and entity."),
            )
        return JSONObject()
            .put("type", "object")
            .put("properties", properties)
            .put(
                "required",
                JSONArray(
                    listOf(
                        "type", "title", "title_is_english", "description", "key_takeaways", "tags",
                        "entity_name", "entities", "recipe", "confidence",
                    ),
                ),
            )
    }

    private fun recipeSchema(): JSONObject = JSONObject()
        .put("type", "object")
        .put(
            "properties",
            JSONObject()
                .put("is_recipe", JSONObject().put("type", "boolean"))
                .put("title", JSONObject().put("type", "string"))
                .put("summary", JSONObject().put("type", "string"))
                .put("servings", JSONObject().put("type", "string"))
                .put("prep_time", JSONObject().put("type", "string"))
                .put("cook_time", JSONObject().put("type", "string"))
                .put("total_time", JSONObject().put("type", "string"))
                .put("cuisine", JSONObject().put("type", "string"))
                .put("meal", JSONObject().put("type", "string"))
                .put(
                    "ingredients",
                    JSONObject()
                        .put("type", "array")
                        .put(
                            "items",
                            JSONObject()
                                .put("type", "object")
                                .put(
                                    "properties",
                                    JSONObject()
                                        .put("section", JSONObject().put("type", "string"))
                                        .put("quantity", JSONObject().put("type", "string"))
                                        .put("unit", JSONObject().put("type", "string"))
                                        .put("name", JSONObject().put("type", "string"))
                                        .put("note", JSONObject().put("type", "string")),
                                )
                                .put("required", JSONArray(listOf("section", "quantity", "unit", "name", "note"))),
                        ),
                )
                .put(
                    "steps",
                    JSONObject()
                        .put("type", "array")
                        .put(
                            "items",
                            JSONObject()
                                .put("type", "object")
                                .put(
                                    "properties",
                                    JSONObject()
                                        .put("section", JSONObject().put("type", "string"))
                                        .put("text", JSONObject().put("type", "string"))
                                        .put("duration", JSONObject().put("type", "string")),
                                )
                                .put("required", JSONArray(listOf("section", "text", "duration"))),
                        ),
                )
                .put(
                    "nutrition",
                    JSONObject()
                        .put("type", "object")
                        .put(
                            "properties",
                            JSONObject()
                                .put("calories", JSONObject().put("type", "string"))
                                .put("protein", JSONObject().put("type", "string"))
                                .put("carbs", JSONObject().put("type", "string"))
                                .put("fat", JSONObject().put("type", "string"))
                                .put("fiber", JSONObject().put("type", "string"))
                                .put("sugar", JSONObject().put("type", "string"))
                                .put("sodium", JSONObject().put("type", "string"))
                                .put("estimated", JSONObject().put("type", "boolean"))
                                .put("note", JSONObject().put("type", "string")),
                        )
                        .put(
                            "required",
                            JSONArray(
                                listOf(
                                    "calories", "protein", "carbs", "fat", "fiber", "sugar", "sodium",
                                    "estimated", "note",
                                ),
                            ),
                        ),
                )
                .put("notes", JSONObject().put("type", "string")),
        )
        .put(
            "required",
            JSONArray(
                listOf(
                    "is_recipe", "title", "summary", "servings", "prep_time", "cook_time", "total_time",
                    "cuisine", "meal", "ingredients", "steps", "nutrition", "notes",
                ),
            ),
        )

    private fun mimeTypeFor(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "heic", "heif" -> "image/heic"
        "mp4", "m4v" -> "video/mp4"
        "mov" -> "video/quicktime"
        "webm" -> "video/webm"
        "3gp" -> "video/3gpp"
        else -> "application/octet-stream"
    }

    companion object {
        private const val BASE = "https://generativelanguage.googleapis.com/v1beta"
        private const val UPLOAD_BASE = "https://generativelanguage.googleapis.com/upload/v1beta"
        private const val API_REVISION = "2026-05-20"
        private const val UNKNOWN = "unknown"
        private const val MAX_INLINE_IMAGE_BYTES = 8L * 1024 * 1024
        private const val MAX_INLINE_RETRIES = 2
        private const val MAX_UPLOAD_POLLS = 90
        private const val SOFTWARE_SEARCH_FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private val JSON_MEDIA = "application/json".toMediaTypeOrNull()
    }
}
