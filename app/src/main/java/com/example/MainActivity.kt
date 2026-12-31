package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.StudioTab
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.EffectsScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.VisualizerScreen
import com.example.ui.theme.PulseWaveTheme
import com.example.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    private val studioViewModel: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PulseWaveTheme {
                PulseWaveApp(viewModel = studioViewModel)
            }
        }
    }
}

@Composable
private fun PulseWaveApp(viewModel: StudioViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val visualizerSnapshot by viewModel.visualizerState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAudioUri(uri)
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    if (uiState.currentTab != StudioTab.VISUALIZER && !uiState.isFullscreenVisualizer) {
        BackHandler { viewModel.selectTab(StudioTab.VISUALIZER) }
    }

    val openAudioPicker = {
        audioPickerLauncher.launch(arrayOf("audio/*"))
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 700.dp && !uiState.isFullscreenVisualizer

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        actionColor = MaterialTheme.colorScheme.primary
                    )
                }
            },
            bottomBar = {
                if (!useRail && !uiState.isFullscreenVisualizer) {
                    PulseWaveBottomBar(
                        currentTab = uiState.currentTab,
                        onSelectTab = viewModel::selectTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    PulseWaveNavRail(
                        currentTab = uiState.currentTab,
                        onSelectTab = viewModel::selectTab
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (uiState.currentTab) {
                        StudioTab.VISUALIZER -> VisualizerScreen(
                            uiState = uiState,
                            visualizerSnapshot = visualizerSnapshot,
                            onTogglePlay = viewModel::togglePlayPause,
                            onSeekFraction = viewModel::seekToFraction,
                            onPrevious = viewModel::skipPrevious,
                            onNext = viewModel::skipNext,
                            onToggleLoop = viewModel::toggleLoop,
                            onSelectMode = viewModel::setVisualizerMode,
                            onSelectPalette = viewModel::setVisualizerPalette,
                            onSensitivityChange = viewModel::setVisualizerSensitivity,
                            onToggleCover = viewModel::toggleCoverInVisualizer,
                            onToggleFullscreen = viewModel::toggleFullscreenVisualizer,
                            onExitFullscreen = viewModel::exitFullscreenVisualizer,
                            onImportClick = openAudioPicker
                        )
                        StudioTab.EDITOR -> EditorScreen(
                            uiState = uiState,
                            visualizerSnapshot = visualizerSnapshot,
                            onTogglePlay = viewModel::togglePlayPause,
                            onSeekFraction = viewModel::seekToFraction,
                            onTrimChange = viewModel::updateTrimRange,
                            onResetTrim = viewModel::resetTrim,
                            onZoomChange = viewModel::setWaveformZoom,
                            onTrimCrop = viewModel::applyTrimCrop,
                            onCutSelection = viewModel::applyCutSelection,
                            onReverse = viewModel::applyReverse,
                            onNormalize = viewModel::applyNormalize,
                            onUndo = viewModel::undoEdit,
                            onRedo = viewModel::redoEdit,
                            onUpdateFx = viewModel::updateFx,
                            onExportWav = viewModel::exportCurrentMix
                        )
                        StudioTab.EFFECTS -> EffectsScreen(
                            uiState = uiState,
                            visualizerSnapshot = visualizerSnapshot,
                            onSelectPreset = viewModel::applyEqPreset,
                            onSetEqBand = viewModel::setEqBand,
                            onUpdateFx = viewModel::updateFx,
                            onResetFx = viewModel::resetAllFx
                        )
                        StudioTab.LIBRARY -> LibraryScreen(
                            uiState = uiState,
                            onImportAudio = openAudioPicker,
                            onSelectDemo = { track ->
                                viewModel.loadDemoTrack(track, autoPlay = true)
                                viewModel.selectTab(StudioTab.VISUALIZER)
                            },
                            onOpenExport = { track, openEditor ->
                                viewModel.loadExportedTrack(track, autoPlay = true, openEditor = openEditor)
                                if (!openEditor) viewModel.selectTab(StudioTab.VISUALIZER)
                            },
                            onSaveToMusic = viewModel::saveExportToDeviceMusic,
                            onShareExport = { track ->
                                viewModel.buildShareIntent(track)?.let { intent ->
                                    context.startActivity(Intent.createChooser(intent, "Share Audio Mix"))
                                }
                            },
                            onDeleteExport = viewModel::deleteExportedTrack
                        )
                    }

                    // Non-blocking loading overlay while synthesizing/decoding audio
                    if (uiState.isLoadingTrack) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = uiState.loadingMessage.ifBlank { "Loading audio..." },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class NavItemSpec(
    val tab: StudioTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val navItems = listOf(
    NavItemSpec(StudioTab.VISUALIZER, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    NavItemSpec(StudioTab.EDITOR, Icons.Rounded.Waves, Icons.Outlined.Waves),
    NavItemSpec(StudioTab.EFFECTS, Icons.Rounded.Tune, Icons.Outlined.Tune),
    NavItemSpec(StudioTab.LIBRARY, Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic)
)

@Composable
private fun PulseWaveBottomBar(
    currentTab: StudioTab,
    onSelectTab: (StudioTab) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        navItems.forEach { item ->
            val selected = currentTab == item.tab
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(item.tab) },
                icon = {
                    Icon(
                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.tab.label
                    )
                },
                label = {
                    Text(
                        text = item.tab.label,
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun PulseWaveNavRail(
    currentTab: StudioTab,
    onSelectTab: (StudioTab) -> Unit
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxHeight()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Spacer(Modifier.height(16.dp))
        navItems.forEach { item ->
            val selected = currentTab == item.tab
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(item.tab) },
                icon = {
                    Icon(
                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.tab.label
                    )
                },
                label = { Text(item.tab.label) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}
