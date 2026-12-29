package com.stash.app.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stash.app.data.db.CollectionEntity
import com.stash.app.data.db.SaveEntity
import com.stash.app.data.settings.AppPreferencesState
import com.stash.app.data.settings.HomeLayoutOption
import com.stash.app.data.settings.HomeSortOption
import com.stash.app.ui.components.EmptyState
import com.stash.app.ui.components.PillSegmentedControl
import com.stash.app.ui.components.SaveCard
import com.stash.app.ui.components.SaveListCard
import com.stash.app.ui.components.SourceIcon
import com.stash.app.ui.model.LibraryCollection
import com.stash.app.ui.theme.StashMotion
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.cardBorder
import com.stash.app.ui.theme.subtleBorder

enum class HomeTab(val label: String) {
    Saves("Saves"),
    Library("Library"),
}

@Composable
fun HomeScreen(
    saves: List<SaveEntity>,
    collections: List<CollectionEntity>,
    library: List<LibraryCollection>,
    preferences: AppPreferencesState,
    onLayoutChange: (HomeLayoutOption) -> Unit,
    onSortChange: (HomeSortOption) -> Unit,
    onOpenCollection: (String) -> Unit,
    onOpenSave: (SaveEntity) -> Unit,
    onCreateCollection: (String, Uri?) -> Unit,
    onRenameCollection: (String, String) -> Unit,
    onSetCollectionCover: (String, Uri) -> Unit,
    onRemoveCollectionCover: (String) -> Unit,
    onSetCollectionPinned: (String, Boolean) -> Unit,
    onSetCollectionFavourite: (String, Boolean) -> Unit,
    onDeleteCollection: (String) -> Unit,
    onMoveSaves: (List<String>, String?) -> Unit,
    onDeleteSaves: (List<String>) -> Unit,
    onUpdateSave: (String, String, String, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.Saves) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeSource by rememberSaveable { mutableStateOf<String?>(null) }
    var typeFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var favouritesOnly by rememberSaveable { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(false) }
    var scrollTopTick by remember { mutableIntStateOf(0) }
    val layout = preferences.homeLayout
    val sort = preferences.homeSort

    val hasAnySaves = saves.isNotEmpty()
    val presentSources = remember(saves) {
        val present = saves.map { it.source.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val standards = STANDARD_SOURCES.filter { it in present }
        val extras = present.filter { it !in STANDARD_SOURCES }.sorted()
        standards + extras
    }
    val presentTypes = remember(saves) {
        saves.mapNotNull { it.type.trim().takeIf(String::isNotBlank) }
            .distinct()
            .sortedBy { it.lowercase() }
    }
    val selectedSource = activeSource?.takeIf { source ->
        presentSources.any { it.equals(source, ignoreCase = true) }
    }
    val selectedType = typeFilter?.takeIf { type ->
        presentTypes.any { it.equals(type, ignoreCase = true) }
    }
    val filteredSaves = remember(saves, searchQuery, selectedSource, selectedType, favouritesOnly, sort) {
        val base = saves.filter { save ->
            (selectedSource == null || save.source.equals(selectedSource, ignoreCase = true)) &&
                (selectedType == null || save.type.equals(selectedType, ignoreCase = true)) &&
                (!favouritesOnly || save.favourite) &&
                matchesSearch(save, searchQuery)
        }
        val comparator = when (sort) {
            HomeSortOption.Newest -> compareByDescending<SaveEntity> { it.createdAt }
            HomeSortOption.Oldest -> compareBy { it.createdAt }
            HomeSortOption.Title -> compareBy<SaveEntity> { it.title.lowercase() }.thenByDescending { it.createdAt }
            HomeSortOption.Source -> compareBy<SaveEntity> { it.source.lowercase() }.thenByDescending { it.createdAt }
            HomeSortOption.Type -> compareBy<SaveEntity> { it.type.ifBlank { "~" }.lowercase() }.thenByDescending { it.createdAt }
            HomeSortOption.Entity -> compareBy<SaveEntity> { it.entityName.ifBlank { "~" }.lowercase() }.thenByDescending { it.createdAt }
        }
        base.sortedWith(comparator)
    }
    val validSelected = selectedIds.intersect(filteredSaves.map { it.id }.toSet())
    val hasSelection = tab == HomeTab.Saves && validSelected.isNotEmpty()
    val hasActiveFilters = selectedSource != null || selectedType != null || favouritesOnly || sort != HomeSortOption.Newest

    BackHandler(enabled = hasSelection) { selectedIds = emptySet() }

    if (showControls) {
        HomeControlsSheet(
            sort = sort,
            typeFilter = selectedType,
            types = presentTypes,
            layout = layout,
            favouritesOnly = favouritesOnly,
            onSortChange = onSortChange,
            onTypeChange = { typeFilter = it },
            onLayoutChange = onLayoutChange,
            onFavouritesOnlyChange = { favouritesOnly = it },
            onClearAll = {
                activeSource = null
                typeFilter = null
                favouritesOnly = false
                onSortChange(HomeSortOption.Newest)
            },
            onDismiss = { showControls = false },
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = StashSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (hasSelection) {
                SelectionHeader(
                    count = validSelected.size,
                    allSelected = filteredSaves.isNotEmpty() && validSelected.size >= filteredSaves.size,
                    onSelectAll = { selectedIds = filteredSaves.map { it.id }.toSet() },
                    onClear = { selectedIds = emptySet() },
                )
            } else {
                PillSegmentedControl(
                    options = HomeTab.entries,
                    selected = tab,
                    label = { it.label },
                    onSelect = { newTab ->
                        if (newTab == tab) {
                            scrollTopTick++
                        } else {
                            selectedIds = emptySet()
                            tab = newTab
                        }
                    },
                )
            }
            if (tab == HomeTab.Saves && !hasSelection) {
                HomeFiltersRow(
                    sources = presentSources,
                    selected = selectedSource,
                    favouritesOnly = favouritesOnly,
                    onSelect = { activeSource = it },
                    onFavouritesOnlyChange = { favouritesOnly = it },
                    onOpenControls = { showControls = true },
                )
                if (hasActiveFilters) {
                    ActiveFiltersRow(
                        selectedSource = selectedSource,
                        selectedType = selectedType,
                        favouritesOnly = favouritesOnly,
                        sort = sort,
                        onClearSource = { activeSource = null },
                        onClearType = { typeFilter = null },
                        onClearFavourites = { favouritesOnly = false },
                        onClearSort = { onSortChange(HomeSortOption.Newest) },
                        onClearAll = {
                            activeSource = null
                            typeFilter = null
                            favouritesOnly = false
                            onSortChange(HomeSortOption.Newest)
                        },
                    )
                }
            }
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    fadeIn(tween(StashMotion.STANDARD, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(StashMotion.FAST, easing = FastOutSlowInEasing))
                },
                label = "homeTabContent",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { current ->
                when (current) {
                    HomeTab.Saves -> SavesTab(
                        saves = filteredSaves,
                        hasAnySaves = hasAnySaves,
                        hasActiveFilters = hasActiveFilters,
                        collections = collections,
                        layout = layout,
                        scrollToTopTick = scrollTopTick,
                        selectedIds = validSelected,
                        onSelectionChange = { selectedIds = it },
                        onOpenSave = onOpenSave,
                        onMoveSaves = { ids, target ->
                            selectedIds = emptySet()
                            onMoveSaves(ids, target)
                        },
                        onDeleteSaves = { ids ->
                            selectedIds = emptySet()
                            onDeleteSaves(ids)
                        },
                        onUpdateSave = { id, title, note, collectionId ->
                            selectedIds = emptySet()
                            onUpdateSave(id, title, note, collectionId)
                        },
                    )
                    HomeTab.Library -> LibraryTab(
                        library = library,
                        scrollToTopTick = scrollTopTick,
                        onOpenCollection = onOpenCollection,
                        onCreateCollection = onCreateCollection,
                        onRenameCollection = onRenameCollection,
                        onSetCollectionCover = onSetCollectionCover,
                        onRemoveCollectionCover = onRemoveCollectionCover,
                        onSetCollectionPinned = onSetCollectionPinned,
                        onSetCollectionFavourite = onSetCollectionFavourite,
                        onDeleteCollection = onDeleteCollection,
                    )
                }
            }
        }

        if (tab == HomeTab.Saves && !hasSelection) {
            HomeSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = StashSpacing.lg, end = StashSpacing.lg, bottom = 96.dp),
            )
        }
    }
}

