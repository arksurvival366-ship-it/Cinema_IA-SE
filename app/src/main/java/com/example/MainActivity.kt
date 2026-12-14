package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.VoxLivreViewModel
import com.example.ui.components.MiniPlayerBar
import com.example.ui.navigation.LibraryRoute
import com.example.ui.navigation.StudioRoute
import com.example.ui.navigation.VoicesRoute
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.VoicesScreen
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.BurnishedGoldDark
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.VoxLivreTheme
import com.example.ui.theme.WarmIvory
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VoxLivreTheme {
                VoxLivreApp()
            }
        }
    }
}

private data class NavDestinationItem(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

@Composable
fun VoxLivreApp(
    viewModel: VoxLivreViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val studioState by viewModel.studioState.collectAsStateWithLifecycle()
    val voicesState by viewModel.voicesState.collectAsStateWithLifecycle()
    val libraryBooks by viewModel.libraryBooks.collectAsStateWithLifecycle()
    val serverStatus by viewModel.serverStatus.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()

    val navItems = remember {
        listOf(
            NavDestinationItem(
                route = StudioRoute,
                label = "Studio AAC",
                selectedIcon = Icons.Filled.GraphicEq,
                unselectedIcon = Icons.Outlined.GraphicEq,
                tag = "nav_studio"
            ),
            NavDestinationItem(
                route = VoicesRoute,
                label = "Voix Duo",
                selectedIcon = Icons.Filled.RecordVoiceOver,
                unselectedIcon = Icons.Outlined.RecordVoiceOver,
                tag = "nav_voices"
            ),
            NavDestinationItem(
                route = LibraryRoute,
                label = "Bibliothèque",
                selectedIcon = Icons.Filled.LibraryBooks,
                unselectedIcon = Icons.Outlined.LibraryBooks,
                tag = "nav_library"
            )
        )
    }

    val navigateTo: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    Column {
                        MiniPlayerBar(
                            playback = playbackState,
                            onTogglePlayPause = {
                                if (playbackState.isPlaying) {
                                    viewModel.playerController.pause()
                                } else {
                                    viewModel.playerController.resume()
                                }
                            },
                            onSkipBack = { viewModel.playerController.skipBy(-10_000L) },
                            onSkipForward = { viewModel.playerController.skipBy(10_000L) },
                            onCycleSpeed = { viewModel.playerController.cycleSpeed() },
                            onStop = { viewModel.playerController.stop() }
                        )
                        NavigationBar(
                            containerColor = StudioSurface,
                            contentColor = WarmIvory
                        ) {
                            navItems.forEach { item ->
                                val selected = when (item.route) {
                                    is StudioRoute -> currentDestination?.hasRoute<StudioRoute>() == true
                                    is VoicesRoute -> currentDestination?.hasRoute<VoicesRoute>() == true
                                    is LibraryRoute -> currentDestination?.hasRoute<LibraryRoute>() == true
                                    else -> false
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(item.route) },
                                    icon = {
                                        if (item.route is LibraryRoute && libraryBooks.isNotEmpty()) {
                                            BadgedBox(
                                                badge = {
                                                    Badge { Text("${libraryBooks.size}") }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = item.label
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        }
                                    },
                                    label = { Text(item.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = BurnishedGold,
                                        selectedTextColor = BurnishedGold,
                                        indicatorColor = BurnishedGoldDark,
                                        unselectedIconColor = MutedSlate,
                                        unselectedTextColor = MutedSlate
                                    ),
                                    modifier = Modifier.testTag(item.tag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = StudioSurface,
                        contentColor = WarmIvory
                    ) {
                        navItems.forEach { item ->
                            val selected = when (item.route) {
                                is StudioRoute -> currentDestination?.hasRoute<StudioRoute>() == true
                                is VoicesRoute -> currentDestination?.hasRoute<VoicesRoute>() == true
                                is LibraryRoute -> currentDestination?.hasRoute<LibraryRoute>() == true
                                else -> false
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = BurnishedGold,
                                    selectedTextColor = BurnishedGold,
                                    indicatorColor = BurnishedGoldDark,
                                    unselectedIconColor = MutedSlate,
                                    unselectedTextColor = MutedSlate
                                ),
                                modifier = Modifier.testTag(item.tag)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    if (useRail) {
                        MiniPlayerBar(
                            playback = playbackState,
                            onTogglePlayPause = {
                                if (playbackState.isPlaying) {
                                    viewModel.playerController.pause()
                                } else {
                                    viewModel.playerController.resume()
                                }
                            },
                            onSkipBack = { viewModel.playerController.skipBy(-10_000L) },
                            onSkipForward = { viewModel.playerController.skipBy(10_000L) },
                            onCycleSpeed = { viewModel.playerController.cycleSpeed() },
                            onStop = { viewModel.playerController.stop() }
                        )
                    }

                    NavHost(
                        navController = navController,
                        startDestination = StudioRoute,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable<StudioRoute> {
                            StudioScreen(
                                uiState = studioState,
                                playback = playbackState,
                                onSelectUri = viewModel::selectSourceUri,
                                onGenerateDemoAac = viewModel::generateAndLoadDemoAac,
                                onPreviewSource = viewModel::previewSelectedSource,
                                onTitleChange = viewModel::updateTitle,
                                onAuthorChange = viewModel::updateAuthor,
                                onNoiseLevelChange = viewModel::updateNoiseSuppression,
                                onExpressionModeChange = viewModel::updateExpressionMode,
                                onBitrateChange = viewModel::updateBitrate,
                                onAutoChapterToggle = viewModel::toggleAutoChaptering,
                                onConvertClick = viewModel::convertAacToAudiobookMp3,
                                onPlayBook = viewModel.playerController::togglePlayBook,
                                getExternalUrl = viewModel::getExternalDownloadUrl,
                                getShareUri = viewModel::getShareUri,
                                onExportDownloads = { book ->
                                    viewModel.exportToDownloads(book) { path ->
                                        showMessage(
                                            if (path.isNotBlank()) "Enregistré dans Téléchargements/VoxLivre"
                                            else "Impossible d'exporter vers Téléchargements"
                                        )
                                    }
                                },
                                onShowMessage = showMessage
                            )
                        }

                        composable<VoicesRoute> {
                            VoicesScreen(
                                uiState = voicesState,
                                onTitleChange = viewModel::updateVoicesBookTitle,
                                onAuthorChange = viewModel::updateVoicesAuthor,
                                onBitrateChange = viewModel::updateVoicesBitrate,
                                onUpdateLine = viewModel::updateDialogueLine,
                                onAddLine = viewModel::addDialogueLine,
                                onRemoveLine = viewModel::removeDialogueLine,
                                onImportBulkText = viewModel::importBulkDialogueText,
                                onPreviewLine = viewModel::previewDialogueLine,
                                onSynthesizeClick = viewModel::synthesizeMultiVoiceAudiobook,
                                onPlayBook = viewModel.playerController::togglePlayBook,
                                getExternalUrl = viewModel::getExternalDownloadUrl,
                                getShareUri = viewModel::getShareUri,
                                onExportDownloads = { book ->
                                    viewModel.exportToDownloads(book) { path ->
                                        showMessage(
                                            if (path.isNotBlank()) "Enregistré dans Téléchargements/VoxLivre"
                                            else "Impossible d'exporter vers Téléchargements"
                                        )
                                    }
                                },
                                onShowMessage = showMessage
                            )
                        }

                        composable<LibraryRoute> {
                            LibraryScreen(
                                books = libraryBooks,
                                serverStatus = serverStatus,
                                playback = playbackState,
                                onTogglePlay = viewModel.playerController::togglePlayBook,
                                onSeekBookTo = { book, ms ->
                                    if (playbackState.activeBookId != book.id) {
                                        viewModel.playerController.togglePlayBook(book)
                                    }
                                    viewModel.playerController.seekTo(ms)
                                },
                                onDeleteBook = viewModel::deleteAudiobook,
                                getExternalUrl = viewModel::getExternalDownloadUrl,
                                getCatalogUrl = viewModel::getCatalogUrl,
                                getShareUri = viewModel::getShareUri,
                                onExportDownloads = { book ->
                                    viewModel.exportToDownloads(book) { path ->
                                        showMessage(
                                            if (path.isNotBlank()) "Enregistré dans Téléchargements/VoxLivre"
                                            else "Impossible d'exporter vers Téléchargements"
                                        )
                                    }
                                },
                                onNavigateToStudio = { navigateTo(StudioRoute) },
                                onShowMessage = showMessage
                            )
                        }
                    }
                }
            }
        }
    }
}
