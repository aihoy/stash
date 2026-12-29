package com.stash.app.data.fetch

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Thin wrapper around youtubedl-android (yt-dlp) used for TikTok and as an Instagram fallback. */
class YtDlpFetcher(context: Context) {
    private val appContext = context.applicationContext
    private val initMutex = Mutex()

    @Volatile
    private var initialized = false

    private val prefs by lazy {
        appContext.getSharedPreferences("stash_ytdlp", Context.MODE_PRIVATE)
    }

    private suspend fun ensureInitialized(): Boolean {
        if (initialized) return true
        return initMutex.withLock {
            if (initialized) return@withLock true
            try {
                withContext(Dispatchers.IO) {
                    YoutubeDL.getInstance().init(appContext)
                    val lastSuccess = prefs.getLong(KEY_LAST_UPDATE_SUCCESS, 0L)
                    if (lastSuccess == 0L || System.currentTimeMillis() - lastSuccess > UPDATE_INTERVAL_MS) {
                        updateYtDlp(UPDATE_INTERVAL_MS)
                    }
                }
                initialized = true
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
        }
    }

    /** Updates yt-dlp, at most once per interval. Returns true when the update ran successfully. */
    private fun updateYtDlp(minIntervalMs: Long): Boolean {
        val now = System.currentTimeMillis()
        val lastAttempt = prefs.getLong(KEY_LAST_UPDATE_ATTEMPT, 0L)
        if (lastAttempt > 0L && now - lastAttempt < minIntervalMs) return false
        prefs.edit().putLong(KEY_LAST_UPDATE_ATTEMPT, now).apply()
        return try {
            YoutubeDL.getInstance().updateYoutubeDL(appContext, YoutubeDL.UpdateChannel._STABLE)
            prefs.edit().putLong(KEY_LAST_UPDATE_SUCCESS, now).apply()
            true
        } catch (e: Exception) {
            false
        }
    }

    private companion object {
        const val UPDATE_INTERVAL_MS = 24L * 60L * 60L * 1000L
        const val FORCE_UPDATE_INTERVAL_MS = 60L * 60L * 1000L
        const val KEY_LAST_UPDATE_ATTEMPT = "last_update_attempt"
        const val KEY_LAST_UPDATE_SUCCESS = "last_update_success"
    }

    suspend fun fetch(url: String): FetchOutcome {
        if (!ensureInitialized()) return FetchOutcome.Unavailable("yt-dlp couldn't start")
        val first = fetchOnce(url)
        if (first is FetchOutcome.Success && first.content.complete) return first
        val updated = withContext(Dispatchers.IO) { updateYtDlp(FORCE_UPDATE_INTERVAL_MS) }
        if (updated) {
            val second = fetchOnce(url)
            if (second is FetchOutcome.Success) return second
            if (first is FetchOutcome.Success) return first
            return second
        }
        return first
    }

    private suspend fun fetchOnce(url: String): FetchOutcome {
        return withContext(Dispatchers.IO) {
            try {
                val request = YoutubeDLRequest(url).apply {
                    addOption("-f", "best[ext=mp4]/best")
                    addOption("--no-playlist")
                }
                val info = YoutubeDL.getInstance().getInfo(request)
                val title = info.title?.takeIf { it.isNotBlank() }
                val description = info.description?.takeIf { it.isNotBlank() }
                val downloaded = downloadWithYtDlp(url)
                val mediaUrl = info.url?.takeIf { it.isNotBlank() }
                val media = when {
                    downloaded != null -> listOf(MediaRef(localFile = downloaded, isVideo = true))
                    mediaUrl != null -> listOf(MediaRef(mediaUrl, info.httpHeaders.orEmpty(), isVideo = true))
                    else -> emptyList()
                }
                if (title == null && description == null && media.isEmpty()) {
                    FetchOutcome.Unavailable("yt-dlp returned no content")
                } else {
                    val contentText = buildList {
                        title?.let { add(it) }
                        description?.let { if (it != title) add(it) }
                    }.joinToString("\n").takeIf { it.isNotBlank() }
                    FetchOutcome.Success(
                        FetchedContent(
                            title = title ?: description,
                            author = info.uploader,
                            description = description ?: title,
                            contentText = contentText,
                            thumbnailUrl = info.thumbnail,
                            media = media,
                            complete = media.isNotEmpty(),
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                FetchOutcome.Unavailable("yt-dlp: ${extractYtDlpError(e)}")
            }
        }
    }

    private fun extractYtDlpError(e: Exception): String {
        val raw = buildString {
            append(e.message.orEmpty())
            var cause = e.cause
            var depth = 0
            while (cause != null && cause !== e && depth < 3) {
                val text = cause.message.orEmpty()
                if (text.isNotEmpty() && !contains(text)) append('\n').append(text)
                cause = cause.cause
                depth++
            }
        }
        val lines = raw.split('\n', '\r')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val errors = lines.filter { line ->
            line.contains("ERROR:", ignoreCase = true) ||
                line.contains("Unsupported URL", ignoreCase = true) ||
                line.startsWith("DownloadError", ignoreCase = true)
        }
        val chosen = when {
            errors.isNotEmpty() -> errors.joinToString(" ")
            else -> lines.filterNot { it.startsWith("WARNING", ignoreCase = true) }.joinToString(" ")
        }
        val clean = chosen.replace(Regex("""\s+"""), " ").trim()
        return clean.ifEmpty {
            lines.firstOrNull()?.replace(Regex("""\s+"""), " ")?.trim().orEmpty()
                .ifEmpty { e.javaClass.simpleName }
        }.take(280)
    }

    private fun downloadWithYtDlp(url: String): String? {
        return try {
            val dir = File(appContext.filesDir, "media").apply { mkdirs() }
            val base = UUID.randomUUID().toString()
            val request = YoutubeDLRequest(url).apply {
                addOption("-f", "best[ext=mp4]/best")
                addOption("--no-playlist")
                addOption("-o", File(dir, "$base.%(ext)s").absolutePath)
            }
            YoutubeDL.getInstance().execute(request)
            dir.listFiles { file -> file.isFile && file.name.startsWith("$base.") }
                ?.maxByOrNull { it.length() }
                ?.absolutePath
        } catch (e: Exception) {
            null
        }
    }
}
