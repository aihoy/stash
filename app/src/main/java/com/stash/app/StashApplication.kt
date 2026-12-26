package com.stash.app

import android.app.Application
import com.stash.app.data.settings.ThemePreferences

class StashApplication : Application() {
    val themePreferences: ThemePreferences by lazy { ThemePreferences(this) }
}
