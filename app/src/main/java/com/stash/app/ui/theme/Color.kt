package com.stash.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.stash.app.data.settings.AccentColor

internal object StashColors {
    val DarkGreyBackground = Color(0xFF141414)
    val DarkGreySurface = Color(0xFF1E1E21)
    val DarkGreySurfaceHigh = Color(0xFF2A2A2E)
    val DarkGreyOutline = Color(0xFF3A3A40)

    val OledBackground = Color(0xFF000000)
    val OledSurface = Color(0xFF0E0E10)
    val OledSurfaceHigh = Color(0xFF1B1B1E)
    val OledOutline = Color(0xFF2C2C31)

    val TextPrimary = Color(0xFFF4F1EA)
    val TextSecondary = Color(0xFFA8A49C)

    val Danger = Color(0xFFFF6B6B)

    val OnAccent = Color(0xFF121214)
}

val AccentColor.color: Color
    get() = when (this) {
        AccentColor.Purple -> Color(0xFFB794FF)
        AccentColor.Red -> Color(0xFFFF6B6B)
        AccentColor.Blue -> Color(0xFF6BB6FF)
        AccentColor.Green -> Color(0xFF5FD39A)
    }
