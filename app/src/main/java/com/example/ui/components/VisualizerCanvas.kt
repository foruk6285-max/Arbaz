package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.VisualizerMode
import com.example.model.VisualizerPalette
import com.example.model.VisualizerSnapshot
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * High-performance 60fps Jetpack Compose Canvas sound visualizer supporting
 * 5 distinct reactive studio modes driven by real-time Radix-2 FFT bins.
 */
@Composable
fun VisualizerCanvas(
    snapshot: VisualizerSnapshot,
    mode: VisualizerMode,
    palette: VisualizerPalette,
    isPlaying: Boolean,
    coverResId: Int?,
    showCoverInOrbital: Boolean,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            val pulse = snapshot.beatPulse

            // Reactive ambient radial glow behind visualizer
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primary.copy(alpha = 0.14f + pulse * 0.16f),
                        palette.tertiary.copy(alpha = 0.06f + snapshot.midEnergy * 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = min(w, h) * (0.48f + pulse * 0.08f)
                ),
                radius = min(w, h) * 0.65f,
                center = Offset(cx, cy)
            )

            when (mode) {
                VisualizerMode.SPECTRUM -> drawSpectrumBars(snapshot, palette)
                VisualizerMode.ORBITAL -> drawOrbitalRing(snapshot, palette)
                VisualizerMode.WAVE_SCOPE -> drawWaveScope(snapshot, palette)
                VisualizerMode.MIRROR_PULSE -> drawMirrorPulse(snapshot, palette)
                VisualizerMode.PARTICLE_AURA -> drawParticleAura(snapshot, palette)
            }
        }

        // Beat-reactive circular album art centerpiece inside Orbital mode
        if (mode == VisualizerMode.ORBITAL && showCoverInOrbital && coverResId != null) {
            val scale = 1f + snapshot.beatPulse * 0.07f + snapshot.bassEnergy * 0.04f
            val previewPainter = if (LocalInspectionMode.current) {
                painterResource(coverResId)
            } else {
                null
            }
            AsyncImage(
                model = coverResId,
                contentDescription = "Track cover artwork",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(134.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSpectrumBars(
    snapshot: VisualizerSnapshot,
    palette: VisualizerPalette
) {
    val barCount = 44
    val spec = snapshot.spectrum
    val peaks = snapshot.peakCaps
    val padX = size.width * 0.05f
    val usableW = size.width - padX * 2f
    val slotW = usableW / barCount
    val barW = slotW * 0.66f
    val baseY = size.height * 0.80f
    val maxBarH = size.height * 0.62f

    // Subtle baseline & reflection horizon
    drawLine(
        brush = Brush.horizontalGradient(
            listOf(Color.Transparent, palette.primary.copy(alpha = 0.45f), Color.Transparent)
        ),
        start = Offset(padX, baseY),
        end = Offset(size.width - padX, baseY),
        strokeWidth = 2f
    )

    val barBrush = Brush.verticalGradient(
        colors = listOf(palette.tertiary, palette.secondary, palette.primary),
        startY = baseY - maxBarH,
        endY = baseY
    )

    for (i in 0 until barCount) {
        val srcIdx = ((i.toFloat() / barCount) * (spec.size - 1)).toInt().coerceIn(0, spec.lastIndex)
        val mag = spec[srcIdx].coerceIn(0.03f, 1f)
        val peak = peaks[srcIdx].coerceIn(0.03f, 1f)
        val barH = mag * maxBarH
        val x = padX + i * slotW + (slotW - barW) / 2f

        // Main glowing bar
        drawRoundRect(
            brush = barBrush,
            topLeft = Offset(x, baseY - barH),
            size = Size(barW, barH),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
        )

        // Floor reflection
        drawRoundRect(
            color = palette.primary.copy(alpha = 0.16f * mag),
            topLeft = Offset(x, baseY + 4f),
            size = Size(barW, barH * 0.24f),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
        )

        // Falling peak-hold cap
        val capY = baseY - peak * maxBarH - 7f
        drawRoundRect(
            color = Color.White.copy(alpha = 0.9f),
            topLeft = Offset(x, capY),
            size = Size(barW, 4f),
            cornerRadius = CornerRadius(2f, 2f)
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawOrbitalRing(
    snapshot: VisualizerSnapshot,
    palette: VisualizerPalette
) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val minDim = min(size.width, size.height)
    val baseRadius = minDim * (0.27f + snapshot.beatPulse * 0.025f)
    val maxSpike = minDim * 0.18f

    // Subtle outer guide ring
    drawCircle(
        color = palette.primary.copy(alpha = 0.16f + snapshot.bassEnergy * 0.2f),
        radius = baseRadius + 4f,
        center = Offset(cx, cy),
        style = Stroke(width = 2.5f)
    )

    // Shockwave bass ring
    if (snapshot.beatPulse > 0.15f) {
        drawCircle(
            color = palette.tertiary.copy(alpha = snapshot.beatPulse * 0.35f),
            radius = baseRadius + maxSpike * (0.4f + snapshot.beatPulse * 0.7f),
            center = Offset(cx, cy),
            style = Stroke(width = 3f)
        )
    }

    val bars = 64
    val spec = snapshot.spectrum
    val peaks = snapshot.peakCaps

    for (i in 0 until bars) {
        // Mirror around vertical axis for pleasing symmetrical halo
        val mirrorIdx = if (i < bars / 2) i else (bars - 1 - i)
        val srcIdx = ((mirrorIdx.toFloat() / (bars / 2)) * (spec.size - 1)).toInt()
            .coerceIn(0, spec.lastIndex)
        val mag = spec[srcIdx].coerceIn(0.04f, 1f)
        val peak = peaks[srcIdx].coerceIn(0.04f, 1f)

        val angle = (i.toFloat() / bars) * (2.0 * PI) - PI / 2.0
        val cosA = cos(angle).toFloat()
        val sinA = sin(angle).toFloat()

        val inner = baseRadius + 10f
        val outer = inner + mag * maxSpike
        val t = mirrorIdx.toFloat() / (bars / 2)
        val color = when {
            t < 0.33f -> lerpColor(palette.primary, palette.secondary, t / 0.33f)
            t < 0.66f -> lerpColor(palette.secondary, palette.tertiary, (t - 0.33f) / 0.33f)
            else -> lerpColor(palette.tertiary, palette.primary, (t - 0.66f) / 0.34f)
        }

        drawLine(
            color = color,
            start = Offset(cx + cosA * inner, cy + sinA * inner),
            end = Offset(cx + cosA * outer, cy + sinA * outer),
            strokeWidth = 6f,
            cap = StrokeCap.Round
        )

        // Peak dot floating outside bar
        val peakR = inner + peak * maxSpike + 9f
        drawCircle(
            color = Color.White.copy(alpha = 0.78f * peak + 0.15f),
            radius = 2.6f,
            center = Offset(cx + cosA * peakR, cy + sinA * peakR)
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWaveScope(
    snapshot: VisualizerSnapshot,
    palette: VisualizerPalette
) {
    val wf = snapshot.waveform
    if (wf.isEmpty()) return
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val amp = h * 0.30f

    // Center studio crosshair line
    drawLine(
        color = Color.White.copy(alpha = 0.10f),
        start = Offset(0f, cy),
        end = Offset(w, cy),
        strokeWidth = 1.5f
    )

    val mainPath = Path()
    val mirrorPath = Path()
    val stepX = w / (wf.size - 1).coerceAtLeast(1)

    for (i in wf.indices) {
        val x = i * stepX
        val y = cy - wf[i] * amp
        val yMirror = cy + wf[i] * amp * 0.55f
        if (i == 0) {
            mainPath.moveTo(x, y)
            mirrorPath.moveTo(x, yMirror)
        } else {
            val prevX = (i - 1) * stepX
            val midX = (prevX + x) / 2f
            val prevY = cy - wf[i - 1] * amp
            val prevMY = cy + wf[i - 1] * amp * 0.55f
            mainPath.quadraticTo(prevX, prevY, midX, (prevY + y) / 2f)
            mirrorPath.quadraticTo(prevX, prevMY, midX, (prevMY + yMirror) / 2f)
        }
    }

    // Harmonic shadow wave
    drawPath(
        path = mirrorPath,
        brush = Brush.horizontalGradient(
            listOf(palette.tertiary.copy(alpha = 0.55f), palette.secondary.copy(alpha = 0.45f))
        ),
        style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Soft glow stroke
    drawPath(
        path = mainPath,
        brush = Brush.horizontalGradient(
            listOf(palette.primary.copy(alpha = 0.30f), palette.secondary.copy(alpha = 0.30f), palette.tertiary.copy(alpha = 0.30f))
        ),
        style = Stroke(width = 16f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Sharp core oscilloscope trace
    drawPath(
        path = mainPath,
        brush = Brush.horizontalGradient(
            listOf(palette.primary, palette.secondary, palette.tertiary)
        ),
        style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMirrorPulse(
    snapshot: VisualizerSnapshot,
    palette: VisualizerPalette
) {
    val barCount = 48
    val spec = snapshot.spectrum
    val cy = size.height / 2f
    val padX = size.width * 0.04f
    val usableW = size.width - padX * 2f
    val slotW = usableW / barCount
    val barW = slotW * 0.60f
    val maxHalfH = size.height * 0.38f

    drawLine(
        brush = Brush.horizontalGradient(
            listOf(Color.Transparent, palette.secondary.copy(alpha = 0.5f), Color.Transparent)
        ),
        start = Offset(padX, cy),
        end = Offset(size.width - padX, cy),
        strokeWidth = 2f
    )

    for (i in 0 until barCount) {
        // Center-out bass focus (low freqs in middle, highs on edges)
        val distFromCenter = kotlin.math.abs(i - (barCount - 1) / 2f) / ((barCount - 1) / 2f)
        val srcIdx = (distFromCenter * (spec.size - 1)).toInt().coerceIn(0, spec.lastIndex)
        val mag = spec[srcIdx].coerceIn(0.05f, 1f)
        val halfH = mag * maxHalfH
        val x = padX + i * slotW + (slotW - barW) / 2f

        val barBrush = Brush.verticalGradient(
            colors = listOf(palette.tertiary, palette.primary, palette.secondary, palette.tertiary),
            startY = cy - halfH,
            endY = cy + halfH
        )
        drawRoundRect(
            brush = barBrush,
            topLeft = Offset(x, cy - halfH),
            size = Size(barW, halfH * 2f),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawParticleAura(
    snapshot: VisualizerSnapshot,
    palette: VisualizerPalette
) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val minDim = min(size.width, size.height)
    val spec = snapshot.spectrum

    // Concentric harmonic aura rings
    val ringLevels = listOf(
        Triple(0.14f, snapshot.bassEnergy, palette.tertiary),
        Triple(0.24f, snapshot.midEnergy, palette.primary),
        Triple(0.34f, snapshot.trebleEnergy, palette.secondary)
    )
    ringLevels.forEach { (baseFrac, energy, col) ->
        val r = minDim * (baseFrac + energy * 0.08f)
        drawCircle(
            color = col.copy(alpha = 0.28f + energy * 0.55f),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 3f + energy * 8f)
        )
    }

    // Core glowing energy sphere
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.85f),
                palette.primary.copy(alpha = 0.75f),
                palette.tertiary.copy(alpha = 0.0f)
            ),
            center = Offset(cx, cy),
            radius = minDim * (0.11f + snapshot.beatPulse * 0.06f)
        ),
        radius = minDim * (0.12f + snapshot.beatPulse * 0.06f),
        center = Offset(cx, cy)
    )

    // Floating radial frequency particles
    val count = 40
    for (i in 0 until count) {
        val srcIdx = ((i.toFloat() / count) * (spec.size - 1)).toInt().coerceIn(0, spec.lastIndex)
        val mag = spec[srcIdx].coerceIn(0f, 1f)
        val angle = (i.toFloat() / count) * (2.0 * PI) + snapshot.midEnergy * 0.6f
        val dist = minDim * (0.17f + mag * 0.28f)
        val px = cx + cos(angle).toFloat() * dist
        val py = cy + sin(angle).toFloat() * dist
        val dotR = 3.5f + mag * 10f
        val color = when (i % 3) {
            0 -> palette.primary
            1 -> palette.secondary
            else -> palette.tertiary
        }
        drawCircle(
            color = color.copy(alpha = 0.35f + mag * 0.65f),
            radius = dotR,
            center = Offset(px, py)
        )
    }
}

/**
 * Compact live spectrum strip displayed in the Mixer FX console so users watch
 * their EQ adjustments reshape live frequency energy in real time.
 */
@Composable
fun MiniSpectrumStrip(
    snapshot: VisualizerSnapshot,
    palette: VisualizerPalette,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val barCount = 32
        val spec = snapshot.spectrum
        val slotW = size.width / barCount
        val barW = slotW * 0.65f
        val h = size.height

        for (i in 0 until barCount) {
            val idx = ((i.toFloat() / barCount) * (spec.size - 1)).toInt().coerceIn(0, spec.lastIndex)
            val mag = spec[idx].coerceIn(0.06f, 1f)
            val barH = mag * h
            val x = i * slotW + (slotW - barW) / 2f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(palette.secondary, palette.primary),
                    startY = h - barH,
                    endY = h
                ),
                topLeft = Offset(x, h - barH),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}

private fun lerpColor(a: Color, b: Color, t: Float): Color {
    val f = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * f,
        green = a.green + (b.green - a.green) * f,
        blue = a.blue + (b.blue - a.blue) * f,
        alpha = a.alpha + (b.alpha - a.alpha) * f
    )
}
