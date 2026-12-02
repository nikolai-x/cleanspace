package com.personal.storagecleaner.domain.phase3

import com.personal.storagecleaner.data.db.FileRecordEntity
import java.util.concurrent.TimeUnit

data class MultiTakeVideoGroup(
    val groupId: String,
    val takes: List<FileRecordEntity>,
    val totalBytes: Long
) {
    /**
     * Multi-Take Videos are NEVER auto-picked; potential savings assume user keeps 1 take.
     */
    val potentialSavingsBytes: Long
        get() = if (takes.size >= 2) totalBytes - takes.minOf { it.sizeBytes } else 0L
}

/**
 * Step 3 of every Quest: Multi-Take Videos
 * Groups 2+ large videos taken within 10 minutes.
 * NEVER auto-picks a winner — all takes start unchecked so the user compares Keyframe Strips.
 */
class MultiTakeVideoDetector {

    companion object {
        val MULTI_TAKE_WINDOW_MILLIS: Long = TimeUnit.MINUTES.toMillis(10)
        const val DEFAULT_MIN_TAKE_BYTES: Long = 10L * 1024L * 1024L // 10 MB
    }

    fun detect(
        videos: List<FileRecordEntity>,
        minTakeBytes: Long = DEFAULT_MIN_TAKE_BYTES
    ): List<MultiTakeVideoGroup> {
        val eligible = videos
            .filter { it.sizeBytes >= minTakeBytes }
            .sortedBy { it.dateTakenMillis }
        if (eligible.size < 2) return emptyList()

        val clusters = mutableListOf<MutableList<FileRecordEntity>>()
        for (video in eligible) {
            val last = clusters.lastOrNull()
            if (last == null ||
                video.dateTakenMillis - last.last().dateTakenMillis > MULTI_TAKE_WINDOW_MILLIS
            ) {
                clusters += mutableListOf(video)
            } else {
                last += video
            }
        }

        return clusters
            .filter { it.size >= 2 }
            .map { takes ->
                MultiTakeVideoGroup(
                    groupId = "multitake_${takes.first().fileKey.hashCode()}",
                    takes = takes,
                    totalBytes = takes.sumOf { it.sizeBytes }
                )
            }
            .sortedByDescending { it.potentialSavingsBytes }
    }
}
