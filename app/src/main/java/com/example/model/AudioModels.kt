package com.example.model

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color

enum class StudioTab(val label: String) {
    VISUALIZER("Visualizer"),
    EDITOR("Editor"),
    EFFECTS("Mixer FX"),
    LIBRARY("Library")
}

enum class VisualizerMode(val label: String, val subtitle: String) {
    SPECTRUM("Spectrum", "Peak Bars"),
    ORBITAL("Orbital", "360° Ring"),
    WAVE_SCOPE("Wave", "Oscilloscope"),
    MIRROR_PULSE("Mirror", "Symmetrical"),
    PARTICLE_AURA("Aura", "Energy Rings")
}

enum class VisualizerPalette(
    val label: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val glow: Color
) {
    CYBER_CYAN(
        label = "Cyber",
        primary = Color(0xFF00E5FF),
        secondary = Color(0xFFA8FF35),
        tertiary = Color(0xFFFF3B7F),
        glow = Color(0xFF0088AA)
    ),
    SUNSET_FLARE(
        label = "Sunset",
        primary = Color(0xFFFF7A3D),
        secondary = Color(0xFFFFD166),
        tertiary = Color(0xFFFF2E63),
        glow = Color(0xFFAA2E46)
    ),
    ACID_MATRIX(
        label = "Acid",
        primary = Color(0xFFA8FF35),
        secondary = Color(0xFF00F5A0),
        tertiary = Color(0xFF00D9F5),
        glow = Color(0xFF397E18)
    ),
    AURORA_VIOLET(
        label = "Aurora",
        primary = Color(0xFFB388FF),
        secondary = Color(0xFF00E5FF),
        tertiary = Color(0xFFFF66C4),
        glow = Color(0xFF5A31A8)
    )
}

enum class EqPreset(val label: String, val gainsDb: List<Float>) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("Bass+", listOf(8f, 5.5f, 0f, -1f, 0.5f)),
    VOCAL("Vocal", listOf(-2f, 0f, 4.5f, 5f, 2f)),
    ELECTRONIC("EDM", listOf(6.5f, 3f, -1.5f, 4f, 6f)),
    ROCK("Rock", listOf(5f, 2f, -1f, 3.5f, 5.5f)),
    LOFI("Lo-Fi", listOf(4f, 3f, 1.5f, -3.5f, -6.5f)),
    CLUB("Club", listOf(7f, 4.5f, 1f, 3f, 4.5f))
}

val EQ_FREQUENCIES_HZ = listOf(60f, 230f, 910f, 3600f, 14000f)
val EQ_LABELS = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")

data class AudioFxParams(
    val eqGainsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val presetName: String = "Flat",
    val masterGain: Float = 1.0f,       // 0.0f .. 2.0f
    val bassPunch: Float = 0.0f,        // 0.0f .. 1.0f
    val echoMix: Float = 0.0f,          // 0.0f .. 0.7f
    val echoDelayMs: Float = 240f,      // 100f .. 480f
    val pan: Float = 0.0f,              // -1.0f (L) .. +1.0f (R)
    val speed: Float = 1.0f,            // 0.5f .. 2.0f
    val fadeInSec: Float = 0.0f,        // 0.0f .. 5.0f
    val fadeOutSec: Float = 0.0f        // 0.0f .. 5.0f
)

enum class TrackSourceType {
    DEMO_SYNTH,
    IMPORTED,
    EXPORTED
}

data class TrackItem(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val sampleRate: Int = 44100,
    val bpm: Int? = null,
    @DrawableRes val coverResId: Int? = null,
    val sourceType: TrackSourceType = TrackSourceType.DEMO_SYNTH,
    val filePath: String? = null,
    val fileSizeBytes: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class VisualizerSnapshot(
    val spectrum: FloatArray = FloatArray(64),
    val peakCaps: FloatArray = FloatArray(64),
    val waveform: FloatArray = FloatArray(128),
    val bassEnergy: Float = 0f,
    val midEnergy: Float = 0f,
    val trebleEnergy: Float = 0f,
    val peakLevel: Float = 0f,
    val beatPulse: Float = 0f,
    val isClipping: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VisualizerSnapshot) return false
        return bassEnergy == other.bassEnergy &&
            midEnergy == other.midEnergy &&
            trebleEnergy == other.trebleEnergy &&
            peakLevel == other.peakLevel &&
            beatPulse == other.beatPulse &&
            spectrum.contentEquals(other.spectrum)
    }

    override fun hashCode(): Int {
        var result = spectrum.contentHashCode()
        result = 31 * result + bassEnergy.hashCode()
        result = 31 * result + peakLevel.hashCode()
        return result
    }
}

data class StudioUiState(
    val currentTab: StudioTab = StudioTab.VISUALIZER,
    val currentTrack: TrackItem? = null,
    val demoTracks: List<TrackItem> = emptyList(),
    val exportedTracks: List<TrackItem> = emptyList(),
    val isLoadingTrack: Boolean = false,
    val loadingMessage: String = "",
    val isPlaying: Boolean = false,
    val isLooping: Boolean = true,
    val isFullscreenVisualizer: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val sampleRate: Int = 44100,
    val trimStartFraction: Float = 0f,
    val trimEndFraction: Float = 1f,
    val waveformZoom: Float = 1f,
    val waveformPeaks: List<Float> = emptyList(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val editHistoryLabel: String = "Original",
    val fxParams: AudioFxParams = AudioFxParams(),
    val visualizerMode: VisualizerMode = VisualizerMode.ORBITAL,
    val visualizerPalette: VisualizerPalette = VisualizerPalette.CYBER_CYAN,
    val visualizerSensitivity: Float = 1.15f,
    val showCoverInVisualizer: Boolean = true,
    val isExporting: Boolean = false,
    val exportProgress: Float = 0f,
    val snackbarMessage: String? = null
)
