package com.stash.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stash.app.data.QueueItem
import com.stash.app.ui.StashViewModel
import com.stash.app.ui.components.EmptyState
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.cardBorder
import com.stash.app.ui.theme.subtleBorder

@Composable
fun QueueScreen(
    viewModel: StashViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot by viewModel.queue.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshQueue() }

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
                text = "Queue & jobs",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            val q = snapshot
            val hasWork = q != null && (q.totalPending > 0 || q.totalFailed > 0)
            if (hasWork) {
                Surface(
                    onClick = { viewModel.retryAllQueue() },
                    shape = RoundedCornerShape(StashRadius.pill),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = "Retry all",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp),
                    )
                }
            }
        }

        val data = snapshot
        if (data == null) {
            Text(
                text = "Checking queue…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(StashSpacing.xl),
            )
        } else {
            val sections = listOf(
                "Waiting to fetch" to data.contentPending,
                "Waiting for AI" to data.analysisPending,
                "Analysis failed" to data.analysisFailed,
                "Title fixes" to data.titlePending,
                "Entity lookups" to data.entityPending,
                "Thumbnails" to data.thumbnailPending,
                "Work identification" to data.identifyPending,
            ).filter { it.second.isNotEmpty() }

            if (sections.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.CloudQueue,
                    title = "All caught up",
                    body = "No pending jobs or failed tasks right now.",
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
                    sections.forEach { (title, items) ->
                        item(key = "header_$title") {
                            Text(
                                text = "$title · ${items.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                            )
                        }
                        items(items, key = { it.kind + "|" + it.id }) { item ->
                            QueueRow(item = item, onRetry = { viewModel.retryQueueItem(item) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueRow(item: QueueItem, onRetry: () -> Unit) {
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(StashSpacing.sm))
            Surface(
                onClick = onRetry,
                shape = RoundedCornerShape(StashRadius.pill),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.primary,
                border = MaterialTheme.colorScheme.subtleBorder,
            ) {
                Text(
                    text = "Retry",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}
