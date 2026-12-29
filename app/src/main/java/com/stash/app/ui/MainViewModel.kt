package com.stash.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.stash.app.StashApplication
import com.stash.app.data.settings.AccentColor
import com.stash.app.data.settings.FontSizeOption
import com.stash.app.data.settings.ThemeBackground
import com.stash.app.data.settings.ThemePreferences
import com.stash.app.data.settings.ThemeSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(private val themePreferences: ThemePreferences) : ViewModel() {
    val theme: StateFlow<ThemeSettings> = themePreferences.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeSettings())

    fun setBackground(background: ThemeBackground) {
        viewModelScope.launch { themePreferences.setBackground(background) }
    }

    fun setAccent(accent: AccentColor) {
        viewModelScope.launch { themePreferences.setAccent(accent) }
    }

    fun setCustomAccent(hex: String?) {
        viewModelScope.launch { themePreferences.setCustomAccent(hex) }
    }

    fun setFontSize(fontSize: FontSizeOption) {
        viewModelScope.launch { themePreferences.setFontSize(fontSize) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as StashApplication
                MainViewModel(app.themePreferences)
            }
        }
    }
}
