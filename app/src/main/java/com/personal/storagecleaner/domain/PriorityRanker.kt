package com.personal.storagecleaner.domain

import com.personal.storagecleaner.data.db.FileCategory
import java.util.concurrent.TimeUnit

object PriorityRanker {

    const val PRE_SELECT_THRESHOLD = 0.80

    /**
     * Attention-Weighted Priority Formula:
     * Priority = (Space Reclaimed (MB) * P(delete)) / Estimated Review Seconds
     */
    fun computePriority(
        reclaimableBytes: Long,
        deleteProbability: Double,
        estimatedReviewSeconds: Double
    ): Double {
        val reclaimableMb = reclaimableBytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
        val clampedProb = deleteProbability.coerceIn(0.0, 1.0)
        val safeSeconds = estimatedReviewSeconds.coerceAtLeast(0.5)
        return (reclaimableMb * clampedProb) / safeSeconds
    }

    /**
     * Category-specific age curve:
     * - Age INCREASES P(delete) for screenshots and temporary downloads.
     * - Age DECREASES P(delete) for personal Camera photos/videos (older memories are more precious).
     */
    fun ageAdjustedDeleteProbability(
        category: FileCategory,
        fileTimestampMillis: Long,
        nowMillis: Long,
        screenshotOldAgeDays: Int = 60
    ): Double {
        val ageDays = TimeUnit.MILLISECONDS.toDays((nowMillis - fileTimestampMillis).coerceAtLeast(0L))
        return when (category) {
            FileCategory.SCREENSHOT -> {
                when {
                    ageDays >= screenshotOldAgeDays * 2 -> 0.84
                    ageDays >= screenshotOldAgeDays -> 0.72
                    ageDays >= 14 -> 0.50
                    else -> 0.25
                }
            }
            FileCategory.DOWNLOAD -> {
                when {
                    ageDays >= 90 -> 0.78
                    ageDays >= 30 -> 0.62
                    else -> 0.35
                }
            }
            FileCategory.WHATSAPP_SENT -> 0.92 // Only used when DCIM/Camera original is confirmed
            FileCategory.PHOTO, FileCategory.VIDEO -> {
                // Older camera memories have LOWER delete probability
                when {
                    ageDays >= 365 -> 0.15
                    ageDays >= 90 -> 0.25
                    else -> 0.35
                }
            }
            FileCategory.OTHER -> 0.40
        }
    }

    fun shouldPreSelect(deleteProbability: Double): Boolean =
        deleteProbability >= PRE_SELECT_THRESHOLD
}
