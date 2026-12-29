package com.stash.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Subject
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stash.app.R
import com.stash.app.data.share.ShareLinks
import com.stash.app.data.share.SharePayload
import com.stash.app.ui.ShareCollectionRow
import com.stash.app.ui.ShareEvent
import com.stash.app.ui.ShareViewModel
import com.stash.app.ui.components.StashImage
import com.stash.app.ui.components.ThumbnailImage
import com.stash.app.ui.components.sourceLabel
import com.stash.app.ui.theme.StashMotion
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.cardBorder
import com.stash.app.ui.theme.subtleBorder
import kotlinx.coroutines.delay

@Composable
fun ShareSheetScreen(
    payload: SharePayload,
    viewModel: ShareViewModel,
    onOpenExisting: (String) -> Unit,
    onClose: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var visible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var showNewDialog by rememberSaveable { mutableStateOf(false) }
    var newName by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) { visible = true }
    LaunchedEffect(payload) { viewModel.checkDuplicate(payload) }
    LaunchedEffect(closing) {
        if (closing) {
            delay(160)
            onClose()
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ShareEvent.Saved -> {
                    Toast.makeText(context.applicationContext, event.message, Toast.LENGTH_SHORT).show()
                    if (!closing) {
                        visible = false
                        closing = true
                    }
                }
                is ShareEvent.Failed -> {
                    Toast.makeText(context.applicationContext, event.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val dismiss: () -> Unit = {
        if (!state.saving && !closing) {
            visible = false
            closing = true
        }
    }
    val openNewCollection: () -> Unit = {
        if (!state.saving) {
            newName = ""
            showNewDialog = true
        }
    }

    BackHandler(enabled = !closing) {
        if (showNewDialog) {
            if (!state.saving) showNewDialog = false
        } else {
            dismiss()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                animationSpec = tween(StashMotion.STANDARD, easing = FastOutSlowInEasing),
            ) { it / 10 } + fadeIn(animationSpec = tween(StashMotion.FAST)),
            exit = fadeOut(animationSpec = tween(StashMotion.FAST)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    ShareHeader(
                        enabled = !state.saving,
                        onNewCollection = openNewCollection,
                        onClose = dismiss,
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(
                            start = StashSpacing.lg,
                            end = StashSpacing.lg,
                            top = StashSpacing.xs,
                            bottom = StashSpacing.md,
                        ),
                        verticalArrangement = Arrangement.spacedBy(StashSpacing.sm),
                    ) {
                        if (payload.isEmpty) {
                            item(key = "empty") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(StashRadius.card),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = MaterialTheme.colorScheme.cardBorder,
                                ) {
                                    Text(
                                        text = "There's nothing in this share to save.",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(18.dp),
                                    )
                                }
                            }
                        } else {
                            item(key = "preview") {
                                SharePreviewCard(payload)
                            }
                            if (state.duplicateTitle != null) {
                                item(key = "duplicate") {
                                    DuplicateWarning(
                                        title = state.duplicateTitle.orEmpty(),
                                        collection = state.duplicateCollection,
                                        onOpenExisting = state.duplicateId?.let { id -> { onOpenExisting(id) } },
                                    )
                                }
                            }
                            if (collections.isEmpty()) {
                                item(key = "no_collections") {
                                    Text(
                                        text = "No collections yet. Tap + to create your first one.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 20.dp),
                                    )
                                }
                            }
                            items(collections, key = { it.id }) { collection ->
                                ShareCollectionRowItem(
                                    collection = collection,
                                    enabled = !state.saving && !payload.isEmpty,
                                    onClick = {
                                        viewModel.save(payload, collection.id, collection.name)
                                    },
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = StashSpacing.lg, vertical = StashSpacing.sm),
                    ) {
                        if (payload.isEmpty) {
                            Button(
                                onClick = dismiss,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                                shape = RoundedCornerShape(StashRadius.pill),
                            ) {
                                Text(
                                    text = "Close",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        } else {
                            Button(
                                onClick = { viewModel.save(payload, null, null) },
                                enabled = !state.saving,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                                shape = RoundedCornerShape(StashRadius.pill),
                                contentPadding = PaddingValues(horizontal = 22.dp),
                            ) {
                                Text(
                                    text = when {
                                        state.saving -> "Saving…"
                                        state.duplicateTitle != null -> "Save anyway without collection"
                                        else -> "Save without collection"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewDialog) {
        NewCollectionNameDialog(
            name = newName,
            onNameChange = { newName = it },
            saving = state.saving,
            onDismiss = { if (!state.saving) showNewDialog = false },
            onCreate = {
                if (newName.isNotBlank() && !state.saving) {
                    showNewDialog = false
                    viewModel.createCollectionAndSave(payload, newName)
                }
            },
        )
    }
}

@Composable
private fun ShareHeader(
    enabled: Boolean,
    onNewCollection: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = StashSpacing.lg, vertical = StashSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
            modifier = Modifier.size(38.dp),
        )
        Spacer(Modifier.width(StashSpacing.sm))
        Text(
            text = "Save to Stash",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Surface(
            onClick = onNewCollection,
            enabled = enabled,
            modifier = Modifier.size(44.dp),
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "New collection",
                    modifier = Modifier.size(23.dp),
                )
            }
        }
        Spacer(Modifier.width(StashSpacing.xs))
        Surface(
            onClick = onClose,
            enabled = enabled,
            modifier = Modifier.size(44.dp),
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    modifier = Modifier.size(23.dp),
                )
            }
        }
    }
}

@Composable
private fun SharePreviewCard(payload: SharePayload) {
    val url = payload.primaryUrl
    val title = sharePreviewTitle(payload, url)
    val sourceKey = shareSourceKey(payload, url)
    val sourceName = if (sourceKey == "image") "Photos" else sourceLabel(sourceKey)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(StashRadius.card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = MaterialTheme.colorScheme.cardBorder,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                if (payload.images.isNotEmpty()) {
                    StashImage(
                        model = payload.images.first(),
                        modifier = Modifier.fillMaxSize(),
                        iconSize = 26.dp,
                    )
                    if (payload.images.size > 1) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(5.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.68f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "+${payload.images.size - 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = shareSourceIcon(sourceKey),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = shareSourceIcon(sourceKey),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Saved from $sourceName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShareCollectionRowItem(
    collection: ShareCollectionRow,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(StashRadius.media))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShareCollectionThumbnail(collection)
        Spacer(Modifier.width(StashSpacing.md))
        Text(
            text = collection.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(StashSpacing.sm))
        Surface(
            modifier = Modifier.size(38.dp),
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Save to ${collection.name}",
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun ShareCollectionThumbnail(collection: ShareCollectionRow) {
    val shape = RoundedCornerShape(16.dp)
    val cover = collection.coverPath
    if (cover != null) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), shape),
        ) {
            ThumbnailImage(
                path = cover,
                modifier = Modifier.fillMaxSize(),
                iconSize = 24.dp,
            )
        }
        return
    }
    val previews = collection.previewPaths
    if (previews.isEmpty()) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(29.dp),
            )
        }
        return
    }
    Box(modifier = Modifier.size(60.dp)) {
        previews.getOrNull(1)?.let { path ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 5.dp, top = 2.dp)
                    .size(30.dp)
                    .graphicsLayer {
                        rotationZ = -8f
                        alpha = 0.8f
                    }
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                ThumbnailImage(path = path, modifier = Modifier.fillMaxSize(), iconSize = 16.dp)
            }
        }
        previews.getOrNull(2)?.let { path ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 5.dp, top = 2.dp)
                    .size(30.dp)
                    .graphicsLayer {
                        rotationZ = 8f
                        alpha = 0.8f
                    }
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                ThumbnailImage(path = path, modifier = Modifier.fillMaxSize(), iconSize = 16.dp)
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .width(58.dp)
                .height(43.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
        ) {
            ThumbnailImage(path = previews.firstOrNull(), modifier = Modifier.fillMaxSize(), iconSize = 20.dp)
        }
    }
}

@Composable
private fun DuplicateWarning(
    title: String,
    collection: String?,
    onOpenExisting: (() -> Unit)?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(StashRadius.card),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "You already saved this link",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (collection != null) {
                    Text(
                        text = "In $collection",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (onOpenExisting != null) {
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = onOpenExisting,
                        shape = RoundedCornerShape(StashRadius.pill),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = "Open existing save",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

private fun sharePreviewTitle(payload: SharePayload, url: String?): String {
    if (payload.images.isNotEmpty() && payload.texts.isEmpty()) {
        return if (payload.images.size == 1) "Shared image" else "${payload.images.size} images"
    }
    val raw = payload.texts.firstOrNull().orEmpty()
    val withoutUrl = raw
        .replace(Regex("""https?://\S+"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
    return when {
        withoutUrl.isNotEmpty() -> withoutUrl
        url != null -> url
        raw.isNotBlank() -> raw.trim()
        else -> "Shared item"
    }
}

private fun shareSourceKey(payload: SharePayload, url: String?): String = when {
    payload.images.isNotEmpty() -> "image"
    url != null -> ShareLinks.sourceFor(url)
    else -> "text"
}

private fun shareSourceIcon(source: String): ImageVector = when (source.lowercase()) {
    "instagram" -> Icons.Rounded.CameraAlt
    "youtube" -> Icons.Rounded.PlayCircle
    "tiktok" -> Icons.Rounded.MusicNote
    "image" -> Icons.Rounded.CameraAlt
    "web" -> Icons.Rounded.Link
    else -> Icons.AutoMirrored.Rounded.Subject
}

@Composable
private fun NewCollectionNameDialog(
    name: String,
    onNameChange: (String) -> Unit,
    saving: Boolean,
    onDismiss: () -> Unit,
    onCreate: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(StashRadius.sheet),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "New collection",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            StashTextField(
                value = name,
                onValueChange = { onNameChange(it.take(MAX_COLLECTION_NAME)) },
                placeholder = "Collection name",
                label = "Name",
            )
        },
        confirmButton = {
            Button(
                onClick = onCreate,
                enabled = name.isNotBlank() && !saving,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
            ) {
                Text("Create", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !saving,
                shape = RoundedCornerShape(50),
            ) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}
