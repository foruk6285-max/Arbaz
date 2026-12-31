package com.example.audio

import com.example.R
import com.example.model.TrackItem
import com.example.model.TrackSourceType
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Generates real, musical, multi-instrument synthesized PCM audio tracks
 * so PulseWave plays live audio with rich bass, mids, and treble right out of the box.
 */
object DemoTrackSynthesizer {
    const val SAMPLE_RATE = 44100

    fun getDemoTrackList(): List<TrackItem> = listOf(
        TrackItem(
            id = "demo_midnight_synth",
            title = "Midnight Synth",
            artist = "PulseWave Studio",
            durationMs = 24_000L,
            sampleRate = SAMPLE_RATE,
            bpm = 118,
            coverResId = R.drawable.img_cover_midnight_synth_1798747585972,
            sourceType = TrackSourceType.DEMO_SYNTH
        ),
        TrackItem(
            id = "demo_lofi_rain",
            title = "Lo-Fi Rain",
            artist = "Neon Vinyl",
            durationMs = 24_000L,
            sampleRate = SAMPLE_RATE,
            bpm = 84,
            coverResId = R.drawable.img_cover_lofi_rain_1798747587880,
            sourceType = TrackSourceType.DEMO_SYNTH
        ),
        TrackItem(
            id = "demo_bass_drop",
            title = "Bass Drop",
            artist = "Sub Frequency",
            durationMs = 20_000L,
            sampleRate = SAMPLE_RATE,
            bpm = 128,
            coverResId = R.drawable.img_cover_bass_drop_1798747587441,
            sourceType = TrackSourceType.DEMO_SYNTH
        )
    )

    fun synthesize(trackId: String): FloatArray = when (trackId) {
        "demo_lofi_rain" -> generateLoFiRain()
        "demo_bass_drop" -> generateBassDrop()
        else -> generateMidnightSynth()
    }

    private fun midiToHz(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

    private fun generateMidnightSynth(): FloatArray {
        val durationSec = 24.0
        val total = (SAMPLE_RATE * durationSec).toInt()
        val pcm = FloatArray(total)
        val bpm = 118.0
        val beatSec = 60.0 / bpm
        val stepSec = beatSec / 4.0
        val rng = Random(42)

        val bassNotes = intArrayOf(33, 33, 29, 29, 36, 36, 31, 31) // A1, F1, C2, G1
        val arpPatterns = arrayOf(
            intArrayOf(57, 60, 64, 69, 64, 60, 67, 64),
            intArrayOf(53, 57, 60, 65, 60, 57, 64, 60),
            intArrayOf(60, 64, 67, 72, 67, 64, 69, 64),
            intArrayOf(55, 59, 62, 67, 62, 59, 65, 62)
        )
        val leadMelody = intArrayOf(76, 0, 74, 72, 69, 0, 72, 74, 76, 0, 79, 76, 74, 0, 72, 69)

        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            val beatIdx = (t / beatSec).toInt()
            val beatPos = t - beatIdx * beatSec
            val barIdx = beatIdx / 4
            val stepIdx = (t / stepSec).toInt()
            val stepPos = t - stepIdx * stepSec

            // Sidechain ducking envelope synced to kick
            val sidechain = (1.0 - exp(-beatPos * 12.0) * 0.72).coerceIn(0.25, 1.0)

            // Punchy kick every beat
            val kickEnv = exp(-beatPos * 13.0)
            val kickFreq = 46.0 + 135.0 * exp(-beatPos * 32.0)
            val kick = sin(2.0 * PI * kickFreq * beatPos) * kickEnv * 0.62

            // Crisp snare on beats 2 & 4
            var snare = 0.0
            if (beatIdx % 2 == 1) {
                val sEnv = exp(-beatPos * 20.0)
                val noise = (rng.nextDouble() * 2.0 - 1.0) * 0.55
                val body = sin(2.0 * PI * 195.0 * beatPos) * 0.45
                snare = (noise + body) * sEnv * 0.30
            }

            // Off-beat shimmer hi-hat
            val hatStep = stepIdx % 4
            val hat = if (hatStep == 2 || hatStep == 3) {
                val hEnv = exp(-stepPos * 46.0)
                val hNoise = (rng.nextDouble() * 2.0 - 1.0)
                hNoise * hEnv * if (hatStep == 2) 0.14 else 0.07
            } else 0.0

            // Warm saw-like bassline
            val bMidi = bassNotes[(barIdx) % bassNotes.size]
            val bHz = midiToHz(bMidi)
            val bPhase = (t * bHz) % 1.0
            val bassSaw = (bPhase * 2.0 - 1.0) * 0.35 + sin(2.0 * PI * bHz * t) * 0.65
            val bass = bassSaw * sidechain * (0.34 + 0.12 * sin(2.0 * PI * 0.25 * t))

            // Retro arpeggio synth
            val arpSet = arpPatterns[(barIdx / 2) % arpPatterns.size]
            val aMidi = arpSet[stepIdx % arpSet.size]
            val aHz = midiToHz(aMidi)
            val aEnv = exp(-stepPos * 9.5)
            val arp = (sin(2.0 * PI * aHz * t) * 0.6 + sin(4.0 * PI * aHz * t) * 0.25 +
                sin(6.0 * PI * aHz * t) * 0.15) * aEnv * sidechain * 0.22

            // Lead hook in second half
            var lead = 0.0
            if (barIdx >= 2) {
                val lNote = leadMelody[(stepIdx / 2) % leadMelody.size]
                if (lNote > 0) {
                    val lPos = t - (stepIdx / 2) * (stepSec * 2.0)
                    val lHz = midiToHz(lNote)
                    val lEnv = exp(-lPos * 4.5) * (1.0 - exp(-lPos * 80.0))
                    val vib = sin(2.0 * PI * 5.2 * t) * 0.004 * lHz
                    lead = (sin(2.0 * PI * (lHz + vib) * t) * 0.7 +
                        sin(4.0 * PI * lHz * t) * 0.25) * lEnv * 0.20
                }
            }

            // Gentle master soft clip
            pcm[i] = tanh((kick + snare + hat + bass + arp + lead) * 1.15).toFloat() * 0.88f
        }
        return normalizePeak(pcm, 0.9f)
    }

