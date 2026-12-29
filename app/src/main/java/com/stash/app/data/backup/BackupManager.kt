package com.stash.app.data.backup

import android.content.Context
import com.stash.app.data.db.CollectionEntity
import com.stash.app.data.db.EntityEntity
import com.stash.app.data.db.SaveEntity
import com.stash.app.data.db.StashDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupExportResult(val saves: Int, val collections: Int, val videos: Int)

data class BackupImportResult(val success: Boolean, val message: String)

/** Zip backup of saves, collections, entities and local files. Videos are optional. */
class BackupManager(
    context: Context,
    private val database: StashDatabase,
) {
    private val appContext = context.applicationContext
    private val saveDao = database.saveDao()
    private val collectionDao = database.collectionDao()
    private val entityDao = database.entityDao()

    suspend fun exportBackup(output: OutputStream, includeVideos: Boolean): BackupExportResult =
        withContext(Dispatchers.IO) {
            val collections = collectionDao.getAll()
            val saves = saveDao.getAll()
            val entities = entityDao.getAll()
            var videoCount = 0
            ZipOutputStream(BufferedOutputStream(output)).use { zip ->
                val added = mutableSetOf<String>()
                fun addFile(dirName: String, path: String?): Boolean {
                    if (path.isNullOrBlank()) return false
                    val file = File(path)
                    if (!file.isFile) return false
                    val entryName = "$dirName/${file.name}"
                    if (added.add(entryName)) {
                        zip.putNextEntry(ZipEntry(entryName))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                    return true
                }

                val collectionsJson = JSONArray()
                collections.forEach { collection ->
                    addFile("covers", collection.coverPath)
                    collectionsJson.put(
                        JSONObject()
                            .put("id", collection.id)
                            .put("name", collection.name)
                            .put("coverPath", collection.coverPath ?: "")
                            .put("pinned", collection.pinned)
                            .put("createdAt", collection.createdAt),
                    )
                }

                val savesJson = JSONArray()
                saves.forEach { save ->
                    val hasThumb = addFile("thumbnails", save.thumbnailPath)
                    val imagePaths = save.imagePaths.split('\n').filter { it.isNotBlank() }
                        .filter { addFile("images", it) }
                    val mediaPaths = if (includeVideos) {
                        save.mediaPaths.split('\n').filter { it.isNotBlank() }.filter { addFile("media", it) }
                    } else {
                        emptyList()
                    }
                    if (includeVideos) {
                        videoCount += mediaPaths.size
                    }
                    savesJson.put(
                        JSONObject()
                            .put("id", save.id)
                            .put("title", save.title)
                            .put("type", save.type)
                            .put("source", save.source)
                            .put("thumbnailPath", if (hasThumb) save.thumbnailPath.orEmpty() else "")
                            .put("sourceUrl", save.sourceUrl ?: JSONObject.NULL)
                            .put("collectionId", save.collectionId ?: JSONObject.NULL)
                            .put("createdAt", save.createdAt)
                            .put("note", save.note)
                            .put("imagePaths", imagePaths.joinToString("\n"))
                            .put("author", save.author)
                            .put("description", save.description)
                            .put("contentText", save.contentText)
                            .put("mediaPaths", mediaPaths.joinToString("\n"))
                            .put("status", save.status)
                            .put("statusMessage", save.statusMessage)
                            .put("aspectRatio", save.aspectRatio.toDouble())
                            .put("tags", save.tags)
                            .put("takeaways", save.takeaways)
                            .put("entities", save.entities)
                            .put("entityName", save.entityName)
                            .put("confidence", save.confidence)
                            .put("originalTitle", save.originalTitle)
                            .put("titleEdited", save.titleEdited)
                            .put("titleNeedsAi", save.titleNeedsAi)
                            .put("titlePrepared", save.titlePrepared)
                            .put("needsThumbnailFetch", save.needsThumbnailFetch)
                            .put("archived", save.archived),
                    )
                }

                val entitiesJson = JSONArray()
                entities.forEach { entity ->
                    entitiesJson.put(
                        JSONObject()
                            .put("entityKey", entity.entityKey)
                            .put("name", entity.name)
                            .put("rawName", entity.rawName)
                            .put("category", entity.category)
                            .put("provider", entity.provider)
                            .put("providerId", entity.providerId)
                            .put("coverUrl", entity.coverUrl)
                            .put("year", entity.year)
                            .put("genres", entity.genres)
                            .put("synopsis", entity.synopsis)
                            .put("score", entity.score)
                            .put("link", entity.link)
                            .put("status", entity.status)
                            .put("statusMessage", entity.statusMessage)
                            .put("candidatesJson", entity.candidatesJson)
                            .put("updatedAt", entity.updatedAt),
                    )
                }

                val root = JSONObject()
                    .put("format", "stash-backup")
                    .put("version", 1)
                    .put("exportedAt", System.currentTimeMillis())
                    .put("includeVideos", includeVideos)
                    .put("collections", collectionsJson)
                    .put("saves", savesJson)
                    .put("entities", entitiesJson)
                zip.putNextEntry(ZipEntry("backup.json"))
                zip.write(root.toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            BackupExportResult(saves = saves.size, collections = collections.size, videos = videoCount)
        }

    suspend fun importBackup(input: InputStream): BackupImportResult = withContext(Dispatchers.IO) {
        try {
            val filesDir = appContext.filesDir
            var jsonText: String? = null
            ZipInputStream(BufferedInputStream(input)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val name = entry.name.replace('\\', '/')
                    if (name == "backup.json" || name.endsWith("/backup.json")) {
                        jsonText = zip.readBytes().toString(Charsets.UTF_8)
                        continue
                    }
                    val dir = name.substringBefore('/')
                    val base = name.substringAfterLast('/')
                    if (
                        dir in setOf("thumbnails", "covers", "images", "media") &&
                        base.isNotBlank() && !base.contains("..") && !base.contains('/')
                    ) {
                        val targetDir = File(filesDir, dir).apply { mkdirs() }
                        val dest = File(targetDir, base)
                        dest.outputStream().use { zip.copyTo(it) }
                    }
                }
            }
            val root = JSONObject(jsonText ?: return@withContext BackupImportResult(false, "Not a Stash backup zip."))
            if (root.optString("format") != "stash-backup") {
                return@withContext BackupImportResult(false, "Not a Stash backup zip.")
            }
            fun resolvePath(dirName: String, original: String?): String? {
                if (original.isNullOrBlank()) return null
                val base = File(original).name
                if (base.isBlank()) return null
                val file = File(File(filesDir, dirName), base)
                return if (file.isFile) file.absolutePath else null
            }

            val collections = mutableListOf<CollectionEntity>()
            val collectionsJson = root.optJSONArray("collections") ?: JSONArray()
            for (i in 0 until collectionsJson.length()) {
                val obj = collectionsJson.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                if (id.isBlank()) continue
                collections += CollectionEntity(
                    id = id,
                    name = obj.optString("name"),
                    coverPath = resolvePath("covers", obj.optString("coverPath")),
                    pinned = obj.optBoolean("pinned", false),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                )
            }

            val saves = mutableListOf<SaveEntity>()
            val savesJson = root.optJSONArray("saves") ?: JSONArray()
            for (i in 0 until savesJson.length()) {
                val obj = savesJson.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                if (id.isBlank()) continue
                val imagePaths = obj.optString("imagePaths").split('\n')
                    .filter { it.isNotBlank() }
                    .mapNotNull { resolvePath("images", it) }
                val mediaPaths = obj.optString("mediaPaths").split('\n')
                    .filter { it.isNotBlank() }
                    .mapNotNull { resolvePath("media", it) }
                saves += SaveEntity(
                    id = id,
                    title = obj.optString("title"),
                    type = obj.optString("type"),
                    source = obj.optString("source"),
                    thumbnailPath = resolvePath("thumbnails", obj.optString("thumbnailPath")),
                    sourceUrl = obj.optString("sourceUrl").takeIf { it.isNotBlank() && !obj.isNull("sourceUrl") },
                    collectionId = obj.optString("collectionId").takeIf { it.isNotBlank() && !obj.isNull("collectionId") },
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    note = obj.optString("note"),
                    imagePaths = imagePaths.joinToString("\n"),
                    author = obj.optString("author"),
                    description = obj.optString("description"),
                    contentText = obj.optString("contentText"),
                    mediaPaths = mediaPaths.joinToString("\n"),
                    status = obj.optString("status"),
                    statusMessage = obj.optString("statusMessage"),
                    aspectRatio = obj.optDouble("aspectRatio", 0.0).toFloat(),
                    tags = obj.optString("tags"),
                    takeaways = obj.optString("takeaways"),
                    entities = obj.optString("entities"),
                    entityName = obj.optString("entityName"),
                    confidence = obj.optDouble("confidence", 0.0),
                    originalTitle = obj.optString("originalTitle"),
                    titleEdited = obj.optBoolean("titleEdited", false),
                    titleNeedsAi = obj.optBoolean("titleNeedsAi", false),
                    titlePrepared = obj.optBoolean("titlePrepared", true),
                    needsThumbnailFetch = obj.optBoolean("needsThumbnailFetch", false),
                    archived = obj.optBoolean("archived", false),
                )
            }

            val entities = mutableListOf<EntityEntity>()
            val entitiesJson = root.optJSONArray("entities") ?: JSONArray()
            for (i in 0 until entitiesJson.length()) {
                val obj = entitiesJson.optJSONObject(i) ?: continue
                val key = obj.optString("entityKey")
                if (key.isBlank()) continue
                entities += EntityEntity(
                    entityKey = key,
                    name = obj.optString("name"),
                    rawName = obj.optString("rawName"),
                    category = obj.optString("category"),
                    provider = obj.optString("provider"),
                    providerId = obj.optString("providerId"),
                    coverUrl = obj.optString("coverUrl"),
                    year = obj.optString("year"),
                    genres = obj.optString("genres"),
                    synopsis = obj.optString("synopsis"),
                    score = obj.optString("score"),
                    link = obj.optString("link"),
                    status = obj.optString("status"),
                    statusMessage = obj.optString("statusMessage"),
                    candidatesJson = obj.optString("candidatesJson", "[]"),
                    updatedAt = obj.optLong("updatedAt", 0L),
                )
            }

            if (collections.isNotEmpty()) collectionDao.upsertAll(collections)
            if (saves.isNotEmpty()) saveDao.upsertAll(saves)
            if (entities.isNotEmpty()) entityDao.upsertAll(entities)
            BackupImportResult(
                success = true,
                message = "Restored ${saves.size} saves and ${collections.size} collections.",
            )
        } catch (e: Exception) {
            BackupImportResult(false, "Couldn't read that backup zip.")
        }
    }
}
