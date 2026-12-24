package dev.pixelslim.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.pixelslim.ui.screens.batch.BatchCompressionScreen
import dev.pixelslim.ui.screens.comparison.ComparisonScreen
import dev.pixelslim.ui.screens.editor.CompressionEditorScreen
import dev.pixelslim.ui.screens.history.HistoryScreen
import dev.pixelslim.ui.screens.home.HomeScreen
import dev.pixelslim.ui.screens.metadata.MetadataEditorScreen
import dev.pixelslim.ui.screens.select.ImageSelectionScreen
import dev.pixelslim.ui.screens.settings.SettingsScreen
import dev.pixelslim.ui.screens.settings.SettingsViewModel

@Composable
fun PixelSlimNavHost(
    settingsViewModel: SettingsViewModel,
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in AppRoutes.bottomBarRoutes

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(220)) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(180)) + fadeOut(),
            ) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { destination ->
                        val selected = currentRoute == destination.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(destination.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                    contentDescription = destination.label,
                                )
                            },
                            label = { Text(destination.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppRoutes.HOME,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            enterTransition = {
                fadeIn(tween(200)) + slideInHorizontally(tween(220)) { it / 10 }
            },
            exitTransition = {
                fadeOut(tween(180))
            },
            popEnterTransition = {
                fadeIn(tween(200))
            },
            popExitTransition = {
                fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { it / 10 }
            },
        ) {
            // 1. Home Dashboard
            composable(AppRoutes.HOME) {
                HomeScreen(
                    onCompressSingleClick = {
                        navController.navigate(AppRoutes.select(mode = AppRoutes.MODE_SINGLE))
                    },
                    onBatchOptimizeClick = {
                        navController.navigate(AppRoutes.select(mode = AppRoutes.MODE_BATCH))
                    },
                    onPresetClick = { presetId ->
                        navController.navigate(
                            AppRoutes.select(mode = AppRoutes.MODE_SINGLE, presetId = presetId)
                        )
                    },
                    onRecordClick = { recordId ->
                        navController.navigate(AppRoutes.comparison(recordId))
                    },
                    onViewAllHistoryClick = {
                        navController.navigate(AppRoutes.HISTORY) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenSettingsClick = {
                        navController.navigate(AppRoutes.SETTINGS) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }

            // 2. Image Selection (Single / Batch)
            composable(
                route = AppRoutes.SELECT_PATTERN,
                arguments = listOf(
                    navArgument(AppRoutes.ARG_MODE) {
                        type = NavType.StringType
                        defaultValue = AppRoutes.MODE_SINGLE
                    },
                    navArgument(AppRoutes.ARG_PRESET) {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) {
                ImageSelectionScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenEditor = { imageId, presetId ->
                        navController.navigate(AppRoutes.editor(imageId, presetId))
                    },
                    onOpenBatch = {
                        navController.navigate(AppRoutes.BATCH)
                    },
                )
            }

            // 3. Compression Editor
            composable(
                route = AppRoutes.EDITOR_PATTERN,
                arguments = listOf(
                    navArgument(AppRoutes.ARG_IMAGE_ID) {
                        type = NavType.StringType
                    },
                    navArgument(AppRoutes.ARG_PRESET) {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) {
                CompressionEditorScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onEditMetadata = { imageId ->
                        navController.navigate(AppRoutes.metadata(imageId))
                    },
                    onCompressionComplete = { recordId ->
                        navController.navigate(AppRoutes.comparison(recordId))
                    },
                )
            }

            // 4. Batch Compression
            composable(AppRoutes.BATCH) {
                BatchCompressionScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onAddMoreClick = {
                        navController.navigate(AppRoutes.select(mode = AppRoutes.MODE_BATCH))
                    },
                    onInspectResult = { recordId ->
                        navController.navigate(AppRoutes.comparison(recordId))
                    },
                    onViewHistory = {
                        navController.navigate(AppRoutes.HISTORY) {
                            popUpTo(AppRoutes.HOME) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                )
            }

            // 5. Before / After Comparison
            composable(
                route = AppRoutes.COMPARISON_PATTERN,
                arguments = listOf(
                    navArgument(AppRoutes.ARG_RECORD_ID) {
                        type = NavType.StringType
                    },
                ),
            ) {
                ComparisonScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onEditMetadata = { imageId ->
                        navController.navigate(AppRoutes.metadata(imageId))
                    },
                    onRecompress = { imageId ->
                        navController.navigate(AppRoutes.editor(imageId))
                    },
                    onDoneHome = {
                        navController.navigate(AppRoutes.HOME) {
                            popUpTo(AppRoutes.HOME) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                )
            }

            // 6. Metadata Editor
            composable(
                route = AppRoutes.METADATA_PATTERN,
                arguments = listOf(
                    navArgument(AppRoutes.ARG_IMAGE_ID) {
                        type = NavType.StringType
                    },
                ),
            ) {
                MetadataEditorScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }

            // 7. Compression History
            composable(AppRoutes.HISTORY) {
                HistoryScreen(
                    onRecordClick = { recordId ->
                        navController.navigate(AppRoutes.comparison(recordId))
                    },
                    onStartCompressingClick = {
                        navController.navigate(AppRoutes.select(mode = AppRoutes.MODE_SINGLE))
                    },
                )
            }

            // 8. Settings and About
            composable(AppRoutes.SETTINGS) {
                SettingsScreen(viewModel = settingsViewModel)
            }
        }
    }
}
