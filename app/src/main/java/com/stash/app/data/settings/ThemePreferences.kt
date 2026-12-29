package com.stash.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "stash_settings")

/** #RRGGBB or RRGGBB → canonical #RRGGBB, or null when invalid. */
fun normalizeHexColor(input: String?): String? {
    val clean = input?.trim()?.removePrefix("#").orEmpty()
    if (!Regex("^[0-9a-fA-F]{6}$").matches(clean)) return null
    return "#" + clean.uppercase()
}

enum class ThemeBackground(val storageKey: String, val label: String) {
    DarkGrey("dark_grey", "Dark"),
    OledBlack("oled_black", "OLED"),
    Light("light", "Light"),
}

enum class AccentColor(val storageKey: String, val label: String) {
    Purple("purple", "Purple"),
    Red("red", "Red"),
    Blue("blue", "Blue"),
    Green("green", "Green"),
    Mocha("mocha", "Mocha"),
    Rose("rose", "Rose"),
    Amber("amber", "Amber"),
    Teal("teal", "Teal"),
}

enum class FontSizeOption(val storageKey: String, val label: String, val scale: Float) {
    Compact("compact", "Compact", 0.90f),
    Default("default", "Default", 1.00f),
    Large("large", "Large", 1.12f),
}

data class ThemeSettings(
    val background: ThemeBackground = ThemeBackground.DarkGrey,
    val accent: AccentColor = AccentColor.Purple,
    val customAccentHex: String? = null,
    val fontSize: FontSizeOption = FontSizeOption.Default,
)

class ThemePreferences(context: Context) {
    private val dataStore = context.applicationContext.themeDataStore

    private val backgroundKey = stringPreferencesKey("theme_background")
    private val accentKey = stringPreferencesKey("theme_accent")
    private val customAccentKey = stringPreferencesKey("theme_accent_hex")
    private val fontSizeKey = stringPreferencesKey("theme_font_size")

    val settings: Flow<ThemeSettings> = dataStore.data.map { prefs ->
        val background = ThemeBackground.entries.firstOrNull { it.storageKey == prefs[backgroundKey] }
            ?: ThemeBackground.DarkGrey
        val accent = AccentColor.entries.firstOrNull { it.storageKey == prefs[accentKey] }
            ?: AccentColor.Purple
        val fontSize = FontSizeOption.entries.firstOrNull { it.storageKey == prefs[fontSizeKey] }
            ?: FontSizeOption.Default
        ThemeSettings(
            background = background,
            accent = accent,
            customAccentHex = prefs[customAccentKey]?.takeIf { it.isNotBlank() },
            fontSize = fontSize,
        )
    }

    suspend fun setBackground(background: ThemeBackground) {
        dataStore.edit { it[backgroundKey] = background.storageKey }
    }

    suspend fun setAccent(accent: AccentColor) {
        dataStore.edit {
            it[accentKey] = accent.storageKey
            it.remove(customAccentKey)
        }
    }

    suspend fun setCustomAccent(hex: String?) {
        dataStore.edit { prefs ->
            val clean = hex?.let(::normalizeHexColor)
            if (clean == null) prefs.remove(customAccentKey) else prefs[customAccentKey] = clean
        }
    }

    suspend fun setFontSize(fontSize: FontSizeOption) {
        dataStore.edit { it[fontSizeKey] = fontSize.storageKey }
    }
}
