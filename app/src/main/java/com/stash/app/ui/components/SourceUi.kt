package com.stash.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.stash.app.R

/**
 * One consistent monochrome source icon for every place a save's source is shown.
 * Brand icons use the current content color so every platform matches in weight and tint.
 */
@Composable
fun SourceIcon(
    source: String,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = null,
) {
    when (source.trim().lowercase()) {
        "instagram" -> Icon(
            painter = painterResource(R.drawable.ic_source_instagram),
            contentDescription = contentDescription,
            modifier = modifier,
            tint = tint,
        )
        "youtube" -> Icon(
            painter = painterResource(R.drawable.ic_source_youtube),
            contentDescription = contentDescription,
            modifier = modifier,
            tint = tint,
        )
        "tiktok" -> Icon(
            painter = painterResource(R.drawable.ic_source_tiktok),
            contentDescription = contentDescription,
            modifier = modifier,
            tint = tint,
        )
        "web" -> Icon(
            imageVector = Icons.Rounded.Language,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = tint,
        )
        "image" -> Icon(
            imageVector = Icons.Rounded.Image,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = tint,
        )
        "note", "text" -> Icon(
            imageVector = Icons.AutoMirrored.Rounded.Notes,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = tint,
        )
        else -> Icon(
            imageVector = Icons.Rounded.Link,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = tint,
        )
    }
}
