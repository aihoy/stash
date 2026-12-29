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
            val original = save.originalTitle.trim()
            if (save.source != "image") {
                when {
                    original.isNotBlank() -> appendLine("Original title: $original")
                    save.source == "instagram" || save.source == "tiktok" ->
                        appendLine("Original title: (none - the caption's first line has no usable text; write a specific English title saying what the post shows)")
                    else -> save.title.takeIf { it.isNotBlank() }?.let { appendLine("Original title: $it") }
                }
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
            - Use only what the content actually supports for facts, entities and descriptions. A wrong entity or fact is worse than "unknown".
            - title: follow the original-title rules exactly. If the original title is already in English, copy it character-for-character (never rewrite, shorten, clean or add punctuation; keep emojis). If the original title is not in English, translate it into English as literally as possible without summarizing. If there is no original title (an Instagram/TikTok caption with no usable first line), write a short, specific English title saying what the post shows; never output generic titles like Video, Post, Reel or Instagram video.
            - title_is_english: true only when the original title was already in English and copied unchanged; false when it was translated or newly created.
            - Write every other field in English: description, key_takeaways, tags, type, entity_name and entities. For an official English name of a work, use that exact official English name.
            - type: pick ONE short, singular, Title Case tag describing what the content is about, in English. For an anime use Anime; for manga use Manga; for a TV series use Series; for a film use Film; for a game use Game; for software use Software. Do not classify by the medium of the post: a video about a novel must be tagged Novel, not Video. Other good tags are Novel, Coding, Recipe, Workout, Product, Place. Never use generic words like Video, Image, Post or Link.
            - Reuse an existing type tag from the library list below (exactly as written) when it fits the content; if none fits, create a new singular tag. Keep tags singular and consistent.
            - entity_name: the single main named work, product, place or subject using its official English name (for example "Grand Theft Auto VI"), or "unknown". This is the found name shown on the item card, separate from the title.
            - description: 1-3 plain English sentences about what the item is and what the content shows or says.
            - key_takeaways: short list of the most useful concrete points from the content in English (empty list if none).
            - tags: short lowercase English topical keywords.
            - entities: every named work, product, place or person that is clearly featured as a subject, using official English names; there may be several. Include entity_name when known.
            - confidence: 0 to 1 for how confident you are in the identified entity.
            Return only JSON.
        """.trimIndent()
    }
}
