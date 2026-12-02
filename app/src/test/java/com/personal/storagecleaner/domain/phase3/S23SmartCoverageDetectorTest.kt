package com.personal.storagecleaner.domain.phase3

import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.data.db.ReviewedState
import com.personal.storagecleaner.domain.ImageDHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class S23SmartCoverageDetectorTest {

    private fun record(
        path: String,
        sizeBytes: Long,
        mime: String,
        category: FileCategory,
        durationMs: Long = 0L,
        dHash: Long? = null,
        modifiedMillis: Long = 1_750_000_000_000L
    ): FileRecordEntity {
        val parent = path.substringBeforeLast('/')
        return FileRecordEntity(
            fileKey = path.lowercase(),
            mediaStoreUri = null,
            absolutePath = path,
            displayName = path.substringAfterLast('/'),
            sizeBytes = sizeBytes,
            dateTakenMillis = modifiedMillis,
            dateModifiedMillis = modifiedMillis,
            mimeType = mime,
            durationMillis = durationMs,
            bucketName = parent.substringAfterLast('/'),
            parentFolderPath = parent,
            category = category,
            dHash = dHash,
            reviewedState = ReviewedState.UNSEEN
        )
    }

    @Test
    fun detectsS23HogsWithSafePreSelectionDefaults() {
        val now = 1_760_000_000_000L
        val fortyDaysAgo = now - TimeUnit.DAYS.toMillis(40)

        val camVideo = record(
            "/storage/emulated/0/DCIM/Camera/20260801_1200.mp4",
            sizeBytes = 120_000_000L,
            mime = "video/mp4",
            category = FileCategory.VIDEO,
            durationMs = 20_000L,
            modifiedMillis = fortyDaysAgo
        )
        val waSentVideo = record(
            "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video/Sent/VID-1.mp4",
            sizeBytes = 18_000_000L,
            mime = "video/mp4",
            category = FileCategory.WHATSAPP_SENT,
            durationMs = 20_500L,
            modifiedMillis = fortyDaysAgo + 60_000L
        )
        val rawDng = record(
            "/storage/emulated/0/DCIM/Expert RAW/IMG_500.dng",
            sizeBytes = 48_000_000L,
            mime = "image/x-adobe-dng",
            category = FileCategory.PHOTO,
            modifiedMillis = fortyDaysAgo
        )
        val pairedJpg = record(
            "/storage/emulated/0/DCIM/Expert RAW/IMG_500.jpg",
            sizeBytes = 6_000_000L,
            mime = "image/jpeg",
            category = FileCategory.PHOTO,
            modifiedMillis = fortyDaysAgo
        )
        val screenRec = record(
            "/storage/emulated/0/DCIM/Screen recordings/Screen_2026.mp4",
            sizeBytes = 35_000_000L,
            mime = "video/mp4",
            category = FileCategory.VIDEO,
            modifiedMillis = fortyDaysAgo
        )
        val oldApk = record(
            "/storage/emulated/0/Download/old_app.apk",
            sizeBytes = 60_000_000L,
            mime = "application/vnd.android.package-archive",
            category = FileCategory.DOWNLOAD,
            modifiedMillis = fortyDaysAgo
        )

        val detector = S23SmartCoverageDetector(
            dHasher = object : ImageDHasher {
                override fun computeDHash(path: String): Long? = null
            },
            fileExistsCheck = { true }
        )

        val items = detector.detectAll(
            listOf(camVideo, waSentVideo, rawDng, pairedJpg, screenRec, oldApk),
            nowMillis = now
        )

        val sentMatch = items.firstOrNull { it.bucket == SmartBucket.WHATSAPP_SENT_VIDEO }
        assertNotNull(sentMatch)
        assertTrue("Verified WhatsApp Sent video with Camera original should be pre-selected", sentMatch!!.preSelected)
        assertEquals(camVideo.fileKey, sentMatch.preservedBy?.fileKey)

        val rawMatch = items.firstOrNull { it.bucket == SmartBucket.RAW_DNG_PAIR }
        assertNotNull(rawMatch)
        assertFalse("RAW .dng pairs must stay UNCHECKED by default (safe side)", rawMatch!!.preSelected)
        assertEquals(pairedJpg.fileKey, rawMatch.preservedBy?.fileKey)

        val screenMatch = items.firstOrNull { it.bucket == SmartBucket.SCREEN_RECORDING }
        assertNotNull(screenMatch)
        assertFalse("Screen recordings must stay UNCHECKED by default", screenMatch!!.preSelected)

        val apkMatch = items.firstOrNull { it.file.displayName == "old_app.apk" }
        assertNotNull(apkMatch)
        assertTrue("Old APK installer (> 30d) should be pre-selected", apkMatch!!.preSelected)
    }
}
