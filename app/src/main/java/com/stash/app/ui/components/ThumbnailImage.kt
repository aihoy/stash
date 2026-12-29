package com.stash.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.stash.app.ui.theme.StashRadius
import java.io.File

@Composable
fun ThumbnailImage(
    path: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    iconSize: Dp = 34.dp,
) {
    StashImage(
        model = path?.let(::File),
        modifier = modifier,
        contentScale = contentScale,
        iconSize = iconSize,
    )
}

@Composable
fun StashImage(
    model: Any?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    iconSize: Dp = 34.dp,
) {
    if (model == null) {
        ThumbnailPlaceholder(modifier, iconSize, shimmer = false)
        return
    }
    SubcomposeAsyncImage(
        model = model,
        contentDescription = null,
        contentScale = contentScale,
        modifier = modifier,
        loading = { ThumbnailPlaceholder(Modifier.fillMaxSize(), iconSize, shimmer = true) },
        error = { ThumbnailPlaceholder(Modifier.fillMaxSize(), iconSize, shimmer = false) },
    )
}

@Composable
fun ThumbnailPlaceholder(
    modifier: Modifier = Modifier,
    iconSize: Dp = 34.dp,
    shimmer: Boolean = true,
) {
    ShimmerPlaceholder(
        modifier = modifier,
        icon = Icons.Rounded.Bookmark,
        iconSize = iconSize,
        iconTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
        shimmer = shimmer,
    )
}

/** Soft animated shimmer used while thumbnails, covers or other async content load. */
@Composable
fun ShimmerPlaceholder(
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconSize: Dp = 34.dp,
    iconTint: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
    shimmer: Boolean = true,
    cornerRadius: Dp = StashRadius.small,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(cornerRadius)
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerProgress",
    )
    val base = colors.surfaceContainer
    val highlight = colors.surfaceContainerHighest
    val brush = if (shimmer) {
        val sweep = progress * 900f
        Brush.linearGradient(
            colors = listOf(base, highlight, base),
            start = Offset(sweep - 520f, 0f),
            end = Offset(sweep, 360f),
        )
    } else {
        Brush.linearGradient(listOf(colors.surfaceContainerHigh, colors.surfaceContainer))
    }
    Box(
        modifier = modifier
            .background(brush, shape)
            .border(1.dp, colors.outline.copy(alpha = 0.25f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}
