package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Decodes local audio files (MP3, WAV, M4A, AAC, OGG, FLAC) into mono FloatArray PCM
 * using Android's MediaExtractor + MediaCodec APIs via SAF URI (zero storage permissions).
 */
object AudioDecoder {
    private const val MAX_DURATION_SEC = 120

    data class DecodedAudio(
        val title: String,
        val samples: FloatArray,
        val sampleRate: Int,
        val durationMs: Long
    )

    suspend fun decodeFromUri(context: Context, uri: Uri): DecodedAudio = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(context, uri)
            ?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() } ?: "Imported Track"

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            decodeWithExtractor(extractor, displayName)
        } finally {
            extractor.release()
        }
    }

    suspend fun decodeFromFile(file: File, title: String): DecodedAudio = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            decodeWithExtractor(extractor, title)
        } finally {
            extractor.release()
        }
    }

    private fun decodeWithExtractor(extractor: MediaExtractor, title: String): DecodedAudio {
        var audioTrackIdx = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) {
                audioTrackIdx = i
                format = f
                break
            }
        }
        if (audioTrackIdx < 0 || format == null) {
            throw IllegalArgumentException("No audio track found in selected file.")
        }

        extractor.selectTrack(audioTrackIdx)
        val mime = format.getString(MediaFormat.KEY_MIME)!!
        val srcSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
        val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
        } else 1
        val maxSamples = srcSampleRate * MAX_DURATION_SEC

        val codec = MediaCodec.createDecoderByType(mime)
        val collected = FloatChunkList(initialCapacity = min(maxSamples, srcSampleRate * 30))

        try {
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone && collected.size < maxSamples) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: continue
                        val read = extractor.readSampleData(inBuf, 0)
                        if (read < 0) {
                            codec.queueInputBuffer(
                                inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val totalShorts = shortBuf.remaining()
                        val frames = totalShorts / channels
                        for (f in 0 until frames) {
                            if (collected.size >= maxSamples) break
                            var sum = 0f
                            for (c in 0 until channels) {
                                sum += shortBuf.get() / 32768f
                            }
                            collected.add((sum / channels).coerceIn(-1f, 1f))
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }
        } finally {
            try {
                codec.stop()
            } catch (_: Exception) {
            }
            codec.release()
        }

        val samples = collected.toFloatArray()
        if (samples.isEmpty()) {
            throw IllegalStateException("Audio file decoded to empty buffer.")
        }
        val durationMs = ((samples.size.toLong() * 1000L) / srcSampleRate).coerceAtLeast(100L)
        return DecodedAudio(
            title = title,
            samples = samples,
            sampleRate = srcSampleRate,
            durationMs = durationMs
        )
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private class FloatChunkList(initialCapacity: Int) {
        private var data = FloatArray(initialCapacity.coerceAtLeast(4096))
        var size = 0
            private set

        fun add(v: Float) {
            if (size >= data.size) {
                val nextSize = (data.size * 1.5).toInt().coerceAtLeast(data.size + 4096)
                data = data.copyOf(nextSize)
            }
            data[size++] = v
        }

        fun toFloatArray(): FloatArray = data.copyOf(size)
    }
}
