package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin Radix-2 Cooley-Tukey FFT processor that computes smoothed
 * logarithmic frequency bins, falling peak-hold caps, and beat pulse energy
 * directly from live PCM audio frames.
 */
class FftProcessor(
    private val fftSize: Int = 1024,
    private val numBands: Int = 64
) {
    private val real = FloatArray(fftSize)
    private val imag = FloatArray(fftSize)
    private val window = FloatArray(fftSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat()
    }
    private val magnitudes = FloatArray(fftSize / 2)
    private val smoothedBands = FloatArray(numBands)
    private val peakCaps = FloatArray(numBands)
    private val bandHoldCounters = IntArray(numBands)
    private val waveformOut = FloatArray(128)
    private var prevBass = 0f
    private var beatPulse = 0f
    private var smoothPeak = 0f

    // Precomputed logarithmic frequency bin indices
    private val bandStartBin = IntArray(numBands)
    private val bandEndBin = IntArray(numBands)

    init {
        val half = fftSize / 2
        val minFreq = 32.0
        val maxFreq = 16000.0
        val nyquist = 22050.0
        for (b in 0 until numBands) {
            val f0 = minFreq * (maxFreq / minFreq).pow(b.toDouble() / numBands)
            val f1 = minFreq * (maxFreq / minFreq).pow((b + 1).toDouble() / numBands)
            val start = ((f0 / nyquist) * half).toInt().coerceIn(1, half - 2)
            val end = max(start + 1, ((f1 / nyquist) * half).toInt().coerceIn(start + 1, half - 1))
            bandStartBin[b] = start
            bandEndBin[b] = end
        }
    }

    data class Result(
        val spectrum: FloatArray,
        val peakCaps: FloatArray,
        val waveform: FloatArray,
        val bassEnergy: Float,
        val midEnergy: Float,
        val trebleEnergy: Float,
        val peakLevel: Float,
        val beatPulse: Float,
        val isClipping: Boolean
    )

    fun analyze(
        pcmWindow: FloatArray,
        sampleRate: Int,
        sensitivity: Float = 1.15f
    ): Result {
        var maxSample = 0f
        val count = min(pcmWindow.size, fftSize)

        for (i in 0 until fftSize) {
            val s = if (i < count) pcmWindow[i] else 0f
            val absS = if (s < 0f) -s else s
            if (absS > maxSample) maxSample = absS
            real[i] = s * window[i]
            imag[i] = 0f
        }

        // Downsampled time-domain waveform for oscilloscope view
        val wfStep = max(1, count / waveformOut.size)
        for (i in waveformOut.indices) {
            val idx = (i * wfStep).coerceIn(0, max(0, count - 1))
            waveformOut[i] = if (count > 0) (pcmWindow[idx] * sensitivity).coerceIn(-1f, 1f) else 0f
        }

        fftInPlace(real, imag)

        val normFactor = 2.0f / fftSize
        val half = fftSize / 2
        for (i in 1 until half) {
            val mag = sqrt(real[i] * real[i] + imag[i] * imag[i]) * normFactor
            magnitudes[i] = mag
        }

        val srScale = 44100.0 / sampleRate.coerceAtLeast(8000)
        var bassSum = 0f
        var midSum = 0f
        var trebleSum = 0f

        for (b in 0 until numBands) {
            val sIdx = (bandStartBin[b] * srScale).toInt().coerceIn(1, half - 2)
            val eIdx = max(sIdx + 1, (bandEndBin[b] * srScale).toInt().coerceIn(sIdx + 1, half - 1))
            var peakBin = 0f
            var avgBin = 0f
            for (k in sIdx until eIdx) {
                val v = magnitudes[k]
                if (v > peakBin) peakBin = v
                avgBin += v
            }
            avgBin /= (eIdx - sIdx).coerceAtLeast(1)

            // Mix peak + average for lively musical response
            val raw = (peakBin * 0.65f + avgBin * 0.35f) * sensitivity
            // Subtle high-frequency tilt so treble bars dance crisply too
            val freqTilt = 1f + (b.toFloat() / numBands) * 1.65f
            val dbScaled = (ln(1f + raw * freqTilt * 14f) / ln(15f)).coerceIn(0f, 1f)

            val prev = smoothedBands[b]
            val next = if (dbScaled > prev) {
                prev + (dbScaled - prev) * 0.72f
            } else {
                prev * 0.80f + dbScaled * 0.20f
            }
            smoothedBands[b] = next.coerceIn(0f, 1f)

            // Falling peak-hold caps
            if (smoothedBands[b] >= peakCaps[b]) {
                peakCaps[b] = smoothedBands[b]
                bandHoldCounters[b] = 8
            } else if (bandHoldCounters[b] > 0) {
                bandHoldCounters[b]--
            } else {
                peakCaps[b] = (peakCaps[b] - 0.022f).coerceAtLeast(0f)
            }

            when {
                b < 14 -> bassSum += smoothedBands[b]
                b < 40 -> midSum += smoothedBands[b]
                else -> trebleSum += smoothedBands[b]
            }
        }

        val bass = (bassSum / 14f).coerceIn(0f, 1f)
        val mid = (midSum / 26f).coerceIn(0f, 1f)
        val treble = (trebleSum / (numBands - 40)).coerceIn(0f, 1f)

        val bassDelta = bass - prevBass
        prevBass = bass
        beatPulse = if (bassDelta > 0.055f && bass > 0.32f) {
            min(1f, bass * 1.25f)
        } else {
            (beatPulse * 0.84f).coerceAtLeast(0f)
        }

        smoothPeak = if (maxSample > smoothPeak) maxSample else smoothPeak * 0.88f

        return Result(
            spectrum = smoothedBands.copyOf(),
            peakCaps = peakCaps.copyOf(),
            waveform = waveformOut.copyOf(),
            bassEnergy = bass,
            midEnergy = mid,
            trebleEnergy = treble,
            peakLevel = smoothPeak.coerceIn(0f, 1.2f),
            beatPulse = beatPulse,
            isClipping = maxSample >= 0.99f
        )
    }

    fun decayIdle(): Result {
        for (b in 0 until numBands) {
            smoothedBands[b] = (smoothedBands[b] * 0.84f).coerceAtLeast(0f)
            peakCaps[b] = (peakCaps[b] - 0.025f).coerceAtLeast(0f)
        }
        for (i in waveformOut.indices) {
            waveformOut[i] *= 0.8f
        }
        beatPulse *= 0.82f
        smoothPeak *= 0.82f
        return Result(
            spectrum = smoothedBands.copyOf(),
            peakCaps = peakCaps.copyOf(),
            waveform = waveformOut.copyOf(),
            bassEnergy = 0f,
            midEnergy = 0f,
            trebleEnergy = 0f,
            peakLevel = smoothPeak,
            beatPulse = beatPulse,
            isClipping = false
        )
    }

    private fun fftInPlace(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]
                re[i] = re[j]
                re[j] = tr
                val ti = im[i]
                im[i] = im[j]
                im[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wlenCos = cos(ang).toFloat()
            val wlenSin = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var wRe = 1f
                var wIm = 0f
                val halfLen = len shr 1
                for (k in 0 until halfLen) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + halfLen] * wRe - im[i + k + halfLen] * wIm
                    val vIm = re[i + k + halfLen] * wIm + im[i + k + halfLen] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + halfLen] = uRe - vRe
                    im[i + k + halfLen] = uIm - vIm
                    val nextRe = wRe * wlenCos - wIm * wlenSin
                    wIm = wRe * wlenSin + wIm * wlenCos
                    wRe = nextRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}
