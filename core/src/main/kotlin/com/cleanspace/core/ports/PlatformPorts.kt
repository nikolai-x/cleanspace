package com.cleanspace.core.ports

import com.cleanspace.core.model.AppUsageInfo
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.TrashEntry

data class FileVerification(
    val itemId: String,
    val existsAndReadable: Boolean,
    val currentSizeBytes: Long,
    val currentModifiedMillis: Long
)

data class ImageMetrics(
    val dHash: Long,
    val sharpness: Double,
    val meanBrightness: Double,
    val brightPixelRatio: Double,
    val edgeDensity: Double
)

data class VideoMetrics(
    val firstFrameDHash: Long?,
    val midFrameDHash: Long? = null,
    val endFrameDHash: Long? = null,
    val darkOrBlurryFrames: Int,
    val frameDiffMean: Double,
    val isShaky: Boolean
)

data class TrashOperationResult(
    val batchId: String,
    val trashedCount: Int,
    val trashedBytes: Long,
    val skippedReasons: Map<String, String> = emptyMap(),
    val requiresUserConfirmationUris: List<String> = emptyList()
)

data class ShrinkResult(
    val success: Boolean,
    /** The finished copy. On Android it is private to the app until the user keeps it. */
    val output: MediaItem? = null,
    val originalBytes: Long = 0L,
    val shrunkBytes: Long = 0L,
    val isHdrToneMapped: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Core platform interface 1: MediaLibrary.
 * Lists items and incremental changes, verifies files right before acting.
 */
interface MediaLibrary {
    suspend fun scanIncremental(
        sinceEpochSeconds: Long,
        includeAllFiles: Boolean,
        includeHiddenFolders: Boolean
    ): List<MediaItem>

    suspend fun verifyItems(items: List<MediaItem>): Map<String, FileVerification>
}

/**
 * Core platform interface 2: Analyzer.
 * Computes hashes, sharpness (bokeh-safe 3x3 grid), brightness, edge density, and video frames.
 */
interface Analyzer {
    suspend fun computePartialHash(item: MediaItem): String?
    suspend fun computeFullSha256(item: MediaItem): String?
    suspend fun analyzePhoto(item: MediaItem): ImageMetrics?
    suspend fun analyzeVideo(item: MediaItem): VideoMetrics?
}

/**
 * Core platform interface 3: Trash.
 * Moves to system media trash or holding folder, restores, empties, expires after 30 days.
 */
interface Trash {
    suspend fun moveToTrash(
        items: List<MediaItem>,
        card: CleanupCard?,
        label: String
    ): TrashOperationResult

    suspend fun restoreEntries(entryIds: List<String>): Int
    suspend fun restoreBatch(batchId: String): Int
    suspend fun emptyEntries(entryIds: List<String>): Long
    suspend fun expireOldHoldingEntries(nowMillis: Long): Int
    suspend fun listActiveTrash(): List<TrashEntry>
}

enum class ShrinkTarget(val heightPx: Int, val label: String, val note: String) {
    ORIGINAL(Int.MAX_VALUE, "Original resolution", "Preserves dimensions; quality still depends on the clip"),
    P1440(1440, "1440p HEVC", "Retains more detail from high-resolution footage"),
    P1080(1080, "1080p HEVC", "Balanced detail and size"),
    P720(720, "720p HEVC", "Smaller, with softer fine detail"),
    P480(480, "480p HEVC", "Smallest, with the most detail lost")
}

/**
 * Core platform interface 4: Compressor.
 * Shrinks video to target resolution (1440p/1080p/720p/480p) HEVC with free-space check, HDR handling, metadata copy & verification.
 */
interface Compressor {
    suspend fun shrinkVideo(
        item: MediaItem,
        target: ShrinkTarget = ShrinkTarget.P1080,
        trimStartMs: Long? = null,
        trimEndMs: Long? = null,
        onProgress: (Float) -> Unit
    ): ShrinkResult
}

/**
 * Core platform interface 5: AppStats.
 * Reads installed app sizes and last-opened timestamps (full flavor only).
 */
interface AppStats {
    fun hasUsagePermission(): Boolean
    suspend fun listAppUsage(nowMillis: Long): List<AppUsageInfo>
}
