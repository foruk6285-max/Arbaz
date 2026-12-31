package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AudioFxParams
import com.example.model.StudioUiState
import com.example.model.VisualizerSnapshot
import com.example.ui.components.StudioBrandHeader
import com.example.ui.components.StudioLabeledSlider
import com.example.ui.components.StudioVuMeter
import com.example.ui.components.WaveformTimeline
import com.example.viewmodel.formatTimeMs
import java.util.Locale

@Composable
fun EditorScreen(
    uiState: StudioUiState,
    visualizerSnapshot: VisualizerSnapshot,
    onTogglePlay: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onTrimChange: (Float, Float) -> Unit,
    onResetTrim: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onTrimCrop: () -> Unit,
    onCutSelection: () -> Unit,
    onReverse: () -> Unit,
    onNormalize: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onUpdateFx: ((AudioFxParams) -> AudioFxParams) -> Unit,
    onExportWav: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showExportDialog by remember { mutableStateOf(false) }

    val durationMs = uiState.durationMs.coerceAtLeast(1L)
    val playheadFrac = (uiState.positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    val trimStartMs = (uiState.trimStartFraction * durationMs).toLong()
    val trimEndMs = (uiState.trimEndFraction * durationMs).toLong()
    val clipLenSec = ((trimEndMs - trimStartMs).coerceAtLeast(100L) / 1000f)

    val fadeInFrac = (uiState.fxParams.fadeInSec / clipLenSec).coerceIn(0f, 0.5f)
    val fadeOutFrac = (uiState.fxParams.fadeOutSec / clipLenSec).coerceIn(0f, 0.5f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        StudioBrandHeader(
            title = "Song Editor",
            subtitle = "${uiState.currentTrack?.title ?: "Studio"} • ${uiState.editHistoryLabel}",
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onUndo,
                        enabled = uiState.canUndo,
                        modifier = Modifier.testTag("editor_undo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = stringResource(R.string.action_undo),
                            tint = if (uiState.canUndo) MaterialTheme.colorScheme.onBackground
                            else MaterialTheme.colorScheme.outline
                        )
                    }
                    IconButton(
                        onClick = onRedo,
                        enabled = uiState.canRedo,
                        modifier = Modifier.testTag("editor_redo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Redo,
                            contentDescription = stringResource(R.string.action_redo),
                            tint = if (uiState.canRedo) MaterialTheme.colorScheme.onBackground
                            else MaterialTheme.colorScheme.outline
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Zoom & Quick Playback Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1f to "1x", 2f to "2x", 4f to "4x").forEach { (z, label) ->
                        val selected = uiState.waveformZoom == z
                        FilterChip(
                            selected = selected,
                            onClick = { onZoomChange(z) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("zoom_chip_$label")
                        )
                    }
                }

                Button(
                    onClick = onTogglePlay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("editor_play_button")
                ) {
                    Icon(
                        imageVector = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (uiState.isPlaying) "Pause" else "Preview")
                }
            }

            // Interactive Waveform Canvas
            WaveformTimeline(
                peaks = uiState.waveformPeaks,
                playheadFraction = playheadFrac,
                trimStartFraction = uiState.trimStartFraction,
                trimEndFraction = uiState.trimEndFraction,
                fadeInFraction = fadeInFrac,
                fadeOutFraction = fadeOutFrac,
                zoom = uiState.waveformZoom,
                onSeek = onSeekFraction,
                onTrimChange = onTrimChange,
                modifier = Modifier.border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(18.dp)
                )
            )

            // Live VU Meter + Clip Warning
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "VU",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                StudioVuMeter(
                    peakLevel = visualizerSnapshot.peakLevel,
                    isClipping = visualizerSnapshot.isClipping,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (visualizerSnapshot.isClipping) "CLIP" else "OK",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (visualizerSnapshot.isClipping) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.secondary
                )
            }

            // Timecode Readouts Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TimecodeColumn("IN", formatTimeMs(trimStartMs), MaterialTheme.colorScheme.tertiary)
                    TimecodeColumn("PLAYHEAD", formatTimeMs(uiState.positionMs), MaterialTheme.colorScheme.secondary)
                    TimecodeColumn("OUT", formatTimeMs(trimEndMs), MaterialTheme.colorScheme.tertiary)
                    TimecodeColumn("CLIP", formatTimeMs((trimEndMs - trimStartMs).coerceAtLeast(0L)), MaterialTheme.colorScheme.primary)
                }
            }

            // Editing Tools Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EditorActionPill("Trim", Icons.Rounded.Crop, onTrimCrop, "action_trim_btn")
                EditorActionPill("Cut", Icons.Rounded.ContentCut, onCutSelection, "action_cut_btn")
                EditorActionPill("Reverse", Icons.Rounded.SwapHoriz, onReverse, "action_reverse_btn")
                EditorActionPill("Normalize", Icons.Rounded.Equalizer, onNormalize, "action_normalize_btn")
                EditorActionPill("Reset Bounds", Icons.Rounded.Refresh, onResetTrim, "action_reset_trim_btn")
            }

            // Non-destructive Envelope & Tempo Studio Rack
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(20.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Fades, Speed & Gain",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    StudioLabeledSlider(
                        label = "Fade In",
                        valueText = String.format(Locale.US, "%.1fs", uiState.fxParams.fadeInSec),
                        value = uiState.fxParams.fadeInSec,
                        valueRange = 0f..5f,
                        onValueChange = { v -> onUpdateFx { it.copy(fadeInSec = v) } },
                        accentColor = MaterialTheme.colorScheme.secondary,
                        testTag = "fade_in_slider"
                    )
                    StudioLabeledSlider(
                        label = "Fade Out",
                        valueText = String.format(Locale.US, "%.1fs", uiState.fxParams.fadeOutSec),
                        value = uiState.fxParams.fadeOutSec,
                        valueRange = 0f..5f,
                        onValueChange = { v -> onUpdateFx { it.copy(fadeOutSec = v) } },
                        accentColor = MaterialTheme.colorScheme.secondary,
                        testTag = "fade_out_slider"
                    )
                    StudioLabeledSlider(
                        label = "Speed / Tempo",
                        valueText = String.format(Locale.US, "%.2fx", uiState.fxParams.speed),
                        value = uiState.fxParams.speed,
                        valueRange = 0.5f..2.0f,
                        onValueChange = { v -> onUpdateFx { it.copy(speed = v) } },
                        accentColor = MaterialTheme.colorScheme.primary,
                        testTag = "speed_slider"
                    )
                    StudioLabeledSlider(
                        label = "Volume Gain",
                        valueText = String.format(Locale.US, "%.0f%%", uiState.fxParams.masterGain * 100f),
                        value = uiState.fxParams.masterGain,
                        valueRange = 0f..2.0f,
                        onValueChange = { v -> onUpdateFx { it.copy(masterGain = v) } },
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        testTag = "gain_slider"
                    )
                }
            }

            // Export Mix CTA
            Button(
                onClick = { showExportDialog = true },
                enabled = !uiState.isExporting,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("export_wav_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (uiState.isExporting) "Rendering WAV..." else stringResource(R.string.action_export_wav),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (uiState.isExporting) {
                LinearProgressIndicator(
                    progress = { uiState.exportProgress },
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showExportDialog) {
        ExportWavDialog(
            defaultName = "${uiState.currentTrack?.title ?: "PulseWave"}_Edit",
            clipDurationMs = ((trimEndMs - trimStartMs) / uiState.fxParams.speed).toLong(),
            eqPreset = uiState.fxParams.presetName,
            sampleRate = uiState.sampleRate,
            onDismiss = { showExportDialog = false },
            onConfirm = { name ->
                showExportDialog = false
                onExportWav(name)
            }
        )
    }
}

@Composable
private fun TimecodeColumn(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = color
        )
    }
}

@Composable
private fun EditorActionPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ExportWavDialog(
    defaultName: String,
    clipDurationMs: Long,
    eqPreset: String,
    sampleRate: Int,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var trackName by remember { mutableStateOf(defaultName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                text = "Export Stereo WAV",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Renders trim bounds, fades, speed, 5-band EQ ($eqPreset), bass punch, and echo into a lossless 16-bit WAV file.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = trackName,
                    onValueChange = { trackName = it },
                    label = { Text("Output Track Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_name_input")
                )
                Text(
                    text = "Length: ${formatTimeMs(clipDurationMs)}  •  ${sampleRate / 1000.0} kHz  •  16-bit Stereo",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(trackName) },
                modifier = Modifier.testTag("confirm_export_button")
            ) {
                Text("Render & Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
