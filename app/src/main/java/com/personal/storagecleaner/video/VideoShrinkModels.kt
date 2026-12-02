package com.personal.storagecleaner.video

import com.personal.storagecleaner.data.db.FileRecordEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VideoShrinkCandidate(
    val file: FileRecordEntity,
    val resolutionLabel: String,
    val projectedShrunkBytes: Long,
    val projectedSavingsBytes: Long,
    val is4kOrHigher: Boolean
)

sealed interface VideoShrinkJobState {
    data object Idle : VideoShrinkJobState
    data class Running(
        val originalFileKey: String,
        val displayName: String,
        val progressPercent: Int,
        val isHdr10PlusDetected: Boolean,
        val hdrStrategyLabel: String
    ) : VideoShrinkJobState

    data class Completed(
        val originalFile: FileRecordEntity,
        val shrunkFilePath: String,
        val originalBytes: Long,
        val shrunkBytes: Long,
        val isHdr10PlusDetected: Boolean,
        val hdrStrategyLabel: String,
        val metadataPreserved: Boolean
    ) : VideoShrinkJobState {
        val actualSavingsBytes: Long
            get() = (originalBytes - shrunkBytes).coerceAtLeast(0L)
    }

    data class Failed(
        val displayName: String,
        val message: String
    ) : VideoShrinkJobState
}

/**
 * Pure-Kotlin projection estimator for 4K -> 1080p HEVC hardware shrinking.
 */
object VideoProjectionCalculator {

    fun buildCandidate(file: FileRecordEntity): VideoShrinkCandidate {
        val maxDim = maxOf(file.width, file.height)
        val minDim = minOf(file.width, file.height)
        val is4k = maxDim >= 3840 || minDim >= 2160
        val resLabel = when {
            maxDim >= 7680 -> "8K"
            is4k -> "4K"
            maxDim >= 1920 || minDim >= 1080 -> "1080p"
            maxDim > 0 -> "${minDim}p"
            else -> "HD"
        }
        // Typical Galaxy S23 4K60/4K30 -> 1080p HEVC yields ~23% of original size (420 MB -> ~96 MB)
        val ratio = when {
            maxDim >= 7680 -> 0.14
            is4k -> 0.23
            else -> 0.48
        }
        val projected = (file.sizeBytes * ratio).toLong().coerceAtLeast(1024L * 1024L)
        val savings = (file.sizeBytes - projected).coerceAtLeast(0L)
        return VideoShrinkCandidate(
            file = file,
            resolutionLabel = resLabel,
            projectedShrunkBytes = projected,
            projectedSavingsBytes = savings,
            is4kOrHigher = is4k
        )
    }
}

object VideoShrinkProgressBus {
    private val _state = MutableStateFlow<VideoShrinkJobState>(VideoShrinkJobState.Idle)
    val state: StateFlow<VideoShrinkJobState> = _state.asStateFlow()

    fun emit(newState: VideoShrinkJobState) {
        _state.value = newState
    }

    fun reset() {
        _state.value = VideoShrinkJobState.Idle
    }
}
