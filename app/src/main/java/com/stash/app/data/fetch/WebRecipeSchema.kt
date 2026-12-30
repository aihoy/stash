package com.stash.app.data.fetch

import androidx.core.text.HtmlCompat
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

data class WebRecipeSchemaData(
    val title: String? = null,
    val description: String? = null,
    val imageUrl: String? = null,
    val text: String,
)

/** Extracts schema.org Recipe JSON-LD so recipe websites stay complete and accurate. */
object WebRecipeSchema {
    private val scriptRegex = Regex(
        """(?is)<script[^>]*type\s*=\s*["']application/ld\+json["'][^>]*>(.*?)</script>""",
    )

    fun extract(html: String): WebRecipeSchemaData? {
        for (match in scriptRegex.findAll(html)) {
            val raw = match.groupValues[1].trim()
                .removePrefix("<!--")
                .removeSuffix("-->")
                .trim()
            if (raw.isEmpty()) continue
            val parsed = parseJson(raw) ?: parseJson(decode(raw)) ?: continue
            val recipe = findRecipe(parsed, 0) ?: continue
            val title = clean(recipe.opt("name")) ?: clean(recipe.opt("headline"))
            val description = clean(recipe.opt("description"))
            val image = imageUrl(recipe.opt("image"))
            val text = buildText(recipe)
            if (text.isNotBlank()) {
                return WebRecipeSchemaData(
                    title = title,
                    description = description,
                    imageUrl = image,
                    text = text,
                )
            }
        }
        return null
    }

    private fun parseJson(raw: String): Any? = try {
        JSONTokener(raw).nextValue()
    } catch (e: Exception) {
        null
    }

