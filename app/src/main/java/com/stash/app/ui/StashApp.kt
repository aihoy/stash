package com.stash.app.ui

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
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
import com.stash.app.data.settings.FontSizeOption
import com.stash.app.data.settings.ThemeBackground
import com.stash.app.data.settings.ThemeSettings
import com.stash.app.ui.components.StashDock
import com.stash.app.ui.navigation.TopLevelDestination
import com.stash.app.ui.screens.ArchiveScreen
import com.stash.app.ui.screens.CollectionScreen
import com.stash.app.ui.screens.EntityPageScreen
import com.stash.app.ui.screens.HomeScreen
import com.stash.app.ui.screens.QueueScreen
import com.stash.app.ui.screens.SaveDetailScreen
import com.stash.app.ui.screens.SettingsScreen
import com.stash.app.ui.screens.TrashScreen
import com.stash.app.ui.screens.ViewerScreen
import com.stash.app.ui.theme.StashMotion
import com.stash.app.ui.theme.StashSpacing

private const val COLLECTION_ROUTE = "collection/{collectionId}"
private const val VIEWER_ROUTE = "viewer/{saveId}?page={page}"
private const val SAVE_ROUTE = "save/{saveId}"
private const val ENTITY_ROUTE = "entity/{entityKey}"
private const val ARCHIVE_ROUTE = "archive"
private const val TRASH_ROUTE = "trash"
private const val QUEUE_ROUTE = "queue"

private fun collectionRoute(id: String): String = "collection/${Uri.encode(id)}"

private fun viewerRoute(id: String, page: Int = 0): String = "viewer/${Uri.encode(id)}?page=$page"

private fun saveRoute(id: String): String = "save/${Uri.encode(id)}"

private fun entityRoute(key: String): String = "entity/${Uri.encode(key)}"

@Composable
fun StashApp(
    theme: ThemeSettings,
    onBackgroundSelected: (ThemeBackground) -> Unit,
    onAccentSelected: (AccentColor) -> Unit,
    onCustomAccentSelected: (String?) -> Unit,
    onFontSizeSelected: (FontSizeOption) -> Unit,
    viewModel: StashViewModel,
    aiViewModel: AiSettingsViewModel,
    openSaveId: String? = null,
    onOpenSaveHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: TopLevelDestination.HOME.route
    val currentDestination = TopLevelDestination.entries.firstOrNull { it.route == currentRoute }

    val saves by viewModel.saves.collectAsStateWithLifecycle()
    val archivedSaves by viewModel.archivedSaves.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()
    val entities by viewModel.entities.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val videoLoading by viewModel.videoLoading.collectAsStateWithLifecycle()
    val videoErrors by viewModel.videoErrors.collectAsStateWithLifecycle()

    LaunchedEffect(openSaveId, saves, archivedSaves) {
        val id = openSaveId ?: return@LaunchedEffect
        if (saves.any { it.id == id } || archivedSaves.any { it.id == id }) {
            navController.navigate(saveRoute(id)) {
                launchSingleTop = true
            }
            onOpenSaveHandled()
        }
    }

    val openSave: (SaveEntity) -> Unit = { save ->
        navController.navigate(saveRoute(save.id)) {
            launchSingleTop = true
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
                fadeIn(animationSpec = tween(StashMotion.STANDARD, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 320f),
                    ) { it / 18 }
            },
            exitTransition = {
                fadeOut(animationSpec = tween(StashMotion.FAST, easing = FastOutSlowInEasing))
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(StashMotion.FAST, easing = FastOutSlowInEasing))
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(StashMotion.FAST, easing = FastOutSlowInEasing)) +
                    slideOutHorizontally(
                        animationSpec = tween(StashMotion.STANDARD, easing = FastOutSlowInEasing),
                    ) { it / 18 }
            },
        ) {
            composable(TopLevelDestination.HOME.route) {
                HomeScreen(
                    saves = saves,
                    collections = collections,
                    library = library,
                    preferences = preferences,
                    onLayoutChange = viewModel::setHomeLayout,
                    onSortChange = viewModel::setHomeSort,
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
                    onSetCollectionFavourite = viewModel::setCollectionFavourite,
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
                    onCustomAccentSelected = onCustomAccentSelected,
                    onFontSizeSelected = onFontSizeSelected,
                    aiViewModel = aiViewModel,
                    viewModel = viewModel,
                    archivedCount = archivedSaves.size,
                    onOpenArchive = {
                        navController.navigate(ARCHIVE_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                    onOpenTrash = {
                        navController.navigate(TRASH_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                    onOpenQueue = {
                        navController.navigate(QUEUE_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(ARCHIVE_ROUTE) {
                ArchiveScreen(
                    archivedSaves = archivedSaves,
                    onBack = { navController.popBackStack() },
                    onRestore = viewModel::restoreSave,
                    onDelete = { id -> viewModel.deleteSaves(listOf(id)) },
                )
            }
            composable(TRASH_ROUTE) {
                TrashScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(QUEUE_ROUTE) {
                QueueScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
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
                route = SAVE_ROUTE,
                arguments = listOf(navArgument("saveId") { type = NavType.StringType }),
            ) { entry ->
                val saveId = entry.arguments?.getString("saveId").orEmpty()
                SaveDetailScreen(
                    saveId = saveId,
                    saves = saves + archivedSaves,
                    collections = collections,
                    entities = entities,
                    viewModel = viewModel,
                    videoLoading = saveId in videoLoading,
                    videoError = videoErrors[saveId],
                    onEnsureVideo = viewModel::ensureVideo,
                    onRetryVideo = viewModel::retryVideo,
                    onBack = { navController.popBackStack() },
                    onOpenEntity = { key ->
                        navController.navigate(entityRoute(key)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenViewer = { save, page ->
                        navController.navigate(viewerRoute(save.id, page)) {
                            launchSingleTop = true
                        }
                    },
                    onReanalyze = viewModel::reanalyzeSave,
                    onArchive = { id ->
                        viewModel.archiveSave(id)
                        navController.popBackStack()
                    },
                    onDelete = { id ->
                        viewModel.deleteSaves(listOf(id))
                        navController.popBackStack()
                    },
                    onUpdateSave = viewModel::updateSave,
                    onMoveSave = { id, collectionId -> viewModel.moveSaves(listOf(id), collectionId) },
                )
            }
            composable(
                route = ENTITY_ROUTE,
                arguments = listOf(navArgument("entityKey") { type = NavType.StringType }),
            ) { entry ->
                val entityKey = entry.arguments?.getString("entityKey").orEmpty()
                EntityPageScreen(
                    entityKey = entityKey,
                    saves = saves,
                    entities = entities,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenSave = { save ->
                        navController.navigate(saveRoute(save.id)) {
                            launchSingleTop = true
                        }
                    },
                    onPickCandidate = viewModel::pickEntityCandidate,
                    onRetry = viewModel::retryEntityLookup,
                )
            }
            composable(
                route = VIEWER_ROUTE,
                arguments = listOf(
                    navArgument("saveId") { type = NavType.StringType },
                    navArgument("page") {
                        type = NavType.IntType
                        defaultValue = 0
                    },
                ),
            ) { entry ->
                val saveId = entry.arguments?.getString("saveId").orEmpty()
                val page = entry.arguments?.getInt("page") ?: 0
                ViewerScreen(
                    saveId = saveId,
                    saves = saves,
                    onBack = { navController.popBackStack() },
                    initialPage = page,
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
                    .padding(horizontal = StashSpacing.xl, vertical = StashSpacing.sm),
            )
        }
    }
}
