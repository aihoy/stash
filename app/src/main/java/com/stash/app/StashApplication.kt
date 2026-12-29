package com.stash.app

import android.app.Application
import com.stash.app.data.StashRepository
import com.stash.app.data.ai.Analyzer
import com.stash.app.data.backup.AlboImporter
import com.stash.app.data.backup.BackupManager
import com.stash.app.data.db.StashDatabase
import com.stash.app.data.settings.AiSettingsStore
import com.stash.app.data.settings.ProviderKeysStore
import com.stash.app.data.settings.ThemePreferences

class StashApplication : Application() {
    val themePreferences: ThemePreferences by lazy { ThemePreferences(this) }
    val aiSettings: AiSettingsStore by lazy { AiSettingsStore(this) }
    val providerKeys: ProviderKeysStore by lazy { ProviderKeysStore(this) }
    val database: StashDatabase by lazy { StashDatabase.create(this) }
    val repository: StashRepository by lazy { StashRepository(this, database, providerKeys, aiSettings) }
    val analyzer: Analyzer by lazy { Analyzer() }
    val backupManager: BackupManager by lazy { BackupManager(this, database) }
    val alboImporter: AlboImporter by lazy { AlboImporter(this, database) }
}
