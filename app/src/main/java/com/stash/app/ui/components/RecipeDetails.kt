package com.stash.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stash.app.data.recipe.RecipeData
import com.stash.app.data.recipe.RecipeIngredient
import com.stash.app.data.recipe.RecipeStep
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.subtleBorder

@Composable
fun RecipeDetails(
    recipe: RecipeData,
    modifier: Modifier = Modifier,
) {
    val ingredientGroups = remember(recipe) {
        val groups = mutableListOf<Pair<String, MutableList<RecipeIngredient>>>()
        recipe.ingredients.forEach { ingredient ->
            val section = ingredient.section.trim()
            val last = groups.lastOrNull()
            if (last == null || !last.first.equals(section, ignoreCase = true)) {
                groups += section to mutableListOf(ingredient)
            } else {
                last.second += ingredient
            }
        }
        groups.map { it.first to it.second.toList() }
    }
    val stepGroups = remember(recipe) {
        val groups = mutableListOf<Pair<String, MutableList<Pair<Int, RecipeStep>>>>()
        var number = 0
        recipe.steps.forEach { step ->
            val section = step.section.trim()
            number++
            val last = groups.lastOrNull()
            if (last == null || !last.first.equals(section, ignoreCase = true)) {
                groups += section to mutableListOf(number to step)
            } else {
                last.second += number to step
            }
        }
        groups.map { it.first to it.second.toList() }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(StashSpacing.lg),
    ) {
        if (recipe.metaParts.isNotEmpty() || recipe.servings.isNotBlank()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
            ) {
                if (recipe.timeSummary.isNotBlank()) {
                    InfoChip(icon = true, text = recipe.timeSummary)
                }
                recipe.cuisine.takeIf { it.isNotBlank() }?.let { InfoChip(text = it) }
                recipe.meal.takeIf { it.isNotBlank() }?.let { InfoChip(text = it) }
                if (recipe.servings.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(StashRadius.pill),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = MaterialTheme.colorScheme.subtleBorder,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Restaurant,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "Serving size: ${recipe.servings}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        if (recipe.summary.isNotBlank()) {
            Text(
                text = recipe.summary,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (recipe.ingredients.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(StashSpacing.xs)) {
                SectionTitle("Ingredients")
                ingredientGroups.forEach { (section, items) ->
                    if (section.isNotBlank()) {
                        Text(
                            text = section.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.2.sp,
                            modifier = Modifier.padding(top = StashSpacing.xs),
                        )
                    }
                    items.forEach { ingredient ->
                        IngredientRow(ingredient)
                    }
                }
            }
        }

        if (recipe.steps.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(StashSpacing.xs)) {
                SectionTitle("Step-by-step instructions")
                stepGroups.forEach { (section, items) ->
                    if (section.isNotBlank()) {
                        Text(
                            text = section.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.2.sp,
                            modifier = Modifier.padding(top = StashSpacing.xs),
                        )
                    }
                    items.forEach { (number, step) ->
                        StepRow(number = number, step = step)
                    }
                }
            }
        }

        val nutrition = recipe.nutrition
        if (nutrition != null && nutrition.hasValues) {
            Column(verticalArrangement = Arrangement.spacedBy(StashSpacing.xs)) {
                SectionTitle("Nutrition")
                Text(
                    text = buildString {
                        append("Per serving")
                        if (nutrition.estimated) append(" \u00b7 estimated from the ingredients")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    modifier = Modifier.padding(top = StashSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                ) {
                    nutrition.entries().forEach { (label, value) ->
                        val highlight = label.equals("Calories", ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (highlight) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = BorderStroke(
                                1.dp,
                                if (highlight) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.32f)
                                },
                            ),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = value,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
                val nutritionNote = nutrition.note.trim()
                if (nutritionNote.isNotBlank() && !nutritionNote.equals("per serving", ignoreCase = true)) {
                    Text(
                        text = nutritionNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (recipe.notes.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(StashSpacing.xs)) {
                SectionTitle("Notes")
                Text(
                    text = recipe.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = StashSpacing.xs),
    )
}

@Composable
private fun InfoChip(text: String, icon: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(StashRadius.pill),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = MaterialTheme.colorScheme.subtleBorder,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun IngredientRow(ingredient: RecipeIngredient) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = MaterialTheme.colorScheme.subtleBorder,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = buildAnnotatedString {
                    if (ingredient.amount.isNotEmpty()) {
                        append(ingredient.amount)
                        append(" ")
                    }
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        append(ingredient.name)
                    }
                    if (ingredient.note.isNotBlank()) {
                        append(", ")
                        append(ingredient.note)
                    }
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun StepRow(number: Int, step: RecipeStep) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(StashSpacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = step.text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (step.duration.isNotBlank()) {
                Spacer(Modifier.size(6.dp))
                Surface(
                    shape = RoundedCornerShape(StashRadius.pill),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = step.duration,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