    private fun generateLoFiRain(): FloatArray {
        val durationSec = 24.0
        val total = (SAMPLE_RATE * durationSec).toInt()
        val pcm = FloatArray(total)
        val bpm = 84.0
        val beatSec = 60.0 / bpm
        val rng = Random(99)

        val chords = arrayOf(
            intArrayOf(57, 60, 64, 67), // Am7
            intArrayOf(53, 57, 60, 64), // Fmaj7
            intArrayOf(55, 59, 62, 65), // G7
            intArrayOf(52, 55, 59, 62)  // Em7
        )
        var prevRain = 0.0

        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            val beatIdx = (t / beatSec).toInt()
            val beatPos = t - beatIdx * beatSec
            val barIdx = beatIdx / 4
            val barPos = t - barIdx * (beatSec * 4.0)

            // Soft dusty kick on 1 and syncopated 2.5
            var kick = 0.0
            if (beatIdx % 4 == 0) {
                kick = sin(2.0 * PI * (50.0 + 75.0 * exp(-beatPos * 26.0)) * beatPos) *
                    exp(-beatPos * 10.0) * 0.45
            } else if (beatIdx % 4 == 2 && beatPos > beatSec * 0.5) {
                val p = beatPos - beatSec * 0.5
                kick = sin(2.0 * PI * (50.0 + 70.0 * exp(-p * 26.0)) * p) * exp(-p * 11.0) * 0.35
            }

            // Warm snare rim on 2 and 4
            var snare = 0.0
            if (beatIdx % 2 == 1) {
                val env = exp(-beatPos * 18.0)
                snare = ((rng.nextDouble() * 2.0 - 1.0) * 0.35 + sin(2.0 * PI * 210.0 * beatPos) * 0.4) * env * 0.22
            }

            // Electric piano warm chord pad
            val chord = chords[barIdx % chords.size]
            val chordEnv = exp(-barPos * 0.9) * (1.0 - exp(-barPos * 42.0))
            var pad = 0.0
            for (note in chord) {
                val hz = midiToHz(note)
                val wobble = sin(2.0 * PI * 1.4 * t) * 0.0025 * hz
                pad += sin(2.0 * PI * (hz + wobble) * t) * 0.11 +
                    sin(4.0 * PI * hz * t) * 0.03 * exp(-barPos * 1.8)
            }
            pad *= chordEnv

            // Soft sub bass following chord root
            val rootHz = midiToHz(chord[0] - 12)
            val bass = sin(2.0 * PI * rootHz * t) * exp(-barPos * 1.1) * 0.28

            // Filtered rain texture + subtle vinyl crackle
            val white = rng.nextDouble() * 2.0 - 1.0
            prevRain = prevRain * 0.92 + white * 0.08
            val crackle = if (rng.nextInt(4500) == 0) (rng.nextDouble() * 0.28) else 0.0

            pcm[i] = tanh((kick + snare + pad + bass + prevRain * 0.14 + crackle) * 1.1).toFloat() * 0.85f
        }
        return normalizePeak(pcm, 0.86f)
    }

    private fun generateBassDrop(): FloatArray {
        val durationSec = 20.0
        val total = (SAMPLE_RATE * durationSec).toInt()
        val pcm = FloatArray(total)
        val bpm = 128.0
        val beatSec = 60.0 / bpm
        val stepSec = beatSec / 4.0
        val rng = Random(7)

        val dropNotes = intArrayOf(28, 28, 28, 31, 33, 33, 31, 26) // E1, G1, A1, D1
        val leadSeq = intArrayOf(64, 67, 71, 67, 69, 67, 64, 62)

        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            val beatIdx = (t / beatSec).toInt()
            val beatPos = t - beatIdx * beatSec
            val barIdx = beatIdx / 4
            val stepIdx = (t / stepSec).toInt()
            val stepPos = t - stepIdx * stepSec

            val isRiser = barIdx < 2
            var sample = 0.0

            if (isRiser) {
                val prog = (t / (beatSec * 8.0)).coerceIn(0.0, 1.0)
                val riseHz = 110.0 + prog * prog * 880.0
                val sweep = sin(2.0 * PI * riseHz * t) * (0.12 + prog * 0.25)
                val noise = (rng.nextDouble() * 2.0 - 1.0) * prog * 0.14
                val rollRate = if (prog > 0.6) stepPos else beatPos
                val rollKick = sin(2.0 * PI * (55.0 + 130.0 * exp(-rollRate * 32.0)) * rollRate) *
                    exp(-rollRate * 16.0) * 0.45
                sample = sweep + noise + rollKick
            } else {
                // Heavy EDM 4-on-the-floor kick
                val kickEnv = exp(-beatPos * 12.0)
                val kickHz = 44.0 + 160.0 * exp(-beatPos * 35.0)
                val kick = sin(2.0 * PI * kickHz * beatPos) * kickEnv * 0.72

                // Clap on 2 & 4
                var clap = 0.0
                if (beatIdx % 2 == 1) {
                    val cEnv = exp(-beatPos * 22.0)
                    clap = (rng.nextDouble() * 2.0 - 1.0) * cEnv * 0.34
                }

                // Bright hi-hat ticks
                val hat = if (stepIdx % 2 == 1) {
                    (rng.nextDouble() * 2.0 - 1.0) * exp(-stepPos * 48.0) * 0.16
                } else 0.0

                // Aggressive wobble sub-bass
                val bMidi = dropNotes[beatIdx % dropNotes.size]
                val bHz = midiToHz(bMidi)
                val wobble = 0.55 + 0.45 * sin(2.0 * PI * 4.0 * t)
                val phase = (t * bHz) % 1.0
                val sub = sin(2.0 * PI * bHz * t) * 0.65 + (phase * 2.0 - 1.0) * 0.35
                val sidechain = (1.0 - exp(-beatPos * 14.0) * 0.8).coerceIn(0.2, 1.0)
                val bass = sub * wobble * sidechain * 0.48

                // Plucky synth lead
                val lMidi = leadSeq[stepIdx % leadSeq.size]
                val lHz = midiToHz(lMidi)
                val lEnv = exp(-stepPos * 12.0)
                val lPhase = (t * lHz) % 1.0
                val lead = ((lPhase * 2.0 - 1.0) * 0.45 + sin(2.0 * PI * lHz * t) * 0.55) * lEnv * 0.24

                sample = kick + clap + hat + bass + lead
            }

            pcm[i] = tanh(sample * 1.25).toFloat() * 0.90f
        }
        return normalizePeak(pcm, 0.92f)
    }

    private fun normalizePeak(pcm: FloatArray, targetPeak: Float): FloatArray {
        var maxAbs = 0f
        for (s in pcm) {
            val a = if (s < 0f) -s else s
            if (a > maxAbs) maxAbs = a
        }
        if (maxAbs > 0.0001f) {
            val scale = targetPeak / maxAbs
            for (i in pcm.indices) {
                pcm[i] *= scale
            }
        }
        return pcm
    }
}
