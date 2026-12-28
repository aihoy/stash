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
                    if (!prefs.getBoolean(KEY_UPDATED, false)) {
                        try {
                            YoutubeDL.getInstance().updateYoutubeDL(appContext, YoutubeDL.UpdateChannel._STABLE)
                            prefs.edit().putBoolean(KEY_UPDATED, true).apply()
                        } catch (e: Exception) {
                            // Keep using the bundled yt-dlp; try updating again next time.
                        }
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

    private companion object {
        const val KEY_UPDATED = "updated_ytdlp"
    }

    suspend fun fetch(url: String): FetchOutcome {
        if (!ensureInitialized()) return FetchOutcome.Unavailable("yt-dlp init failed")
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
                FetchOutcome.Unavailable("yt-dlp failed: ${e.message.orEmpty()}")
            }
        }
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
