package com.cleanspace.platform.compressor

import android.content.Context
import android.util.AtomicFile
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.TrashEntry
import com.cleanspace.core.ports.ShrinkTarget
import com.cleanspace.core.rules.VideoCompressionEstimator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
enum class CompressionJobStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED
}

@Serializable
data class CompressionJobRecord(
    val id: String,
    val item: MediaItem,
    val targetHeightPx: Int,
    val targetLabel: String,
    val estimatedSavedBytes: Long,
    val trimStartMs: Long? = null,
    val trimEndMs: Long? = null,
    val status: CompressionJobStatus = CompressionJobStatus.QUEUED,
    val progress: Float = 0f,
    val originalBytes: Long = item.sizeBytes,
    val shrunkBytes: Long? = null,
    val savedBytes: Long = 0L,
    val outputUri: String? = null,
    val outputPath: String? = null,
    val errorMessage: String? = null,
    val queuedAtMillis: Long = System.currentTimeMillis(),
    val completedAtMillis: Long? = null
) {
    val target: ShrinkTarget
        get() = resolveTarget()

    val isTrim: Boolean
        get() = trimStartMs != null && trimEndMs != null && trimEndMs > trimStartMs

    fun resolveTarget(): ShrinkTarget =
        ShrinkTarget.entries.firstOrNull { it.heightPx == targetHeightPx } ?: ShrinkTarget.P1080
}

/** Trash ID of an original whose gallery entry now holds the smaller copy, so the two are never mixed up. */
fun replacedOriginalId(recordId: String): String = "replaced_$recordId"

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
    val isHdrToneMapped: Boolean = false,
    val originalUri: String = "",
    val originalPath: String = "",
    val originalItem: MediaItem? = null,
    val outputItem: MediaItem? = null,
    /** Remembered when compressing, in case the original is gone by the time the copy is saved. */
    val originalDateAddedSeconds: Long? = null
) {
    /** The copy is still in the app's private storage, so no gallery has seen it. */
    val isPrivateCopy: Boolean
        get() = PrivateCopies.isPrivate(outputItem)

    fun privateCopyExists(): Boolean = isPrivateCopy && File(outputPath).isFile

    /** The copy was written into the original's own gallery entry; the original is in the holding folder. */
    val replacedInPlace: Boolean
        get() = outputItem != null && outputItem.id == originalItemId

    /** Whether [entry] is this record's original in the trash. */
    fun isOriginalIn(entry: TrashEntry): Boolean =
        entry.itemId == if (replacedInPlace) replacedOriginalId(id) else originalItemId
}

/**
 * Process-wide, disk-backed compression queue & history store shared between
 * CleanSpaceViewModel (UI) and VideoCompressionWorker (Foreground WorkManager service).
 * Survives screen locks, app switching, and process restarts.
 */
class CompressionQueueStore private constructor(private val appContext: Context) {

