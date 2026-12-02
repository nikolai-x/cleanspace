package com.personal.storagecleaner.domain.phase3

import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.data.db.ReviewedState
import com.personal.storagecleaner.domain.DuplicateGroup
import com.personal.storagecleaner.video.VideoShrinkCandidate
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

enum class TimelineSortOrder(val label: String) {
    HIGHEST_IMPACT("Highest savings"),
    NEWEST_FIRST("Newest first"),
    OLDEST_FIRST("Oldest first")
}

data class SpaceSortedQuest(
    val questId: String,
    val title: String,
    val shortTitle: String,
    val year: Int,
    val coverImagePath: String?,
    val sortDateKey: Long,
    val isQuarterMerged: Boolean,
    /** Unreviewed/staged files remaining in this month/quarter. */
    val files: List<FileRecordEntity>,
    val totalFileCount: Int,
    val reviewedFileCount: Int,
    val totalBytes: Long,
    val estimatedReclaimableBytes: Long
) {
    val reviewedPercent: Int
        get() = if (totalFileCount <= 0) 100 else ((reviewedFileCount * 100) / totalFileCount).coerceIn(0, 100)

    val isCompleted: Boolean
        get() = totalFileCount > 0 && files.isEmpty()

    val statusLabel: String
        get() = when {
            isCompleted -> "Completed • All candidates reviewed"
            reviewedPercent > 0 -> "$reviewedPercent% reviewed"
            else -> "Ready to review"
        }
}

/**
 * Structured 7-step Monthly Cleanup session inside each Month / Quarter:
 * 1. Exact duplicates and unnecessary copies (cross-month intelligence)
 * 2. Oversized videos suitable for compression
 * 3. Accidental photos and recordings
 * 4. Near-identical photo bursts
 * 5. Multiple takes of videos
 * 6. Temporary screenshots and obsolete information (incl. OCR text containment)
 * 7. Similar memories requiring personal judgment (NEVER auto-selected)
 */
data class QuestDetailAnalysis(
    val questId: String,
    val exactDuplicates: List<DuplicateGroup>,
    val oversizedVideos: List<VideoShrinkCandidate>,
    val instantJunk: List<InstantJunkItem>,
    val accidentalVideos: List<AccidentalVideoItem>,
    val burstGroups: List<BurstGroup>,
    val multiTakeVideos: List<MultiTakeVideoGroup>,
    val redundantScreenshots: List<RedundantScreenshotMatch>,
    val temporaryUtilities: List<TemporaryUtilityItem>,
    val similarEventGroups: List<SimilarEventGroup>
)

/**
 * Monthly Cleanup Timeline Grouper:
 * - Groups gallery media by Month (merging quiet months into Quarters).
 * - Computes live review progress from Room's per-file reviewedState (shared with Discover).
 * - Supports sorting by Highest impact (default), Newest first, or Oldest first.
 */
object QuestGrouper {

    const val DEFAULT_MIN_MONTH_BYTES: Long = 50L * 1024L * 1024L // 50 MB
    const val DEFAULT_MIN_MONTH_FILES: Int = 15

