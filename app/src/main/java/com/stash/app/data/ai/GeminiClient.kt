package com.stash.app.data.ai

import android.util.Base64
import kotlinx.coroutines.Dispatchers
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

    suspend fun analyze(
        apiKey: String,
        model: String,
        promptText: String,
        imagePaths: List<String>,
        videoPaths: List<String>,
        youtubeUrl: String?,
    ): AnalysisOutcome = withContext(Dispatchers.IO) {
        val uploaded = mutableListOf<String>()
        try {
            val parts = JSONArray()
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
                        is UploadOutcome.Error -> return@withContext result.outcome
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
                    is UploadOutcome.Error -> return@withContext result.outcome
                }
            }
            if (!youtubeUrl.isNullOrBlank()) {
                parts.put(JSONObject().put("type", "video").put("uri", youtubeUrl))
            }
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
            postInteractionWithRetry(apiKey, body)
        } catch (e: IOException) {
            AnalysisOutcome.TransientError
        } catch (e: Exception) {
            AnalysisOutcome.PermanentError("Couldn't prepare the request")
        } finally {
            uploaded.forEach { name -> deleteFile(apiKey, name) }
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
        val entities = stringList(obj.optJSONArray("entities")).distinct().toMutableList()
        if (entities.isEmpty() && entityName != UNKNOWN) entities += entityName
        if (entityName == UNKNOWN && entities.isNotEmpty()) entityName = entities.first()
        val confidence = obj.optDouble("confidence", 0.0).let { if (it.isNaN()) 0.0 else it.coerceIn(0.0, 1.0) }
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
        )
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
                    .put("description", "The single main named work, product, place or subject (official English name), or \"unknown\"."),
            )
            .put(
                "entities",
                JSONObject()
                    .put("type", "array")
                    .put("items", JSONObject().put("type", "string"))
                    .put("description", "Every named work, product, place or person clearly featured in the content, using official English names."),
            )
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
                        "entity_name", "entities", "confidence",
                    ),
                ),
            )
    }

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
        private val JSON_MEDIA = "application/json".toMediaTypeOrNull()
    }
}
