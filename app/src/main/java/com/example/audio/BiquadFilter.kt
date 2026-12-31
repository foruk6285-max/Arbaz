package com.example.audio

import com.example.model.EQ_FREQUENCIES_HZ
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Audio EQ Cookbook biquad filter for real-time 5-band parametric EQ processing
 * and frequency response curve rendering.
 */
class BiquadFilter {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0

    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    fun configurePeaking(sampleRate: Int, freqHz: Float, gainDb: Float, q: Float = 1.2f) {
        val sr = sampleRate.toDouble().coerceAtLeast(8000.0)
        val f = freqHz.toDouble().coerceIn(20.0, sr * 0.45)
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f / sr
        val cosW = cos(w0)
        val alpha = sin(w0) / (2.0 * q)

        val rawB0 = 1.0 + alpha * a
        val rawB1 = -2.0 * cosW
        val rawB2 = 1.0 - alpha * a
        val rawA0 = 1.0 + alpha / a
        val rawA1 = -2.0 * cosW
        val rawA2 = 1.0 - alpha / a

        b0 = rawB0 / rawA0
        b1 = rawB1 / rawA0
        b2 = rawB2 / rawA0
        a1 = rawA1 / rawA0
        a2 = rawA2 / rawA0
    }

    fun configureLowShelf(sampleRate: Int, freqHz: Float, gainDb: Float, slope: Float = 0.9f) {
        val sr = sampleRate.toDouble().coerceAtLeast(8000.0)
        val f = freqHz.toDouble().coerceIn(20.0, sr * 0.45)
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f / sr
        val cosW = cos(w0)
        val sinW = sin(w0)
        val alpha = sinW / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val rawB0 = a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)
        val rawB1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)
        val rawB2 = a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)
        val rawA0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
        val rawA1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW)
        val rawA2 = (a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha

        b0 = rawB0 / rawA0
        b1 = rawB1 / rawA0
        b2 = rawB2 / rawA0
        a1 = rawA1 / rawA0
        a2 = rawA2 / rawA0
    }

    fun configureHighShelf(sampleRate: Int, freqHz: Float, gainDb: Float, slope: Float = 0.9f) {
        val sr = sampleRate.toDouble().coerceAtLeast(8000.0)
        val f = freqHz.toDouble().coerceIn(20.0, sr * 0.45)
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f / sr
        val cosW = cos(w0)
        val sinW = sin(w0)
        val alpha = sinW / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val rawB0 = a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha)
        val rawB1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)
        val rawB2 = a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha)
        val rawA0 = (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha
        val rawA1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW)
        val rawA2 = (a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha

        b0 = rawB0 / rawA0
        b1 = rawB1 / rawA0
        b2 = rawB2 / rawA0
        a1 = rawA1 / rawA0
        a2 = rawA2 / rawA0
    }

    fun process(sample: Float): Float {
        val x = sample.toDouble()
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1
        x1 = x
        y2 = y1
        y1 = y
        return y.toFloat()
    }

    fun magnitudeDbAt(sampleRate: Int, freqHz: Double): Double {
        val w = 2.0 * PI * freqHz / sampleRate.toDouble()
        val cos1 = cos(w)
        val sin1 = sin(w)
        val cos2 = cos(2.0 * w)
        val sin2 = sin(2.0 * w)

        val numRe = b0 + b1 * cos1 + b2 * cos2
        val numIm = -(b1 * sin1 + b2 * sin2)
        val denRe = 1.0 + a1 * cos1 + a2 * cos2
        val denIm = -(a1 * sin1 + a2 * sin2)

        val numMag2 = numRe * numRe + numIm * numIm
        val denMag2 = (denRe * denRe + denIm * denIm).coerceAtLeast(1e-12)
        return 10.0 * log10((numMag2 / denMag2).coerceAtLeast(1e-12))
    }

    fun reset() {
        x1 = 0.0
        x2 = 0.0
        y1 = 0.0
        y2 = 0.0
    }
}

class FiveBandEqualizer(private var sampleRate: Int = 44100) {
    private val filters = Array(5) { BiquadFilter() }
    private var lastGains = listOf(0f, 0f, 0f, 0f, 0f)
    private var lastBassPunch = 0f

    init {
        update(lastGains, sampleRate, 0f)
    }

    fun update(gainsDb: List<Float>, sampleRate: Int, bassPunch: Float = 0f) {
        if (sampleRate == this.sampleRate && gainsDb == lastGains && bassPunch == lastBassPunch) {
            return
        }
        this.sampleRate = sampleRate
        this.lastGains = gainsDb.toList()
        this.lastBassPunch = bassPunch

        val g0 = (gainsDb.getOrElse(0) { 0f } + bassPunch * 7.5f).coerceIn(-15f, 18f)
        val g1 = (gainsDb.getOrElse(1) { 0f } + bassPunch * 3.5f).coerceIn(-15f, 16f)
        val g2 = gainsDb.getOrElse(2) { 0f }.coerceIn(-12f, 12f)
        val g3 = gainsDb.getOrElse(3) { 0f }.coerceIn(-12f, 12f)
        val g4 = gainsDb.getOrElse(4) { 0f }.coerceIn(-12f, 12f)

        filters[0].configureLowShelf(sampleRate, EQ_FREQUENCIES_HZ[0], g0)
        filters[1].configurePeaking(sampleRate, EQ_FREQUENCIES_HZ[1], g1, q = 1.15f)
        filters[2].configurePeaking(sampleRate, EQ_FREQUENCIES_HZ[2], g2, q = 1.15f)
        filters[3].configurePeaking(sampleRate, EQ_FREQUENCIES_HZ[3], g3, q = 1.15f)
        filters[4].configureHighShelf(sampleRate, EQ_FREQUENCIES_HZ[4], g4)
    }

    fun process(sample: Float): Float {
        var s = sample
        for (i in filters.indices) {
            s = filters[i].process(s)
        }
        return s
    }

    fun reset() {
        filters.forEach { it.reset() }
    }

    companion object {
        fun computeCurveDb(gainsDb: List<Float>, sampleRate: Int = 44100, points: Int = 80): List<Float> {
            val temp = Array(5) { BiquadFilter() }
            temp[0].configureLowShelf(sampleRate, EQ_FREQUENCIES_HZ[0], gainsDb.getOrElse(0) { 0f })
            temp[1].configurePeaking(sampleRate, EQ_FREQUENCIES_HZ[1], gainsDb.getOrElse(1) { 0f }, q = 1.15f)
            temp[2].configurePeaking(sampleRate, EQ_FREQUENCIES_HZ[2], gainsDb.getOrElse(2) { 0f }, q = 1.15f)
            temp[3].configurePeaking(sampleRate, EQ_FREQUENCIES_HZ[3], gainsDb.getOrElse(3) { 0f }, q = 1.15f)
            temp[4].configureHighShelf(sampleRate, EQ_FREQUENCIES_HZ[4], gainsDb.getOrElse(4) { 0f })

            val minF = 30.0
            val maxF = 18000.0
            return List(points) { i ->
                val t = i.toDouble() / (points - 1).coerceAtLeast(1)
                val freq = minF * (maxF / minF).pow(t)
                var totalDb = 0.0
                for (f in temp) totalDb += f.magnitudeDbAt(sampleRate, freq)
                totalDb.toFloat().coerceIn(-16f, 16f)
            }
        }
    }
}
