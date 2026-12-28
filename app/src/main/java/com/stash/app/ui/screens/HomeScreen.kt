package com.stash.app.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stash.app.data.db.CollectionEntity
import com.stash.app.data.db.SaveEntity
import com.stash.app.ui.components.EmptyState
import com.stash.app.ui.components.PillSegmentedControl
import com.stash.app.ui.components.SaveCard
import com.stash.app.ui.model.LibraryCollection

enum class HomeTab(val label: String) {
    Saves("Saves"),
    Library("Library"),
}

@Composable
fun HomeScreen(
    saves: List<SaveEntity>,
    collections: List<CollectionEntity>,
    library: List<LibraryCollection>,
    onOpenCollection: (String) -> Unit,
    onOpenSave: (SaveEntity) -> Unit,
    onCreateCollection: (String, Uri?) -> Unit,
    onRenameCollection: (String, String) -> Unit,
    onSetCollectionCover: (String, Uri) -> Unit,
    onRemoveCollectionCover: (String) -> Unit,
    onSetCollectionPinned: (String, Boolean) -> Unit,
    onDeleteCollection: (String) -> Unit,
    onMoveSaves: (List<String>, String?) -> Unit,
    onDeleteSaves: (List<String>) -> Unit,
    onUpdateSave: (String, String, String, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.Saves) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    val validSelected = selectedIds.intersect(saves.map { it.id }.toSet())
    val hasSelection = tab == HomeTab.Saves && validSelected.isNotEmpty()

    BackHandler(enabled = hasSelection) { selectedIds = emptySet() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (hasSelection) {
            SelectionHeader(
                count = validSelected.size,
                onClear = { selectedIds = emptySet() },
            )
        } else {
            PillSegmentedControl(
                options = HomeTab.entries,
                selected = tab,
                label = { it.label },
                onSelect = { newTab ->
                    selectedIds = emptySet()
                    tab = newTab
                },
            )
        }
        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
            label = "homeTabContent",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { current ->
            when (current) {
                HomeTab.Saves -> SavesTab(
                    saves = saves,
                    collections = collections,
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
                    onOpenCollection = onOpenCollection,
                    onCreateCollection = onCreateCollection,
                    onRenameCollection = onRenameCollection,
                    onSetCollectionCover = onSetCollectionCover,
                    onRemoveCollectionCover = onRemoveCollectionCover,
                    onSetCollectionPinned = onSetCollectionPinned,
                    onDeleteCollection = onDeleteCollection,
                )
            }
        }
    }
}

@Composable
private fun SelectionHeader(
    count: Int,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = onClear,
            modifier = Modifier.size(44.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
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
        )
    }
}

@Composable
private fun SavesTab(
    saves: List<SaveEntity>,
    collections: List<CollectionEntity>,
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
    val hasSelection = selectedIds.isNotEmpty()
    val selectedSaves = saves.filter { it.id in selectedIds }

    if (saves.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.BookmarkBorder,
            title = "Nothing saved yet",
            body = "Share a link or image to Stash and it will show up here.",
            modifier = modifier,
        )
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 18.dp,
                bottom = if (hasSelection) 178.dp else 118.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalItemSpacing = 16.dp,
        ) {
            items(saves, key = { it.id }) { save ->
                val isSelected = save.id in selectedIds
                SaveCard(
                    save = save,
                    selected = isSelected,
                    selectionMode = hasSelection,
                    onClick = {
                        if (hasSelection) {
                            onSelectionChange(
                                if (isSelected) selectedIds - save.id else selectedIds + save.id,
                            )
                        } else {
                            onOpenSave(save)
                        }
                    },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSelectionChange(selectedIds + save.id)
                    },
                    modifier = Modifier.animateItem(),
                )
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
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        shadowElevation = 12.dp,
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
