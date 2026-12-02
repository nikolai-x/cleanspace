package com.personal.storagecleaner.domain.phase3

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.domain.PriorityRanker
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.concurrent.TimeUnit

enum class UtilityKind {
    EXPIRED_BOARDING_PASS,
    OLD_OTP,
    OLD_TRACKING_SCREENSHOT,
    RECEIPT_FOR_REVIEW,
    OLD_SCREENSHOT
}

data class TemporaryUtilityItem(
    val file: FileRecordEntity,
    val kind: UtilityKind,
    val reasonLabel: String,
    val deleteProbability: Double,
    val preSelected: Boolean,
    /** Receipts (> 30 days) offer an "Archive / Keep for Taxes" action alongside Trash. */
    val isReceipt: Boolean = false
)

interface OcrTextExtractor {
    suspend fun extractText(path: String): String
}

class MlKitOcrTextExtractor(private val context: Context) : OcrTextExtractor {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun extractText(path: String): String {
        return runCatching {
            val image = InputImage.fromFilePath(context, Uri.fromFile(File(path)))
            recognizer.process(image).await().text
        }.getOrDefault("")
    }
}

/**
 * Step 4 of every Quest: Temporary Utility
 * Uses on-device ML Kit OCR + photo age scoring:
 * - Expired boarding passes -> pre-selected (P = 0.90)
 * - Old OTPs & tracking screenshots -> scored by photo age (offline-safe)
 * - Receipts (> 30 days) -> unchecked by default, offered with "Archive / Keep for Taxes"
 */
class TemporaryUtilityDetector(
    private val ocrExtractor: OcrTextExtractor
) {

    suspend fun classify(
        file: FileRecordEntity,
        nowMillis: Long = System.currentTimeMillis(),
        screenshotOldAgeDays: Int = 60
    ): TemporaryUtilityItem? {
        val ageDays = TimeUnit.MILLISECONDS.toDays((nowMillis - file.dateTakenMillis).coerceAtLeast(0L))
        val text = ocrExtractor.extractText(file.absolutePath).lowercase()

        // 1. Boarding pass (expired when photo is > 2 days old)
        if ((text.contains("boarding pass") || (text.contains("gate") && text.contains("seat"))) && ageDays >= 2) {
            val prob = 0.90
            return TemporaryUtilityItem(
                file = file,
                kind = UtilityKind.EXPIRED_BOARDING_PASS,
                reasonLabel = "Expired boarding pass • ${ageDays}d old",
                deleteProbability = prob,
                preSelected = PriorityRanker.shouldPreSelect(prob)
            )
        }

        // 2. OTP / Verification code (scored by age: >= 3 days old)
        if ((text.contains("verification code") || text.contains("one-time") || text.contains("otp")) && ageDays >= 3) {
            val prob = 0.88
            return TemporaryUtilityItem(
                file = file,
                kind = UtilityKind.OLD_OTP,
                reasonLabel = "Expired OTP screenshot • ${ageDays}d old",
                deleteProbability = prob,
                preSelected = PriorityRanker.shouldPreSelect(prob)
            )
        }

        // 3. Receipt (> 30 days) -> Unchecked by default, offers Archive / Keep for Taxes
        if ((text.contains("receipt") || text.contains("subtotal") || text.contains("invoice") || text.contains("vat")) &&
            ageDays >= 30
        ) {
            return TemporaryUtilityItem(
                file = file,
                kind = UtilityKind.RECEIPT_FOR_REVIEW,
                reasonLabel = "Receipt • ${ageDays / 30} mo old (Review / Archive)",
                deleteProbability = 0.55,
                preSelected = false,
                isReceipt = true
            )
        }

        // 4. Tracking / Delivery screenshot (scored by photo age since live status isn't checked offline)
        if ((text.contains("tracking") || text.contains("out for delivery") || text.contains("shipment")) &&
            ageDays >= 21
        ) {
            val prob = 0.84
            return TemporaryUtilityItem(
                file = file,
                kind = UtilityKind.OLD_TRACKING_SCREENSHOT,
                reasonLabel = "Tracking screenshot • ${ageDays}d old",
                deleteProbability = prob,
                preSelected = PriorityRanker.shouldPreSelect(prob)
            )
        }

        // 5. General old screenshot
        if (ageDays >= screenshotOldAgeDays) {
            val prob = if (ageDays >= screenshotOldAgeDays * 2) 0.84 else 0.72
            return TemporaryUtilityItem(
                file = file,
                kind = UtilityKind.OLD_SCREENSHOT,
                reasonLabel = "Screenshot • ${ageDays / 30} mo old",
                deleteProbability = prob,
                preSelected = PriorityRanker.shouldPreSelect(prob)
            )
        }

        return null
    }
}