private fun matchesSearch(save: SaveEntity, rawQuery: String): Boolean {
    val query = rawQuery.trim()
    if (query.isEmpty()) return true
    return save.title.contains(query, ignoreCase = true) ||
        save.originalTitle.contains(query, ignoreCase = true) ||
        save.contentText.contains(query, ignoreCase = true) ||
        save.description.contains(query, ignoreCase = true) ||
        save.tags.contains(query, ignoreCase = true) ||
        save.note.contains(query, ignoreCase = true) ||
        save.entityName.contains(query, ignoreCase = true) ||
        save.entities.contains(query, ignoreCase = true)
}

@Composable
private fun HomeFiltersRow(
    sources: List<String>,
    selected: String?,
    favouritesOnly: Boolean,
    onSelect: (String?) -> Unit,
    onFavouritesOnlyChange: (Boolean) -> Unit,
    onOpenControls: () -> Unit,
) {
    if (sources.isEmpty()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = StashSpacing.lg, vertical = StashSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HomeFilterChip(
            label = "All",
            selected = selected == null && !favouritesOnly,
            onClick = {
                onSelect(null)
                onFavouritesOnlyChange(false)
            },
        )
        HomeFilterChip(
            label = "Favourites",
            selected = favouritesOnly,
            icon = Icons.Rounded.Star,
            onClick = { onFavouritesOnlyChange(!favouritesOnly) },
        )
        sources.forEach { source ->
            val isSelected = selected != null && selected.equals(source, ignoreCase = true)
            HomeFilterChip(
                label = sourceFilterLabel(source),
                selected = isSelected,
                source = source,
                onClick = { onSelect(if (isSelected) null else source) },
            )
        }
        HomeFilterChip(
            label = "Sort & view",
            selected = false,
            icon = Icons.Rounded.Tune,
            onClick = onOpenControls,
        )
    }
}

