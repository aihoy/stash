package com.stash.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.request.crossfade
import com.stash.app.data.StashRepository
import com.stash.app.data.ai.Analyzer
import com.stash.app.data.backup.AlboImporter
import com.stash.app.data.backup.BackupManager
import com.stash.app.data.db.StashDatabase
import com.stash.app.data.settings.AiSettingsStore
import com.stash.app.data.settings.AppPreferences
import com.stash.app.data.settings.ProviderKeysStore
import com.stash.app.data.settings.ThemePreferences
import com.stash.app.notifications.AppVisibility

class StashApplication : Application() {
    val themePreferences: ThemePreferences by lazy { ThemePreferences(this) }
    val aiSettings: AiSettingsStore by lazy { AiSettingsStore(this) }
    val appPreferences: AppPreferences by lazy { AppPreferences(this) }
    val providerKeys: ProviderKeysStore by lazy { ProviderKeysStore(this) }
    val database: StashDatabase by lazy { StashDatabase.create(this) }
    val repository: StashRepository by lazy { StashRepository(this, database, providerKeys, aiSettings, appPreferences) }
    val analyzer: Analyzer by lazy { Analyzer() }
    val backupManager: BackupManager by lazy { BackupManager(this, database) }
    val alboImporter: AlboImporter by lazy { AlboImporter(this, database) }

    override fun onCreate() {
        super.onCreate()
        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context)
                .crossfade(140)
                .build()
        }
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityStarted(activity: Activity) {
                    AppVisibility.onStarted()
                }
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivityStopped(activity: Activity) {
                    AppVisibility.onStopped()
                }
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
    }
}
