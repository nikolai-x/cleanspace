package com.personal.storagecleaner.domain.phase3

import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.data.db.ReviewedState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class QuestGrouperTest {

    private fun recordOn(year: Int, month: Int, day: Int, sizeMb: Long, category: FileCategory): FileRecordEntity {
        val millis = LocalDate.of(year, month, day)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val path = "/storage/emulated/0/DCIM/Camera/${year}_${month}_${day}_${sizeMb}.jpg"
        return FileRecordEntity(
            fileKey = path.lowercase(),
            mediaStoreUri = "content://media/external/images/media/${path.hashCode()}",
            absolutePath = path,
            displayName = path.substringAfterLast('/'),
            sizeBytes = sizeMb * 1024L * 1024L,
            dateTakenMillis = millis,
            dateModifiedMillis = millis,
            mimeType = if (category == FileCategory.VIDEO) "video/mp4" else "image/jpeg",
            bucketName = "Camera",
            parentFolderPath = "/storage/emulated/0/DCIM/Camera",
            category = category,
            reviewedState = ReviewedState.UNSEEN
        )
    }

    @Test
    fun mergesSmallMonthsIntoQuartersAndSortsByReclaimableMbNotDate() {
        val files = listOf(
            // Small months in Q1 2026 (10 MB + 12 MB < 50 MB each) -> should merge into Q1 2026
            recordOn(2026, 1, 10, sizeMb = 10, FileCategory.PHOTO),
            recordOn(2026, 2, 15, sizeMb = 12, FileCategory.PHOTO),
            // Large older month (July 2025, 400 MB video) -> should rank #1 despite being older!
            recordOn(2025, 7, 4, sizeMb = 400, FileCategory.VIDEO),
            // Medium recent month (October 2026, 100 MB photo) -> should rank #2
            recordOn(2026, 10, 1, sizeMb = 100, FileCategory.PHOTO)
        )

        val quests = QuestGrouper.buildQuests(files, zoneId = ZoneOffset.UTC)
        assertEquals(3, quests.size)

        // Sorted by reclaimable MB descending, NOT date
        assertEquals("July 2025", quests[0].title)
        assertFalse(quests[0].isQuarterMerged)

        assertEquals("October 2026", quests[1].title)
        assertFalse(quests[1].isQuarterMerged)

        assertEquals("Q1 2026", quests[2].title)
        assertTrue(quests[2].isQuarterMerged)
        assertEquals(2, quests[2].files.size)

        // Verify Newest-first and Oldest-first sort modes
        val newestFirst = QuestGrouper.sortQuests(quests, TimelineSortOrder.NEWEST_FIRST)
        assertEquals("October 2026", newestFirst.first().title)

        val oldestFirst = QuestGrouper.sortQuests(quests, TimelineSortOrder.OLDEST_FIRST)
        assertEquals("July 2025", oldestFirst.first().title)
    }
}
