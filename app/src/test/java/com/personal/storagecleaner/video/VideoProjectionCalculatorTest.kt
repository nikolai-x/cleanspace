package com.personal.storagecleaner.video

import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoProjectionCalculatorTest {

    @Test
    fun projects4kTo1080pHevcSavingsAccurately() {
        val video4k = FileRecordEntity(
            fileKey = "/storage/emulated/0/dcim/camera/20260801_vid.mp4",
            mediaStoreUri = "content://media/external/video/media/99",
            absolutePath = "/storage/emulated/0/DCIM/Camera/20260801_VID.mp4",
            displayName = "20260801_VID.mp4",
            sizeBytes = 420L * 1024L * 1024L,
            dateTakenMillis = 1_750_000_000_000L,
            dateModifiedMillis = 1_750_000_000_000L,
            mimeType = "video/mp4",
            width = 3840,
            height = 2160,
            durationMillis = 60_000L,
            bucketName = "Camera",
            parentFolderPath = "/storage/emulated/0/DCIM/Camera",
            category = FileCategory.VIDEO
        )

        val candidate = VideoProjectionCalculator.buildCandidate(video4k)
        assertEquals("4K", candidate.resolutionLabel)
        assertTrue(candidate.is4kOrHigher)
        // 420 MB * 0.23 ~= 96.6 MB
        val projectedMb = candidate.projectedShrunkBytes / (1024.0 * 1024.0)
        assertTrue("Expected projected ~96 MB, got $projectedMb", projectedMb in 90.0..105.0)
        assertTrue(candidate.projectedSavingsBytes > 300L * 1024L * 1024L)
    }
}
