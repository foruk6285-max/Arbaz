package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.StudioUiState
import com.example.model.VisualizerMode
import com.example.model.VisualizerPalette
import com.example.model.VisualizerSnapshot
import com.example.ui.components.StudioBrandHeader
import com.example.ui.components.StudioLabeledSlider
import com.example.ui.components.StudioTransportBar
import com.example.ui.components.VisualizerCanvas
import java.util.Locale

@Composable
fun VisualizerScreen(
    uiState: StudioUiState,
    visualizerSnapshot: VisualizerSnapshot,
    onTogglePlay: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleLoop: () -> Unit,
    onSelectMode: (VisualizerMode) -> Unit,
    onSelectPalette: (VisualizerPalette) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onToggleCover: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onExitFullscreen: () -> Unit,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showTunePanel by remember { mutableStateOf(false) }

    if (uiState.isFullscreenVisualizer) {
        BackHandler(onBack = onExitFullscreen)
        FullscreenVisualizerStage(
            uiState = uiState,
            snapshot = visualizerSnapshot,
            onTogglePlay = onTogglePlay,
            onExitFullscreen = onExitFullscreen,
            onSelectMode = onSelectMode,
            modifier = modifier
        )
        return
    }

    val palette = uiState.visualizerPalette
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        StudioBrandHeader(
            title = "PulseWave",
            subtitle = "LIVE FFT VISUALIZER",
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onImportClick,
                        modifier = Modifier.testTag("visualizer_import_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FileUpload,
                            contentDescription = stringResource(R.string.action_import_audio),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier.testTag("visualizer_fullscreen_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = stringResource(R.string.action_fullscreen),
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Main Neon Visualizer Stage Card
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(318.dp)
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                palette.primary.copy(alpha = 0.45f),
                                Color.White.copy(alpha = 0.08f),
                                palette.tertiary.copy(alpha = 0.35f)
                            )
                        ),
                        shape = RoundedCornerShape(28.dp)
                    )
                    .clickable(onClick = onToggleFullscreen)
                    .testTag("visualizer_stage_card")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    VisualizerCanvas(
                        snapshot = visualizerSnapshot,
                        mode = uiState.visualizerMode,
                        palette = palette,
                        isPlaying = uiState.isPlaying,
                        coverResId = uiState.currentTrack?.coverResId,
                        showCoverInOrbital = uiState.showCoverInVisualizer,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Top live frequency energy telemetry pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color.Black.copy(alpha = 0.52f)
                        ) {
                            Text(
                                text = uiState.visualizerMode.subtitle.uppercase(Locale.US),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EnergyPill("LOW", visualizerSnapshot.bassEnergy, palette.tertiary)
                            EnergyPill("MID", visualizerSnapshot.midEnergy, palette.primary)
                            EnergyPill("HI", visualizerSnapshot.trebleEnergy, palette.secondary)
                        }
                    }

                    // Bottom track info strip overlaid cleanly inside stage
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                                )
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.currentTrack?.title ?: "No Track Loaded",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = buildString {
                                append(uiState.currentTrack?.artist ?: "PulseWave")
                                uiState.currentTrack?.bpm?.let { append(" • $it BPM") }
                                if (uiState.editHistoryLabel != "Original") {
                                    append(" • ${uiState.editHistoryLabel}")
                                }
                            }
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (uiState.fxParams.speed != 1.0f) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.secondary.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%.2fx", uiState.fxParams.speed),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.secondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Visualizer Mode Selector Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VisualizerMode.entries.forEach { mode ->
                    val selected = uiState.visualizerMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectMode(mode) },
                        label = {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.primary.copy(alpha = 0.18f),
                            selectedLabelColor = palette.primary,
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            selectedBorderColor = palette.primary,
                            borderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.testTag("mode_chip_${mode.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Palette Color Swatches + Tune Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VisualizerPalette.entries.forEach { p ->
                        val active = uiState.visualizerPalette == p
                        Surface(
                            onClick = { onSelectPalette(p) },
                            shape = RoundedCornerShape(99.dp),
                            color = if (active) p.primary.copy(alpha = 0.18f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) p.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(99.dp)
                                )
                                .testTag("palette_chip_${p.name.lowercase()}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(p.primary, p.tertiary)))
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = p.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) p.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = { showTunePanel = !showTunePanel },
                    modifier = Modifier.testTag("visualizer_tune_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Visualizer settings",
                        tint = if (showTunePanel) palette.secondary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(
                visible = showTunePanel,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        StudioLabeledSlider(
                            label = "Reactivity Sensitivity",
                            valueText = String.format(Locale.US, "%.0f%%", uiState.visualizerSensitivity * 100f),
                            value = uiState.visualizerSensitivity,
                            valueRange = 0.4f..2.2f,
                            onValueChange = onSensitivityChange,
                            accentColor = palette.primary,
                            testTag = "sensitivity_slider"
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Show Cover Art in Orbital",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FilterChip(
                                selected = uiState.showCoverInVisualizer,
                                onClick = onToggleCover,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Album,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(if (uiState.showCoverInVisualizer) "Visible" else "Hidden") },
                                modifier = Modifier.testTag("toggle_cover_chip")
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Primary Playback Transport Console
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(24.dp)
                    )
            ) {
                StudioTransportBar(
                    isPlaying = uiState.isPlaying,
                    isLooping = uiState.isLooping,
                    positionMs = uiState.positionMs,
                    durationMs = uiState.durationMs,
                    onSeekFraction = onSeekFraction,
                    onTogglePlay = onTogglePlay,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onToggleLoop = onToggleLoop,
                    modifier = Modifier.padding(vertical = 14.dp)
                )
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun EnergyPill(label: String, level: Float, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.Black.copy(alpha = 0.56f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.3f + level.coerceIn(0f, 1f) * 0.7f))
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun FullscreenVisualizerStage(
    uiState: StudioUiState,
    snapshot: VisualizerSnapshot,
    onTogglePlay: () -> Unit,
    onExitFullscreen: () -> Unit,
    onSelectMode: (VisualizerMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = uiState.visualizerPalette
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(onClick = onTogglePlay)
    ) {
        VisualizerCanvas(
            snapshot = snapshot,
            mode = uiState.visualizerMode,
            palette = palette,
            isPlaying = uiState.isPlaying,
            coverResId = uiState.currentTrack?.coverResId,
            showCoverInOrbital = uiState.showCoverInVisualizer,
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = uiState.currentTrack?.title ?: "PulseWave",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (uiState.isPlaying) "Tap anywhere to pause" else "Tap anywhere to play",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.primary
                )
            }
            IconButton(
                onClick = onExitFullscreen,
                modifier = Modifier.testTag("exit_fullscreen_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloseFullscreen,
                    contentDescription = "Exit fullscreen",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp, start = 16.dp, end = 16.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VisualizerMode.entries.forEach { mode ->
                val selected = uiState.visualizerMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { onSelectMode(mode) },
                    label = { Text(mode.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.primary.copy(alpha = 0.24f),
                        selectedLabelColor = palette.primary,
                        containerColor = Color.Black.copy(alpha = 0.55f),
                        labelColor = Color.White.copy(alpha = 0.8f)
                    )
                )
            }
        }
    }
}
