package com.stash.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stash.app.data.share.ShareIntents
import com.stash.app.notifications.AnalysisNotifier
import com.stash.app.ui.MainViewModel
import com.stash.app.ui.ShareViewModel
import com.stash.app.ui.screens.ShareSheetScreen
import com.stash.app.ui.theme.StashTheme

class ShareActivity : ComponentActivity() {
    private val themeViewModel: MainViewModel by viewModels { MainViewModel.Factory }
    private val shareViewModel: ShareViewModel by viewModels { ShareViewModel.Factory }
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            AnalysisNotifier.requestPermissionIfNeeded(this, notificationPermissionLauncher)
        }
        val payload = ShareIntents.parse(intent)
        setContent {
            val theme by themeViewModel.theme.collectAsStateWithLifecycle()
            StashTheme(settings = theme) {
                ShareSheetScreen(
                    payload = payload,
                    viewModel = shareViewModel,
                    onClose = { finish() },
                )
            }
        }
    }
}
