package com.stash.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.stash.app.data.settings.AccentColor
import com.stash.app.data.settings.normalizeHexColor

fun parseHexColor(input: String?): Color? {
    val clean = normalizeHexColor(input)?.removePrefix("#") ?: return null
    return Color(0xFF000000L or clean.toLong(16))
}

internal object StashColors {
    // Dark grey layered neutrals.
    val DarkGreyBackground = Color(0xFF111214)
    val DarkGreySurfaceLow = Color(0xFF16181B)
    val DarkGreySurface = Color(0xFF1B1D22)
    val DarkGreySurfaceHigh = Color(0xFF24272E)
    val DarkGreySurfaceHighest = Color(0xFF2E323B)
    val DarkGreyOutline = Color(0xFF404550)
    val DarkGreyTextPrimary = Color(0xFFF5F4F0)
    val DarkGreyTextSecondary = Color(0xFFA9AEB9)

    val OledBackground = Color(0xFF000000)
    val OledSurfaceLow = Color(0xFF0A0B0D)
    val OledSurface = Color(0xFF111317)
    val OledSurfaceHigh = Color(0xFF1B1E24)
    val OledSurfaceHighest = Color(0xFF252931)
    val OledOutline = Color(0xFF343943)

    // Light layered neutrals.
    val LightBackground = Color(0xFFF4F2ED)
    val LightSurfaceLow = Color(0xFFEDEAE3)
    val LightSurface = Color(0xFFFCFBF8)
    val LightSurfaceHigh = Color(0xFFFFFFFF)
    val LightSurfaceHighest = Color(0xFFE8E4DC)
    val LightOutline = Color(0xFFCFCAC1)
    val LightTextPrimary = Color(0xFF1B1D21)
    val LightTextSecondary = Color(0xFF656A75)

    val Danger = Color(0xFFFF7373)
    val DarkOnAccent = Color(0xFF101114)
}

/** Accent color tuned for dark or light surfaces. */
fun AccentColor.colorFor(light: Boolean): Color = if (light) {
    when (this) {
        AccentColor.Purple -> Color(0xFF7655F5)
        AccentColor.Red -> Color(0xFFD8444E)
        AccentColor.Blue -> Color(0xFF2C76E5)
        AccentColor.Green -> Color(0xFF1C9868)
        AccentColor.Mocha -> Color(0xFF9A6A45)
        AccentColor.Rose -> Color(0xFFD64579)
        AccentColor.Amber -> Color(0xFFB57A00)
        AccentColor.Teal -> Color(0xFF0D9189)
    }
} else {
    when (this) {
        AccentColor.Purple -> Color(0xFFC2AEFF)
        AccentColor.Red -> Color(0xFFFF7E7E)
        AccentColor.Blue -> Color(0xFF7DBAFF)
        AccentColor.Green -> Color(0xFF6ED6A6)
        AccentColor.Mocha -> Color(0xFFD8B894)
        AccentColor.Rose -> Color(0xFFFF9CBC)
        AccentColor.Amber -> Color(0xFFFFD27A)
        AccentColor.Teal -> Color(0xFF72E0D6)
    }
}

val AccentColor.color: Color
    get() = colorFor(light = false)
