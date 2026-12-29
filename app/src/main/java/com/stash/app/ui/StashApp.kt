package com.stash.app.ui

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.stash.app.data.db.SaveEntity
import com.stash.app.data.db.images
import com.stash.app.data.settings.AccentColor
import com.stash.app.data.settings.ThemeBackground
import com.stash.app.data.settings.ThemeSettings
import com.stash.app.ui.components.StashDock
import com.stash.app.ui.navigation.TopLevelDestination
import com.stash.app.ui.screens.CollectionScreen
import com.stash.app.ui.screens.HomeScreen
import com.stash.app.ui.screens.SettingsScreen
import com.stash.app.ui.screens.ViewerScreen

private const val COLLECTION_ROUTE = "collection/{collectionId}"
private const val VIEWER_ROUTE = "viewer/{saveId}"

private fun collectionRoute(id: String): String = "collection/${Uri.encode(id)}"

private fun viewerRoute(id: String): String = "viewer/${Uri.encode(id)}"

@Composable
fun StashApp(
    theme: ThemeSettings,
    onBackgroundSelected: (ThemeBackground) -> Unit,
    onAccentSelected: (AccentColor) -> Unit,
    viewModel: StashViewModel,
    aiViewModel: AiSettingsViewModel,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: TopLevelDestination.HOME.route
    val currentDestination = TopLevelDestination.entries.firstOrNull { it.route == currentRoute }

    val saves by viewModel.saves.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()

    val openSave: (SaveEntity) -> Unit = { save ->
        if (save.images.isNotEmpty()) {
            navController.navigate(viewerRoute(save.id)) {
                launchSingleTop = true
            }
        }
    }

    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.HOME.route,
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                fadeIn(animationSpec = tween(220)) +
                    slideInHorizontally(animationSpec = tween(260)) { it / 16 }
            },
            exitTransition = { fadeOut(animationSpec = tween(160)) },
            popEnterTransition = { fadeIn(animationSpec = tween(220)) },
            popExitTransition = {
                fadeOut(animationSpec = tween(160)) +
                    slideOutHorizontally(animationSpec = tween(240)) { it / 16 }
            },
        ) {
            composable(TopLevelDestination.HOME.route) {
                HomeScreen(
                    saves = saves,
                    collections = collections,
                    library = library,
                    onOpenCollection = { id ->
                        navController.navigate(collectionRoute(id)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenSave = openSave,
                    onCreateCollection = viewModel::createCollection,
                    onRenameCollection = viewModel::renameCollection,
                    onSetCollectionCover = viewModel::setCollectionCover,
                    onRemoveCollectionCover = viewModel::removeCollectionCover,
                    onSetCollectionPinned = viewModel::setCollectionPinned,
                    onDeleteCollection = viewModel::deleteCollection,
                    onMoveSaves = viewModel::moveSaves,
                    onDeleteSaves = viewModel::deleteSaves,
                    onUpdateSave = viewModel::updateSave,
                )
            }
            composable(TopLevelDestination.SETTINGS.route) {
                SettingsScreen(
                    theme = theme,
                    onBackgroundSelected = onBackgroundSelected,
                    onAccentSelected = onAccentSelected,
                    aiViewModel = aiViewModel,
                )
            }
            composable(
                route = COLLECTION_ROUTE,
                arguments = listOf(navArgument("collectionId") { type = NavType.StringType }),
            ) { entry ->
                val collectionId = entry.arguments?.getString("collectionId").orEmpty()
                CollectionScreen(
                    collectionId = collectionId,
                    collections = collections,
                    saves = saves,
                    onBack = { navController.popBackStack() },
                    onAddSaves = viewModel::moveSaves,
                    onMoveSaves = viewModel::moveSaves,
                    onDeleteSaves = viewModel::deleteSaves,
                    onOpenSave = openSave,
                )
            }
            composable(
                route = VIEWER_ROUTE,
                arguments = listOf(navArgument("saveId") { type = NavType.StringType }),
            ) { entry ->
                val saveId = entry.arguments?.getString("saveId").orEmpty()
                ViewerScreen(
                    saveId = saveId,
                    saves = saves,
                    onBack = { navController.popBackStack() },
                )
            }
        }

        if (currentDestination != null) {
            StashDock(
                current = currentDestination,
                onSelect = { destination ->
                    if (destination.route != currentRoute) {
                        navController.navigate(destination.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
    }
}
