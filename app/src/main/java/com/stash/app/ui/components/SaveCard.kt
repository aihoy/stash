package com.stash.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stash.app.data.db.SaveEntity
import com.stash.app.data.db.SaveStatus
import com.stash.app.data.db.images
import com.stash.app.ui.theme.StashMotion
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.pressScale

private val SOURCE_LABELS = mapOf(
    "instagram" to "Instagram",
    "youtube" to "YouTube",
    "tiktok" to "TikTok",
    "web" to "Web",
    "note" to "Note",
    "text" to "Text",
    "image" to "Image",
)

fun sourceLabel(source: String): String {
    val key = source.lowercase()
    return SOURCE_LABELS[key] ?: key.replaceFirstChar { it.uppercase() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SaveCard(
    save: SaveEntity,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(if (compact) StashRadius.media else StashRadius.card)
    val interactionSource = remember { MutableInteractionSource() }
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        },
        animationSpec = StashMotion.fastSpec(),
        label = "saveCardBorder",
    )
    val clickModifier = if (onClick != null || onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClick = { onClick?.invoke() },
            onLongClick = onLongClick,
        )
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, borderColor, shape)
            .then(clickModifier),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(if (save.aspectRatio > 0f) save.aspectRatio else 0.78f),
        ) {
            ThumbnailImage(
                path = save.thumbnailPath,
                modifier = Modifier.fillMaxSize(),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(if (compact) 8.dp else StashSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)) {
                    if (!compact) {
                        Badge(
                            text = sourceLabel(save.source),
                            background = Color(0xCC111214),
                            content = Color.White,
                            source = save.source,
                        )
                    }
                    if (save.type.isNotBlank()) {
                        Badge(
                            text = save.type,
                            background = MaterialTheme.colorScheme.primary,
                            content = MaterialTheme.colorScheme.onPrimary,
                            compact = compact,
                        )
                    }
                }
                val statusText = when (save.status) {
                    SaveStatus.NEEDS_MORE_INFO -> "Needs more info"
                    SaveStatus.FETCHED -> if (save.statusMessage.isBlank()) {
                        "Waiting for AI"
                    } else {
                        "Waiting for AI · ${save.statusMessage}"
                    }
                    SaveStatus.ANALYSIS_FAILED -> if (save.statusMessage.isBlank()) {
                        "Analysis failed"
                    } else {
                        "Analysis failed · ${save.statusMessage}"
                    }
                    else -> null
                }
                if (statusText != null) {
                    val failure = save.status == SaveStatus.ANALYSIS_FAILED
                    Badge(
                        text = statusText,
                        background = when {
                            save.status == SaveStatus.NEEDS_MORE_INFO -> Color(0xCC3A2E16)
                            failure -> Color(0xCC3A1A1A)
                            else -> Color(0xCC1E2636)
                        },
                        content = when {
                            save.status == SaveStatus.NEEDS_MORE_INFO -> Color(0xFFFFC66B)
                            failure -> Color(0xFFFF8A8A)
                            else -> Color(0xFFB9C7E6)
                        },
                        maxLines = 2,
                        compact = compact,
                    )
                }
            }
            if (save.favourite && !selectionMode) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(if (compact) 8.dp else StashSpacing.sm),
                    shape = CircleShape,
                    color = Color(0xCC111214),
                    contentColor = MaterialTheme.colorScheme.primary,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                ) {
                    Box(modifier = Modifier.size(if (compact) 24.dp else 28.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Favourite",
                            modifier = Modifier.size(if (compact) 14.dp else 16.dp),
                        )
                    }
                }
            }
            val imageCount = save.images.size
            if (imageCount > 1) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(StashSpacing.sm),
                    shape = RoundedCornerShape(StashRadius.pill),
                    color = Color(0xCC111214),
                    contentColor = Color.White,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = imageCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (selectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(StashSpacing.sm)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary else Color(0xB3111214),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                        )
                    }
                }
            }
        }
        Text(
            text = save.title,
            style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compact) 9.dp else 14.dp,
                    vertical = if (compact) 10.dp else 13.dp,
                ),
        )
    }
}

@Composable
private fun Badge(
    text: String,
    background: Color,
    content: Color,
    maxLines: Int = 1,
    compact: Boolean = false,
    source: String? = null,
) {
    Surface(
        shape = if (maxLines > 1) RoundedCornerShape(10.dp) else RoundedCornerShape(StashRadius.pill),
        color = background,
        contentColor = content,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 9.dp,
                vertical = if (compact) 3.dp else 5.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp),
        ) {
            if (source != null) {
                SourceIcon(
                    source = source,
                    tint = content,
                    modifier = Modifier.size(if (compact) 11.dp else 13.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SaveListCard(
    save: SaveEntity,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(StashRadius.card)
    val interactionSource = remember { MutableInteractionSource() }
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
        animationSpec = StashMotion.fastSpec(),
        label = "saveListBorder",
    )
    val clickModifier = if (onClick != null || onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClick = { onClick?.invoke() },
            onLongClick = onLongClick,
        )
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, borderColor, shape)
            .then(clickModifier),
    ) {
        Row(
            modifier = Modifier.padding(StashSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 76.dp, height = 102.dp)
                    .clip(RoundedCornerShape(StashRadius.media))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                ThumbnailImage(
                    path = save.thumbnailPath,
                    modifier = Modifier.fillMaxSize(),
                    iconSize = 28.dp,
                )
                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color(0xB3111214)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(StashSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = save.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    SourceIcon(
                        source = save.source,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = listOf(sourceLabel(save.source), save.type.ifBlank { "Other" }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val entity = save.entityName.trim().takeIf {
                    it.isNotEmpty() && !it.equals("unknown", ignoreCase = true)
                }
                if (entity != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = entity,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (save.favourite) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = "Favourite",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
