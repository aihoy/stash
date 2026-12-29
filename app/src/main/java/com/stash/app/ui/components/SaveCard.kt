package com.stash.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(24.dp)
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(180),
        label = "saveCardBorder",
    )
    val clickModifier = if (onClick != null || onLongClick != null) {
        Modifier.combinedClickable(
            onClick = { onClick?.invoke() },
            onLongClick = onLongClick,
        )
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(2.dp, borderColor, shape)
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
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Badge(
                        text = sourceLabel(save.source),
                        background = Color(0xCC121214),
                        content = Color.White,
                    )
                    if (save.type.isNotBlank()) {
                        Badge(
                            text = save.type,
                            background = MaterialTheme.colorScheme.primary,
                            content = MaterialTheme.colorScheme.onPrimary,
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
                    )
                }
            }
            val imageCount = save.images.size
            if (imageCount > 1) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    shape = RoundedCornerShape(50),
                    color = Color(0xCC121214),
                    contentColor = Color.White,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                        .padding(10.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary else Color(0xB3121214),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(17.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .border(1.5.dp, Color.White.copy(alpha = 0.75f), CircleShape),
                        )
                    }
                }
            }
        }
        Text(
            text = save.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
        )
    }
}

@Composable
private fun Badge(
    text: String,
    background: Color,
    content: Color,
    maxLines: Int = 1,
) {
    Surface(
        shape = if (maxLines > 1) RoundedCornerShape(12.dp) else RoundedCornerShape(50),
        color = background,
        contentColor = content,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
