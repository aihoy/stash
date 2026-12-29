package com.stash.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.stash.app.data.settings.ThemeBackground
import com.stash.app.data.settings.ThemeSettings

@Composable
fun StashTheme(settings: ThemeSettings, content: @Composable () -> Unit) {
    val light = settings.background == ThemeBackground.Light
    val oled = settings.background == ThemeBackground.OledBlack
    val paletteSpec = tween<Color>(durationMillis = StashMotion.SLOW)

    val resolvedAccent = settings.customAccentHex?.let(::parseHexColor) ?: settings.accent.colorFor(light)
    val accent by animateColorAsState(resolvedAccent, paletteSpec, label = "accent")
    val onAccent by animateColorAsState(
        targetValue = if (resolvedAccent.luminance() > 0.18f) StashColors.DarkOnAccent else Color.White,
        animationSpec = paletteSpec,
        label = "onAccent",
    )
    val background by animateColorAsState(
        targetValue = when {
            light -> StashColors.LightBackground
            oled -> StashColors.OledBackground
            else -> StashColors.DarkGreyBackground
        },
        animationSpec = paletteSpec,
        label = "background",
    )
    val surfaceLow by animateColorAsState(
        targetValue = when {
            light -> StashColors.LightSurfaceLow
            oled -> StashColors.OledSurfaceLow
            else -> StashColors.DarkGreySurfaceLow
        },
        animationSpec = paletteSpec,
        label = "surfaceLow",
    )
    val surface by animateColorAsState(
        targetValue = when {
            light -> StashColors.LightSurface
            oled -> StashColors.OledSurface
            else -> StashColors.DarkGreySurface
        },
        animationSpec = paletteSpec,
        label = "surface",
    )
    val surfaceHigh by animateColorAsState(
        targetValue = when {
            light -> StashColors.LightSurfaceHigh
            oled -> StashColors.OledSurfaceHigh
            else -> StashColors.DarkGreySurfaceHigh
        },
        animationSpec = paletteSpec,
        label = "surfaceHigh",
    )
    val surfaceHighest by animateColorAsState(
        targetValue = when {
            light -> StashColors.LightSurfaceHighest
            oled -> StashColors.OledSurfaceHighest
            else -> StashColors.DarkGreySurfaceHighest
        },
        animationSpec = paletteSpec,
        label = "surfaceHighest",
    )
    val outline by animateColorAsState(
        targetValue = when {
            light -> StashColors.LightOutline
            oled -> StashColors.OledOutline
            else -> StashColors.DarkGreyOutline
        },
        animationSpec = paletteSpec,
        label = "outline",
    )
    val textPrimary by animateColorAsState(
        targetValue = if (light) StashColors.LightTextPrimary else StashColors.DarkGreyTextPrimary,
        animationSpec = paletteSpec,
        label = "textPrimary",
    )
    val textSecondary by animateColorAsState(
        targetValue = if (light) StashColors.LightTextSecondary else StashColors.DarkGreyTextSecondary,
        animationSpec = paletteSpec,
        label = "textSecondary",
    )
    val error = if (light) Color(0xFFC43B48) else StashColors.Danger

    val colorScheme = if (light) {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.14f),
            onPrimaryContainer = accent,
            secondary = accent,
            onSecondary = onAccent,
            secondaryContainer = accent.copy(alpha = 0.10f),
            onSecondaryContainer = accent,
            tertiary = accent,
            onTertiary = onAccent,
            background = background,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceHigh,
            onSurfaceVariant = textSecondary,
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = background,
            surfaceContainerLow = surfaceLow,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHighest,
            outline = outline,
            outlineVariant = outline.copy(alpha = 0.55f),
            error = error,
            onError = Color.White,
            errorContainer = error.copy(alpha = 0.12f),
            onErrorContainer = error,
            scrim = Color.Black,
        )
    } else {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.18f),
            onPrimaryContainer = accent,
            secondary = accent,
            onSecondary = onAccent,
            secondaryContainer = accent.copy(alpha = 0.14f),
            onSecondaryContainer = accent,
            tertiary = accent,
            onTertiary = onAccent,
            background = background,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceHigh,
            onSurfaceVariant = textSecondary,
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = background,
            surfaceContainerLow = surfaceLow,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHighest,
            outline = outline,
            outlineVariant = outline.copy(alpha = 0.55f),
            error = error,
            onError = if (light) Color.White else StashColors.DarkOnAccent,
            errorContainer = error.copy(alpha = 0.16f),
            onErrorContainer = error,
            scrim = Color.Black,
        )
    }

    val baseDensity = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale * settings.fontSize.scale,
        ),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StashTypography,
            shapes = StashShapes,
            content = content,
        )
    }
}
