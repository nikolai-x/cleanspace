package com.personal.storagecleaner.domain

import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.data.db.ReviewedState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppSentDetectorTest {

    @Test
    fun onlyPreSelectsWhenCameraOriginalIsConfirmedOnDisk() {
        val fakeDHasher = object : ImageDHasher {
            override fun computeDHash(path: String): Long = 0b1010_1100_0011_0101L
        }

        val sent = FileRecordEntity(
            fileKey = "/storage/emulated/0/android/media/com.whatsapp/whatsapp/media/whatsapp images/sent/img-1.jpg",
            mediaStoreUri = null,
            absolutePath = "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent/IMG-1.jpg",
            displayName = "IMG-1.jpg",
            sizeBytes = 350_000L,
            dateTakenMillis = 1_700_000_000_000L,
            dateModifiedMillis = 1_700_000_000_000L,
            mimeType = "image/jpeg",
            bucketName = "Sent",
            parentFolderPath = "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent",
            category = FileCategory.WHATSAPP_SENT,
            reviewedState = ReviewedState.UNSEEN
        )
        val cameraOriginal = FileRecordEntity(
            fileKey = "/storage/emulated/0/dcim/camera/20260101_120000.jpg",
            mediaStoreUri = "content://media/external/images/media/42",
            absolutePath = "/storage/emulated/0/DCIM/Camera/20260101_120000.jpg",
            displayName = "20260101_120000.jpg",
            sizeBytes = 3_500_000L,
            dateTakenMillis = 1_700_000_000_000L,
            dateModifiedMillis = 1_700_000_000_000L,
            mimeType = "image/jpeg",
            bucketName = "Camera",
            parentFolderPath = "/storage/emulated/0/DCIM/Camera",
            category = FileCategory.PHOTO,
            reviewedState = ReviewedState.UNSEEN
        )

        // When Camera original is missing on disk -> must NOT match/pre-select
        val missingDetector = WhatsAppSentDetector(fakeDHasher, fileExistsCheck = { false })
        val missingResult = missingDetector.detect(listOf(sent, cameraOriginal))
        assertTrue(missingResult.confirmedMatches.isEmpty())

        // When Camera original IS confirmed present on disk -> pre-selected with P >= 0.80
        val presentDetector = WhatsAppSentDetector(fakeDHasher, fileExistsCheck = { true })
        val presentResult = presentDetector.detect(listOf(sent, cameraOriginal))
        assertEquals(1, presentResult.confirmedMatches.size)
        assertTrue(presentResult.confirmedMatches.first().preSelected)
        assertEquals(0, presentResult.confirmedMatches.first().hammingDistance)
    }
}