    companion object {
        private const val QUEUE_FILE = "compression_queue.json"
        private const val HISTORY_FILE = "compressed_videos.json"
        private const val MAX_HISTORY = 200

        @Volatile
        private var INSTANCE: CompressionQueueStore? = null

        fun getInstance(context: Context): CompressionQueueStore {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: CompressionQueueStore(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val ioLock = Any()
    private val cancelLock = Any()
    private var activeJobId: String? = null
    private var activeCancelAction: (() -> Unit)? = null

    private val _queue = MutableStateFlow(loadQueueRecoveringRunning())
    val queue: StateFlow<List<CompressionJobRecord>> = _queue.asStateFlow()

    private val _history = MutableStateFlow(loadHistory())
    val history: StateFlow<List<CompressedVideoRecord>> = _history.asStateFlow()

    fun enqueue(item: MediaItem, target: ShrinkTarget): CompressionJobRecord? {
        val alreadyActive = _queue.value.any {
            it.item.id == item.id &&
                (it.status == CompressionJobStatus.QUEUED || it.status == CompressionJobStatus.RUNNING)
        }
        if (alreadyActive) return null

        val est = VideoCompressionEstimator.estimate(item, target)
        val job = CompressionJobRecord(
            id = "cmp_${UUID.randomUUID().toString().take(8)}",
            item = item,
            targetHeightPx = target.heightPx,
            targetLabel = target.label,
            estimatedSavedBytes = est.estimatedSavedBytes
        )
        _queue.update { it + job }
        persistQueue()
        return job
    }

    fun enqueueTrim(
        item: MediaItem,
        startMs: Long,
        endMs: Long,
        target: ShrinkTarget
    ): CompressionJobRecord? {
        val alreadyActive = _queue.value.any {
            it.item.id == item.id &&
                (it.status == CompressionJobStatus.QUEUED || it.status == CompressionJobStatus.RUNNING)
        }
        if (alreadyActive) return null

        val keptMs = (endMs - startMs).coerceAtLeast(500L)
        val trimmedSource = item.copy(durationMillis = keptMs)
        val ratio = if (item.durationMillis > 0L) {
            (keptMs.toDouble() / item.durationMillis.toDouble()).coerceIn(0.05, 1.0)
        } else 0.7
        val estOutBytes = if (target == ShrinkTarget.ORIGINAL) {
            (item.sizeBytes * ratio * 0.85).toLong()
        } else {
            VideoCompressionEstimator.estimate(trimmedSource, target).estimatedOutputBytes
        }
        val estSaved = (item.sizeBytes - estOutBytes).coerceAtLeast(0L)
        val rangeLabel = "${formatClockShort(startMs)}–${formatClockShort(endMs)}"
        val label = if (target == ShrinkTarget.ORIGINAL) "Trim $rangeLabel" else "Trim $rangeLabel · ${target.label}"

        val job = CompressionJobRecord(
            id = "trm_${UUID.randomUUID().toString().take(8)}",
            item = item,
            targetHeightPx = target.heightPx,
            targetLabel = label,
            estimatedSavedBytes = estSaved,
            trimStartMs = startMs,
            trimEndMs = endMs
        )
        _queue.update { it + job }
        persistQueue()
        return job
    }

    private fun formatClockShort(ms: Long): String {
        val sec = (ms / 1000L).coerceAtLeast(0L)
        return "%d:%02d".format(sec / 60L, sec % 60L)
    }

    fun enqueueBatch(items: List<MediaItem>, target: ShrinkTarget? = null): List<CompressionJobRecord> {
        val activeIds = _queue.value
            .filter { it.status == CompressionJobStatus.QUEUED || it.status == CompressionJobStatus.RUNNING }
            .map { it.item.id }
            .toSet()

        val added = items
            .filter { it.id !in activeIds }
            .map { video ->
                val chosen = target ?: VideoCompressionEstimator.recommendedTarget(video)
                val est = VideoCompressionEstimator.estimate(video, chosen)
                CompressionJobRecord(
                    id = "cmp_${UUID.randomUUID().toString().take(8)}",
                    item = video,
                    targetHeightPx = chosen.heightPx,
                    targetLabel = chosen.label,
                    estimatedSavedBytes = est.estimatedSavedBytes
                )
            }
        if (added.isNotEmpty()) {
            _queue.update { it + added }
            persistQueue()
        }
        return added
    }

    fun nextQueuedJob(): CompressionJobRecord? =
        _queue.value.firstOrNull { it.status == CompressionJobStatus.QUEUED }

    fun markRunning(jobId: String) {
        _queue.update { list ->
            list.map {
                if (it.id == jobId) it.copy(status = CompressionJobStatus.RUNNING, progress = 0f) else it
            }
        }
        persistQueue()
    }

    fun updateProgress(jobId: String, progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        _queue.update { list ->
            list.map {
                if (it.id == jobId && it.status == CompressionJobStatus.RUNNING) {
                    it.copy(progress = clamped)
                } else it
            }
        }
    }

    fun markCompleted(jobId: String, record: CompressedVideoRecord) {
        synchronized(ioLock) {
            val updated = limitHistory(
                listOf(record) + _history.value.filterNot { it.id == record.id }, MAX_HISTORY
            ) { it.privateCopyExists() }
            persistHistory(updated)
            _history.value = updated
        }
        _queue.update { list -> list.filterNot { it.id == jobId } }
        persistQueue()
    }

    /** Save the new output before allowing either of the source copies to be removed. */
    fun recordOutputPlacement(recordId: String, output: MediaItem): Boolean = synchronized(ioLock) {
        val history = _history.value
        if (history.none { it.id == recordId }) return@synchronized false
        val updated = history.map { record ->
            if (record.id == recordId) {
                record.copy(outputUri = output.uri, outputPath = output.path, outputItem = output)
            } else record
        }
        if (!persistHistory(updated)) return@synchronized false
        _history.value = updated
        true
    }

    fun markFailed(jobId: String, errorMessage: String) {
        _queue.update { list ->
            list.map {
                if (it.id == jobId) {
                    it.copy(
                        status = CompressionJobStatus.FAILED,
                        errorMessage = errorMessage,
                        completedAtMillis = System.currentTimeMillis()
                    )
                } else it
            }
        }
        persistQueue()
    }

    fun registerActiveCancel(jobId: String, cancelAction: () -> Unit) {
        synchronized(cancelLock) {
            activeJobId = jobId
            activeCancelAction = cancelAction
        }
    }

    fun clearActiveCancel(jobId: String) {
        synchronized(cancelLock) {
            if (activeJobId == jobId) {
                activeJobId = null
                activeCancelAction = null
            }
        }
    }

    fun isCancelled(jobId: String): Boolean {
        val current = _queue.value.firstOrNull { it.id == jobId }
        return current == null || current.status == CompressionJobStatus.CANCELLED
    }

    fun cancelJob(jobId: String): CompressionJobRecord? {
        val target = _queue.value.firstOrNull { it.id == jobId } ?: return null
        when (target.status) {
            CompressionJobStatus.QUEUED -> {
                _queue.update { list -> list.filterNot { it.id == jobId } }
                persistQueue()
            }
            CompressionJobStatus.RUNNING -> {
                _queue.update { list ->
                    list.map { if (it.id == jobId) it.copy(status = CompressionJobStatus.CANCELLED) else it }
                }
                val cancelFn = synchronized(cancelLock) {
                    if (activeJobId == jobId) activeCancelAction else null
                }
                runCatching { cancelFn?.invoke() }
                persistQueue()
            }
            else -> {
                _queue.update { list -> list.filterNot { it.id == jobId } }
                persistQueue()
            }
        }
        return target
    }

    fun removeJob(jobId: String) {
        _queue.update { list -> list.filterNot { it.id == jobId } }
        persistQueue()
    }

    fun clearQueued() {
        _queue.update { list -> list.filterNot { it.status == CompressionJobStatus.QUEUED } }
        persistQueue()
    }

    /** Clears the list except for private copies: removing their record would lose the only way to reach them. */
    fun clearHistory(): Int = synchronized(ioLock) {
        val undecided = _history.value.filter { it.privateCopyExists() }
        if (undecided.isEmpty()) historyFile().delete() else persistHistory(undecided)
        _history.value = undecided
        undecided.size
    }

    private fun historyFile() = AtomicFile(File(appContext.filesDir, HISTORY_FILE))

    private fun loadQueueRecoveringRunning(): List<CompressionJobRecord> = synchronized(ioLock) {
        runCatching {
            val file = File(appContext.filesDir, QUEUE_FILE)
            if (!file.exists()) return emptyList()
            val decoded = json.decodeFromString<List<CompressionJobRecord>>(file.readText())
            // Recover interrupted RUNNING jobs back to QUEUED so WorkManager resumes them automatically
            decoded
                .filter { it.status != CompressionJobStatus.CANCELLED && it.status != CompressionJobStatus.COMPLETED }
                .map {
                    if (it.status == CompressionJobStatus.RUNNING) {
                        it.copy(status = CompressionJobStatus.QUEUED, progress = 0f)
                    } else it
                }
        }.getOrDefault(emptyList())
    }

    private fun loadHistory(): List<CompressedVideoRecord> = synchronized(ioLock) {
        runCatching {
            json.decodeFromString<List<CompressedVideoRecord>>(historyFile().readFully().decodeToString())
                .sortedByDescending { it.completedAtMillis }
        }.getOrDefault(emptyList())
    }

    private fun persistQueue() = synchronized(ioLock) {
        runCatching {
            val file = File(appContext.filesDir, QUEUE_FILE)
            val tmp = File(appContext.filesDir, "$QUEUE_FILE.tmp")
            tmp.writeText(json.encodeToString(_queue.value))
            if (!tmp.renameTo(file)) {
                file.writeText(json.encodeToString(_queue.value))
                tmp.delete()
            }
        }
    }

    private fun persistHistory(records: List<CompressedVideoRecord>): Boolean {
        return runCatching {
            val file = historyFile()
            val stream = file.startWrite()
            try {
                stream.write(json.encodeToString(records).encodeToByteArray())
                file.finishWrite(stream)
            } catch (error: Exception) {
                file.failWrite(stream)
                throw error
            }
        }.isSuccess
    }
}
