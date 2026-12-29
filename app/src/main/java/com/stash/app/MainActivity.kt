package com.stash.app

import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.stash.app.data.ai.AnalysisScheduler
import com.stash.app.data.ai.TitleFixScheduler
import com.stash.app.data.entities.EntityLookupScheduler
import com.stash.app.data.fetch.ContentFetchScheduler
import com.stash.app.data.fetch.ThumbnailFetchScheduler
import com.stash.app.data.share.PendingNotices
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

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        PendingNotices.drain(this).forEach { message ->
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
        lifecycleScope.launch {
            val app = application as StashApplication
            app.repository.backfillAspectRatios()
            app.repository.backfillTitles()
            app.repository.ensureEntitiesForAnalyzedSaves()
            if (app.repository.hasPendingContentWork()) {
                ContentFetchScheduler.schedule(this@MainActivity)
            }
            if (app.aiSettings.current().geminiKey.isNotBlank() && app.repository.hasPendingAnalysis()) {
                AnalysisScheduler.schedule(this@MainActivity)
            }
            if (app.aiSettings.current().geminiKey.isNotBlank() && app.repository.hasPendingTitleFixes()) {
                TitleFixScheduler.schedule(this@MainActivity)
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
            StashTheme(settings = theme) {
                StashApp(
                    theme = theme,
                    onBackgroundSelected = themeViewModel::setBackground,
                    onAccentSelected = themeViewModel::setAccent,
                    viewModel = stashViewModel,
                    aiViewModel = aiSettingsViewModel,
                )
            }
        }
    }
}
