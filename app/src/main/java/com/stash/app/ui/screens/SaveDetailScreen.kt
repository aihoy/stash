package com.stash.app.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.stash.app.R
import com.stash.app.data.db.CollectionEntity
import com.stash.app.data.db.EntityEntity
import com.stash.app.data.db.EntityKeys
import com.stash.app.data.db.SaveEntity
import com.stash.app.data.db.foundEntityNames
import com.stash.app.data.recipe.RecipeData
import com.stash.app.data.db.images
import com.stash.app.data.db.media
import com.stash.app.ui.StashViewModel
import com.stash.app.ui.components.EntityCard
import com.stash.app.ui.components.SourceIcon
import com.stash.app.ui.components.StashImage
import com.stash.app.ui.components.categoryIcon
import com.stash.app.ui.components.openExternalUrl
import com.stash.app.ui.components.sourceLabel
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.cardBorder
import com.stash.app.ui.theme.subtleBorder
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveDetailScreen(
    saveId: String,
    saves: List<SaveEntity>,
    collections: List<CollectionEntity>,
    entities: List<EntityEntity>,
    viewModel: StashViewModel,
    onBack: () -> Unit,
    onOpenEntity: (String) -> Unit,
    onOpenViewer: (SaveEntity, Int) -> Unit,
    onReanalyze: (String) -> Unit,
    onArchive: (String) -> Unit,
    onDelete: (String) -> Unit,
    onUpdateSave: (String, String, String, String?) -> Unit,
    onMoveSave: (String, String?) -> Unit,
    videoLoading: Boolean = false,
    videoError: String? = null,
    onEnsureVideo: (String) -> Unit = {},
    onRetryVideo: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val save = saves.firstOrNull { it.id == saveId }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val background = MaterialTheme.colorScheme.background
    val heroHeight = (LocalConfiguration.current.screenHeightDp * 0.5f).dp

    var titleExpanded by rememberSaveable(saveId) { mutableStateOf(false) }
    var takeawaysExpanded by rememberSaveable(saveId) { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var showMove by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var fullscreen by rememberSaveable(saveId) { mutableStateOf(false) }
    var playerFailed by remember(saveId) { mutableStateOf(false) }
    var showEditTags by rememberSaveable(saveId) { mutableStateOf(false) }
    var entityMenuName by remember(saveId) { mutableStateOf<String?>(null) }
    var entitySearchRequest by remember(saveId) { mutableStateOf<EntitySearchRequest?>(null) }

    val videoPath = save?.media?.firstOrNull { File(it).isFile }
    val exoPlayer = remember(saveId, videoPath) {
        if (videoPath == null) {
            null
        } else {
            ExoPlayer.Builder(context).build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 0f
                setMediaItem(MediaItem.fromUri(Uri.fromFile(File(videoPath))))
                prepare()
                playWhenReady = true
            }
        }
    }

    LaunchedEffect(videoPath) {
        playerFailed = false
        fullscreen = false
    }
    LaunchedEffect(saveId) {
        if (save != null) onEnsureVideo(saveId)
    }
    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer?.release() }
    }
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playerFailed = true
            }
        }
        exoPlayer?.addListener(listener)
        onDispose { exoPlayer?.removeListener(listener) }
    }
    LifecycleStartEffect(exoPlayer) {
        exoPlayer?.play()
        onStopOrDispose { exoPlayer?.pause() }
    }
    LaunchedEffect(exoPlayer, fullscreen) {
        exoPlayer?.volume = if (fullscreen) 1f else 0f
    }
    BackHandler(enabled = fullscreen) { fullscreen = false }

    val activity = remember(context) { context.findActivity() }
    DisposableEffect(fullscreen) {
        val controller = activity?.let { WindowCompat.getInsetsController(it.window, it.window.decorView) }
        if (fullscreen) {
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (fullscreen) controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(background),
    ) {
        if (save == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                TopBarButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    description = "Back",
                    onClick = onBack,
                    modifier = Modifier.padding(14.dp),
                )
                EmptySaveState()
            }
            return@Box
        }

        val images = save.images
        val pagerState = rememberPagerState(
            pageCount = { images.size.coerceAtLeast(1) },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            // Top half: image(s) or thumbnail with a fade into the background.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heroHeight)
                    .clipToBounds(),
            ) {
                val showVideo = videoPath != null && !playerFailed
                if (showVideo && exoPlayer != null) {
                    if (!fullscreen) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clipToBounds(),
                        ) {
                            InlineVideo(
                                player = exoPlayer,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clickable { fullscreen = true },
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black),
                        )
                    }
                } else if (images.isNotEmpty()) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { onOpenViewer(save, page) },
                        ) {
                            StashImage(
                                model = File(images[page]),
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                                iconSize = 40.dp,
                            )
                        }
                    }
                } else if (save.thumbnailPath != null) {
                    StashImage(
                        model = File(save.thumbnailPath),
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable {
                                if (save.source == "youtube") {
                                    save.sourceUrl?.let { openExternalUrl(context, it) }
                                } else {
                                    onOpenViewer(save, 0)
                                }
                            },
                        contentScale = ContentScale.Crop,
                        iconSize = 40.dp,
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            modifier = Modifier.size(48.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.52f to Color.Transparent,
                                0.76f to background.copy(alpha = 0.72f),
                                1.0f to background,
                            ),
                        ),
                )

                if (images.size > 1) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 18.dp, bottom = 10.dp),
                        shape = RoundedCornerShape(StashRadius.pill),
                        color = Color(0x99121214),
                        contentColor = Color.White,
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${images.size}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }

                if (
                    videoLoading && videoPath == null &&
                    (save.source == "instagram" || save.source == "tiktok")
                ) {
                    Surface(
                        modifier = Modifier.align(Alignment.Center),
                        shape = RoundedCornerShape(StashRadius.pill),
                        color = Color(0xCC121214),
                        contentColor = Color.White,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Loading video…",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(
                            start = 20.dp,
                            end = if (images.size > 1) 64.dp else 20.dp,
                            bottom = 8.dp,
                        ),
                ) {
                    val creator = creatorLabel(save)
                    val textShadow = Shadow(
                        color = Color.Black.copy(alpha = 0.65f),
                        offset = Offset(0f, 2f),
                        blurRadius = 14f,
                    )
                    if (creator.isNotEmpty()) {
                        Text(
                            text = creator,
                            style = MaterialTheme.typography.titleSmall.copy(shadow = textShadow),
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    Text(
                        text = save.title,
                        style = MaterialTheme.typography.headlineSmall.copy(shadow = textShadow),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = if (titleExpanded) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { titleExpanded = !titleExpanded },
                    )
                }
            }

            // Content below the top half.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = StashSpacing.xl),
            ) {
                Spacer(Modifier.height(StashSpacing.sm))
                val sourceUrl = save.sourceUrl?.trim().orEmpty()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        SourceButton(save = save)
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ReanalyzeButton(onClick = { onReanalyze(save.id) })
                        CircleActionButton(
                            icon = if (save.favourite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            description = if (save.favourite) "Remove from favourites" else "Add to favourites",
                            tint = if (save.favourite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            onClick = { viewModel.setFavourite(save.id, !save.favourite) },
                        )
                        CircleActionButton(
                            icon = Icons.Rounded.ContentCopy,
                            description = "Copy title",
                            onClick = {
                                copyToClipboard(context, "title", save.title)
                                Toast.makeText(context, "Title copied", Toast.LENGTH_SHORT).show()
                            },
                        )
                        if (sourceUrl.isNotEmpty()) {
                            CircleActionButton(
                                icon = Icons.Rounded.Link,
                                description = "Copy link",
                                onClick = {
                                    copyToClipboard(context, "link", sourceUrl)
                                    Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                    }
                }

                if (videoError != null && videoPath == null && !videoLoading) {
                    Spacer(Modifier.height(12.dp))
                    VideoErrorPanel(
                        reason = videoError.orEmpty(),
                        onRetry = { onRetryVideo(save.id) },
                    )
                }

                Spacer(Modifier.height(StashSpacing.md))
                val collection = collections.firstOrNull { it.id == save.collectionId }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (save.type.isNotBlank()) {
                        TypeChip(save.type)
                    }
                    CollectionChip(
                        collectionName = collection?.name,
                        onClick = { showMove = true },
                    )
                    save.tags.split('\n')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .forEach { tag -> TagPill(tag) }
                    Surface(
                        onClick = { showEditTags = true },
                        shape = RoundedCornerShape(StashRadius.pill),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        border = MaterialTheme.colorScheme.subtleBorder,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Tags",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(StashSpacing.xs))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { takeawaysExpanded = !takeawaysExpanded }
                        .padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Key takeaways",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = if (takeawaysExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (takeawaysExpanded) "Hide key takeaways" else "Show key takeaways",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "Saved ${relativeSavedTime(save.createdAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AnimatedVisibility(
                    visible = takeawaysExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    val takeaways = save.takeaways.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
                    Column(
                        modifier = Modifier.padding(bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (takeaways.isEmpty()) {
                            Text(
                                text = "No key takeaways yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            takeaways.forEach { takeaway ->
                                Row {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 8.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = takeaway,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                )

                val foundNames = save.foundEntityNames()
                Spacer(Modifier.height(StashSpacing.xl))
                Column(verticalArrangement = Arrangement.spacedBy(StashSpacing.sm)) {
                    foundNames.forEach { name ->
                        val key = EntityKeys.of(name)
                        val entity = entities.firstOrNull { it.entityKey == key }
                        val count = saves.count { candidate ->
                            candidate.foundEntityNames().any { EntityKeys.of(it) == key }
                        }
                        val entityRecipe = entity?.let { RecipeData.fromJson(it.recipeJson) }
                        val recipeCoverPath = if (entityRecipe != null) {
                            saves.firstOrNull {
                                !it.thumbnailPath.isNullOrBlank() &&
                                    it.foundEntityNames().any { found -> EntityKeys.of(found) == key }
                            }?.thumbnailPath
                        } else {
                            null
                        }
                        EntityCard(
                            name = entity?.name ?: name,
                            category = entity?.category?.takeIf { it.isNotBlank() }
                                ?: save.type.ifBlank { "Other" },
                            coverUrl = entity?.coverUrl,
                            saveCount = count,
                            onClick = { onOpenEntity(key) },
                            modifier = Modifier.fillMaxWidth(),
                            onMoreClick = { entityMenuName = name },
                            coverPath = recipeCoverPath,
                            detail = entityRecipe?.metaLine?.takeIf { it.isNotBlank() },
                        )
                    }
                    AddEntityCard(
                        onClick = { entitySearchRequest = EntitySearchRequest.Add },
                    )
                }

                val description = save.description.trim().ifEmpty { save.contentText.trim() }
                if (description.isNotEmpty() && description != save.title) {
                    Spacer(Modifier.height(28.dp))
                    Text(
                        text = description.take(2000),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(40.dp))
            }
        }

        // Fixed top controls over the top half.
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopBarButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                description = "Back",
                onClick = onBack,
            )
            Spacer(Modifier.weight(1f))
            TopBarButton(
                icon = Icons.Rounded.MoreHoriz,
                description = "More options",
                onClick = { showMenu = true },
            )
        }

        if (fullscreen && exoPlayer != null && !playerFailed) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .zIndex(2f),
            ) {
                FullscreenVideo(
                    player = exoPlayer,
                    modifier = Modifier.fillMaxSize(),
                )
                TopBarButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    description = "Exit full screen",
                    onClick = { fullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 14.dp, top = 18.dp)
                        .zIndex(3f),
                )
            }
        }
    }

    if (save != null) {
        if (showMenu) {
            SaveMenuSheet(
                save = save,
                onDismiss = { showMenu = false },
                onEdit = {
                    showMenu = false
                    showEdit = true
                },
                onEditTags = {
                    showMenu = false
                    showEditTags = true
                },
                onMove = {
                    showMenu = false
                    showMove = true
                },
                onReanalyze = {
                    showMenu = false
                    onReanalyze(save.id)
                },
                onShare = {
                    showMenu = false
                    shareSave(context, save)
                },
                onArchive = {
                    showMenu = false
                    onArchive(save.id)
                },
                onDelete = {
                    showMenu = false
                    showDelete = true
                },
            )
        }
        if (showEdit) {
            EditSaveDialog(
                save = save,
                collections = collections,
                onDismiss = { showEdit = false },
                onSave = { title, note, collectionId ->
                    showEdit = false
                    onUpdateSave(save.id, title, note, collectionId)
                },
            )
        }
        if (showMove) {
            MoveSavesSheet(
                count = 1,
                collections = collections,
                currentCollectionId = save.collectionId,
                onDismiss = { showMove = false },
                onMove = { target ->
                    showMove = false
                    onMoveSave(save.id, target)
                },
            )
        }
        if (showDelete) {
            DeleteSavesDialog(
                count = 1,
                onDismiss = { showDelete = false },
                onConfirm = {
                    showDelete = false
                    onDelete(save.id)
                },
            )
        }
        if (showEditTags) {
            EditTagsDialog(
                initialTags = save.tags.split('\n').map { it.trim() }.filter { it.isNotEmpty() },
                onDismiss = { showEditTags = false },
                onSave = { tags ->
                    showEditTags = false
                    viewModel.updateTags(save.id, tags)
                },
            )
        }
        val menuName = entityMenuName
        if (menuName != null) {
            EntitySaveActionsDialog(
                entityName = menuName,
                onChangeMatch = {
                    entityMenuName = null
                    entitySearchRequest = EntitySearchRequest.Change(menuName)
                },
                onRemove = {
                    entityMenuName = null
                    viewModel.removeEntityFromSave(save.id, menuName)
                },
                onDismiss = { entityMenuName = null },
            )
        }
        val request = entitySearchRequest
        if (request != null) {
            val category = save.type.trim().ifBlank { "Other" }
            when (request) {
                EntitySearchRequest.Add -> EntitySearchDialog(
                    title = "Add entity",
                    category = category,
                    initialQuery = "",
                    onSearch = { query, callback -> viewModel.searchEntities(query, category, callback) },
                    onPick = { candidate ->
                        entitySearchRequest = null
                        viewModel.addEntityToSave(save.id, candidate, category)
                    },
                    onDismiss = { entitySearchRequest = null },
                )
                is EntitySearchRequest.Change -> EntitySearchDialog(
                    title = "Change match",
                    category = category,
                    initialQuery = request.oldName,
                    onSearch = { query, callback -> viewModel.searchEntities(query, category, callback) },
                    onPick = { candidate ->
                        entitySearchRequest = null
                        viewModel.changeEntityForSave(save.id, request.oldName, candidate, category)
                    },
                    onDismiss = { entitySearchRequest = null },
                )
            }
        }
    }
}

private sealed interface EntitySearchRequest {
    data object Add : EntitySearchRequest
    data class Change(val oldName: String) : EntitySearchRequest
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun InlineVideo(
    player: ExoPlayer,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            (LayoutInflater.from(ctx).inflate(R.layout.view_player, null) as PlayerView).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                keepScreenOn = false
                setPlayer(player)
            }
        },
        update = { view ->
            if (view.player !== player) view.player = player
        },
        onRelease = { view -> view.player = null },
    )
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun FullscreenVideo(
    player: ExoPlayer,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            (LayoutInflater.from(ctx).inflate(R.layout.view_player, null) as PlayerView).apply {
                useController = true
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                keepScreenOn = true
                setPlayer(player)
                post { showController() }
            }
        },
        update = { view ->
            if (view.player !== player) view.player = player
        },
        onRelease = { view -> view.player = null },
    )
}

@Composable
private fun VideoErrorPanel(
    reason: String,
    onRetry: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(StashRadius.media),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = MaterialTheme.colorScheme.cardBorder,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Video couldn't load",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Surface(
                onClick = onRetry,
                shape = RoundedCornerShape(StashRadius.pill),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                contentColor = MaterialTheme.colorScheme.primary,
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

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

@Composable
private fun EmptySaveState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Save not found",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "This save was removed.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TopBarButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(44.dp),
        shape = CircleShape,
        color = Color(0x99000000),
        contentColor = Color.White,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun SourceButton(save: SaveEntity) {
    val context = LocalContext.current
    val url = save.sourceUrl?.trim().orEmpty()
    val label = sourceLabel(save.source)
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SourceIcon(
                source = save.source,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            if (url.isNotEmpty()) {
                Spacer(Modifier.width(7.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Open original",
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
    if (url.isNotEmpty()) {
        Surface(
            onClick = { openExternalUrl(context, url) },
            shape = RoundedCornerShape(StashRadius.pill),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = MaterialTheme.colorScheme.subtleBorder,
            content = content,
        )
    } else {
        Surface(
            shape = RoundedCornerShape(StashRadius.pill),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = MaterialTheme.colorScheme.subtleBorder,
            content = content,
        )
    }
}

@Composable
private fun TypeChip(type: String) {
    Surface(
        shape = RoundedCornerShape(StashRadius.pill),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
        contentColor = MaterialTheme.colorScheme.primary,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = categoryIcon(type),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = type,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ReanalyzeButton(onClick: () -> Unit) {
    CircleActionButton(
        icon = Icons.Rounded.Refresh,
        description = "Reanalyze",
        onClick = onClick,
    )
}

@Composable
private fun CircleActionButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(40.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = tint,
        border = MaterialTheme.colorScheme.subtleBorder,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun AddEntityCard(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(StashRadius.card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = MaterialTheme.colorScheme.subtleBorder,
    ) {
        Row(
            modifier = Modifier.padding(StashSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StashSpacing.sm),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Add entity",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Search and attach another main subject",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EditTagsDialog(
    initialTags: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initialTags.joinToString(", ")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(StashRadius.sheet),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "Edit tags",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column {
                Text(
                    text = "Separate tags with commas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(StashSpacing.sm))
                StashTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = "anime, action, favorite",
                    label = "Tags",
                    singleLine = false,
                    minLines = 3,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val tags = text.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(tags)
                },
                shape = RoundedCornerShape(StashRadius.pill),
            ) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        },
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
private fun CollectionChip(collectionName: String?, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(StashRadius.pill),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (collectionName != null) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        border = MaterialTheme.colorScheme.subtleBorder,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (collectionName != null) Icons.Rounded.Folder else Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = collectionName ?: "Add to collection",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TagPill(tag: String) {
    Surface(
        shape = RoundedCornerShape(StashRadius.pill),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            text = "#$tag",
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SaveMenuSheet(
    save: SaveEntity,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onEditTags: () -> Unit,
    onMove: () -> Unit,
    onReanalyze: () -> Unit,
    onShare: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        shape = RoundedCornerShape(topStart = StashRadius.sheet, topEnd = StashRadius.sheet),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outline) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = StashSpacing.lg, end = StashSpacing.lg, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
        ) {
            SheetAction(label = "Edit", icon = Icons.Rounded.Edit, onClick = onEdit)
            SheetAction(label = "Edit tags", icon = Icons.Rounded.Check, onClick = onEditTags)
            SheetAction(
                label = if (save.collectionId == null) "Add to collection" else "Move collection",
                icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                onClick = onMove,
            )
            SheetAction(label = "Reanalyze", icon = Icons.Rounded.Refresh, onClick = onReanalyze)
            SheetAction(label = "Share", icon = Icons.Rounded.Share, onClick = onShare)
            SheetAction(
                label = "Archive",
                subtitle = "Hide from Saves and Library",
                icon = Icons.Rounded.Archive,
                onClick = onArchive,
            )
            SheetAction(
                label = "Delete",
                icon = Icons.Rounded.Delete,
                onClick = onDelete,
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

private fun creatorLabel(save: SaveEntity): String {
    val author = save.author.trim()
    if (author.isEmpty()) return ""
    if (author.startsWith("@")) return author
    return when (save.source.lowercase()) {
        "instagram", "tiktok" -> "@$author"
        else -> author
    }
}

private fun relativeSavedTime(createdAt: Long): String {
    val diff = ((System.currentTimeMillis() - createdAt).coerceAtLeast(0L)) / 1000L
    return when {
        diff < 60 -> "just now"
        diff < 3600 -> "${diff / 60}m ago"
        diff < 86_400 -> "${diff / 3600}h ago"
        diff < 7 * 86_400 -> "${diff / 86_400}d ago"
        diff < 30 * 86_400 -> "${diff / (7 * 86_400)}w ago"
        diff < 365 * 86_400 -> "${diff / (30 * 86_400)}mo ago"
        else -> "${diff / (365 * 86_400)}y ago"
    }
}

private fun shareSave(context: Context, save: SaveEntity) {
    val text = listOfNotNull(
        save.title.takeIf { it.isNotBlank() },
        save.sourceUrl?.takeIf { it.isNotBlank() } ?: save.description.takeIf { it.isNotBlank() },
    ).joinToString("\n")
    try {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(
            Intent.createChooser(send, "Share save").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (e: Exception) {
        // Nothing to share or no share target; leave the screen as it is.
    }
}
