package com.stash.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.cardBorder
import com.stash.app.ui.theme.subtleBorder

fun categoryIcon(category: String): ImageVector = when (category.trim().lowercase()) {
    "anime" -> Icons.Rounded.Tv
    "manga", "manhwa" -> Icons.AutoMirrored.Rounded.MenuBook
    "film" -> Icons.Rounded.Movie
    "series" -> Icons.Rounded.LiveTv
    "game", "games" -> Icons.Rounded.SportsEsports
    "software", "coding" -> Icons.Rounded.Code
    "book", "novel" -> Icons.Rounded.AutoStories
    "recipe" -> Icons.Rounded.Restaurant
    "workout" -> Icons.Rounded.FitnessCenter
    "product" -> Icons.Rounded.ShoppingBag
    "place" -> Icons.Rounded.Place
    "article" -> Icons.AutoMirrored.Rounded.Article
    else -> Icons.Rounded.Category
}

/** Cover image with a category-icon fallback. Keeps the whole cover visible (no cropping). */
@Composable
fun EntityCover(
    coverUrl: String?,
    category: String,
    modifier: Modifier = Modifier,
    cornerRadius: Int = 18,
) {
    val shape = RoundedCornerShape(cornerRadius.dp)
    val colors = MaterialTheme.colorScheme
    val url = coverUrl?.takeIf { it.isNotBlank() }
    if (url == null) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(colors.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = categoryIcon(category),
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(28.dp),
            )
        }
        return
    }
    SubcomposeAsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .clip(shape)
            .background(colors.surfaceContainerHigh),
        loading = {
            ShimmerPlaceholder(
                modifier = Modifier.fillMaxSize(),
                icon = categoryIcon(category),
                iconSize = 28.dp,
                shimmer = true,
                cornerRadius = cornerRadius.dp,
            )
        },
        error = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = categoryIcon(category),
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
        },
    )
}

/** One "thing found" card like Albo: cover/icon, name, short category and save count. */
@Composable
fun EntityCard(
    name: String,
    category: String,
    coverUrl: String?,
    saveCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMoreClick: (() -> Unit)? = null,
    coverPath: String? = null,
    detail: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(StashRadius.card),
        color = colors.surfaceContainer,
        border = colors.cardBorder,
    ) {
        Row(
            modifier = Modifier.padding(StashSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!coverPath.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(86.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.surfaceContainerHigh),
                ) {
                    ThumbnailImage(
                        path = coverPath,
                        modifier = Modifier.fillMaxSize(),
                        iconSize = 26.dp,
                    )
                }
            } else {
                EntityCover(
                    coverUrl = coverUrl,
                    category = category,
                    modifier = Modifier
                        .width(64.dp)
                        .height(86.dp),
                )
            }
            Spacer(Modifier.width(StashSpacing.md))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = categoryIcon(category),
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = detail?.takeIf { it.isNotBlank() } ?: category.ifBlank { "Other" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (saveCount == 1) "1 save" else "$saveCount saves",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(StashSpacing.xs))
            if (onMoreClick != null) {
                Surface(
                    onClick = onMoreClick,
                    shape = RoundedCornerShape(StashRadius.pill),
                    color = colors.surfaceContainerHigh,
                    contentColor = colors.onSurfaceVariant,
                    border = colors.subtleBorder,
                ) {
                    Box(
                        modifier = Modifier.size(36.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Entity actions",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(StashRadius.pill),
                    color = colors.surfaceContainerHigh,
                    contentColor = colors.onSurfaceVariant,
                ) {
                    Box(
                        modifier = Modifier.size(34.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

fun openExternalUrl(context: Context, url: String): Boolean {
    val clean = url.trim()
    if (clean.isEmpty()) return false
    return try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: Exception) {
        false
    }
}
