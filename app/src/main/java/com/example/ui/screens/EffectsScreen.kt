package com.example.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.FiveBandEqualizer
import com.example.model.AudioFxParams
import com.example.model.EQ_LABELS
import com.example.model.EqPreset
import com.example.model.StudioUiState
import com.example.model.VisualizerSnapshot
import com.example.ui.components.MiniSpectrumStrip
import com.example.ui.components.StudioBrandHeader
import com.example.ui.components.StudioLabeledSlider
import java.util.Locale

@Composable
fun EffectsScreen(
    uiState: StudioUiState,
    visualizerSnapshot: VisualizerSnapshot,
    onSelectPreset: (EqPreset) -> Unit,
    onSetEqBand: (Int, Float) -> Unit,
    onUpdateFx: ((AudioFxParams) -> AudioFxParams) -> Unit,
    onResetFx: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fx = uiState.fxParams
    val palette = uiState.visualizerPalette
    val curveDb = remember(fx.eqGainsDb, uiState.sampleRate) {
        FiveBandEqualizer.computeCurveDb(fx.eqGainsDb, uiState.sampleRate, points = 72)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        StudioBrandHeader(
            title = "Mixer FX",
            subtitle = "5-BAND EQ • ${fx.presetName.uppercase(Locale.US)}",
            trailing = {
                IconButton(
                    onClick = onResetFx,
                    modifier = Modifier.testTag("reset_fx_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = "Reset FX",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(24.dp)
                    )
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
            // EQ Frequency Response Curve + Live Mini Spectrum
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(22.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Frequency Response Curve",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "+12 / -12 dB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    EqResponseCurveCanvas(
                        curveDb = curveDb,
                        primaryColor = palette.primary,
                        secondaryColor = palette.secondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(112.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    MiniSpectrumStrip(
                        snapshot = visualizerSnapshot,
                        palette = palette,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                    )
                }
            }

            // One-Tap EQ Presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EqPreset.entries.forEach { preset ->
                    val selected = fx.presetName == preset.label
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPreset(preset) },
                        label = {
                            Text(preset.label, style = MaterialTheme.typography.labelLarge)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.secondary.copy(alpha = 0.2f),
                            selectedLabelColor = palette.secondary,
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        modifier = Modifier.testTag("eq_preset_${preset.name.lowercase()}")
                    )
                }
            }

            // 5-Band Vertical Parametric Equalizer Faders
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(22.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Parametric Bands",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    EQ_LABELS.forEachIndexed { idx, hzLabel ->
                        val gain = fx.eqGainsDb.getOrElse(idx) { 0f }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = hzLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(50.dp)
                            )
                            Slider(
                                value = gain,
                                onValueChange = { onSetEqBand(idx, it) },
                                valueRange = -12f..12f,
                                colors = SliderDefaults.colors(
                                    thumbColor = if (gain >= 0f) palette.primary else palette.tertiary,
                                    activeTrackColor = if (gain >= 0f) palette.primary else palette.tertiary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("eq_slider_$idx")
                            )
                            Text(
                                text = String.format(Locale.US, "%+.1fdB", gain),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = when {
                                    gain > 0.2f -> palette.primary
                                    gain < -0.2f -> palette.tertiary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.width(52.dp)
                            )
                        }
                    }
                }
            }

            // Spatial & Mastering FX Rack
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(22.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Studio Mastering FX",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    StudioLabeledSlider(
                        label = "Bass Punch",
                        valueText = String.format(Locale.US, "%.0f%%", fx.bassPunch * 100f),
                        value = fx.bassPunch,
                        valueRange = 0f..1f,
                        onValueChange = { v -> onUpdateFx { it.copy(bassPunch = v) } },
                        accentColor = palette.tertiary,
                        testTag = "bass_punch_slider"
                    )
                    StudioLabeledSlider(
                        label = "Echo Mix",
                        valueText = String.format(Locale.US, "%.0f%%", fx.echoMix * 100f),
                        value = fx.echoMix,
                        valueRange = 0f..0.7f,
                        onValueChange = { v -> onUpdateFx { it.copy(echoMix = v) } },
                        accentColor = palette.primary,
                        testTag = "echo_mix_slider"
                    )
                    StudioLabeledSlider(
                        label = "Echo Delay Time",
                        valueText = "${fx.echoDelayMs.toInt()} ms",
                        value = fx.echoDelayMs,
                        valueRange = 100f..480f,
                        onValueChange = { v -> onUpdateFx { it.copy(echoDelayMs = v) } },
                        accentColor = palette.primary,
                        testTag = "echo_delay_slider"
                    )
                    val panLabel = when {
                        fx.pan < -0.08f -> String.format(Locale.US, "L %.0f%%", -fx.pan * 100f)
                        fx.pan > 0.08f -> String.format(Locale.US, "R %.0f%%", fx.pan * 100f)
                        else -> "CENTER"
                    }
                    StudioLabeledSlider(
                        label = "Stereo Balance (L / R)",
                        valueText = panLabel,
                        value = fx.pan,
                        valueRange = -1f..1f,
                        onValueChange = { v -> onUpdateFx { it.copy(pan = v) } },
                        accentColor = palette.secondary,
                        testTag = "pan_slider"
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun EqResponseCurveCanvas(
    curveDb: List<Float>,
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
    ) {
        if (curveDb.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val cy = h / 2f

        // Horizontal dB reference grid lines (+6, 0, -6)
        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            drawLine(
                color = Color.White.copy(alpha = if (frac == 0.5f) 0.16f else 0.06f),
                start = Offset(0f, h * frac),
                end = Offset(w, h * frac),
                strokeWidth = 1.2f
            )
        }

        val linePath = Path()
        val fillPath = Path()
        val stepX = w / (curveDb.size - 1)

        for (i in curveDb.indices) {
            val x = i * stepX
            val norm = (curveDb[i] / 16f).coerceIn(-1f, 1f)
            val y = cy - norm * (h * 0.44f)
            if (i == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, cy)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, cy)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(primaryColor.copy(alpha = 0.28f), Color.Transparent),
                startY = 0f,
                endY = h
            )
        )
        drawPath(
            path = linePath,
            brush = Brush.horizontalGradient(listOf(primaryColor, secondaryColor)),
            style = Stroke(width = 4f, cap = StrokeCap.Round)
        )
    }
}