@Composable
private fun ActiveFiltersRow(
    selectedSource: String?,
    selectedType: String?,
    favouritesOnly: Boolean,
    sort: HomeSortOption,
    onClearSource: () -> Unit,
    onClearType: () -> Unit,
    onClearFavourites: () -> Unit,
    onClearSort: () -> Unit,
    onClearAll: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = StashSpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectedSource != null) {
            ActiveFilterPill("Source: ${sourceFilterLabel(selectedSource)}", onClearSource, source = selectedSource)
        }
        if (selectedType != null) {
            ActiveFilterPill("Type: $selectedType", onClearType)
        }
        if (favouritesOnly) {
            ActiveFilterPill("Favourites", onClearFavourites)
        }
        if (sort != HomeSortOption.Newest) {
            ActiveFilterPill("Sort: ${sort.label}", onClearSort)
        }
        Surface(
            onClick = onClearAll,
            shape = RoundedCornerShape(StashRadius.pill),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.primary,
            border = MaterialTheme.colorScheme.subtleBorder,
        ) {
            Text(
                text = "Clear all",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun ActiveFilterPill(
    label: String,
    onRemove: () -> Unit,
    source: String? = null,
) {
    Surface(
        onClick = onRemove,
        shape = RoundedCornerShape(StashRadius.pill),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = MaterialTheme.colorScheme.subtleBorder,
    ) {
        Row(
            modifier = Modifier.padding(start = 11.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (source != null) {
                SourceIcon(
                    source = source,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove filter",
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val STANDARD_SOURCES = listOf("instagram", "youtube", "tiktok", "web", "image", "text")

private fun sourceFilterLabel(source: String): String = when (source.lowercase()) {
    "instagram" -> "Instagram"
    "youtube" -> "YouTube"
    "tiktok" -> "TikTok"
    "web" -> "Web"
    "image" -> "Photos"
    "text" -> "Notes"
    "note" -> "Notes"
    else -> source.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
}

@Composable
private fun HomeFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    source: String? = null,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = StashMotion.standardSpec(),
        label = "filterChipContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = StashMotion.standardSpec(),
        label = "filterChipContent",
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(StashRadius.pill),
        color = containerColor,
        contentColor = contentColor,
        border = if (selected) null else MaterialTheme.colorScheme.subtleBorder,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (source != null) {
                SourceIcon(
                    source = source,
                    modifier = Modifier.size(15.dp),
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun HomeSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(StashRadius.pill),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = MaterialTheme.colorScheme.cardBorder,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 18.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 15.dp),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search titles, captions, tags, notes…",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                ClearSearchButton(
                    visible = query.isNotEmpty(),
                    onClick = { onQueryChange("") },
                )
            }
        }
    }
}

@Composable
private fun ClearSearchButton(visible: Boolean, onClick: () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(StashMotion.fastSpec()) + scaleIn(StashMotion.fastSpec(), initialScale = 0.8f),
        exit = fadeOut(StashMotion.fastSpec()) + scaleOut(StashMotion.fastSpec(), targetScale = 0.8f),
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier.size(32.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear search",
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
private fun SelectionHeader(
    count: Int,
    allSelected: Boolean,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = StashSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = onClear,
            modifier = Modifier.size(44.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear selection",
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = "$count selected",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (!allSelected) {
            Surface(
                onClick = onSelectAll,
                shape = RoundedCornerShape(StashRadius.pill),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.primary,
                border = MaterialTheme.colorScheme.subtleBorder,
            ) {
                Text(
                    text = "Select all",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun SavesTab(
    saves: List<SaveEntity>,
    hasAnySaves: Boolean,
    hasActiveFilters: Boolean,
    collections: List<CollectionEntity>,
    layout: HomeLayoutOption,
    scrollToTopTick: Int,
    selectedIds: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    onOpenSave: (SaveEntity) -> Unit,
    onMoveSaves: (List<String>, String?) -> Unit,
    onDeleteSaves: (List<String>) -> Unit,
    onUpdateSave: (String, String, String, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    var showMoveSheet by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var editingSaveId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectionAnchor by remember { mutableStateOf<String?>(null) }
    val gridState = rememberLazyStaggeredGridState()
    val listState = rememberLazyListState()
    val hasSelection = selectedIds.isNotEmpty()
    val selectedSaves = saves.filter { it.id in selectedIds }

    LaunchedEffect(scrollToTopTick, layout) {
        if (scrollToTopTick > 0) {
            if (layout == HomeLayoutOption.List) {
                if (listState.firstVisibleItemIndex > 0) listState.animateScrollToItem(0)
            } else {
                if (gridState.firstVisibleItemIndex > 0) gridState.animateScrollToItem(0)
            }
        }
    }
    LaunchedEffect(hasSelection) {
        if (!hasSelection) selectionAnchor = null
    }

    val toggleSelection: (SaveEntity) -> Unit = { save ->
        val isSelected = save.id in selectedIds
        onSelectionChange(if (isSelected) selectedIds - save.id else selectedIds + save.id)
    }
    val handleLongPress: (SaveEntity) -> Unit = { save ->
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val anchor = selectionAnchor
        if (hasSelection && anchor != null && anchor != save.id) {
            val anchorIndex = saves.indexOfFirst { it.id == anchor }
            val targetIndex = saves.indexOfFirst { it.id == save.id }
            if (anchorIndex >= 0 && targetIndex >= 0) {
                val range = if (anchorIndex <= targetIndex) {
                    saves.subList(anchorIndex, targetIndex + 1).map { it.id }
                } else {
                    saves.subList(targetIndex, anchorIndex + 1).map { it.id }
                }
                onSelectionChange(selectedIds + range)
            } else {
                onSelectionChange(selectedIds + save.id)
            }
        } else {
            selectionAnchor = save.id
            onSelectionChange(selectedIds + save.id)
        }
    }

    if (saves.isEmpty()) {
        if (hasAnySaves) {
            EmptyState(
                icon = Icons.Rounded.Search,
                title = "No saves found",
                body = "Try a different search or clear the filters.",
                modifier = modifier,
            )
        } else {
            EmptyState(
                icon = Icons.Rounded.BookmarkBorder,
                title = "Nothing saved yet",
                body = "Share a link or image to Stash and it will show up here.",
                modifier = modifier,
            )
        }
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (layout) {
            HomeLayoutOption.Grid2, HomeLayoutOption.Grid3 -> {
                val columns = if (layout == HomeLayoutOption.Grid3) 3 else 2
                val gap = if (layout == HomeLayoutOption.Grid3) StashSpacing.sm else StashSpacing.md
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = if (layout == HomeLayoutOption.Grid3) StashSpacing.md else StashSpacing.lg,
                        end = if (layout == HomeLayoutOption.Grid3) StashSpacing.md else StashSpacing.lg,
                        top = StashSpacing.lg,
                        bottom = if (hasSelection) 184.dp else 196.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalItemSpacing = if (layout == HomeLayoutOption.Grid3) StashSpacing.md else StashSpacing.lg,
                ) {
                    items(saves, key = { it.id }) { save ->
                        val isSelected = save.id in selectedIds
                        SaveCard(
                            save = save,
                            selected = isSelected,
                            selectionMode = hasSelection,
                            compact = layout == HomeLayoutOption.Grid3,
                            onClick = {
                                if (hasSelection) toggleSelection(save) else onOpenSave(save)
                            },
                            onLongClick = { handleLongPress(save) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
            HomeLayoutOption.List -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = StashSpacing.lg,
                        end = StashSpacing.lg,
                        top = StashSpacing.md,
                        bottom = if (hasSelection) 184.dp else 196.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(StashSpacing.sm),
                ) {
                    items(saves, key = { it.id }) { save ->
                        val isSelected = save.id in selectedIds
                        SaveListCard(
                            save = save,
                            selected = isSelected,
                            selectionMode = hasSelection,
                            onClick = {
                                if (hasSelection) toggleSelection(save) else onOpenSave(save)
                            },
                            onLongClick = { handleLongPress(save) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }

        if (hasSelection) {
            SelectionActionBar(
                singleSelected = selectedSaves.size == 1,
                onEdit = { editingSaveId = selectedSaves.firstOrNull()?.id },
                onMove = { showMoveSheet = true },
                onDelete = { showDeleteDialog = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 96.dp),
            )
        }
    }

    if (showMoveSheet) {
        MoveSavesSheet(
            count = selectedIds.size,
            collections = collections,
            currentCollectionId = null,
            onDismiss = { showMoveSheet = false },
            onMove = { target ->
                val ids = selectedIds.toList()
                showMoveSheet = false
                if (ids.isNotEmpty()) onMoveSaves(ids, target)
            },
        )
    }

    if (showDeleteDialog) {
        DeleteSavesDialog(
            count = selectedIds.size,
            onDismiss = { showDeleteDialog = false },
            onConfirm = {
                val ids = selectedIds.toList()
                showDeleteDialog = false
                if (ids.isNotEmpty()) onDeleteSaves(ids)
            },
        )
    }

    val editingSave = saves.firstOrNull { it.id == editingSaveId }
    if (editingSave != null) {
        EditSaveDialog(
            save = editingSave,
            collections = collections,
            onDismiss = { editingSaveId = null },
            onSave = { title, note, collectionId ->
                editingSaveId = null
                onUpdateSave(editingSave.id, title, note, collectionId)
            },
        )
    }
}

@Composable
private fun SelectionActionBar(
    singleSelected: Boolean,
    onEdit: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(StashRadius.pill),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = MaterialTheme.colorScheme.cardBorder,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(StashSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (singleSelected) {
                ActionPillButton(
                    label = "Edit",
                    icon = Icons.Rounded.Edit,
                    container = MaterialTheme.colorScheme.surfaceContainer,
                    content = MaterialTheme.colorScheme.onSurface,
                    onClick = onEdit,
                )
            }
            Button(
                onClick = onMove,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.DriveFileMove,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Move",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Surface(
                onClick = onDelete,
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.18f),
                contentColor = MaterialTheme.colorScheme.error,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Delete",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionPillButton(
    label: String,
    icon: ImageVector,
    container: Color,
    content: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = container,
        contentColor = content,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
