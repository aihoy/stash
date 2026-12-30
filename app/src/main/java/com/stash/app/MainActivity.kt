package com.stash.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.stash.app.data.ai.AnalysisScheduler
import com.stash.app.data.ai.IdentifyScheduler
import com.stash.app.data.ai.TitleFixScheduler
import com.stash.app.data.entities.EntityLookupScheduler
import com.stash.app.data.fetch.ContentFetchScheduler
import com.stash.app.data.fetch.ThumbnailFetchScheduler
import com.stash.app.data.settings.ThemeBackground
import com.stash.app.data.share.PendingNotices
import com.stash.app.notifications.AnalysisNotifier
import com.stash.app.ui.AiSettingsViewModel
import com.stash.app.ui.MainViewModel
import com.stash.app.ui.StashApp
import com.stash.app.ui.StashViewModel
import com.stash.app.ui.theme.StashTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val themeViewModel: MainViewModel by viewModels { MainViewModel.Factory }
    private val stashViewModel: StashViewModel by viewModels { StashViewModel.Factory }
    private val aiSettingsViewModel: AiSettingsViewModel by viewModels { AiSettingsViewModel.Factory }
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private var openSaveId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        openSaveId = intent?.getStringExtra(AnalysisNotifier.EXTRA_OPEN_SAVE)
        AnalysisNotifier.requestPermissionIfNeeded(this, notificationPermissionLauncher)
        PendingNotices.drain(this).forEach { message ->
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
        lifecycleScope.launch {
            val app = application as StashApplication
            app.repository.backfillAspectRatios()
            app.repository.runAutomaticCleanup()
            app.repository.backfillTitles()
            app.repository.repairKnownEntityMistakes()
            app.repository.sanitizeLegacyEntitiesOnce()
            app.repository.ensureEntitiesForAnalyzedSaves()
            app.repository.resetSoftwareEntitiesToOfficialLookup()
            app.repository.resetBrokenOfficialLinks()
            app.repository.backfillEntitySynopses()
            app.repository.backfillRecipesIfNeeded()
            if (app.repository.hasPendingContentWork()) {
                ContentFetchScheduler.schedule(this@MainActivity)
            }
            if (app.aiSettings.current().geminiKey.isNotBlank() && app.repository.hasPendingAnalysis()) {
                AnalysisScheduler.schedule(this@MainActivity)
            }
            if (app.aiSettings.current().geminiKey.isNotBlank() && app.repository.hasPendingTitleFixes()) {
                TitleFixScheduler.schedule(this@MainActivity)
            }
            if (app.aiSettings.current().geminiKey.isNotBlank() && app.repository.hasPendingWorkIdentifications()) {
                IdentifyScheduler.schedule(this@MainActivity)
            }
            if (app.repository.hasPendingEntityLookups()) {
                EntityLookupScheduler.schedule(this@MainActivity)
            }
            if (app.repository.hasPendingThumbnailFetches()) {
                ThumbnailFetchScheduler.schedule(this@MainActivity)
            }
        }
        setContent {
            val theme by themeViewModel.theme.collectAsStateWithLifecycle()
            val light = theme.background == ThemeBackground.Light
            LaunchedEffect(light) {
                val style = if (light) {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                } else {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            StashTheme(settings = theme) {
                StashApp(
                    theme = theme,
                    onBackgroundSelected = themeViewModel::setBackground,
                    onAccentSelected = themeViewModel::setAccent,
                    onCustomAccentSelected = themeViewModel::setCustomAccent,
                    onFontSizeSelected = themeViewModel::setFontSize,
                    viewModel = stashViewModel,
                    aiViewModel = aiSettingsViewModel,
                    openSaveId = openSaveId,
                    onOpenSaveHandled = { openSaveId = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(AnalysisNotifier.EXTRA_OPEN_SAVE)?.let { openSaveId = it }
    }
}
