package com.stash.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stash.app.ui.MainViewModel
import com.stash.app.ui.StashApp
import com.stash.app.ui.StashViewModel
import com.stash.app.ui.theme.StashTheme

class MainActivity : ComponentActivity() {
    private val themeViewModel: MainViewModel by viewModels { MainViewModel.Factory }
    private val stashViewModel: StashViewModel by viewModels { StashViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            val theme by themeViewModel.theme.collectAsStateWithLifecycle()
            StashTheme(settings = theme) {
                StashApp(
                    theme = theme,
                    onBackgroundSelected = themeViewModel::setBackground,
                    onAccentSelected = themeViewModel::setAccent,
                    viewModel = stashViewModel,
                )
            }
        }
    }
}
