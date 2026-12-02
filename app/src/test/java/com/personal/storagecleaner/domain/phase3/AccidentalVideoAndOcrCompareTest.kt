package com.personal.storagecleaner.domain.phase3

import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.domain.PersonalPreferenceLearner
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccidentalVideoAndOcrCompareTest {

    @Test
    fun detectsDarkPocketVideoRecording() = runTest {
        val clip = FileRecordEntity(
            fileKey = "/storage/emulated/0/dcim/camera/pocket.mp4",
            mediaStoreUri = null,
            absolutePath = "/storage/emulated/0/DCIM/Camera/pocket.mp4",
            displayName = "pocket.mp4",
            sizeBytes = 25_000_000L,
            dateTakenMillis = 1_750_000_000_000L,
            dateModifiedMillis = 1_750_000_000_000L,
            mimeType = "video/mp4",
            durationMillis = 8_000L,
            bucketName = "Camera",
            parentFolderPath = "/storage/emulated/0/DCIM/Camera",
            category = FileCategory.VIDEO
        )
        val detector = AccidentalVideoDetector(object : VideoFrameMetricsSampler {
            override suspend fun sampleFrameMetrics(file: FileRecordEntity) = listOf(
                ImageVisualMetrics(meanLuminance = 5.0, luminanceStdDev = 2.0, laplacianVariance = 1.0),
                ImageVisualMetrics(meanLuminance = 6.0, luminanceStdDev = 3.0, laplacianVariance = 1.0)
            )
        })
        val result = detector.evaluate(clip)
        assertNotNull(result)
        assertTrue(result!!.preSelected)
    }

    @Test
    fun ocrScreenshotComparatorFlagsContainedTextAndProtectsUniqueInfo() = runTest {
        fun shot(name: String) = FileRecordEntity(
            fileKey = "/storage/emulated/0/dcim/screenshots/$name",
            mediaStoreUri = null,
            absolutePath = "/storage/emulated/0/DCIM/Screenshots/$name",
            displayName = name,
            sizeBytes = 500_000L,
            dateTakenMillis = 1_750_000_000_000L,
            dateModifiedMillis = 1_750_000_000_000L,
            mimeType = "image/png",
            bucketName = "Screenshots",
            parentFolderPath = "/storage/emulated/0/DCIM/Screenshots",
            category = FileCategory.SCREENSHOT
        )

        val partial = shot("recipe_part.png")
        val full = shot("recipe_full.png")
        val uniqueMeasurements = shot("kitchen_measurements.png")

        val fakeOcr = object : OcrTextExtractor {
            override suspend fun extractText(path: String): String = when {
                path.contains("part") -> "olive oil garlic basil tomatoes pasta salt"
                path.contains("full") -> "olive oil garlic basil tomatoes pasta salt parmesan pepper cook ten minutes"
                else -> "countertop width 245cm depth 62cm backsplash height 54cm"
            }
        }

        val matches = OcrScreenshotComparator(fakeOcr).findRedundantScreenshots(
            listOf(partial, full, uniqueMeasurements)
        )
        assertEquals(1, matches.size)
        assertEquals("recipe_part.png", matches.first().redundantFile.displayName)
        assertEquals("recipe_full.png", matches.first().preservedBy.displayName)
    }

    @Test
    fun preferenceLearnerMultiplierStaysBoundedAndGentle() {
        assertEquals(1.0, PersonalPreferenceLearner.computeMultiplier(0, 0), 0.0001)
        val mostlyRemoved = PersonalPreferenceLearner.computeMultiplier(keptCount = 0, removedCount = 20)
        val mostlyKept = PersonalPreferenceLearner.computeMultiplier(keptCount = 20, removedCount = 0)
        assertTrue(mostlyRemoved in 1.1..1.35)
        assertTrue(mostlyKept in 0.65..0.9)
    }
}
