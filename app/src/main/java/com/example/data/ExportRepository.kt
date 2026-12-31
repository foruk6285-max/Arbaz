package com.example.data

import android.content.Context
import android.media.MediaMetadataRetriever
import com.example.model.TrackItem
import com.example.model.TrackSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Manages exported WAV tracks stored locally inside the app's private exports directory.
 */
class ExportRepository(private val context: Context) {
    val exportsDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    suspend fun listExportedTracks(): List<TrackItem> = withContext(Dispatchers.IO) {
        val files = exportsDir.listFiles { f -> f.isFile && f.extension.equals("wav", ignoreCase = true) }
            ?: return@withContext emptyList()

        files.sortedByDescending { it.lastModified() }.map { file ->
            val durationMs = readDurationMs(file)
            TrackItem(
                id = "export_${file.name}",
                title = file.nameWithoutExtension.replace('_', ' '),
                artist = "Exported WAV",
                durationMs = durationMs,
                sampleRate = 44100,
                sourceType = TrackSourceType.EXPORTED,
                filePath = file.absolutePath,
                fileSizeBytes = file.length(),
                createdAtMs = file.lastModified()
            )
        }
    }

    fun createExportFile(rawTitle: String): File {
        val cleanBase = rawTitle
            .trim()
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { "PulseWave_Mix" }
            .take(36)
        var candidate = File(exportsDir, "$cleanBase.wav")
        var idx = 1
        while (candidate.exists()) {
            candidate = File(exportsDir, "${cleanBase}_$idx.wav")
            idx++
        }
        return candidate
    }

    suspend fun deleteExport(track: TrackItem): Boolean = withContext(Dispatchers.IO) {
        val path = track.filePath ?: return@withContext false
        val file = File(path)
        if (file.exists()) file.delete() else false
    }

    private fun readDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: estimateWavDurationMs(file.length())
        } catch (_: Exception) {
            estimateWavDurationMs(file.length())
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun estimateWavDurationMs(bytes: Long): Long {
        val dataBytes = (bytes - 44L).coerceAtLeast(0L)
        // 44100 Hz * 2 channels * 2 bytes = 176400 bytes/sec
        return ((dataBytes * 1000L) / 176400L).coerceAtLeast(100L)
    }
}
