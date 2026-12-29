package com.stash.app.data.backup

import android.content.Context
import com.stash.app.data.captionFirstLineTitle
import com.stash.app.data.db.CollectionEntity
import com.stash.app.data.db.SaveEntity
import com.stash.app.data.db.SaveStatus
import com.stash.app.data.db.StashDatabase
import com.stash.app.data.fetch.ImageInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.PushbackInputStream
import java.time.Instant
import java.util.UUID
import java.util.zip.ZipInputStream

data class AlboImportResult(
    val success: Boolean,
    val message: String,
    val saves: Int = 0,
    val collections: Int = 0,
    val needingThumbnails: Int = 0,
    val needsTitleAi: Boolean = false,
)

/**
 * Imports albo-export.json (or a zip with albo-export.json + albo-media files).
 * Imports become saves, collections are kept, and local covers are copied when present.
 */
class AlboImporter(
    context: Context,
    private val database: StashDatabase,
) {
    private val appContext = context.applicationContext
    private val saveDao = database.saveDao()
    private val collectionDao = database.collectionDao()

    suspend fun importAlbo(input: InputStream): AlboImportResult = withContext(Dispatchers.IO) {
        val tempDir = File(appContext.cacheDir, "albo_import_tmp").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            val push = PushbackInputStream(BufferedInputStream(input), 2)
            val first = push.read()
            val second = push.read()
            if (second >= 0) push.unread(second)
            if (first >= 0) push.unread(first)
            val isZip = first == 0x50 && second == 0x4B

            var jsonText: String? = null
            val mediaFiles = mutableMapOf<String, File>()
            if (isZip) {
                ZipInputStream(push).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val name = entry.name.replace('\\', '/').removePrefix("./")
                        when {
                            name == "albo-export.json" || name.endsWith("/albo-export.json") -> {
                                jsonText = zip.readBytes().toString(Charsets.UTF_8)
                            }
                            name.endsWith(".json") && !name.contains("manifest") && jsonText == null -> {
                                val bytes = zip.readBytes()
                                if (String(bytes, 0, minOf(bytes.size, 200), Charsets.UTF_8).contains("\"imports\"")) {
                                    jsonText = String(bytes, Charsets.UTF_8)
                                }
                            }
                            name.contains("albo-media/files/") || name.startsWith("files/") -> {
                                val base = name.substringAfterLast('/')
                                if (base.isNotBlank() && !base.contains("..")) {
                                    val dest = File(tempDir, base)
                                    dest.outputStream().use { zip.copyTo(it) }
                                    mediaFiles[name] = dest
                                    mediaFiles[base] = dest
                                }
                            }
                        }
                    }
                }
            } else {
                jsonText = push.readBytes().toString(Charsets.UTF_8)
            }
            val root = try {
                JSONObject(jsonText ?: return@withContext AlboImportResult(false, "Couldn't find albo-export.json in that file."))
            } catch (e: Exception) {
                return@withContext AlboImportResult(false, "That file is not a valid Albo export.")
            }
            if (!root.has("imports") || !root.has("collections")) {
                return@withContext AlboImportResult(false, "That file is not a valid Albo export.")
            }

            val existingCollections = collectionDao.getAll().map { it.id }.toSet()
            val existingSaves = saveDao.getAll().map { it.id }.toSet()
            val now = System.currentTimeMillis()

            val newCollections = mutableListOf<CollectionEntity>()
            val collectionIdsInFile = mutableSetOf<String>()

            fun resolveMedia(path: String?): File? {
                val clean = path?.trim()?.replace('\\', '/')?.removePrefix("./").orEmpty()
                if (clean.isEmpty()) return null
                return mediaFiles[clean] ?: mediaFiles[clean.substringAfterLast('/')]
            }

            fun copyToAppDir(source: File, dirName: String, extension: String): String? {
                return try {
                    val dir = File(appContext.filesDir, dirName).apply { mkdirs() }
                    val dest = File(dir, "${UUID.randomUUID()}.$extension")
                    source.copyTo(dest, overwrite = true)
                    if (dest.length() > 0L) dest.absolutePath else {
                        dest.delete()
                        null
                    }
                } catch (e: Exception) {
                    null
                }
            }

            val collectionsJson = root.optJSONArray("collections") ?: JSONArray()
            for (i in 0 until collectionsJson.length()) {
                val obj = collectionsJson.optJSONObject(i) ?: continue
                val alboId = obj.optString("id").trim()
                val name = obj.optString("title").trim()
                if (alboId.isBlank() || name.isBlank()) continue
                val id = "albo-$alboId"
                collectionIdsInFile += id
                if (id in existingCollections) continue
                var coverPath: String? = null
                val covers = obj.optJSONArray("coverImages")
                if (covers != null) {
                    for (ci in 0 until covers.length()) {
                        val cover = covers.optJSONObject(ci) ?: continue
                        val local = cover.optString("local").takeIf { it.isNotBlank() }
                            ?: cover.optJSONObject("variants")?.optJSONObject("w600")?.optString("local")
                        val file = resolveMedia(local)
                        if (file != null) {
                            coverPath = copyToAppDir(file, "covers", "cover")
                            if (coverPath != null) break
                        }
                    }
                }
                newCollections += CollectionEntity(
                    id = id,
                    name = name,
                    coverPath = coverPath,
                    pinned = obj.optBoolean("isPinned", false),
                    createdAt = parseAlboTime(obj.optString("createdAt")) ?: now,
                )
            }

            val newSaves = mutableListOf<SaveEntity>()
            var needingThumbnails = 0
            var needsTitleAi = false
            val importsJson = root.optJSONArray("imports") ?: JSONArray()
            for (i in 0 until importsJson.length()) {
                val obj = importsJson.optJSONObject(i) ?: continue
                val alboId = obj.optString("id").trim()
                if (alboId.isBlank()) continue
                val saveId = "albo-$alboId"
                if (saveId in existingSaves) continue

                val url = obj.optString("url").trim().takeIf { it.isNotBlank() }
                val sourceType = obj.optString("sourceType").trim().lowercase()
                val source = when (sourceType) {
                    "instagram" -> "instagram"
                    "youtube" -> "youtube"
                    "tiktok" -> "tiktok"
                    "images" -> "image"
                    else -> com.stash.app.data.share.ShareLinks.sourceFor(url)
                }
                val rawTitle = obj.optString("title").trim()
                val description = obj.optString("description").trim()
                val hasNonLatin = rawTitle.any { it.isLetter() && it.code > 0x024F }
                val titleNeedsAi = rawTitle.isBlank() || hasNonLatin
                if (titleNeedsAi) needsTitleAi = true
                val title = when {
                    rawTitle.isNotBlank() -> rawTitle
                    description.isNotBlank() -> captionFirstLineTitle(description).ifBlank { "Imported save" }
                    else -> "Imported save"
                }

                val localCover = obj.optString("coverImageLocal").takeIf { it.isNotBlank() }
                var thumbPath: String? = null
                val coverFile = resolveMedia(localCover)
                if (coverFile != null) {
                    val ext = coverFile.extension.lowercase().takeIf { it.isNotBlank() } ?: "jpg"
                    thumbPath = copyToAppDir(coverFile, "thumbnails", ext)
                }
                val coverAspect = obj.optDouble("coverAspectRatio", 0.0)
                    .let { if (it.isNaN() || it <= 0.0) 0f else it.toFloat() }
                val aspect = when {
                    coverAspect > 0f -> coverAspect
                    thumbPath != null -> ImageInfo.aspectRatio(thumbPath).takeIf { it > 0f } ?: 0f
                    else -> 0f
                }
                val needsThumb = thumbPath == null && url != null
                if (needsThumb) needingThumbnails++

                val collectionIds = obj.optJSONArray("collectionIds")
                var collectionId: String? = null
                if (collectionIds != null) {
                    for (ci in 0 until collectionIds.length()) {
                        val candidate = "albo-${collectionIds.optString(ci).trim()}"
                        if (candidate in collectionIdsInFile) {
                            collectionId = candidate
                            break
                        }
                    }
                }

                newSaves += SaveEntity(
                    id = saveId,
                    title = title,
                    type = "",
                    originalTitle = rawTitle,
                    titleEdited = false,
                    titleNeedsAi = titleNeedsAi,
                    titlePrepared = true,
                    source = source,
                    thumbnailPath = thumbPath,
                    sourceUrl = url,
                    collectionId = collectionId,
                    createdAt = parseAlboTime(obj.optString("createdAt")) ?: (now - i),
                    note = "",
                    author = obj.optString("authorName").trim(),
                    description = description,
                    contentText = description,
                    status = SaveStatus.FETCHED,
                    aspectRatio = aspect,
                    needsThumbnailFetch = needsThumb,
                )
            }

            if (newCollections.isNotEmpty()) collectionDao.upsertAll(newCollections)
            if (newSaves.isNotEmpty()) saveDao.upsertAll(newSaves)

            val skippedSaves = importsJson.length() - newSaves.size
            val message = buildString {
                append("Imported ${newSaves.size} saves and ${newCollections.size} collections")
                if (skippedSaves > 0) append(" (${skippedSaves} already existed)")
                if (needingThumbnails > 0) append(". ${needingThumbnails} thumbnails will load in the background.")
                else append(".")
            }
            AlboImportResult(
                success = true,
                message = message,
                saves = newSaves.size,
                collections = newCollections.size,
                needingThumbnails = needingThumbnails,
                needsTitleAi = needsTitleAi,
            )
        } catch (e: Exception) {
            AlboImportResult(false, "Couldn't import that Albo file.")
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun parseAlboTime(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        return try {
            Instant.parse(value).toEpochMilli()
        } catch (e: Exception) {
            null
        }
    }
}
