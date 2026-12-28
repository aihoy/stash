package com.stash.app.data.fetch

import android.content.Context
import android.net.Uri
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.UUID

class FileDownloader(context: Context) {
    private val appContext = context.applicationContext

    fun downloadThumbnail(url: String, headers: Map<String, String> = emptyMap()): String? =
        download(url, "thumbnails", MAX_THUMBNAIL_BYTES, headers)

    fun downloadMedia(ref: MediaRef, dirName: String = "media"): String? =
        download(ref.url, dirName, MAX_MEDIA_BYTES, ref.headers)

    private fun download(
        url: String,
        dirName: String,
        maxBytes: Long,
        headers: Map<String, String>,
    ): String? {
        var dest: File? = null
        return try {
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", FetchHttp.MOBILE_USER_AGENT)
                .header("Accept", "*/*")
            headers.forEach { (name, value) ->
                if (name.isNotBlank() && value.isNotBlank()) builder.header(name, value)
            }
            FetchHttp.downloadClient.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) return null
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.startsWith("text/")) return null
                val ext = extensionFor(contentType, url)
                val dir = File(appContext.filesDir, dirName).apply { mkdirs() }
                val file = File(dir, "${UUID.randomUUID()}.$ext")
                dest = file
                response.body.byteStream().use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            total += read
                            if (total > maxBytes) throw IOException("File too large")
                            output.write(buffer, 0, read)
                        }
                    }
                }
                if (file.length() == 0L) {
                    file.delete()
                    dest = null
                    null
                } else {
                    file.absolutePath
                }
            }
        } catch (e: Exception) {
            dest?.delete()
            null
        }
    }

    private fun extensionFor(contentType: String, url: String): String = when {
        contentType.contains("jpeg") || contentType.contains("jpg") -> "jpg"
        contentType.contains("png") -> "png"
        contentType.contains("webp") -> "webp"
        contentType.contains("gif") -> "gif"
        contentType.contains("mp4") -> "mp4"
        contentType.contains("quicktime") -> "mov"
        contentType.contains("webm") -> "webm"
        contentType.contains("mpeg") && !contentType.contains("image") -> "mp3"
        contentType.contains("m4a") || contentType.contains("audio/mp4") -> "m4a"
        else -> {
            val fromUrl = Uri.parse(url).lastPathSegment?.substringAfterLast('.', "")?.lowercase().orEmpty()
            if (fromUrl.length in 2..5 && fromUrl.all { it.isLetterOrDigit() }) fromUrl else "bin"
        }
    }

    companion object {
        private const val MAX_THUMBNAIL_BYTES = 15L * 1024 * 1024
        private const val MAX_MEDIA_BYTES = 250L * 1024 * 1024
    }
}
