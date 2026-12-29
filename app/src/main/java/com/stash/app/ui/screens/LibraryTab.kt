package com.stash.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stash.app.ui.components.EmptyState
import com.stash.app.ui.components.ThumbnailImage
import com.stash.app.ui.model.LibraryCollection
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.pressScale

private const val NEW_COVER_TARGET = "__new_collection__"

@Composable
fun LibraryTab(
    library: List<LibraryCollection>,
    scrollToTopTick: Int,
    onOpenCollection: (String) -> Unit,
    onCreateCollection: (String, Uri?) -> Unit,
    onRenameCollection: (String, String) -> Unit,
    onSetCollectionCover: (String, Uri) -> Unit,
    onRemoveCollectionCover: (String) -> Unit,
    onSetCollectionPinned: (String, Boolean) -> Unit,
    onSetCollectionFavourite: (String, Boolean) -> Unit,
    onDeleteCollection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuCollectionId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameCollectionId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteCollectionId by rememberSaveable { mutableStateOf<String?>(null) }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var newName by rememberSaveable { mutableStateOf("") }
    var newCoverUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var coverTarget by rememberSaveable { mutableStateOf<String?>(null) }
    val gridState = rememberLazyGridState()
    LaunchedEffect(scrollToTopTick) {
        if (scrollToTopTick > 0 && gridState.firstVisibleItemIndex > 0) {
            gridState.animateScrollToItem(0)
        }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val target = coverTarget
        coverTarget = null
        if (uri != null && target != null) {
            if (target == NEW_COVER_TARGET) {
                newCoverUri = uri
            } else {
                onSetCollectionCover(target, uri)
            }
        }
    }
    val pickCover: (String) -> Unit = { target ->
        coverTarget = target
        coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StashSpacing.lg, vertical = StashSpacing.sm),
        ) {
            Button(
                onClick = {
                    newName = ""
                    newCoverUri = null
                    showCreateDialog = true
                },
                shape = RoundedCornerShape(StashRadius.pill),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 11.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "New collection",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        if (library.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.FolderOpen,
                title = "No collections yet",
                body = "Tap New collection to create your first folder.",
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = gridState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(
                    start = StashSpacing.lg,
                    end = StashSpacing.lg,
                    top = StashSpacing.xs,
                    bottom = 120.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(StashSpacing.md),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                items(library, key = { it.id }) { item ->
                    FolderCard(
                        item = item,
                        onClick = { onOpenCollection(item.id) },
                        onLongClick = { menuCollectionId = item.id },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    val menuCollection = library.firstOrNull { it.id == menuCollectionId }
    if (menuCollection != null) {
        CollectionOptionsSheet(
            collection = menuCollection,
            onDismiss = { menuCollectionId = null },
            onRename = {
                menuCollectionId = null
                renameCollectionId = menuCollection.id
            },
            onChangeCover = {
                menuCollectionId = null
                pickCover(menuCollection.id)
            },
            onRemoveCover = {
                menuCollectionId = null
                onRemoveCollectionCover(menuCollection.id)
            },
            onTogglePin = {
                menuCollectionId = null
                onSetCollectionPinned(menuCollection.id, !menuCollection.pinned)
            },
            onToggleFavourite = {
                menuCollectionId = null
                onSetCollectionFavourite(menuCollection.id, !menuCollection.favourite)
            },
            onDelete = {
                menuCollectionId = null
                deleteCollectionId = menuCollection.id
            },
        )
    }

    val renameCollection = library.firstOrNull { it.id == renameCollectionId }
    if (renameCollection != null) {
        RenameCollectionDialog(
            initialName = renameCollection.name,
            onDismiss = { renameCollectionId = null },
            onRename = { name ->
                onRenameCollection(renameCollection.id, name)
                renameCollectionId = null
            },
        )
    }

    val deleteCollection = library.firstOrNull { it.id == deleteCollectionId }
    if (deleteCollection != null) {
        DeleteCollectionDialog(
            collection = deleteCollection,
            onDismiss = { deleteCollectionId = null },
            onConfirm = {
                onDeleteCollection(deleteCollection.id)
                deleteCollectionId = null
            },
        )
    }

    if (showCreateDialog) {
        NewCollectionDialog(
            name = newName,
            onNameChange = { newName = it },
            coverUri = newCoverUri,
            onPickCover = { pickCover(NEW_COVER_TARGET) },
            onRemoveCover = { newCoverUri = null },
            onDismiss = { showCreateDialog = false },
            onCreate = {
                onCreateCollection(newName, newCoverUri)
                showCreateDialog = false
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderCard(
    item: LibraryCollection,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource)
            .clip(RoundedCornerShape(StashRadius.card))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClickLabel = "Collection options",
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            ),
    ) {
        FolderArtwork(item = item)
        Spacer(Modifier.height(StashSpacing.sm))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (item.pinned) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = "Pinned",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp),
                )
            }
            if (item.favourite) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = "Favourite",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(4.dp))
        // The leading thin space keeps the digit from being the first glyph in the
        // text layout, which avoids a glyph-clipping glitch inside clipped layers.
        Text(
            text = "\u2009${item.saveCount} ${if (item.saveCount == 1) "save" else "saves"}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}

@Composable
private fun FolderArtwork(item: LibraryCollection) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(196.dp),
    ) {
        // Back of the folder.
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(top = 18.dp)
                .clip(RoundedCornerShape(StashRadius.card))
                .background(colors.surfaceContainer),
        )
        // Folder tab.
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp)
                .width(84.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 14.dp))
                .background(colors.surfaceContainer),
        )

        if (item.coverPath != null) {
            PeekImage(
                path = item.coverPath,
                iconSize = 30.dp,
                shape = RoundedCornerShape(StashRadius.media),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 58.dp)
                    .fillMaxWidth(0.88f)
                    .height(112.dp),
            )
        } else {
            val previews = item.previewPaths
            val sideShape = RoundedCornerShape(StashRadius.input)
            if (previews.size > 1) {
                PeekImage(
                    path = previews[1],
                    iconSize = 24.dp,
                    shape = sideShape,
                    rotation = -7f,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, bottom = 60.dp)
                        .width(86.dp)
                        .height(86.dp),
                )
            }
            if (previews.size > 2) {
                PeekImage(
                    path = previews[2],
                    iconSize = 24.dp,
                    shape = sideShape,
                    rotation = 7f,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 60.dp)
                        .width(86.dp)
                        .height(86.dp),
                )
            }
            if (previews.isNotEmpty()) {
                PeekImage(
                    path = previews[0],
                    iconSize = 30.dp,
                    shape = RoundedCornerShape(StashRadius.media),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 60.dp)
                        .width(118.dp)
                        .height(108.dp),
                )
            }
        }

        // Front pocket.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(88.dp)
                .clip(RoundedCornerShape(StashRadius.card))
                .background(
                    Brush.verticalGradient(
                        listOf(colors.surfaceContainerHigh, colors.surfaceContainer),
                    ),
                )
                .border(1.dp, colors.outline.copy(alpha = 0.35f), RoundedCornerShape(StashRadius.card)),
            contentAlignment = Alignment.Center,
        ) {
            if (item.coverPath == null && item.previewPaths.isEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

@Composable
private fun PeekImage(
    path: String?,
    iconSize: androidx.compose.ui.unit.Dp,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    rotation: Float = 0f,
) {
    val colors = MaterialTheme.colorScheme
    if (rotation != 0f) {
        Box(
            modifier = modifier
                .graphicsLayer { rotationZ = rotation }
                .clip(shape)
                .background(colors.surfaceContainerHigh)
                .border(1.dp, colors.outline.copy(alpha = 0.45f), shape),
        ) {
            ThumbnailImage(path = path, modifier = Modifier.fillMaxSize(), iconSize = iconSize)
        }
    } else {
        Box(
            modifier = modifier
                .clip(shape)
                .background(colors.surfaceContainerHigh)
                .border(1.dp, colors.outline.copy(alpha = 0.45f), shape),
        ) {
            ThumbnailImage(path = path, modifier = Modifier.fillMaxSize(), iconSize = iconSize)
        }
    }
}
