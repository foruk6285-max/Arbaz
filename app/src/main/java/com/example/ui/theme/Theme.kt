package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PulseWaveColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = ObsidianBg,
    primaryContainer = NeonCyanDim,
    onPrimaryContainer = NeonCyan,
    secondary = AcidLime,
    onSecondary = ObsidianBg,
    secondaryContainer = AcidLimeDim,
    onSecondaryContainer = AcidLime,
    tertiary = VividMagenta,
    onTertiary = TextPrimary,
    tertiaryContainer = VividMagentaDim,
    onTertiaryContainer = VividMagenta,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceHigh,
    surfaceContainerHigh = StudioSurfaceHighest,
    surfaceContainerHighest = StudioSurfaceHighest,
    outline = StudioOutline,
    outlineVariant = StudioSurfaceHighest
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun PulseWaveTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PulseWaveColorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content
    )
}
