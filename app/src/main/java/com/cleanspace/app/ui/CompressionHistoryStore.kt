package com.cleanspace.app.ui

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class CompressedVideoRecord(
    val id: String,
    val originalItemId: String,
    val displayName: String,
    val targetLabel: String,
    val originalBytes: Long,
    val shrunkBytes: Long,
    val savedBytes: Long,
    val outputUri: String,
    val outputPath: String,
    val completedAtMillis: Long,
    val isHdrToneMapped: Boolean = false
)

/**
 * Lightweight, 100% offline JSON store for completed video compressions
 * so users can always inspect and play their compressed videos across app restarts.
 */
object CompressionHistoryStore {
    private const val FILE_NAME = "compressed_videos.json"
    private const val MAX_RECORDS = 200

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(context: Context): List<CompressedVideoRecord> = runCatching {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return emptyList()
        json.decodeFromString<List<CompressedVideoRecord>>(file.readText())
            .sortedByDescending { it.completedAtMillis }
    }.getOrDefault(emptyList())

    fun append(context: Context, record: CompressedVideoRecord): List<CompressedVideoRecord> {
        val updated = (listOf(record) + load(context).filterNot { it.id == record.id })
            .take(MAX_RECORDS)
        save(context, updated)
        return updated
    }

    fun clear(context: Context) {
        runCatching {
            val file = File(context.filesDir, FILE_NAME)
            if (file.exists()) file.delete()
        }
    }

    private fun save(context: Context, records: List<CompressedVideoRecord>) {
        runCatching {
            val file = File(context.filesDir, FILE_NAME)
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            tmp.writeText(json.encodeToString(records))
            if (!tmp.renameTo(file)) {
                file.writeText(json.encodeToString(records))
                tmp.delete()
            }
        }
    }
}
