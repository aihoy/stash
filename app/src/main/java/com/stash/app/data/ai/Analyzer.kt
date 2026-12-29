package com.stash.app.data.ai

import android.net.Uri
import com.stash.app.data.db.SaveEntity
import com.stash.app.data.db.images
import com.stash.app.data.db.media

/** Builds the multimodal request for one save and sends it to Gemini. */
class Analyzer(private val client: GeminiClient = GeminiClient()) {
    suspend fun analyze(
        save: SaveEntity,
        apiKey: String,
        model: String,
        existingTypes: List<String>,
    ): AnalysisOutcome {
        val images = mutableListOf<String>()
        val localImages = save.images
        if (localImages.isNotEmpty()) {
            images += localImages
        } else if (save.source != "instagram" && save.source != "tiktok" && save.source != "youtube") {
            save.thumbnailPath?.takeIf { it.isNotBlank() }?.let { images += it }
        }
        val videos = save.media.toMutableList()
        val youtubeUrl = if (save.source == "youtube") youtubeWatchUrl(save.sourceUrl) else null
        if (save.source == "youtube" && youtubeUrl == null) {
            save.thumbnailPath?.takeIf { it.isNotBlank() }?.let { images += it }
        }
        return client.analyze(
            apiKey = apiKey,
            model = model,
            promptText = buildPrompt(save, existingTypes),
            imagePaths = images.distinct(),
            videoPaths = videos,
            youtubeUrl = youtubeUrl,
        )
    }

    private fun buildPrompt(save: SaveEntity, existingTypes: List<String>): String {
        val details = buildString {
            appendLine("Source: ${save.source}")
            save.sourceUrl?.takeIf { it.isNotBlank() }?.let { appendLine("URL: $it") }
            save.author.takeIf { it.isNotBlank() }?.let { appendLine("Author: $it") }
            if (save.source != "image") {
                save.title.takeIf { it.isNotBlank() }?.let { appendLine("Title or caption: $it") }
            }
            save.description.takeIf { it.isNotBlank() && it != save.title }?.let { appendLine("Description: $it") }
            val text = save.contentText.trim()
            if (text.isNotBlank() && text != save.title && text != save.description) {
                appendLine("Full text:\n${text.take(MAX_TEXT_CHARS)}")
            }
            save.note.takeIf { it.isNotBlank() }?.let { appendLine("User note: $it") }
            if (save.source == "image") appendLine("The user shared the attached image(s) with no caption.")
            if (save.source == "text" && save.contentText.isBlank()) appendLine("The user saved this as a quick text note.")
            val existing = if (existingTypes.isEmpty()) "(none yet)" else existingTypes.joinToString(", ")
            appendLine("Existing type tags in this library: $existing")
        }
        return "$INSTRUCTIONS\n\nSaved item details:\n$details"
    }

    private fun youtubeWatchUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val uri = Uri.parse(url)
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
        val id = when {
            host == "youtu.be" -> uri.pathSegments.firstOrNull { it.isNotBlank() }
            host.endsWith("youtube.com") || host.endsWith("youtube-nocookie.com") -> {
                uri.getQueryParameter("v")?.takeIf { it.isNotBlank() }
                    ?: if (uri.pathSegments.firstOrNull() in listOf("shorts", "embed", "live", "v")) {
                        uri.pathSegments.getOrNull(1)
                    } else {
                        null
                    }
            }
            else -> null
        }
        return id?.takeIf { it.isNotBlank() }?.let { "https://www.youtube.com/watch?v=$it" }
    }

    companion object {
        private const val MAX_TEXT_CHARS = 12_000

        private val INSTRUCTIONS = """
            You are the organizer inside a personal bookmark app. Read the attached media and the saved text, work out what this item is, and return one JSON object matching the schema.
            Rules:
            - Use only what the content actually supports. Never guess a title, work or fact. A wrong title is worse than "unknown": if you cannot identify it, use "unknown".
            - Write every field in English: title, description, key_takeaways, tags, type, entity_name and entities. If a work has an official English title, use that exact official English title. Never output Spanish or another language; if there is no official English title, use the commonly used English title or the original title in Latin script, and "unknown" if unsure.
            - type: pick ONE short, singular, Title Case tag describing what the content is about, in English. For an anime use Anime; for manga use Manga; for a TV series use Series; for a film use Film; for a game use Game; for software use Software. Do not classify by the medium of the post: a video about a novel must be tagged Novel, not Video. Other good tags are Novel, Coding, Recipe, Workout, Product, Place. Never use generic words like Video, Image, Post or Link.
            - Reuse an existing type tag from the library list below (exactly as written) when it fits the content; if none fits, create a new singular tag. Keep tags singular and consistent.
            - title: the official English name of the main work or item (anime, series, film, manga, manhwa, book, novel, game, recipe, product, place, software, article headline, etc.), kept short, or "unknown".
            - description: 1-3 plain English sentences about what the item is and what the content shows or says.
            - key_takeaways: short list of the most useful concrete points from the content in English (empty list if none).
            - tags: short lowercase English topical keywords.
            - entity_name: the single main named work, product, place or subject using its official English name, or "unknown".
            - entities: every named work, product, place or person that is clearly featured as a subject, using official English names; there may be several. Include entity_name when known.
            - confidence: 0 to 1 for how confident you are in the identified title and entity.
            Return only JSON.
        """.trimIndent()
    }
}
