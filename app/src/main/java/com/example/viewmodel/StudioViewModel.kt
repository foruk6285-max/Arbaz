package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioDecoder
import com.example.audio.DemoTrackSynthesizer
import com.example.audio.StudioAudioEngine
import com.example.audio.WavExporter
import com.example.audio.WaveformCalculator
import com.example.data.ExportRepository
import com.example.model.AudioFxParams
import com.example.model.EqPreset
import com.example.model.StudioTab
import com.example.model.StudioUiState
import com.example.model.TrackItem
import com.example.model.TrackSourceType
import com.example.model.VisualizerMode
import com.example.model.VisualizerPalette
import com.example.model.VisualizerSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private data class PcmSnapshot(
    val samples: FloatArray,
    val label: String
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val engine = StudioAudioEngine()
    private val exportRepository = ExportRepository(application)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    val visualizerState: StateFlow<VisualizerSnapshot> = engine.visualizer

    private var currentPcm: FloatArray = FloatArray(0)
    private var currentSampleRate: Int = DemoTrackSynthesizer.SAMPLE_RATE
    private val undoStack = ArrayDeque<PcmSnapshot>()
    private val redoStack = ArrayDeque<PcmSnapshot>()
    private val maxHistorySteps = 12

    init {
        val demos = DemoTrackSynthesizer.getDemoTrackList()
        _uiState.update { it.copy(demoTracks = demos) }

        viewModelScope.launch {
            engine.isPlaying.collect { playing ->
                _uiState.update { it.copy(isPlaying = playing) }
            }
        }
        viewModelScope.launch {
            engine.positionMs.collect { pos ->
                _uiState.update { it.copy(positionMs = pos) }
            }
        }

        // Load saved exports & default studio demo track immediately
        refreshExports()
        demos.firstOrNull()?.let { loadDemoTrack(it, autoPlay = false) }
    }

    fun selectTab(tab: StudioTab) {
        _uiState.update {
            it.copy(
                currentTab = tab,
                isFullscreenVisualizer = if (tab != StudioTab.VISUALIZER) false else it.isFullscreenVisualizer
            )
        }
    }

    fun toggleFullscreenVisualizer() {
        _uiState.update { it.copy(isFullscreenVisualizer = !it.isFullscreenVisualizer) }
    }

    fun exitFullscreenVisualizer() {
        _uiState.update { it.copy(isFullscreenVisualizer = false) }
    }

    fun togglePlayPause() {
        engine.togglePlayPause()
    }

    fun toggleLoop() {
        val next = !_uiState.value.isLooping
        engine.setLooping(next)
        _uiState.update { it.copy(isLooping = next) }
    }

    fun seekToFraction(fraction: Float) {
        engine.seekToFraction(fraction)
    }

    fun skipPrevious() {
        if (_uiState.value.positionMs > 1800L) {
            engine.seekToFraction(_uiState.value.trimStartFraction)
            return
        }
        val list = _uiState.value.demoTracks
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == _uiState.value.currentTrack?.id }
        val prevIdx = if (idx <= 0) list.lastIndex else idx - 1
        loadDemoTrack(list[prevIdx], autoPlay = _uiState.value.isPlaying)
    }

    fun skipNext() {
        val list = _uiState.value.demoTracks
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == _uiState.value.currentTrack?.id }
        val nextIdx = if (idx < 0 || idx >= list.lastIndex) 0 else idx + 1
        loadDemoTrack(list[nextIdx], autoPlay = _uiState.value.isPlaying)
    }

    fun loadDemoTrack(track: TrackItem, autoPlay: Boolean = true) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isLoadingTrack = true, loadingMessage = "Synthesizing ${track.title}...")
            }
            val pcm = withContext(Dispatchers.Default) {
                DemoTrackSynthesizer.synthesize(track.id)
            }
            applyNewTrack(track, pcm, DemoTrackSynthesizer.SAMPLE_RATE, autoPlay)
        }
    }

    fun importAudioUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isLoadingTrack = true, loadingMessage = "Decoding audio waveform...")
            }
            try {
                val decoded = AudioDecoder.decodeFromUri(getApplication(), uri)
                val track = TrackItem(
                    id = "import_${System.currentTimeMillis()}",
                    title = decoded.title,
                    artist = "Imported Audio",
                    durationMs = decoded.durationMs,
                    sampleRate = decoded.sampleRate,
                    sourceType = TrackSourceType.IMPORTED
                )
                applyNewTrack(track, decoded.samples, decoded.sampleRate, autoPlay = true)
                showMessage("Loaded \"${decoded.title}\"")
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoadingTrack = false, loadingMessage = "") }
                showMessage("Could not decode audio: ${e.message ?: "Unsupported format"}")
            }
        }
    }

    fun loadExportedTrack(track: TrackItem, autoPlay: Boolean = true, openEditor: Boolean = false) {
        val path = track.filePath ?: return
        val file = File(path)
        if (!file.exists()) {
            showMessage("File not found")
            refreshExports()
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(isLoadingTrack = true, loadingMessage = "Opening ${track.title}...")
            }
            try {
                val decoded = AudioDecoder.decodeFromFile(file, track.title)
                applyNewTrack(track, decoded.samples, decoded.sampleRate, autoPlay)
                if (openEditor) {
                    _uiState.update { it.copy(currentTab = StudioTab.EDITOR) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoadingTrack = false, loadingMessage = "") }
                showMessage("Failed to open WAV: ${e.message ?: "Error"}")
            }
        }
    }

    private suspend fun applyNewTrack(
        track: TrackItem,
        samples: FloatArray,
        sampleRate: Int,
        autoPlay: Boolean
    ) {
        val peaks = withContext(Dispatchers.Default) {
            WaveformCalculator.computePeaks(samples, barCount = 220)
        }
        currentPcm = samples
        currentSampleRate = sampleRate
        undoStack.clear()
        redoStack.clear()

        val durationMs = ((samples.size.toLong() * 1000L) / sampleRate).coerceAtLeast(100L)
        engine.loadTrack(samples, sampleRate)
        engine.updateTrim(0f, 1f)

        _uiState.update {
            it.copy(
                currentTrack = track.copy(durationMs = durationMs, sampleRate = sampleRate),
                isLoadingTrack = false,
                loadingMessage = "",
                durationMs = durationMs,
                sampleRate = sampleRate,
                positionMs = 0L,
                trimStartFraction = 0f,
                trimEndFraction = 1f,
                waveformZoom = 1f,
                waveformPeaks = peaks,
                canUndo = false,
                canRedo = false,
                editHistoryLabel = "Original"
            )
        }
        if (autoPlay) {
            engine.play()
        }
    }

    // ---- Visualizer Controls ----

    fun setVisualizerMode(mode: VisualizerMode) {
        _uiState.update { it.copy(visualizerMode = mode) }
    }

    fun setVisualizerPalette(palette: VisualizerPalette) {
        _uiState.update { it.copy(visualizerPalette = palette) }
    }

    fun setVisualizerSensitivity(value: Float) {
        val v = value.coerceIn(0.4f, 2.2f)
        engine.setSensitivity(v)
        _uiState.update { it.copy(visualizerSensitivity = v) }
    }

    fun toggleCoverInVisualizer() {
        _uiState.update { it.copy(showCoverInVisualizer = !it.showCoverInVisualizer) }
    }

    // ---- Waveform & Editing Controls ----

    fun updateTrimRange(start: Float, end: Float) {
        val s = start.coerceIn(0f, 0.96f)
        val e = end.coerceIn(s + 0.04f, 1f)
        engine.updateTrim(s, e)
        _uiState.update {
            it.copy(trimStartFraction = s, trimEndFraction = e)
        }
    }

    fun resetTrim() {
        updateTrimRange(0f, 1f)
    }

    fun setWaveformZoom(zoom: Float) {
        _uiState.update { it.copy(waveformZoom = zoom.coerceIn(1f, 4f)) }
    }

    fun applyTrimCrop() {
        val s = _uiState.value.trimStartFraction
        val e = _uiState.value.trimEndFraction
        if (s <= 0.005f && e >= 0.995f) {
            showMessage("Drag trim handles first to select a region")
            return
        }
        applyDestructiveEdit("Trimmed") { pcm ->
            WaveformCalculator.trim(pcm, s, e)
        }
    }

    fun applyCutSelection() {
        val s = _uiState.value.trimStartFraction
        val e = _uiState.value.trimEndFraction
        if (s <= 0.005f && e >= 0.995f) {
            showMessage("Select a middle section to cut out")
            return
        }
        applyDestructiveEdit("Cut Region") { pcm ->
            WaveformCalculator.cutSelection(pcm, s, e)
        }
    }

    fun applyReverse() {
        applyDestructiveEdit("Reversed") { pcm ->
            WaveformCalculator.reverse(pcm)
        }
    }

    fun applyNormalize() {
        applyDestructiveEdit("Normalized") { pcm ->
            WaveformCalculator.normalize(pcm, targetPeak = 0.94f)
        }
    }

    private fun applyDestructiveEdit(actionLabel: String, transform: (FloatArray) -> FloatArray) {
        if (currentPcm.isEmpty()) return
        val oldPcm = currentPcm
        val prevLabel = _uiState.value.editHistoryLabel
        viewModelScope.launch {
            val newPcm = withContext(Dispatchers.Default) { transform(oldPcm) }
            if (newPcm.size < 256) {
                showMessage("Selection is too short")
                return@launch
            }
            pushUndo(oldPcm, prevLabel)
            redoStack.clear()
            commitPcm(newPcm, actionLabel)
            showMessage("$actionLabel applied")
        }
    }

    fun undoEdit() {
        if (undoStack.isEmpty()) return
        val prev = undoStack.removeLast()
        redoStack.addLast(PcmSnapshot(currentPcm, _uiState.value.editHistoryLabel))
        viewModelScope.launch {
            commitPcm(prev.samples, prev.label)
            showMessage("Undid edit")
        }
    }

    fun redoEdit() {
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStack.addLast(PcmSnapshot(currentPcm, _uiState.value.editHistoryLabel))
        viewModelScope.launch {
            commitPcm(next.samples, next.label)
            showMessage("Redid edit")
        }
    }

    private fun pushUndo(samples: FloatArray, label: String) {
        if (undoStack.size >= maxHistorySteps) {
            undoStack.removeFirst()
        }
        undoStack.addLast(PcmSnapshot(samples, label))
    }

    private suspend fun commitPcm(newPcm: FloatArray, label: String) {
        val peaks = withContext(Dispatchers.Default) {
            WaveformCalculator.computePeaks(newPcm, barCount = 220)
        }
        currentPcm = newPcm
        val durationMs = ((newPcm.size.toLong() * 1000L) / currentSampleRate).coerceAtLeast(100L)
        engine.updatePcmKeepingPosition(newPcm, resetPosition = true)
        engine.updateTrim(0f, 1f)
        _uiState.update {
            it.copy(
                durationMs = durationMs,
                positionMs = 0L,
                trimStartFraction = 0f,
                trimEndFraction = 1f,
                waveformPeaks = peaks,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                editHistoryLabel = label
            )
        }
    }

    // ---- Audio FX & EQ Controls ----

    fun updateFx(transform: (AudioFxParams) -> AudioFxParams) {
        val updated = transform(_uiState.value.fxParams)
        engine.updateFx(updated)
        _uiState.update { it.copy(fxParams = updated) }
    }

    fun applyEqPreset(preset: EqPreset) {
        updateFx { it.copy(eqGainsDb = preset.gainsDb.toList(), presetName = preset.label) }
    }

    fun setEqBand(index: Int, gainDb: Float) {
        updateFx { fx ->
            val next = fx.eqGainsDb.toMutableList()
            if (index in next.indices) {
                next[index] = gainDb.coerceIn(-12f, 12f)
            }
            fx.copy(eqGainsDb = next, presetName = "Custom")
        }
    }

    fun resetAllFx() {
        val defaults = AudioFxParams()
        engine.updateFx(defaults)
        _uiState.update { it.copy(fxParams = defaults) }
        showMessage("Mixer FX reset to flat")
    }

    // ---- Export, Save to Music, Share & Delete ----

    fun exportCurrentMix(customName: String) {
        if (currentPcm.isEmpty() || _uiState.value.isExporting) return
        val state = _uiState.value
        val outputFile = exportRepository.createExportFile(
            customName.ifBlank { "${state.currentTrack?.title ?: "PulseWave"}_Mix" }
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, exportProgress = 0f) }
            try {
                WavExporter.exportToWav(
                    samples = currentPcm,
                    sampleRate = currentSampleRate,
                    trimStartFraction = state.trimStartFraction,
                    trimEndFraction = state.trimEndFraction,
                    fx = state.fxParams,
                    outputFile = outputFile,
                    onProgress = { p ->
                        _uiState.update { it.copy(exportProgress = p) }
                    }
                )
                refreshExports()
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportProgress = 1f,
                        currentTab = StudioTab.LIBRARY
                    )
                }
                showMessage("Exported \"${outputFile.nameWithoutExtension.replace('_', ' ')}\"")
            } catch (e: Exception) {
                _uiState.update { it.copy(isExporting = false, exportProgress = 0f) }
                showMessage("Export failed: ${e.message ?: "Unknown error"}")
            }
        }
    }

    fun saveExportToDeviceMusic(track: TrackItem) {
        val path = track.filePath ?: return
        val file = File(path)
        if (!file.exists()) {
            showMessage("File not found")
            return
        }
        viewModelScope.launch {
            val ok = WavExporter.saveToDeviceMusicFolder(getApplication(), file, track.title)
            if (ok) {
                showMessage("Saved to Music/PulseWave/${track.title}.wav")
            } else {
                showMessage("Could not save to Music folder")
            }
        }
    }

    fun buildShareIntent(track: TrackItem): Intent? {
        val path = track.filePath ?: return null
        val file = File(path)
        if (!file.exists()) return null
        val app = getApplication<Application>()
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, track.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun deleteExportedTrack(track: TrackItem) {
        viewModelScope.launch {
            val deleted = exportRepository.deleteExport(track)
            if (deleted) {
                refreshExports()
                showMessage("Deleted \"${track.title}\"")
            }
        }
    }

    fun refreshExports() {
        viewModelScope.launch {
            val list = exportRepository.listExportedTracks()
            _uiState.update { it.copy(exportedTracks = list) }
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    override fun onCleared() {
        engine.release()
        super.onCleared()
    }
}

fun formatTimeMs(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSec = safe / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    val tenths = (safe % 1000L) / 100L
    return String.format(Locale.US, "%02d:%02d.%d", min, sec, tenths)
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
    else String.format(Locale.US, "%d KB", (bytes / 1024L).coerceAtLeast(1L))
}
