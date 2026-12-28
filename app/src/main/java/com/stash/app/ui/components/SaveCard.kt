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

val SAVE_TYPES = listOf(
    "anime", "series", "film", "manga", "manhwa", "book", "software", "game",
    "recipe", "workout", "product", "place", "article", "video", "note", "other",
)

private val TYPE_LABELS = mapOf(
    "anime" to "Anime",
    "series" to "Series",
    "film" to "Film",
    "manga" to "Manga",
    "manhwa" to "Manhwa",
    "book" to "Book",
    "software" to "Software",
    "game" to "Game",
    "recipe" to "Recipe",
    "workout" to "Workout",
    "product" to "Product",
    "place" to "Place",
    "article" to "Article",
    "video" to "Video",
    "note" to "Note",
    "other" to "Other",
)

private val SOURCE_LABELS = mapOf(
    "instagram" to "Instagram",
    "youtube" to "YouTube",
    "tiktok" to "TikTok",
    "web" to "Web",
    "note" to "Note",
    "text" to "Text",
    "image" to "Image",
)

fun typeLabel(type: String): String {
    val key = type.lowercase()
    return TYPE_LABELS[key] ?: key.replaceFirstChar { it.uppercase() }.ifEmpty { "Other" }
}

fun sourceLabel(source: String): String {
    val key = source.lowercase()
    return SOURCE_LABELS[key] ?: key.replaceFirstChar { it.uppercase() }
}

fun orderTypes(types: Collection<String>): List<String> {
    val present = types.map { it.lowercase() }.toSet()
    val ordered = SAVE_TYPES.filter { it in present }
    val extra = present.filter { it !in SAVE_TYPES }.sorted()
    return ordered + extra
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
                            text = typeLabel(save.type),
                            background = MaterialTheme.colorScheme.primary,
                            content = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
                if (save.status == SaveStatus.NEEDS_MORE_INFO) {
                    Badge(
                        text = "Needs more info",
                        background = Color(0xCC3A2E16),
                        content = Color(0xFFFFC66B),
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
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = background,
        contentColor = content,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
