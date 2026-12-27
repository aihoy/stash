package com.stash.app

import android.app.Application
import com.stash.app.data.StashRepository
import com.stash.app.data.db.StashDatabase
import com.stash.app.data.settings.ThemePreferences

class StashApplication : Application() {
    val themePreferences: ThemePreferences by lazy { ThemePreferences(this) }
    val database: StashDatabase by lazy { StashDatabase.create(this) }
    val repository: StashRepository by lazy { StashRepository(this, database) }
}
