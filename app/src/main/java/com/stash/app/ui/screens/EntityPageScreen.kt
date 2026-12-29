package com.stash.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stash.app.data.db.EntityEntity
import com.stash.app.data.db.EntityStatus
import com.stash.app.data.db.SaveEntity
import com.stash.app.data.db.foundEntityNames
import com.stash.app.data.db.EntityKeys
import com.stash.app.data.entities.EntityCandidates
import com.stash.app.data.entities.providerAttribution
import com.stash.app.data.entities.providerLabel
import com.stash.app.ui.components.EntityCover
import com.stash.app.ui.components.SaveCard
import com.stash.app.ui.components.categoryIcon
import com.stash.app.ui.components.openExternalUrl

@Composable
fun EntityPageScreen(
    entityKey: String,
    saves: List<SaveEntity>,
    entities: List<EntityEntity>,
    onBack: () -> Unit,
    onOpenSave: (SaveEntity) -> Unit,
    onPickCandidate: (String, String) -> Unit,
    onRetry: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entity = entities.firstOrNull { it.entityKey == entityKey }
    val relatedSaves = saves.filter { save ->
        save.foundEntityNames().any { EntityKeys.of(it) == entityKey }
    }
    val context = LocalContext.current
    val fallbackName = entityKey.split(' ').joinToString(" ") { word ->
        word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 36.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalItemSpacing = 16.dp,
    ) {
        item(span = StaggeredGridItemSpan.FullLine) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = onBack,
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }

        item(span = StaggeredGridItemSpan.FullLine) {
            if (entity == null) {
                Column {
                    Text(
                        text = fallbackName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "No official info yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                EntityHeader(
                    entity = entity,
                    onPickCandidate = onPickCandidate,
                    onRetry = onRetry,
                    onOpenLink = { url -> openExternalUrl(context, url) },
                )
            }
        }

        if (relatedSaves.isNotEmpty()) {
            item(span = StaggeredGridItemSpan.FullLine) {
                Text(
                    text = "MY SAVES",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.4.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            items(relatedSaves, key = { it.id }) { save ->
                SaveCard(
                    save = save,
                    onClick = { onOpenSave(save) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun EntityHeader(
    entity: EntityEntity,
    onPickCandidate: (String, String) -> Unit,
    onRetry: (String) -> Unit,
    onOpenLink: (String) -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.Top) {
            EntityCover(
                coverUrl = entity.coverUrl.takeIf { entity.status == EntityStatus.RESOLVED },
                category = entity.category,
                modifier = Modifier
                    .width(116.dp)
                    .height(160.dp),
                cornerRadius = 22,
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entity.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = categoryIcon(entity.category),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = entity.category.ifBlank { "Other" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val sourceLabel = providerLabel(entity.provider)
                if (entity.provider.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = sourceLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        when (entity.status) {
            EntityStatus.RESOLVED -> ResolvedInfo(entity, onOpenLink)
            EntityStatus.PICK -> CandidatePicker(entity, onPickCandidate, onRetry)
            EntityStatus.FAILED -> StatusWithRetry(
                message = entity.statusMessage.ifBlank { "Couldn't load official info." },
                entityKey = entity.entityKey,
                onRetry = onRetry,
            )
            EntityStatus.NEEDS_KEY -> StatusWithRetry(
                message = entity.statusMessage.ifBlank {
                    "Add your ${providerLabel(entity.provider)} API key in Settings."
                },
                entityKey = entity.entityKey,
                onRetry = onRetry,
            )
            EntityStatus.NOT_FOUND -> Column {
                if (entity.synopsis.isNotBlank()) {
                    Text(
                        text = entity.synopsis,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                }
                StatusWithRetry(
                    message = "No official match found for \"${entity.rawName}\".",
                    entityKey = entity.entityKey,
                    onRetry = onRetry,
                )
            }
            EntityStatus.PENDING -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Looking up official info…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> Column {
                if (entity.synopsis.isNotBlank()) {
                    Text(
                        text = entity.synopsis,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Text(
                    text = "No official source for this kind of content.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val isProduct = entity.category.equals("Product", ignoreCase = true)
        val canBrowse = isProduct ||
            (entity.link.isBlank() && entity.status != EntityStatus.PENDING)
        if (canBrowse) {
            if (entity.link.isNotBlank() || entity.status == EntityStatus.RESOLVED) {
                Spacer(Modifier.height(10.dp))
            } else {
                Spacer(Modifier.height(16.dp))
            }
            BrowserSearchButton(
                entity = entity,
                primary = entity.link.isBlank() && entity.status != EntityStatus.RESOLVED,
                onOpenLink = onOpenLink,
            )
        }
    }
}

private fun browserSearchUrl(entity: EntityEntity): String {
    val name = entity.name.trim().ifBlank { entity.rawName.trim() }
    val query = if (entity.category.equals("Product", ignoreCase = true)) "$name buy" else name
    return "https://www.google.com/search?q=" + Uri.encode(query)
}

@Composable
private fun BrowserSearchButton(
    entity: EntityEntity,
    primary: Boolean,
    onOpenLink: (String) -> Unit,
) {
    val label = if (entity.category.equals("Product", ignoreCase = true)) "Shop in browser" else "Search in browser"
    val onClick = { onOpenLink(browserSearchUrl(entity)) }
    val content: @Composable () -> Unit = {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
    val padding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
    val shape = RoundedCornerShape(50)
    if (primary) {
        Button(onClick = onClick, shape = shape, contentPadding = padding) { content() }
    } else {
        OutlinedButton(onClick = onClick, shape = shape, contentPadding = padding) { content() }
    }
}

private fun linkButtonLabel(link: String): String {
    val host = Uri.parse(link).host?.lowercase().orEmpty()
    return when {
        host == "github.com" || host.endsWith(".github.com") -> "Open GitHub"
        host.contains("galaxystore") || host == "play.google.com" || host == "apps.apple.com" -> "Open store page"
        else -> "Open website"
    }
}

@Composable
private fun ResolvedInfo(entity: EntityEntity, onOpenLink: (String) -> Unit) {
    val facts = listOfNotNull(
        entity.year.takeIf { it.isNotBlank() }?.let { "Year $it" },
        entity.score.takeIf { it.isNotBlank() }?.let { "Score $it" },
    )
    if (facts.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            facts.forEach { fact ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Text(
                        text = fact,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
    val genres = entity.genres.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    if (genres.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            genres.forEach { genre ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = genre,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
    if (entity.synopsis.isNotBlank()) {
        Spacer(Modifier.height(16.dp))
        Text(
            text = "ABOUT",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.4.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = entity.synopsis,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(18.dp))
    if (entity.link.isNotBlank()) {
        Button(
            onClick = { onOpenLink(entity.link) },
            shape = RoundedCornerShape(50),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Text(
                text = if (entity.provider == "official") linkButtonLabel(entity.link) else "Open link",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        }
    }
    providerAttribution(entity.provider)?.let { (label, url) ->
        Spacer(Modifier.height(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { onOpenLink(url) },
        )
    }
}

@Composable
private fun CandidatePicker(
    entity: EntityEntity,
    onPickCandidate: (String, String) -> Unit,
    onRetry: (String) -> Unit,
) {
    val candidates = EntityCandidates.fromJson(entity.candidatesJson)
    if (candidates.isEmpty()) {
        StatusWithRetry(
            message = "No clear match. Try again in a moment.",
            entityKey = entity.entityKey,
            onRetry = onRetry,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (entity.synopsis.isNotBlank()) {
            Text(
                text = entity.synopsis,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
        }
        Text(
            text = "Which one is this?",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        candidates.forEach { candidate ->
            Surface(
                onClick = { onPickCandidate(entity.entityKey, candidate.id) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EntityCover(
                        coverUrl = candidate.coverUrl,
                        category = entity.category,
                        modifier = Modifier
                            .width(48.dp)
                            .height(64.dp),
                        cornerRadius = 12,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = candidate.name,
                            style = MaterialTheme.typography.titleSmall,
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
    }
}

@Composable
private fun StatusWithRetry(
    message: String,
    entityKey: String,
    onRetry: (String) -> Unit,
) {
    Column {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Surface(
            onClick = { onRetry(entityKey) },
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Text(
                text = "Try again",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
    }
}
