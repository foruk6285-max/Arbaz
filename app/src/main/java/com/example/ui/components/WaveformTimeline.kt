package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Interactive zoomable waveform timeline editor with draggable Trim Start/End handles,
 * shaded Fade In / Fade Out ramps, playhead scrubbing, and real-time trim bounds.
 */
@Composable
fun WaveformTimeline(
    peaks: List<Float>,
    playheadFraction: Float,
    trimStartFraction: Float,
    trimEndFraction: Float,
    fadeInFraction: Float,
    fadeOutFraction: Float,
    zoom: Float,
    onSeek: (Float) -> Unit,
    onTrimChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val surfaceLow = MaterialTheme.colorScheme.surface
    val mutedBar = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)

    val currentTrimStart by rememberUpdatedState(trimStartFraction)
    val currentTrimEnd by rememberUpdatedState(trimEndFraction)
    val currentOnTrimChange by rememberUpdatedState(onTrimChange)
    val currentOnSeek by rememberUpdatedState(onSeek)

    val scrollState = rememberScrollState()
    var activeHandle by remember { mutableStateOf<DragHandle?>(null) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(surfaceLow)
            .testTag("waveform_timeline")
    ) {
        val innerWidth = maxWidth * zoom.coerceIn(1f, 4f)
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .then(
                    if (zoom > 1.05f) Modifier.horizontalScroll(scrollState)
                    else Modifier
                )
        ) {
            Canvas(
                modifier = Modifier
                    .width(innerWidth)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width).coerceIn(0f, 1f)
                            currentOnSeek(frac)
                        }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val frac = (startOffset.x / w).coerceIn(0f, 1f)
                                val distStart = abs(frac - currentTrimStart)
                                val distEnd = abs(frac - currentTrimEnd)
                                val handleThreshold = 0.08f
                                activeHandle = when {
                                    distStart < handleThreshold && distStart <= distEnd -> DragHandle.START
                                    distEnd < handleThreshold -> DragHandle.END
                                    else -> DragHandle.PLAYHEAD
                                }
                            },
                            onDragEnd = { activeHandle = null },
                            onDragCancel = { activeHandle = null },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val frac = (change.position.x / w).coerceIn(0f, 1f)
                                when (activeHandle) {
                                    DragHandle.START -> currentOnTrimChange(
                                        frac.coerceAtMost(currentTrimEnd - 0.04f),
                                        currentTrimEnd
                                    )
                                    DragHandle.END -> currentOnTrimChange(
                                        currentTrimStart,
                                        frac.coerceAtLeast(currentTrimStart + 0.04f)
                                    )
                                    DragHandle.PLAYHEAD, null -> currentOnSeek(frac)
                                }
                            }
                        )
                    }
            ) {
                val w = size.width
                val h = size.height
                val cy = h / 2f
                val maxBarHalf = h * 0.36f

                // Subtle studio grid lines
                val gridCols = 8
                for (g in 1 until gridCols) {
                    val gx = (w / gridCols) * g
                    drawLine(
                        color = Color.White.copy(alpha = 0.04f),
                        start = Offset(gx, 0f),
                        end = Offset(gx, h),
                        strokeWidth = 1f
                    )
                }
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(0f, cy),
                    end = Offset(w, cy),
                    strokeWidth = 1f
                )

                val trimStartX = trimStartFraction.coerceIn(0f, 1f) * w
                val trimEndX = trimEndFraction.coerceIn(0f, 1f) * w
                val playX = playheadFraction.coerceIn(0f, 1f) * w

                // Active trim region soft tint
                drawRect(
                    color = primary.copy(alpha = 0.07f),
                    topLeft = Offset(trimStartX, 0f),
                    size = Size((trimEndX - trimStartX).coerceAtLeast(0f), h)
                )

                // Draw waveform bars
                val count = peaks.size
                if (count > 0) {
                    val slotW = w / count
                    val barW = (slotW * 0.62f).coerceAtLeast(2f)
                    for (i in peaks.indices) {
                        val frac = i.toFloat() / count
                        val x = i * slotW + (slotW - barW) / 2f
                        val inTrim = frac in trimStartFraction..trimEndFraction
                        val played = frac <= playheadFraction && inTrim
                        val barHalf = peaks[i].coerceIn(0.06f, 1f) * maxBarHalf

                        val color = when {
                            !inTrim -> mutedBar
                            played -> primary
                            else -> primary.copy(alpha = 0.42f)
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, cy - barHalf),
                            size = Size(barW, barHalf * 2f),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }

                // Shaded Fade-In ramp inside trim region
                val regionW = (trimEndX - trimStartX).coerceAtLeast(1f)
                if (fadeInFraction > 0.005f) {
                    val fiW = (fadeInFraction * regionW).coerceAtMost(regionW * 0.5f)
                    val path = Path().apply {
                        moveTo(trimStartX, 0f)
                        lineTo(trimStartX + fiW, 0f)
                        lineTo(trimStartX, h)
                        close()
                    }
                    drawPath(
                        path = path,
                        color = Color.Black.copy(alpha = 0.42f)
                    )
                    drawLine(
                        color = secondary,
                        start = Offset(trimStartX, h - 10f),
                        end = Offset(trimStartX + fiW, 12f),
                        strokeWidth = 3f
                    )
                }

                // Shaded Fade-Out ramp inside trim region
                if (fadeOutFraction > 0.005f) {
                    val foW = (fadeOutFraction * regionW).coerceAtMost(regionW * 0.5f)
                    val path = Path().apply {
                        moveTo(trimEndX, 0f)
                        lineTo(trimEndX - foW, 0f)
                        lineTo(trimEndX, h)
                        close()
                    }
                    drawPath(
                        path = path,
                        color = Color.Black.copy(alpha = 0.42f)
                    )
                    drawLine(
                        color = secondary,
                        start = Offset(trimEndX - foW, 12f),
                        end = Offset(trimEndX, h - 10f),
                        strokeWidth = 3f
                    )
                }

                // Dim out excluded regions outside trim handles
                if (trimStartX > 0f) {
                    drawRect(
                        color = Color.Black.copy(alpha = 0.54f),
                        topLeft = Offset(0f, 0f),
                        size = Size(trimStartX, h)
                    )
                }
                if (trimEndX < w) {
                    drawRect(
                        color = Color.Black.copy(alpha = 0.54f),
                        topLeft = Offset(trimEndX, 0f),
                        size = Size((w - trimEndX).coerceAtLeast(0f), h)
                    )
                }

                // Top & bottom neon trim border rails
                drawLine(
                    color = tertiary,
                    start = Offset(trimStartX, 2f),
                    end = Offset(trimEndX, 2f),
                    strokeWidth = 4f
                )
                drawLine(
                    color = tertiary,
                    start = Offset(trimStartX, h - 2f),
                    end = Offset(trimEndX, h - 2f),
                    strokeWidth = 4f
                )

                // Trim Start Handle
                drawTrimHandle(x = trimStartX, height = h, color = tertiary, isStart = true)
                // Trim End Handle
                drawTrimHandle(x = trimEndX, height = h, color = tertiary, isStart = false)

                // Glowing Playhead Line
                drawLine(
                    brush = Brush.verticalGradient(listOf(secondary, Color.White, secondary)),
                    start = Offset(playX, 0f),
                    end = Offset(playX, h),
                    strokeWidth = 4f
                )
                drawCircle(
                    color = secondary,
                    radius = 9f,
                    center = Offset(playX, 12f)
                )
                drawCircle(
                    color = Color.White,
                    radius = 4f,
                    center = Offset(playX, 12f)
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTrimHandle(
    x: Float,
    height: Float,
    color: Color,
    isStart: Boolean
) {
    drawLine(
        color = color,
        start = Offset(x, 0f),
        end = Offset(x, height),
        strokeWidth = 5f
    )
    val pillW = 22f
    val pillH = 54f
    val left = if (isStart) x else x - pillW
    drawRoundRect(
        color = color,
        topLeft = Offset(left.coerceIn(0f, size.width - pillW), (height - pillH) / 2f),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(10f, 10f)
    )
    val gripX = (left + pillW / 2f).coerceIn(4f, size.width - 4f)
    drawLine(
        color = Color.White,
        start = Offset(gripX, height / 2f - 12f),
        end = Offset(gripX, height / 2f + 12f),
        strokeWidth = 3f
    )
}

/**
 * Live horizontal stereo peak/VU meter bar with clip indicator LED.
 */
@Composable
fun StudioVuMeter(
    peakLevel: Float,
    isClipping: Boolean,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    Canvas(modifier = modifier.height(8.dp)) {
        val segs = 28
        val gap = 3f
        val segW = (size.width - gap * (segs - 1)) / segs
        val active = (peakLevel.coerceIn(0f, 1f) * segs).toInt()

        for (i in 0 until segs) {
            val lit = i < active || (isClipping && i == segs - 1)
            val color = when {
                !lit -> Color.White.copy(alpha = 0.08f)
                i >= segs - 4 -> tertiary
                i >= segs - 10 -> secondary
                else -> primary
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (segW + gap), 0f),
                size = Size(segW, size.height),
                cornerRadius = CornerRadius(3f, 3f)
            )
        }
    }
}

private enum class DragHandle { START, END, PLAYHEAD }
