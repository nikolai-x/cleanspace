package com.personal.storagecleaner.domain.phase3

import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.domain.ImageDHasher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class BurstAndMultiTakeDetectorTest {

    private fun photo(name: String, takenMillis: Long): FileRecordEntity {
        val path = "/storage/emulated/0/DCIM/Camera/$name"
        return FileRecordEntity(
            fileKey = path.lowercase(),
            mediaStoreUri = "content://media/external/images/media/${name.hashCode()}",
            absolutePath = path,
            displayName = name,
            sizeBytes = 4_000_000L,
            dateTakenMillis = takenMillis,
            dateModifiedMillis = takenMillis,
            mimeType = "image/jpeg",
            bucketName = "Camera",
            parentFolderPath = "/storage/emulated/0/DCIM/Camera",
            category = FileCategory.PHOTO
        )
    }

    private fun video(name: String, takenMillis: Long, sizeMb: Long): FileRecordEntity {
        val path = "/storage/emulated/0/DCIM/Camera/$name"
        return FileRecordEntity(
            fileKey = path.lowercase(),
            mediaStoreUri = "content://media/external/video/media/${name.hashCode()}",
            absolutePath = path,
            displayName = name,
            sizeBytes = sizeMb * 1024L * 1024L,
            dateTakenMillis = takenMillis,
            dateModifiedMillis = takenMillis,
            mimeType = "video/mp4",
            width = 3840,
            height = 2160,
            durationMillis = 15_000L,
            bucketName = "Camera",
            parentFolderPath = "/storage/emulated/0/DCIM/Camera",
            category = FileCategory.VIDEO
        )
    }

    @Test
    fun burstPinsSharpestWithOpenEyesAndPreSelectsRejects() = runTest {
        val base = 1_750_000_000_000L
        val p1 = photo("shot1_blink.jpg", base)
        val p2 = photo("shot2_best.jpg", base + 2_000L)
        val p3 = photo("shot3_blur.jpg", base + 4_000L)

        val dHasher = object : ImageDHasher {
            override fun computeDHash(path: String): Long = 0x1234_5678_9ABC_DEF0L
        }
        val metrics = object : ImageMetricsAnalyzer {
            override fun analyzeMetrics(path: String): ImageVisualMetrics = when {
                path.contains("shot1") -> ImageVisualMetrics(120.0, 40.0, 220.0)
                path.contains("shot2") -> ImageVisualMetrics(120.0, 40.0, 200.0)
                else -> ImageVisualMetrics(120.0, 40.0, 40.0)
            }
        }
        val faces = object : FaceOpenEyesEvaluator {
            override suspend fun evaluateEyes(path: String): FaceEyeStatus = when {
                path.contains("shot1") -> FaceEyeStatus(faceCount = 1, allEyesOpen = false, averageEyeOpenProb = 0.1f)
                else -> FaceEyeStatus(faceCount = 1, allEyesOpen = true, averageEyeOpenProb = 0.95f)
            }
        }

        val detector = BurstGroupDetector(dHasher, metrics, faces)
        val bursts = detector.detectBursts(listOf(p1, p2, p3))

        assertEquals(1, bursts.size)
        val burst = bursts.first()
        assertEquals("shot2_best.jpg", burst.bestShot.file.displayName)
        assertTrue(burst.bestShot.isBestShot)
        assertEquals("Sharpest • Eyes open", burst.bestShot.reasonLabel)
        assertEquals(2, burst.rejects.size)
        assertTrue(burst.preSelected)
    }

    @Test
    fun multiTakeGroupsVideosWithin10MinutesWithoutAutoPicking() {
        val base = 1_750_000_000_000L
        val v1 = video("take1.mp4", base, sizeMb = 80)
        val v2 = video("take2.mp4", base + TimeUnit.MINUTES.toMillis(3), sizeMb = 95)
        val vLater = video("later.mp4", base + TimeUnit.MINUTES.toMillis(30), sizeMb = 120)

        val groups = MultiTakeVideoDetector().detect(listOf(v1, v2, vLater))
        assertEquals(1, groups.size)
        assertEquals(2, groups.first().takes.size)
        assertFalse(groups.first().takes.any { it.displayName == "later.mp4" })
    }
}
