package com.stash.app.ui.screens

import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.stash.app.data.recipe.RecipeData
import com.stash.app.ui.StashViewModel
import com.stash.app.ui.components.EntityCover
import com.stash.app.ui.components.RecipeDetails
import com.stash.app.ui.components.SaveCard
import com.stash.app.ui.components.ThumbnailImage
import com.stash.app.ui.components.categoryIcon
import com.stash.app.ui.components.openExternalUrl
import com.stash.app.ui.theme.StashMotion
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.cardBorder
import com.stash.app.ui.theme.subtleBorder

@Composable
fun EntityPageScreen(
    entityKey: String,
    saves: List<SaveEntity>,
    entities: List<EntityEntity>,
    viewModel: StashViewModel,
    onBack: () -> Unit,
    onOpenSave: (SaveEntity) -> Unit,
    onPickCandidate: (String, String) -> Unit,
    onRetry: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entity = entities.firstOrNull { it.entityKey == entityKey }
    var showActions by remember(entityKey) { mutableStateOf(false) }
    var showChangeSearch by remember(entityKey) { mutableStateOf(false) }
    var showMerge by remember(entityKey) { mutableStateOf(false) }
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
        contentPadding = PaddingValues(
            start = StashSpacing.lg,
            end = StashSpacing.lg,
            top = StashSpacing.sm,
            bottom = 40.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(StashSpacing.md),
        verticalItemSpacing = StashSpacing.lg,
    ) {
        item(span = StaggeredGridItemSpan.FullLine) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                Spacer(Modifier.weight(1f))
                if (entity != null) {
                    Surface(
                        onClick = { showActions = true },
                        modifier = Modifier.size(44.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = MaterialTheme.colorScheme.cardBorder,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Entity actions",
                                modifier = Modifier.size(22.dp),
                            )
                        }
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
                    coverPath = relatedSaves.firstOrNull { !it.thumbnailPath.isNullOrBlank() }?.thumbnailPath,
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

    val current = entity
    if (current != null) {
        if (showActions) {
            EntityPageActionsDialog(
                entityName = current.name,
                onChangeMatch = {
                    showActions = false
                    showChangeSearch = true
                },
                onMerge = {
                    showActions = false
                    showMerge = true
                },
                onRemove = {
                    showActions = false
                    viewModel.removeEntityEverywhere(current.entityKey)
                    onBack()
                },
                onDismiss = { showActions = false },
            )
        }
        if (showChangeSearch) {
            EntitySearchDialog(
                title = "Change match",
                category = current.category,
                initialQuery = current.rawName.ifBlank { current.name },
                onSearch = { query, callback ->
                    viewModel.searchEntities(query, current.category, callback)
                },
                onPick = { candidate ->
                    showChangeSearch = false
                    viewModel.changeEntityEverywhere(current.entityKey, candidate, current.category) { ok ->
                        if (ok) onBack()
                    }
                },
                onDismiss = { showChangeSearch = false },
            )
        }
        if (showMerge) {
            MergeEntityDialog(
                sourceKey = current.entityKey,
                sourceName = current.name,
                entities = entities,
                onPick = { target ->
                    showMerge = false
                    viewModel.mergeEntities(current.entityKey, target.entityKey) { ok ->
                        if (ok) onBack()
                    }
                },
                onDismiss = { showMerge = false },
            )
        }
    }
}

@Composable
private fun EntityHeader(
    entity: EntityEntity,
    coverPath: String?,
    onPickCandidate: (String, String) -> Unit,
    onRetry: (String) -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val recipe = remember(entity.recipeJson) { RecipeData.fromJson(entity.recipeJson) }
    val recipeReady = recipe != null && recipe.hasDetails
    val category = if (recipeReady) "Recipe" else entity.category
    Column(modifier = Modifier.animateContentSize(animationSpec = StashMotion.standardSpec())) {
        Row(verticalAlignment = Alignment.Top) {
            if (recipeReady && !coverPath.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .width(118.dp)
                        .height(162.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    ThumbnailImage(
                        path = coverPath,
                        modifier = Modifier.fillMaxSize(),
                        iconSize = 34.dp,
                    )
                }
            } else {
                EntityCover(
                    coverUrl = entity.coverUrl.takeIf { entity.status == EntityStatus.RESOLVED },
                    category = category,
                    modifier = Modifier
                        .width(118.dp)
                        .height(162.dp),
                    cornerRadius = 20,
                )
            }
            Spacer(Modifier.width(StashSpacing.lg))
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
                        imageVector = categoryIcon(category),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = category.ifBlank { "Other" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (recipeReady && recipe != null) {
                    val meta = recipe.metaLine
                    if (meta.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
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
        }

        Spacer(Modifier.height(18.dp))

        if (recipeReady && recipe != null) {
            RecipeDetails(recipe = recipe)
        } else if (entity.category.equals("Recipe", ignoreCase = true)) {
            Column {
                if (entity.synopsis.isNotBlank()) {
                    Text(
                        text = entity.synopsis,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Text(
                    text = "Recipe details haven't been extracted yet. Reanalyze one of the saves to pull out the ingredients, steps, and nutrition.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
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
                        text = "Looking up official info.",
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
            val externalLinks = externalEntityLinks(entity)
            if (externalLinks.isNotEmpty()) {
                Spacer(Modifier.height(StashSpacing.xl))
                Text(
                    text = "FIND IT ON",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.6.sp,
                )
                Spacer(Modifier.height(StashSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                ) {
                    externalLinks.forEach { (label, url) ->
                        Surface(
                            onClick = { onOpenLink(url) },
                            shape = RoundedCornerShape(StashRadius.pill),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = MaterialTheme.colorScheme.subtleBorder,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun externalEntityLinks(entity: EntityEntity): List<Pair<String, String>> {
    val name = entity.name.trim().ifBlank { entity.rawName.trim() }
    if (name.isEmpty()) return emptyList()
    val encoded = Uri.encode(name)
    val links = mutableListOf<Pair<String, String>>()
    fun add(label: String, url: String) {
        if (url.isNotBlank() && links.none { it.first == label }) links += label to url
    }
    val category = entity.category.trim().lowercase()
    val link = entity.link.trim()
    when {
        category.contains("manga") || category.contains("manhwa") || category.contains("manhua") -> {
            add(
                "AniList",
                link.takeIf { it.contains("anilist.co", ignoreCase = true) }
                    ?: "https://anilist.co/search/manga?search=$encoded",
            )
            add("MyAnimeList", "https://myanimelist.net/search/all?q=$encoded")
            add("MangaDex", "https://mangadex.org/search?q=$encoded")
        }
        category.contains("anime") -> {
            add(
                "AniList",
                link.takeIf { it.contains("anilist.co", ignoreCase = true) }
                    ?: "https://anilist.co/search/anime?search=$encoded",
            )
            add("MyAnimeList", "https://myanimelist.net/search/all?q=$encoded")
        }
        category == "film" || category == "movie" || category == "series" || category == "tv series" -> {
            add(
                "TMDB",
                link.takeIf { it.contains("themoviedb.org", ignoreCase = true) }
                    ?: "https://www.themoviedb.org/search?query=$encoded",
            )
            add("IMDb", "https://www.imdb.com/find/?q=$encoded")
        }
        category == "game" || category == "games" -> {
            add(
                "RAWG",
                link.takeIf { it.contains("rawg.io", ignoreCase = true) }
                    ?: "https://rawg.io/search?query=$encoded",
            )
            add("Steam", "https://store.steampowered.com/search/?term=$encoded")
        }
        category == "software" || category == "coding" || category.contains("app") ||
            category.contains("software") || category.contains("developer") -> {
            add("Search GitHub", "https://github.com/search?q=$encoded&type=repositories")
        }
        category == "product" -> {
            add("Google Shopping", "https://www.google.com/search?q=$encoded&tbm=shop")
        }
    }
    return links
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
        Spacer(Modifier.height(StashSpacing.sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
        ) {
            genres.forEach { genre ->
                Surface(
                    shape = RoundedCornerShape(StashRadius.pill),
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
        Spacer(Modifier.height(StashSpacing.lg))
        Text(
            text = "ABOUT",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.6.sp,
        )
        Spacer(Modifier.height(StashSpacing.xs))
        Text(
            text = entity.synopsis,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(StashSpacing.lg))
    if (entity.link.isNotBlank()) {
        Button(
            onClick = { onOpenLink(entity.link) },
            shape = RoundedCornerShape(StashRadius.pill),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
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
                shape = RoundedCornerShape(StashRadius.card),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = MaterialTheme.colorScheme.cardBorder,
            ) {
                Row(
                    modifier = Modifier.padding(StashSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EntityCover(
                        coverUrl = candidate.coverUrl,
                        category = entity.category,
                        modifier = Modifier
                            .width(50.dp)
                            .height(68.dp),
                        cornerRadius = 14,
                    )
                    Spacer(Modifier.width(StashSpacing.sm))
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
            shape = RoundedCornerShape(StashRadius.pill),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = MaterialTheme.colorScheme.subtleBorder,
        ) {
            Text(
                text = "Try again",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}