    private fun decode(raw: String): String = try {
        HtmlCompat.fromHtml(raw, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
    } catch (e: Exception) {
        raw
    }

    private fun findRecipe(node: Any?, depth: Int): JSONObject? {
        if (node == null || depth > 30) return null
        if (node is JSONObject) {
            if (hasRecipeType(node.opt("@type")) || hasRecipeType(node.opt("type"))) return node
            val keys = node.keys()
            while (keys.hasNext()) {
                val value = node.opt(keys.next())
                if (value is JSONObject || value is JSONArray) {
                    findRecipe(value, depth + 1)?.let { return it }
                }
            }
        } else if (node is JSONArray) {
            for (index in 0 until node.length()) {
                val value = node.opt(index)
                if (value is JSONObject || value is JSONArray) {
                    findRecipe(value, depth + 1)?.let { return it }
                }
            }
        }
        return null
    }

    private fun hasRecipeType(value: Any?): Boolean = when (value) {
        is String -> value.split('/', ',', ' ').any { it.trim().equals("Recipe", ignoreCase = true) }
        is JSONArray -> (0 until value.length()).any { hasRecipeType(value.opt(it)) }
        else -> false
    }

    private fun buildText(recipe: JSONObject): String {
        val lines = mutableListOf<String>()
        clean(recipe.opt("name"))?.let { lines += "Name: $it" }
        clean(recipe.opt("description"))?.let { lines += "Description: $it" }
        clean(recipe.opt("recipeYield"))?.let { lines += "Servings: $it" }
        formatDuration(recipe.opt("prepTime"))?.let { lines += "Prep time: $it" }
        formatDuration(recipe.opt("cookTime"))?.let { lines += "Cook time: $it" }
        formatDuration(recipe.opt("totalTime"))?.let { lines += "Total time: $it" }
        clean(recipe.opt("recipeCuisine"))?.let { lines += "Cuisine: $it" }
        clean(recipe.opt("recipeCategory"))?.let { lines += "Category: $it" }
        clean(recipe.opt("keywords"))?.let { lines += "Keywords: $it" }

        val ingredients = stringList(recipe.opt("recipeIngredient"))
            .ifEmpty { stringList(recipe.opt("ingredients")) }
        if (ingredients.isNotEmpty()) {
            lines += "Ingredients:"
            ingredients.forEach { lines += "- $it" }
        }

        val instructionLines = mutableListOf<String>()
        collectInstructions(recipe.opt("recipeInstructions"), "", instructionLines, 0)
        if (instructionLines.isNotEmpty()) {
            lines += "Instructions:"
            lines += instructionLines
        }

        val nutrition = recipe.optJSONObject("nutrition")
        if (nutrition != null) {
            val nutritionLines = mutableListOf<String>()
            fun nutrient(label: String, key: String) {
                clean(nutrition.opt(key))?.let { nutritionLines += "- $label: $it" }
            }
            nutrient("Calories", "calories")
            nutrient("Protein", "proteinContent")
            nutrient("Carbs", "carbohydrateContent")
            nutrient("Fat", "fatContent")
            nutrient("Fiber", "fiberContent")
            nutrient("Sugar", "sugarContent")
            nutrient("Sodium", "sodiumContent")
            clean(nutrition.opt("servingSize"))?.let { nutritionLines += "- Serving size: $it" }
            if (nutritionLines.isNotEmpty()) {
                lines += "Nutrition per serving:"
                lines += nutritionLines
            }
        }
        return lines.joinToString("\n")
    }

    private fun collectInstructions(
        value: Any?,
        section: String,
        out: MutableList<String>,
        depth: Int,
    ) {
        if (value == null || depth > 12 || out.size >= 80) return
        when (value) {
            is String -> value.split('\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { line ->
                    val prefix = if (section.isNotBlank()) "[$section] " else ""
                    out += "$prefix$line"
                }
            is JSONArray -> for (index in 0 until value.length()) {
                collectInstructions(value.opt(index), section, out, depth + 1)
            }
            is JSONObject -> {
                val type = clean(value.opt("@type")).orEmpty()
                val name = clean(value.opt("name"))
                val text = clean(value.opt("text")) ?: clean(value.opt("description"))
                when {
                    type.contains("HowToSection", ignoreCase = true) || (name != null && value.has("itemListElement")) -> {
                        val sectionName = name ?: section
                        collectInstructions(value.opt("itemListElement"), sectionName, out, depth + 1)
                    }
                    text != null -> {
                        val prefix = if (section.isNotBlank()) "[$section] " else ""
                        out += prefix + text
                    }
                    else -> {
                        val keys = value.keys()
                        while (keys.hasNext() && out.size < 80) {
                            val child = value.opt(keys.next())
                            if (child is JSONObject || child is JSONArray) {
                                collectInstructions(child, section, out, depth + 1)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun stringList(value: Any?): List<String> = when (value) {
        is JSONArray -> (0 until value.length()).mapNotNull { clean(value.opt(it)) }.filter { it.isNotBlank() }
        is String -> value.lines().map { it.trim() }.filter { it.isNotEmpty() }
        null -> emptyList()
        else -> clean(value)?.let { listOf(it) }.orEmpty()
    }

    private fun clean(value: Any?): String? {
        if (value == null || value == JSONObject.NULL) return null
        val text = when (value) {
            is String -> value
            is Number, is Boolean -> value.toString()
            is JSONArray -> (0 until value.length()).mapNotNull { clean(value.opt(it)) }.joinToString(", ")
            is JSONObject -> clean(value.opt("name")) ?: clean(value.opt("url"))
            else -> value.toString()
        }?.replace(Regex("""\s+"""), " ")?.trim()
        return text?.takeIf {
            it.isNotEmpty() && !it.equals("null", ignoreCase = true) && !it.equals("undefined", ignoreCase = true)
        }
    }

    private fun imageUrl(value: Any?): String? = when (value) {
        is String -> value.trim().takeIf { it.startsWith("http") }
        is JSONArray -> (0 until value.length()).firstNotNullOfOrNull { imageUrl(value.opt(it)) }
        is JSONObject -> clean(value.opt("url"))?.takeIf { it.startsWith("http") }
        else -> null
    }

    private fun formatDuration(value: Any?): String? {
        val raw = clean(value) ?: return null
        val match = Regex("""^P(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$""", RegexOption.IGNORE_CASE)
            .matchEntire(raw) ?: return raw
        val days = match.groupValues[1].toIntOrNull() ?: 0
        val hours = (match.groupValues[2].toIntOrNull() ?: 0) + days * 24
        val minutes = match.groupValues[3].toIntOrNull() ?: 0
        val seconds = match.groupValues[4].toIntOrNull() ?: 0
        val parts = mutableListOf<String>()
        if (hours > 0) parts += "${hours} hr"
        if (minutes > 0) parts += "$minutes mins"
        if (seconds > 0 && hours == 0 && minutes == 0) parts += "$seconds secs"
        return parts.joinToString(" ").ifBlank { raw }
    }
}
