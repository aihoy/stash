package com.stash.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import com.stash.app.data.settings.ThemeBackground
import com.stash.app.data.settings.ThemeSettings

@Composable
fun StashTheme(settings: ThemeSettings, content: @Composable () -> Unit) {
    val oled = settings.background == ThemeBackground.OledBlack

    val accent by animateColorAsState(settings.accent.color, tween(350), label = "accent")
    val background by animateColorAsState(
        targetValue = if (oled) StashColors.OledBackground else StashColors.DarkGreyBackground,
        animationSpec = tween(350),
        label = "background",
    )
    val surface by animateColorAsState(
        targetValue = if (oled) StashColors.OledSurface else StashColors.DarkGreySurface,
        animationSpec = tween(350),
        label = "surface",
    )
    val surfaceHigh by animateColorAsState(
        targetValue = if (oled) StashColors.OledSurfaceHigh else StashColors.DarkGreySurfaceHigh,
        animationSpec = tween(350),
        label = "surfaceHigh",
    )
    val outline by animateColorAsState(
        targetValue = if (oled) StashColors.OledOutline else StashColors.DarkGreyOutline,
        animationSpec = tween(350),
        label = "outline",
    )

    val colorScheme = darkColorScheme(
        primary = accent,
        onPrimary = StashColors.OnAccent,
        primaryContainer = accent.copy(alpha = 0.20f),
        onPrimaryContainer = accent,
        secondary = accent,
        onSecondary = StashColors.OnAccent,
        secondaryContainer = accent.copy(alpha = 0.16f),
        onSecondaryContainer = accent,
        tertiary = accent,
        onTertiary = StashColors.OnAccent,
        background = background,
        onBackground = StashColors.TextPrimary,
        surface = surface,
        onSurface = StashColors.TextPrimary,
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = StashColors.TextSecondary,
        surfaceContainerLowest = background,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHigh,
        outline = outline,
        outlineVariant = outline.copy(alpha = 0.6f),
        error = StashColors.Danger,
        onError = StashColors.OnAccent,
        errorContainer = StashColors.Danger.copy(alpha = 0.18f),
        onErrorContainer = StashColors.Danger,
        scrim = Color.Black,
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = StashTypography,
        content = content,
    )
}
