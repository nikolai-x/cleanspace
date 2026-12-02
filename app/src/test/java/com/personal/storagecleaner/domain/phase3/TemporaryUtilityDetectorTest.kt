package com.personal.storagecleaner.domain.phase3

import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class TemporaryUtilityDetectorTest {

    private fun screenshot(name: String, ageDays: Long, nowMillis: Long): FileRecordEntity {
        val ts = nowMillis - TimeUnit.DAYS.toMillis(ageDays)
        val path = "/storage/emulated/0/DCIM/Screenshots/$name"
        return FileRecordEntity(
            fileKey = path.lowercase(),
            mediaStoreUri = "content://media/external/images/media/${name.hashCode()}",
            absolutePath = path,
            displayName = name,
            sizeBytes = 400_000L,
            dateTakenMillis = ts,
            dateModifiedMillis = ts,
            mimeType = "image/png",
            bucketName = "Screenshots",
            parentFolderPath = "/storage/emulated/0/DCIM/Screenshots",
            category = FileCategory.SCREENSHOT
        )
    }

    @Test
    fun preSelectsExpiredBoardingPassAndLeavesOldReceiptUncheckedWithArchiveFlag() = runTest {
        val now = 1_760_000_000_000L
        val fakeOcr = object : OcrTextExtractor {
            override suspend fun extractText(path: String): String = when {
                path.contains("boarding") -> "BOARDING PASS Gate B12 Seat 14A"
                path.contains("receipt") -> "Store Receipt Subtotal 42.50 VAT 10%"
                else -> ""
            }
        }
        val detector = TemporaryUtilityDetector(fakeOcr)

        val boarding = detector.classify(screenshot("boarding.png", ageDays = 5, nowMillis = now), nowMillis = now)
        assertNotNull(boarding)
        assertEquals(UtilityKind.EXPIRED_BOARDING_PASS, boarding!!.kind)
        assertTrue("Expired boarding pass should be pre-selected", boarding.preSelected)
        assertFalse(boarding.isReceipt)

        val receipt = detector.classify(screenshot("receipt.png", ageDays = 45, nowMillis = now), nowMillis = now)
        assertNotNull(receipt)
        assertEquals(UtilityKind.RECEIPT_FOR_REVIEW, receipt!!.kind)
        assertFalse("Receipts > 30 days must be unchecked by default", receipt.preSelected)
        assertTrue("Receipts must offer Archive / Keep for Taxes", receipt.isReceipt)
    }
}
