package com.personal.storagecleaner.domain

import com.personal.storagecleaner.data.db.FileCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class PriorityRankerTest {

    @Test
    fun priorityFormulaMatchesBriefSpecification() {
        // 10 MB * 0.90 / 2.0 sec = 4.5
        val tenMb = 10L * 1024L * 1024L
        val score = PriorityRanker.computePriority(
            reclaimableBytes = tenMb,
            deleteProbability = 0.90,
            estimatedReviewSeconds = 2.0
        )
        assertEquals(4.5, score, 0.0001)
    }

    @Test
    fun ageCurveIncreasesForScreenshotsAndDecreasesForCameraPhotos() {
        val now = 1_750_000_000_000L
        val fiveDaysAgo = now - TimeUnit.DAYS.toMillis(5)
        val fourHundredDaysAgo = now - TimeUnit.DAYS.toMillis(400)

        val recentScreenshot = PriorityRanker.ageAdjustedDeleteProbability(
            FileCategory.SCREENSHOT, fiveDaysAgo, now
        )
        val oldScreenshot = PriorityRanker.ageAdjustedDeleteProbability(
            FileCategory.SCREENSHOT, fourHundredDaysAgo, now
        )
        assertTrue("Older screenshots should have higher P(delete)", oldScreenshot > recentScreenshot)

        val recentPhoto = PriorityRanker.ageAdjustedDeleteProbability(
            FileCategory.PHOTO, fiveDaysAgo, now
        )
        val oldPhoto = PriorityRanker.ageAdjustedDeleteProbability(
            FileCategory.PHOTO, fourHundredDaysAgo, now
        )
        assertTrue("Older camera photos should have LOWER P(delete)", oldPhoto < recentPhoto)
    }
}
