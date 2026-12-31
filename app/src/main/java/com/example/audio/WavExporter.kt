package com.example.audio

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.model.AudioFxParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Renders edited PCM audio through the complete DSP chain (Trim, Speed, Fade In/Out,
 * 5-band Biquad EQ, Bass Punch drive, Echo delay, Stereo Pan, Master Gain) and writes
 * a standard 16-bit Stereo PCM WAV file.
 */
object WavExporter {

    suspend fun exportToWav(
        samples: FloatArray,
        sampleRate: Int,
        trimStartFraction: Float,
        trimEndFraction: Float,
        fx: AudioFxParams,
        outputFile: File,
        onProgress: (Float) -> Unit
    ): Long = withContext(Dispatchers.Default) {
        outputFile.parentFile?.mkdirs()

        val startIdx = (trimStartFraction.coerceIn(0f, 0.98f) * samples.size).toInt()
        val endIdx = (trimEndFraction.coerceIn(0.02f, 1f) * samples.size).toInt()
            .coerceAtLeast(startIdx + min(512, samples.size - startIdx))
            .coerceAtMost(samples.size)

        val srcLength = (endIdx - startIdx).coerceAtLeast(1)
        val speed = fx.speed.coerceIn(0.5f, 2.0f)
        val outFrames = max(1, (srcLength / speed).toInt())

        val eq = FiveBandEqualizer(sampleRate)
        eq.update(fx.eqGainsDb, sampleRate, fx.bassPunch)

        val maxDelaySamples = (sampleRate * 0.5f).toInt().coerceAtLeast(1)
        val delaySamples = ((fx.echoDelayMs / 1000f) * sampleRate).toInt().coerceIn(64, maxDelaySamples - 1)
        val delayBuffer = FloatArray(maxDelaySamples)
        var delayIdx = 0

        val fadeInFrames = (fx.fadeInSec * sampleRate).toInt().coerceAtLeast(0)
        val fadeOutFrames = (fx.fadeOutSec * sampleRate).toInt().coerceAtLeast(0)

        val panAngle = ((fx.pan.coerceIn(-1f, 1f) + 1f) * 0.25 * Math.PI)
        val leftGain = (cos(panAngle) * 1.4142).toFloat().coerceIn(0f, 1.4f)
        val rightGain = (sin(panAngle) * 1.4142).toFloat().coerceIn(0f, 1.4f)

        val channels = 2
        val bitsPerSample = 16
        val dataSize = outFrames * channels * (bitsPerSample / 8)

        BufferedOutputStream(FileOutputStream(outputFile), 64 * 1024).use { out ->
            writeWavHeader(out, dataSize, sampleRate, channels, bitsPerSample)

            val chunkFrames = 4096
            val byteBuf = ByteArray(chunkFrames * channels * 2)
            var framePos = 0

            while (framePos < outFrames) {
                val count = min(chunkFrames, outFrames - framePos)
                var bIdx = 0

                for (i in 0 until count) {
                    val f = framePos + i
                    val srcPos = startIdx + f * speed
                    val i0 = srcPos.toInt().coerceIn(startIdx, endIdx - 1)
                    val i1 = min(endIdx - 1, i0 + 1)
                    val frac = srcPos - i0
                    var s = samples[i0] + (samples[i1] - samples[i0]) * frac

                    // Fade In / Out envelope
                    if (fadeInFrames > 0 && f < fadeInFrames) {
                        s *= f.toFloat() / fadeInFrames
                    }
                    if (fadeOutFrames > 0 && f >= outFrames - fadeOutFrames) {
                        s *= ((outFrames - 1 - f).toFloat() / fadeOutFrames).coerceAtLeast(0f)
                    }

                    // 5-band parametric EQ + bass punch
                    s = eq.process(s)
                    if (fx.bassPunch > 0.01f) {
                        val drive = 1f + fx.bassPunch * 0.65f
                        s = tanh((s * drive).toDouble()).toFloat()
                    }

                    // Echo feedback delay
                    if (fx.echoMix > 0.01f) {
                        val readIdx = (delayIdx - delaySamples + maxDelaySamples) % maxDelaySamples
                        val delayed = delayBuffer[readIdx]
                        val fb = (delayed * 0.42f + s).coerceIn(-1.5f, 1.5f)
                        delayBuffer[delayIdx] = fb
                        s += delayed * fx.echoMix
                    } else {
                        delayBuffer[delayIdx] = 0f
                    }
                    delayIdx = (delayIdx + 1) % maxDelaySamples

                    // Master gain + gentle limiter
                    s = tanh((s * fx.masterGain).toDouble()).toFloat()

                    val sL = (s * leftGain * 32767f).toInt().coerceIn(-32768, 32767)
                    val sR = (s * rightGain * 32767f).toInt().coerceIn(-32768, 32767)

                    byteBuf[bIdx++] = (sL and 0xFF).toByte()
                    byteBuf[bIdx++] = ((sL shr 8) and 0xFF).toByte()
                    byteBuf[bIdx++] = (sR and 0xFF).toByte()
                    byteBuf[bIdx++] = ((sR shr 8) and 0xFF).toByte()
                }

                out.write(byteBuf, 0, bIdx)
                framePos += count
                onProgress((framePos.toFloat() / outFrames).coerceIn(0f, 1f))
            }
            out.flush()
        }

        ((outFrames.toLong() * 1000L) / sampleRate).coerceAtLeast(100L)
    }

    suspend fun saveToDeviceMusicFolder(
        context: Context,
        sourceFile: File,
        title: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val safeName = title.replace(Regex("[^a-zA-Z0-9._ -]"), "_").ifBlank { "PulseWave_Mix" }
            val fileName = "$safeName.wav"
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                put(MediaStore.Audio.Media.TITLE, safeName)
                put(MediaStore.Audio.Media.ARTIST, "PulseWave Studio")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/PulseWave")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            } ?: return@withContext false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                resolver.update(uri, done, null, null)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun writeWavHeader(
        out: OutputStream,
        dataSize: Int,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val chunkSize = 36 + dataSize

        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }

        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        writeIntLE(chunkSize)
        out.write("WAVE".toByteArray(Charsets.US_ASCII))
        out.write("fmt ".toByteArray(Charsets.US_ASCII))
        writeIntLE(16) // PCM subchunk size
        writeShortLE(1) // AudioFormat = 1 (PCM)
        writeShortLE(channels)
        writeIntLE(sampleRate)
        writeIntLE(byteRate)
        writeShortLE(blockAlign)
        writeShortLE(bitsPerSample)
        out.write("data".toByteArray(Charsets.US_ASCII))
        writeIntLE(dataSize)
    }
}
