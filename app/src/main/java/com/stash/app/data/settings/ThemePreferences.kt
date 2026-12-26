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

enum class ThemeBackground(val storageKey: String, val label: String) {
    DarkGrey("dark_grey", "Dark grey"),
    OledBlack("oled_black", "OLED black"),
}

enum class AccentColor(val storageKey: String, val label: String) {
    Purple("purple", "Purple"),
    Red("red", "Red"),
    Blue("blue", "Blue"),
    Green("green", "Green"),
}

data class ThemeSettings(
    val background: ThemeBackground = ThemeBackground.DarkGrey,
    val accent: AccentColor = AccentColor.Purple,
)

class ThemePreferences(context: Context) {
    private val dataStore = context.applicationContext.themeDataStore

    private val backgroundKey = stringPreferencesKey("theme_background")
    private val accentKey = stringPreferencesKey("theme_accent")

    val settings: Flow<ThemeSettings> = dataStore.data.map { prefs ->
        val background = ThemeBackground.entries.firstOrNull { it.storageKey == prefs[backgroundKey] }
            ?: ThemeBackground.DarkGrey
        val accent = AccentColor.entries.firstOrNull { it.storageKey == prefs[accentKey] }
            ?: AccentColor.Purple
        ThemeSettings(background = background, accent = accent)
    }

    suspend fun setBackground(background: ThemeBackground) {
        dataStore.edit { it[backgroundKey] = background.storageKey }
    }

    suspend fun setAccent(accent: AccentColor) {
        dataStore.edit { it[accentKey] = accent.storageKey }
    }
}