    fun buildQuests(
        files: List<FileRecordEntity>,
        sortOrder: TimelineSortOrder = TimelineSortOrder.HIGHEST_IMPACT,
        zoneId: ZoneId = ZoneId.systemDefault(),
        minMonthBytes: Long = DEFAULT_MIN_MONTH_BYTES,
        minMonthFiles: Int = DEFAULT_MIN_MONTH_FILES
    ): List<SpaceSortedQuest> {
        val galleryFiles = files.filter {
            it.category == FileCategory.PHOTO ||
                it.category == FileCategory.VIDEO ||
                it.category == FileCategory.SCREENSHOT
        }
        if (galleryFiles.isEmpty()) return emptyList()

        val byMonth = galleryFiles.groupBy { record ->
            val ldt = Instant.ofEpochMilli(record.dateTakenMillis).atZone(zoneId).toLocalDate()
            YearMonth.of(ldt.year, ldt.month)
        }

        val quests = mutableListOf<SpaceSortedQuest>()
        val smallMonthsByQuarter = mutableMapOf<Pair<Int, Int>, MutableList<FileRecordEntity>>()

        for ((ym, monthFiles) in byMonth) {
            val totalBytes = monthFiles.sumOf { it.sizeBytes }
            val isSmallMonth = totalBytes < minMonthBytes && monthFiles.size < minMonthFiles
            if (isSmallMonth) {
                val quarter = ((ym.monthValue - 1) / 3) + 1
                smallMonthsByQuarter.getOrPut(ym.year to quarter) { mutableListOf() }.addAll(monthFiles)
            } else {
                val monthName = ym.month.getDisplayName(TextStyle.FULL, Locale.US)
                val remaining = monthFiles.filter {
                    it.reviewedState == ReviewedState.UNSEEN || it.reviewedState == ReviewedState.STAGED
                }
                val reviewed = monthFiles.size - remaining.size
                val cover = monthFiles
                    .firstOrNull { it.category == FileCategory.PHOTO }?.absolutePath
                    ?: monthFiles.firstOrNull()?.absolutePath
                quests += SpaceSortedQuest(
                    questId = "month_${ym.year}_${ym.monthValue}",
                    title = "$monthName ${ym.year}",
                    shortTitle = monthName,
                    year = ym.year,
                    coverImagePath = cover,
                    sortDateKey = ym.year * 100L + ym.monthValue,
                    isQuarterMerged = false,
                    files = remaining,
                    totalFileCount = monthFiles.size,
                    reviewedFileCount = reviewed,
                    totalBytes = totalBytes,
                    estimatedReclaimableBytes = estimateReclaimableBytes(remaining)
                )
            }
        }

        for ((yearQuarter, qFiles) in smallMonthsByQuarter) {
            val (year, quarter) = yearQuarter
            val totalBytes = qFiles.sumOf { it.sizeBytes }
            val remaining = qFiles.filter {
                it.reviewedState == ReviewedState.UNSEEN || it.reviewedState == ReviewedState.STAGED
            }
            val reviewed = qFiles.size - remaining.size
            val cover = qFiles
                .firstOrNull { it.category == FileCategory.PHOTO }?.absolutePath
                ?: qFiles.firstOrNull()?.absolutePath
            quests += SpaceSortedQuest(
                questId = "quarter_${year}_Q$quarter",
                title = "Q$quarter $year",
                shortTitle = "Q$quarter",
                year = year,
                coverImagePath = cover,
                sortDateKey = year * 100L + (quarter * 3L),
                isQuarterMerged = true,
                files = remaining,
                totalFileCount = qFiles.size,
                reviewedFileCount = reviewed,
                totalBytes = totalBytes,
                estimatedReclaimableBytes = estimateReclaimableBytes(remaining)
            )
        }

        return sortQuests(quests, sortOrder)
    }

    fun sortQuests(
        quests: List<SpaceSortedQuest>,
        sortOrder: TimelineSortOrder
    ): List<SpaceSortedQuest> {
        return when (sortOrder) {
            TimelineSortOrder.HIGHEST_IMPACT ->
                quests.sortedWith(
                    compareBy<SpaceSortedQuest> { it.isCompleted }
                        .thenByDescending { it.estimatedReclaimableBytes }
                )
            TimelineSortOrder.NEWEST_FIRST ->
                quests.sortedByDescending { it.sortDateKey }
            TimelineSortOrder.OLDEST_FIRST ->
                quests.sortedBy { it.sortDateKey }
        }
    }

    private fun estimateReclaimableBytes(files: List<FileRecordEntity>): Long {
        return files.sumOf { file ->
            val factor = when (file.category) {
                FileCategory.SCREENSHOT -> 0.60
                FileCategory.VIDEO -> 0.45
                FileCategory.PHOTO -> 0.25
                else -> 0.20
            }
            (file.sizeBytes * factor).toLong()
        }
    }
}
