package com.stash.app.data.recipe

import org.json.JSONArray
import org.json.JSONObject

data class RecipeIngredient(
    val section: String = "",
    val quantity: String = "",
    val unit: String = "",
    val name: String = "",
    val note: String = "",
) {
    val amount: String
        get() = listOf(quantity.trim(), unit.trim()).filter { it.isNotEmpty() }.joinToString(" ")
}

data class RecipeStep(
    val section: String = "",
    val text: String = "",
    val duration: String = "",
)

data class RecipeNutrition(
    val calories: String = "",
    val protein: String = "",
    val carbs: String = "",
    val fat: String = "",
    val fiber: String = "",
    val sugar: String = "",
    val sodium: String = "",
    val estimated: Boolean = true,
    val note: String = "",
) {
    val hasValues: Boolean
        get() = listOf(calories, protein, carbs, fat, fiber, sugar, sodium).any { it.isNotBlank() }

    fun entries(): List<Pair<String, String>> = listOf(
        "Calories" to calories,
        "Protein" to protein,
        "Carbs" to carbs,
        "Fat" to fat,
        "Fiber" to fiber,
        "Sugar" to sugar,
        "Sodium" to sodium,
    ).filter { it.second.isNotBlank() }
}

data class RecipeData(
    val title: String = "",
    val summary: String = "",
    val servings: String = "",
    val prepTime: String = "",
    val cookTime: String = "",
    val totalTime: String = "",
    val cuisine: String = "",
    val meal: String = "",
    val ingredients: List<RecipeIngredient> = emptyList(),
    val steps: List<RecipeStep> = emptyList(),
    val nutrition: RecipeNutrition? = null,
    val notes: String = "",
) {
    val hasDetails: Boolean
        get() = ingredients.isNotEmpty() || steps.isNotEmpty() ||
            nutrition?.hasValues == true || summary.isNotBlank() || notes.isNotBlank() ||
            servings.isNotBlank() || timeSummary.isNotBlank() || cuisine.isNotBlank() || meal.isNotBlank()

    val timeSummary: String
        get() = totalTime.trim().ifEmpty {
            listOf(
                prepTime.trim().takeIf { it.isNotEmpty() }?.let { "Prep $it" },
                cookTime.trim().takeIf { it.isNotEmpty() }?.let { "Cook $it" },
            ).filterNotNull().joinToString(" · ")
        }

    val metaParts: List<String>
        get() = listOf(timeSummary, cuisine.trim(), meal.trim()).filter { it.isNotEmpty() }

    val metaLine: String
        get() = metaParts.joinToString(" \u00b7 ")

    fun toJson(): String {
        val root = JSONObject()
            .put("title", title)
            .put("summary", summary)
            .put("servings", servings)
            .put("prep_time", prepTime)
            .put("cook_time", cookTime)
            .put("total_time", totalTime)
            .put("cuisine", cuisine)
            .put("meal", meal)
            .put("notes", notes)
        val ingredientArray = JSONArray()
        ingredients.forEach { ingredient ->
            ingredientArray.put(
                JSONObject()
                    .put("section", ingredient.section)
                    .put("quantity", ingredient.quantity)
                    .put("unit", ingredient.unit)
                    .put("name", ingredient.name)
                    .put("note", ingredient.note),
            )
        }
        root.put("ingredients", ingredientArray)
        val stepArray = JSONArray()
        steps.forEach { step ->
            stepArray.put(
                JSONObject()
                    .put("section", step.section)
                    .put("text", step.text)
                    .put("duration", step.duration),
            )
        }
        root.put("steps", stepArray)
        nutrition?.let { n ->
            root.put(
                "nutrition",
                JSONObject()
                    .put("calories", n.calories)
                    .put("protein", n.protein)
                    .put("carbs", n.carbs)
                    .put("fat", n.fat)
                    .put("fiber", n.fiber)
                    .put("sugar", n.sugar)
                    .put("sodium", n.sodium)
                    .put("estimated", n.estimated)
                    .put("note", n.note),
            )
        }
        return root.toString()
    }

    companion object {
        fun fromJson(raw: String?): RecipeData? {
            if (raw.isNullOrBlank()) return null
            return try {
                fromJson(JSONObject(raw))
            } catch (e: Exception) {
                null
            }
        }

        fun fromJson(obj: JSONObject?): RecipeData? {
            if (obj == null) return null
            val ingredients = mutableListOf<RecipeIngredient>()
            obj.optJSONArray("ingredients")?.let { array ->
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val name = item.clean("name")
                    if (name.isEmpty()) continue
                    ingredients += RecipeIngredient(
                        section = item.clean("section"),
                        quantity = item.clean("quantity"),
                        unit = item.clean("unit"),
                        name = name,
                        note = item.clean("note"),
                    )
                }
            }
            val steps = mutableListOf<RecipeStep>()
            obj.optJSONArray("steps")?.let { array ->
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val text = item.clean("text")
                    if (text.isEmpty()) continue
                    steps += RecipeStep(
                        section = item.clean("section"),
                        text = text,
                        duration = item.clean("duration"),
                    )
                }
            }
            val nutrition = obj.optJSONObject("nutrition")?.let { n ->
                RecipeNutrition(
                    calories = n.clean("calories"),
                    protein = n.clean("protein"),
                    carbs = n.clean("carbs"),
                    fat = n.clean("fat"),
                    fiber = n.clean("fiber"),
                    sugar = n.clean("sugar"),
                    sodium = n.clean("sodium"),
                    estimated = n.optBoolean("estimated", true),
                    note = n.clean("note"),
                ).takeIf { it.hasValues || it.note.isNotBlank() }
            }
            val recipe = RecipeData(
                title = obj.clean("title"),
                summary = obj.clean("summary"),
                servings = obj.clean("servings"),
                prepTime = obj.clean("prep_time"),
                cookTime = obj.clean("cook_time"),
                totalTime = obj.clean("total_time"),
                cuisine = obj.clean("cuisine"),
                meal = obj.clean("meal"),
                ingredients = ingredients,
                steps = steps,
                nutrition = nutrition,
                notes = obj.clean("notes"),
            )
            return recipe.takeIf { it.hasDetails }
        }
    }
}

private fun JSONObject.clean(key: String): String {
    if (!has(key) || isNull(key)) return ""
    val value = optString(key).trim()
    return value.takeUnless {
        it.equals("null", ignoreCase = true) || it.equals("undefined", ignoreCase = true)
    }.orEmpty()
}
