package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.model.AudioFxParams
import com.example.model.VisualizerSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Real-time AudioTrack PCM streaming engine with live 5-band biquad EQ, bass punch,
 * echo delay, stereo pan, speed resampling, fade envelopes, trim loop bounds,
 * and synchronized Radix-2 FFT visualization snapshots.
 */
class StudioAudioEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var renderJob: Job? = null
    private var decayJob: Job? = null

    @Volatile
    private var pcmSamples: FloatArray = FloatArray(0)

    @Volatile
    private var sampleRate: Int = 44100

    @Volatile
    private var fxParams: AudioFxParams = AudioFxParams()

    @Volatile
    private var trimStartFraction: Float = 0f

    @Volatile
    private var trimEndFraction: Float = 1f

    @Volatile
    private var isLooping: Boolean = true

    @Volatile
    private var visualizerSensitivity: Float = 1.15f

    @Volatile
    private var playbackCursor: Double = 0.0

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _visualizer = MutableStateFlow(VisualizerSnapshot())
    val visualizer: StateFlow<VisualizerSnapshot> = _visualizer.asStateFlow()

    private val fftProcessor = FftProcessor(fftSize = 1024, numBands = 64)
    private val equalizer = FiveBandEqualizer(44100)

    private var delayBuffer = FloatArray(44100 / 2)
    private var delayIdx = 0

    fun loadTrack(samples: FloatArray, rate: Int) {
        val wasPlaying = _isPlaying.value
        stopPlaybackInternal()
        pcmSamples = samples
        sampleRate = rate.coerceIn(8000, 96000)
        delayBuffer = FloatArray((sampleRate * 0.5f).toInt().coerceAtLeast(1024))
        delayIdx = 0
        equalizer.reset()
        equalizer.update(fxParams.eqGainsDb, sampleRate, fxParams.bassPunch)
        playbackCursor = 0.0
        _positionMs.value = 0L
        if (wasPlaying && samples.isNotEmpty()) {
            play()
        }
    }

    fun updatePcmKeepingPosition(samples: FloatArray, resetPosition: Boolean = false) {
        pcmSamples = samples
        if (resetPosition || playbackCursor >= samples.size) {
            playbackCursor = 0.0
            _positionMs.value = 0L
        }
    }

    fun updateFx(params: AudioFxParams) {
        fxParams = params
    }

    fun updateTrim(startFraction: Float, endFraction: Float) {
        val s = startFraction.coerceIn(0f, 0.98f)
        val e = endFraction.coerceIn(s + 0.02f, 1f)
        trimStartFraction = s
        trimEndFraction = e
        val len = pcmSamples.size
        if (len > 0) {
            val minIdx = s * len
            val maxIdx = e * len
            if (playbackCursor < minIdx || playbackCursor >= maxIdx) {
                playbackCursor = minIdx.toDouble()
                _positionMs.value = ((playbackCursor * 1000.0) / sampleRate).toLong()
            }
        }
    }

    fun setLooping(loop: Boolean) {
        isLooping = loop
    }

    fun setSensitivity(value: Float) {
        visualizerSensitivity = value.coerceIn(0.4f, 2.2f)
    }

    fun seekToMs(ms: Long) {
        val samples = pcmSamples
        if (samples.isEmpty()) return
        val targetSample = ((ms.coerceAtLeast(0L) / 1000.0) * sampleRate)
            .coerceIn(0.0, (samples.size - 1).toDouble())
        playbackCursor = targetSample
        _positionMs.value = ((playbackCursor * 1000.0) / sampleRate).toLong()
    }

    fun seekToFraction(fraction: Float) {
        val samples = pcmSamples
        if (samples.isEmpty()) return
        playbackCursor = (fraction.coerceIn(0f, 1f) * (samples.size - 1)).toDouble()
        _positionMs.value = ((playbackCursor * 1000.0) / sampleRate).toLong()
    }

    fun togglePlayPause() {
        if (_isPlaying.value) pause() else play()
    }

    fun play() {
        val samples = pcmSamples
        if (samples.isEmpty() || _isPlaying.value) return
        decayJob?.cancel()
        decayJob = null

        val minIdx = (trimStartFraction * samples.size).toDouble()
        val maxIdx = (trimEndFraction * samples.size).toDouble()
        if (playbackCursor < minIdx || playbackCursor >= maxIdx - 128) {
            playbackCursor = minIdx
        }

        _isPlaying.value = true
        renderJob = scope.launch {
            val sr = sampleRate
            val minBufBytes = AudioTrack.getMinBufferSize(
                sr,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(max(minBufBytes, 1024 * 4 * 2))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Exception) {
                _isPlaying.value = false
                return@launch
            }

            try {
                track.play()
                val chunkFrames = 1024
                val stereoOut = ShortArray(chunkFrames * 2)
                val fftInput = FloatArray(chunkFrames)

                while (isActive && _isPlaying.value) {
                    val data = pcmSamples
                    if (data.isEmpty()) break

                    val fx = fxParams
                    equalizer.update(fx.eqGainsDb, sr, fx.bassPunch)

                    val startSample = (trimStartFraction * data.size).toInt().coerceIn(0, data.size - 1)
                    val endSample = (trimEndFraction * data.size).toInt()
                        .coerceIn(startSample + min(128, data.size - startSample), data.size)
                    val regionLength = (endSample - startSample).coerceAtLeast(1)

                    val speed = fx.speed.coerceIn(0.5f, 2.0f)
                    val fadeInSamples = (fx.fadeInSec * sr * speed).toFloat()
                    val fadeOutSamples = (fx.fadeOutSec * sr * speed).toFloat()

                    val maxDelay = delayBuffer.size
                    val delaySamples = ((fx.echoDelayMs / 1000f) * sr).toInt().coerceIn(64, maxDelay - 1)

                    val panAngle = ((fx.pan.coerceIn(-1f, 1f) + 1f) * 0.25 * Math.PI)
                    val leftGain = (cos(panAngle) * 1.4142).toFloat().coerceIn(0f, 1.4f)
                    val rightGain = (sin(panAngle) * 1.4142).toFloat().coerceIn(0f, 1.4f)

                    var cursor = playbackCursor
                    if (cursor < startSample || cursor >= endSample) {
                        cursor = startSample.toDouble()
                    }

                    var ended = false
                    for (i in 0 until chunkFrames) {
                        if (cursor >= endSample) {
                            if (isLooping) {
                                cursor = startSample.toDouble()
                            } else {
                                ended = true
                                for (rem in i until chunkFrames) {
                                    fftInput[rem] = 0f
                                    stereoOut[rem * 2] = 0
                                    stereoOut[rem * 2 + 1] = 0
                                }
                                break
                            }
                        }

                        val i0 = cursor.toInt().coerceIn(startSample, endSample - 1)
                        val i1 = min(endSample - 1, i0 + 1)
                        val frac = (cursor - i0).toFloat()
                        var s = data[i0] + (data[i1] - data[i0]) * frac

                        // Real-time fade in/out preview inside trim region
                        val rel = (i0 - startSample).toFloat()
                        val relEnd = (endSample - 1 - i0).toFloat()
                        if (fadeInSamples > 1f && rel < fadeInSamples) {
                            s *= (rel / fadeInSamples).coerceIn(0f, 1f)
                        }
                        if (fadeOutSamples > 1f && relEnd < fadeOutSamples) {
                            s *= (relEnd / fadeOutSamples).coerceIn(0f, 1f)
                        }

                        // Real 5-band parametric EQ + bass punch saturation
                        s = equalizer.process(s)
                        if (fx.bassPunch > 0.01f) {
                            s = tanh((s * (1f + fx.bassPunch * 0.65f)).toDouble()).toFloat()
                        }

                        // Echo feedback delay
                        if (fx.echoMix > 0.01f) {
                            val rIdx = (delayIdx - delaySamples + maxDelay) % maxDelay
                            val delayed = delayBuffer[rIdx]
                            delayBuffer[delayIdx] = (delayed * 0.42f + s).coerceIn(-1.5f, 1.5f)
                            s += delayed * fx.echoMix
                        } else {
                            delayBuffer[delayIdx] = 0f
                        }
                        delayIdx = (delayIdx + 1) % maxDelay

                        // Master gain & gentle soft limiter
                        s = tanh((s * fx.masterGain).toDouble()).toFloat()
                        fftInput[i] = s

                        val sL = (s * leftGain * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                        val sR = (s * rightGain * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                        stereoOut[i * 2] = sL
                        stereoOut[i * 2 + 1] = sR

                        cursor += speed.toDouble()
                    }

                    playbackCursor = cursor
                    _positionMs.value = ((cursor * 1000.0) / sr).toLong()

                    val fftRes = fftProcessor.analyze(
                        pcmWindow = fftInput,
                        sampleRate = sr,
                        sensitivity = visualizerSensitivity
                    )
                    _visualizer.value = VisualizerSnapshot(
                        spectrum = fftRes.spectrum,
                        peakCaps = fftRes.peakCaps,
                        waveform = fftRes.waveform,
                        bassEnergy = fftRes.bassEnergy,
                        midEnergy = fftRes.midEnergy,
                        trebleEnergy = fftRes.trebleEnergy,
                        peakLevel = fftRes.peakLevel,
                        beatPulse = fftRes.beatPulse,
                        isClipping = fftRes.isClipping
                    )

                    track.write(stereoOut, 0, stereoOut.size)

                    if (ended) {
                        playbackCursor = startSample.toDouble()
                        _positionMs.value = ((playbackCursor * 1000.0) / sr).toLong()
                        _isPlaying.value = false
                        startIdleDecay()
                        break
                    }
                }
            } finally {
                try {
                    track.pause()
                    track.flush()
                    track.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun pause() {
        _isPlaying.value = false
        renderJob?.cancel()
        renderJob = null
        startIdleDecay()
    }

    private fun stopPlaybackInternal() {
        _isPlaying.value = false
        renderJob?.cancel()
        renderJob = null
        startIdleDecay()
    }

    private fun startIdleDecay() {
        decayJob?.cancel()
        decayJob = scope.launch {
            repeat(24) {
                val res = fftProcessor.decayIdle()
                _visualizer.value = VisualizerSnapshot(
                    spectrum = res.spectrum,
                    peakCaps = res.peakCaps,
                    waveform = res.waveform,
                    bassEnergy = res.bassEnergy,
                    midEnergy = res.midEnergy,
                    trebleEnergy = res.trebleEnergy,
                    peakLevel = res.peakLevel,
                    beatPulse = res.beatPulse,
                    isClipping = false
                )
                delay(28L)
            }
        }
    }

    fun release() {
        stopPlaybackInternal()
        decayJob?.cancel()
        scope.cancel()
    }
}
