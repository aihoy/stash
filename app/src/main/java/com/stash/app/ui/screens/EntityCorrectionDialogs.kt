package com.stash.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.stash.app.data.db.EntityEntity
import com.stash.app.data.entities.EntityCandidate
import com.stash.app.data.settings.ProviderKeysStore
import com.stash.app.ui.components.EntityCover
import com.stash.app.ui.components.categoryIcon
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.cardBorder
import com.stash.app.ui.theme.subtleBorder

@Composable
fun EntitySearchDialog(
    title: String,
    category: String,
    initialQuery: String,
    onSearch: (String, (List<EntityCandidate>) -> Unit) -> Unit,
    onPick: (EntityCandidate) -> Unit,
    onDismiss: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    var query by remember { mutableStateOf(initialQuery.trim()) }
    var results by remember { mutableStateOf<List<EntityCandidate>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }

    fun search() {
        val clean = query.trim()
        if (clean.isEmpty()) return
        loading = true
        searched = false
        onSearch(clean) { list ->
            loading = false
            searched = true
            results = list
        }
    }

    LaunchedEffect(Unit) {
        if (query.isNotEmpty()) search()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(StashRadius.sheet),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StashSpacing.xl),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) {
                        TextButton(onClick = onBack, shape = RoundedCornerShape(StashRadius.pill)) {
                            Text("Back")
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Searches ${providerLabelForCategory(category)} for \"$category\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(StashSpacing.md))
                StashTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Type a name",
                    label = "Name",
                )
                Spacer(Modifier.height(StashSpacing.sm))
                Button(
                    onClick = { search() },
                    enabled = query.isNotBlank() && !loading,
                    shape = RoundedCornerShape(StashRadius.pill),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Text(if (loading) "Searching…" else "Search", fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(StashSpacing.md))

                val canCustom = query.isNotBlank() && results.none { it.id == "manual" }
                if (searched && results.isEmpty() && !loading) {
                    Text(
                        text = "No matches found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(StashSpacing.xs))
                }
                if (results.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                    ) {
                        items(results, key = { it.id + "|" + it.name }) { candidate ->
                            CandidateRow(candidate = candidate, category = category, onClick = { onPick(candidate) })
                        }
                    }
                    Spacer(Modifier.height(StashSpacing.xs))
                }
                if (canCustom) {
                    Surface(
                        onClick = {
                            onPick(
                                EntityCandidate(
                                    id = "manual",
                                    name = query.trim(),
                                    year = "",
                                    coverUrl = "",
                                    subtitle = "Use this name",
                                    link = "",
                                ),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(StashRadius.media),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = MaterialTheme.colorScheme.subtleBorder,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = categoryIcon(category),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Use \"${query.trim()}\" as the entity name",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    Spacer(Modifier.height(StashSpacing.xs))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(StashRadius.pill),
                    ) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private fun providerLabelForCategory(category: String): String = when (category.trim().lowercase()) {
    "anime", "manga", "manhwa" -> "AniList"
    "film", "series" -> "TMDB"
    "game", "games" -> "RAWG"
    "software", "coding", "app", "apps", "application", "applications", "saas",
    "programming language", "developer tool", "developer tools", "ai tool", "operating system" -> "the official software lookup"
    else -> "your library"
}

@Composable
private fun CandidateRow(
    candidate: EntityCandidate,
    category: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(StashRadius.media),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = MaterialTheme.colorScheme.subtleBorder,
    ) {
        Row(
            modifier = Modifier.padding(StashSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EntityCover(
                coverUrl = candidate.coverUrl.takeIf { it.isNotBlank() },
                category = category,
                modifier = Modifier.width(48.dp).height(64.dp),
                cornerRadius = 12,
            )
            Spacer(Modifier.width(StashSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = candidate.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (candidate.subtitle.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = candidate.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun EntitySaveActionsDialog(
    entityName: String,
    onChangeMatch: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(StashRadius.sheet),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = entityName,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(StashSpacing.xs)) {
                SheetAction(
                    label = "Change match",
                    icon = Icons.Rounded.Edit,
                    subtitle = "Search and replace this entity on the save",
                    onClick = onChangeMatch,
                )
                SheetAction(
                    label = "Remove from this save",
                    icon = Icons.Rounded.Delete,
                    subtitle = "Keep the save and its analysis",
                    onClick = onRemove,
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(StashRadius.pill),
            ) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
fun EntityPageActionsDialog(
    entityName: String,
    onChangeMatch: () -> Unit,
    onMerge: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(StashRadius.sheet),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = entityName,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(StashSpacing.xs)) {
                SheetAction(
                    label = "Change match",
                    icon = Icons.Rounded.Edit,
                    subtitle = "Search and replace this entity everywhere",
                    onClick = onChangeMatch,
                )
                SheetAction(
                    label = "Merge duplicate",
                    icon = Icons.Rounded.Merge,
                    subtitle = "Move all saves into another entity",
                    onClick = onMerge,
                )
                SheetAction(
                    label = "Remove entity",
                    icon = Icons.Rounded.Delete,
                    subtitle = "Remove it from all saves and the library",
                    onClick = onRemove,
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(StashRadius.pill),
            ) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
fun MergeEntityDialog(
    sourceKey: String,
    sourceName: String,
    entities: List<EntityEntity>,
    onPick: (EntityEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val candidates = remember(entities, sourceKey, query) {
        val clean = query.trim()
        entities.filter { it.entityKey != sourceKey && (clean.isEmpty() || it.name.contains(clean, ignoreCase = true)) }
            .sortedWith(
                compareByDescending<EntityEntity> {
                    // same category first
                    it.category.equals(entities.firstOrNull { e -> e.entityKey == sourceKey }?.category, true)
                }.thenBy { it.name.lowercase() },
            )
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(StashRadius.sheet),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StashSpacing.xl),
            ) {
                Text(
                    text = "Merge \"$sourceName\"",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Pick the entity that should remain. All saves will move to it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(StashSpacing.md))
                StashTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Filter entities",
                    label = "Search",
                )
                Spacer(Modifier.height(StashSpacing.sm))
                if (candidates.isEmpty()) {
                    Text(
                        text = "No other entities to merge with.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                    ) {
                        candidates.forEach { candidate ->
                            Surface(
                                onClick = { onPick(candidate) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(StashRadius.media),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = MaterialTheme.colorScheme.subtleBorder,
                            ) {
                                Row(
                                    modifier = Modifier.padding(StashSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    EntityCover(
                                        coverUrl = candidate.coverUrl.takeIf { it.isNotBlank() },
                                        category = candidate.category,
                                        modifier = Modifier.width(44.dp).height(58.dp),
                                        cornerRadius = 12,
                                    )
                                    Spacer(Modifier.width(StashSpacing.sm))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = candidate.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = listOf(candidate.category, candidate.year)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(StashSpacing.sm))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(StashRadius.pill),
                    ) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
