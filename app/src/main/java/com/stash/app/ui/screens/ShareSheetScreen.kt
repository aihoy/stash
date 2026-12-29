package com.stash.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Subject
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stash.app.data.db.CollectionEntity
import com.stash.app.data.share.ShareLinks
import com.stash.app.data.share.SharePayload
import com.stash.app.ui.ShareEvent
import com.stash.app.ui.ShareViewModel
import com.stash.app.ui.components.StashImage
import com.stash.app.ui.theme.StashMotion
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.cardBorder
import com.stash.app.ui.theme.subtleBorder
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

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
    var picking by rememberSaveable { mutableStateOf(false) }
    var showNewDialog by rememberSaveable { mutableStateOf(false) }
    var newName by rememberSaveable { mutableStateOf("") }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val animatedDrag by animateFloatAsState(
        targetValue = if (dragging) dragOffset else 0f,
        animationSpec = tween(if (dragging) 0 else 180),
        label = "shareSheetDrag",
    )
    val dismissThreshold = with(LocalDensity.current) { 110.dp.toPx() }

    LaunchedEffect(Unit) { visible = true }
    LaunchedEffect(payload) { viewModel.checkDuplicate(payload) }
    LaunchedEffect(closing) {
        if (closing) {
            delay(200)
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

    BackHandler(enabled = !closing) {
        when {
            showNewDialog -> if (!state.saving) showNewDialog = false
            picking -> picking = false
            else -> dismiss()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(160)),
            modifier = Modifier.matchParentSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "Close",
                        onClick = dismiss,
                    ),
            )
        }

        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(animationSpec = spring(dampingRatio = 0.86f, stiffness = 320f)) { it } + fadeIn(animationSpec = tween(StashMotion.STANDARD, easing = FastOutSlowInEasing)),
            exit = slideOutVertically(animationSpec = tween(StashMotion.FAST, easing = FastOutSlowInEasing)) { it } + fadeOut(animationSpec = tween(140)),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, animatedDrag.roundToInt()) },
                shape = RoundedCornerShape(topStart = StashRadius.sheet, topEnd = StashRadius.sheet),
                color = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = MaterialTheme.colorScheme.cardBorder,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = StashSpacing.xl, end = StashSpacing.xl, bottom = StashSpacing.xl),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(state.saving) {
                                if (state.saving) return@pointerInput
                                detectVerticalDragGestures(
                                    onDragStart = { dragging = true },
                                    onVerticalDrag = { _, dragAmount ->
                                        dragOffset = (dragOffset + dragAmount).coerceAtLeast(0f)
                                    },
                                    onDragEnd = {
                                        dragging = false
                                        if (dragOffset > dismissThreshold) {
                                            dragOffset = 0f
                                            dismiss()
                                        } else {
                                            dragOffset = 0f
                                        }
                                    },
                                    onDragCancel = {
                                        dragging = false
                                        dragOffset = 0f
                                    },
                                )
                            }
                            .padding(top = 10.dp, bottom = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.outline),
                        )
                    }
                    AnimatedContent(
                        targetState = picking,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                        label = "shareSheetMode",
                        modifier = Modifier.fillMaxWidth(),
                    ) { inPicker ->
                        if (inPicker) {
                            CollectionPicker(
                                collections = collections,
                                saving = state.saving,
                                onBack = { picking = false },
                                onNewCollection = {
                                    newName = ""
                                    showNewDialog = true
                                },
                                onPick = { collection ->
                                    viewModel.save(payload, collection.id, collection.name)
                                },
                            )
                        } else {
                            SaveChoice(
                                payload = payload,
                                duplicateTitle = state.duplicateTitle,
                                duplicateCollection = state.duplicateCollection,
                                duplicateId = state.duplicateId,
                                saving = state.saving,
                                onSave = { viewModel.save(payload, null, null) },
                                onAddToCollection = { picking = true },
                                onOpenExisting = onOpenExisting,
                                onClose = dismiss,
                            )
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
private fun SaveChoice(
    payload: SharePayload,
    duplicateTitle: String?,
    duplicateCollection: String?,
    duplicateId: String?,
    saving: Boolean,
    onSave: () -> Unit,
    onAddToCollection: () -> Unit,
    onOpenExisting: (String) -> Unit,
    onClose: () -> Unit,
) {
    val payloadUrl = payload.primaryUrl
    val subtitle = when {
        payload.isEmpty -> "Nothing to save"
        payload.images.isNotEmpty() -> if (payload.images.size == 1) "1 image" else "${payload.images.size} images"
        payloadUrl != null -> "Link · ${ShareLinks.hostOf(payloadUrl) ?: "web"}"
        else -> "Text"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Save to Stash",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(StashSpacing.md))

        if (payload.isEmpty) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(StashRadius.media),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    text = "There's nothing in this share to save.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            Spacer(Modifier.height(StashSpacing.lg))
            Button(
                onClick = onClose,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(50),
            ) {
                Text("Close", fontWeight = FontWeight.SemiBold)
            }
        } else {
            if (payload.images.isNotEmpty()) {
                ImagePreview(payload)
            } else {
                TextPreview(payload, payloadUrl)
            }

            if (duplicateTitle != null) {
                Spacer(Modifier.height(StashSpacing.sm))
                DuplicateWarning(
                    title = duplicateTitle,
                    collection = duplicateCollection,
                    onOpenExisting = duplicateId?.let { id -> { onOpenExisting(id) } },
                )
            }

            Spacer(Modifier.height(StashSpacing.lg))
            Button(
                onClick = onSave,
                enabled = !saving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 22.dp),
            ) {
                Text(
                    text = when {
                        saving -> "Saving…"
                        duplicateTitle != null -> "Save anyway"
                        else -> "Save"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onAddToCollection,
                enabled = !saving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                contentPadding = PaddingValues(horizontal = 20.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Add to collection",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TextPreview(payload: SharePayload, url: String?) {
    val firstText = payload.texts.firstOrNull().orEmpty()
    val title = ShareLinks.titleFor(firstText, url)
    val host = ShareLinks.hostOf(url)
    val meta = buildList {
        if (host != null) add(host)
        if (payload.texts.size > 1) add("+${payload.texts.size - 1} more")
        if (isEmpty()) add("Plain text")
    }.joinToString(" · ")

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(StashRadius.media),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = MaterialTheme.colorScheme.subtleBorder,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (url != null) Icons.Rounded.Link else Icons.AutoMirrored.Rounded.Subject,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(21.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ImagePreview(payload: SharePayload) {
    val images = payload.images
    if (images.size == 1) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            StashImage(
                model = images[0],
                modifier = Modifier.fillMaxSize(),
                iconSize = 34.dp,
            )
        }
        return
    }
    val shown = images.take(if (images.size > 4) 3 else 4)
    val extra = images.size - shown.size
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        shown.forEach { uri ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(88.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                StashImage(
                    model = uri,
                    modifier = Modifier.fillMaxSize(),
                    iconSize = 22.dp,
                )
            }
        }
        if (extra > 0) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(88.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$extra",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
        shape = RoundedCornerShape(StashRadius.media),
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

@Composable
private fun CollectionPicker(
    collections: List<CollectionEntity>,
    saving: Boolean,
    onBack: () -> Unit,
    onNewCollection: () -> Unit,
    onPick: (CollectionEntity) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onBack,
                enabled = !saving,
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = "Add to collection",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SheetAction(
                label = "New collection",
                icon = Icons.Rounded.Add,
                onClick = onNewCollection,
                enabled = !saving,
                tint = MaterialTheme.colorScheme.primary,
            )
            if (collections.isEmpty()) {
                Text(
                    text = "No collections yet. Create one to file this save.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                )
            } else {
                collections.forEach { collection ->
                    SheetAction(
                        label = collection.name,
                        icon = Icons.Rounded.Folder,
                        onClick = { onPick(collection) },
                        enabled = !saving,
                    )
                }
            }
        }
    }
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
