package com.example.audio

import kotlin.math.abs
import kotlin.math.max

/**
 * Computes normalized visual waveform bars and applies real PCM editing operations
 * (trim, cut, reverse, normalize).
 */
object WaveformCalculator {

    fun computePeaks(samples: FloatArray, barCount: Int = 220): List<Float> {
        if (samples.isEmpty() || barCount <= 0) return emptyList()
        val chunk = max(1, samples.size / barCount)
        val raw = FloatArray(barCount)
        var maxPeak = 0.001f

        for (i in 0 until barCount) {
            val start = i * chunk
            if (start >= samples.size) break
            val end = minOf(samples.size, start + chunk)
            var peak = 0f
            var sumSq = 0f
            var count = 0
            // Stride slightly on very long tracks for instant UI updates
            val step = max(1, (end - start) / 64)
            var j = start
            while (j < end) {
                val v = abs(samples[j])
                if (v > peak) peak = v
                sumSq += v * v
                count++
                j += step
            }
            val rms = if (count > 0) kotlin.math.sqrt(sumSq / count) else 0f
            val blended = peak * 0.65f + rms * 0.35f
            raw[i] = blended
            if (blended > maxPeak) maxPeak = blended
        }

        return raw.map { (it / maxPeak).coerceIn(0.06f, 1f) }
    }

    fun trim(samples: FloatArray, startFraction: Float, endFraction: Float): FloatArray {
        if (samples.isEmpty()) return samples
        val sIdx = (startFraction.coerceIn(0f, 0.98f) * samples.size).toInt()
        val eIdx = (endFraction.coerceIn(0.02f, 1f) * samples.size).toInt()
            .coerceAtLeast(sIdx + minOf(256, samples.size - sIdx))
            .coerceAtMost(samples.size)
        return samples.copyOfRange(sIdx, eIdx)
    }

    fun cutSelection(samples: FloatArray, startFraction: Float, endFraction: Float): FloatArray {
        if (samples.isEmpty()) return samples
        val sIdx = (startFraction.coerceIn(0f, 0.98f) * samples.size).toInt()
        val eIdx = (endFraction.coerceIn(0.02f, 1f) * samples.size).toInt().coerceAtMost(samples.size)
        if (eIdx <= sIdx || (sIdx == 0 && eIdx >= samples.size - 256)) return samples

        val remaining = sIdx + (samples.size - eIdx)
        if (remaining < 256) return samples

        val result = FloatArray(remaining)
        System.arraycopy(samples, 0, result, 0, sIdx)
        System.arraycopy(samples, eIdx, result, sIdx, samples.size - eIdx)

        // Subtle 256-sample cross-smoothing around cut splice to prevent clicks
        val fadeLen = minOf(200, minOf(sIdx, samples.size - eIdx))
        for (i in 0 until fadeLen) {
            val factor = i.toFloat() / fadeLen
            if (sIdx - fadeLen + i >= 0) {
                result[sIdx - fadeLen + i] *= (1f - factor * 0.5f)
            }
            if (sIdx + i < result.size) {
                result[sIdx + i] *= (0.5f + factor * 0.5f)
            }
        }
        return result
    }

    fun reverse(samples: FloatArray): FloatArray {
        val out = FloatArray(samples.size)
        val last = samples.size - 1
        for (i in samples.indices) {
            out[i] = samples[last - i]
        }
        return out
    }

    fun normalize(samples: FloatArray, targetPeak: Float = 0.94f): FloatArray {
        var maxAbs = 0f
        for (s in samples) {
            val a = abs(s)
            if (a > maxAbs) maxAbs = a
        }
        if (maxAbs < 0.0001f) return samples.copyOf()
        val scale = targetPeak / maxAbs
        return FloatArray(samples.size) { (samples[it] * scale).coerceIn(-1f, 1f) }
    }
}
