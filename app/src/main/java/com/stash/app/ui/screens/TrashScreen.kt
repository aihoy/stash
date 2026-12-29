package com.stash.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stash.app.ui.StashViewModel
import com.stash.app.ui.components.EmptyState
import com.stash.app.ui.components.ThumbnailImage
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.cardBorder
import com.stash.app.ui.theme.subtleBorder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TrashScreen(
    viewModel: StashViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val trashed by viewModel.trashedSaves.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    var pendingDeleteAll by remember { mutableStateOf(false) }
    val dateFormat = remember { SimpleDateFormat("MMM d, yyyy", Locale.US) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StashSpacing.md, vertical = StashSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onBack,
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = MaterialTheme.colorScheme.cardBorder,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.width(StashSpacing.md))
            Text(
                text = "Trash",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (trashed.isNotEmpty()) {
                Surface(
                    onClick = { pendingDeleteAll = true },
                    shape = RoundedCornerShape(StashRadius.pill),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                    contentColor = MaterialTheme.colorScheme.error,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteForever,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = "Delete all",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        if (trashed.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Delete,
                title = "Trash is empty",
                body = "Deleted saves stay here until they are restored or automatically removed.",
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(
                    start = StashSpacing.lg,
                    end = StashSpacing.lg,
                    top = StashSpacing.sm,
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(StashSpacing.sm),
            ) {
                items(trashed, key = { it.id }) { save ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(StashRadius.card),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = MaterialTheme.colorScheme.cardBorder,
                    ) {
                        Row(
                            modifier = Modifier.padding(StashSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ThumbnailImage(
                                path = save.thumbnailPath,
                                modifier = Modifier
                                    .width(58.dp)
                                    .height(78.dp)
                                    .clip(RoundedCornerShape(StashRadius.small)),
                            )
                            Spacer(Modifier.width(StashSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = save.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "Deleted ${dateFormat.format(Date(save.trashedAt))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs)) {
                                    Surface(
                                        onClick = { viewModel.restoreTrashedSaves(listOf(save.id)) },
                                        shape = RoundedCornerShape(StashRadius.pill),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                        contentColor = MaterialTheme.colorScheme.primary,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Restore,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = "Restore",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = { pendingDelete = save.id },
                                        shape = RoundedCornerShape(StashRadius.pill),
                                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                                        contentColor = MaterialTheme.colorScheme.error,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteForever,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = "Delete forever",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StashSpacing.lg, vertical = StashSpacing.sm),
            shape = RoundedCornerShape(StashRadius.card),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Column(modifier = Modifier.padding(StashSpacing.md)) {
                Text(
                    text = "Permanently delete after",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                ) {
                    listOf("7 days" to 7, "30 days" to 30, "90 days" to 90, "Never" to 0).forEach { (label, days) ->
                        val selected = preferences.trashRetentionDays == days
                        Surface(
                            onClick = { viewModel.setTrashRetentionDays(days) },
                            shape = RoundedCornerShape(StashRadius.pill),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            border = if (selected) null else MaterialTheme.colorScheme.subtleBorder,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (pendingDeleteAll) {
        val count = trashed.size
        AlertDialog(
            onDismissRequest = { pendingDeleteAll = false },
            shape = RoundedCornerShape(StashRadius.sheet),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = if (count == 1) "Delete this save forever?" else "Delete all $count saves forever?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Text(
                    text = if (count == 1) {
                        "This permanently removes the save, its images and its downloaded videos. It cannot be undone."
                    } else {
                        "This permanently removes all $count saves in Trash, their images and their downloaded videos. It cannot be undone."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteAll = false
                        val ids = trashed.map { it.id }
                        if (ids.isNotEmpty()) {
                            viewModel.deleteTrashedSavesForever(ids)
                        }
                    },
                    shape = RoundedCornerShape(StashRadius.pill),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(
                        text = if (count == 1) "Delete forever" else "Delete all",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteAll = false },
                    shape = RoundedCornerShape(StashRadius.pill),
                ) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    val deleteId = pendingDelete
    if (deleteId != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            shape = RoundedCornerShape(StashRadius.sheet),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "Delete forever?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Text(
                    text = "This permanently removes the save, its images and its downloaded videos. It cannot be undone.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        viewModel.deleteTrashedSavesForever(listOf(deleteId))
                    },
                    shape = RoundedCornerShape(StashRadius.pill),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Delete forever", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    shape = RoundedCornerShape(StashRadius.pill),
                ) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }
}
