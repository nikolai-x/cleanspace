package com.personal.storagecleaner.domain

import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.data.db.ReviewedState
import java.io.File
import kotlin.math.abs

data class WhatsAppSentMatch(
    val sentFile: FileRecordEntity,
    val cameraOriginal: FileRecordEntity,
    val hammingDistance: Int,
    val deleteProbability: Double,
    val preSelected: Boolean,
    val reasonLabel: String,
    val priorityScore: Double
)

data class WhatsAppSentScanResult(
    val confirmedMatches: List<WhatsAppSentMatch>,
    val newlyComputedDHashes: Map<String, Long>
)

/**
 * WhatsApp Sent Sweeper:
 * Finds perceptual-hash (dHash) matches between WhatsApp/.../Sent and DCIM/Camera.
 *
 * SAFETY RULE: A WhatsApp Sent file is ONLY pre-selected when its matching original
 * is CONFIRMED PRESENT ON DISK in DCIM/Camera.
 */
class WhatsAppSentDetector(
    private val dHasher: ImageDHasher,
    private val fileExistsCheck: (String) -> Boolean = { File(it).exists() }
) {

    fun detect(
        files: List<FileRecordEntity>,
        maxHammingDistance: Int = 8
    ): WhatsAppSentScanResult {
        val sentImages = files.filter {
            it.category == FileCategory.WHATSAPP_SENT &&
                it.mimeType.startsWith("image/") &&
                (it.reviewedState == ReviewedState.UNSEEN || it.reviewedState == ReviewedState.STAGED)
        }
        if (sentImages.isEmpty()) {
            return WhatsAppSentScanResult(emptyList(), emptyMap())
        }

        // Only Camera originals that actually exist on disk right now
        val cameraImages = files.filter {
            isDcimCamera(it.parentFolderPath) &&
                it.mimeType.startsWith("image/") &&
                it.reviewedState != ReviewedState.TRASHED &&
                fileExistsCheck(it.absolutePath)
        }
        if (cameraImages.isEmpty()) {
            return WhatsAppSentScanResult(emptyList(), emptyMap())
        }

        val newlyComputed = mutableMapOf<String, Long>()

        fun getOrComputeDHash(record: FileRecordEntity): Long? {
            record.dHash?.let { return it }
            return dHasher.computeDHash(record.absolutePath)?.also {
                newlyComputed[record.fileKey] = it
            }
        }

        val cameraWithHashes = cameraImages.mapNotNull { cam ->
            getOrComputeDHash(cam)?.let { hash -> cam to hash }
        }

        val matches = mutableListOf<WhatsAppSentMatch>()

        for (sent in sentImages) {
            val sentHash = getOrComputeDHash(sent) ?: continue
            var bestMatch: Pair<FileRecordEntity, Int>? = null

            for ((cam, camHash) in cameraWithHashes) {
                val dist = PerceptualHash.hammingDistance(sentHash, camHash)
                if (dist <= maxHammingDistance) {
                    val currentBest = bestMatch
                    if (currentBest == null ||
                        dist < currentBest.second ||
                        (dist == currentBest.second &&
                            abs(cam.dateTakenMillis - sent.dateTakenMillis) <
                            abs(currentBest.first.dateTakenMillis - sent.dateTakenMillis))
                    ) {
                        bestMatch = cam to dist
                    }
                }
            }

            if (bestMatch != null) {
                val (original, dist) = bestMatch
                val prob = 0.92
                matches += WhatsAppSentMatch(
                    sentFile = sent,
                    cameraOriginal = original,
                    hammingDistance = dist,
                    deleteProbability = prob,
                    preSelected = PriorityRanker.shouldPreSelect(prob),
                    reasonLabel = "WhatsApp Sent copy • Original in DCIM/Camera",
                    priorityScore = PriorityRanker.computePriority(
                        reclaimableBytes = sent.sizeBytes,
                        deleteProbability = prob,
                        estimatedReviewSeconds = 1.0
                    )
                )
            }
        }

        return WhatsAppSentScanResult(
            confirmedMatches = matches.sortedByDescending { it.priorityScore },
            newlyComputedDHashes = newlyComputed
        )
    }

    private fun isDcimCamera(parentFolderPath: String): Boolean {
        val norm = parentFolderPath.replace('\\', '/').trimEnd('/').lowercase()
        return norm.endsWith("/dcim/camera") || norm.contains("/dcim/camera/")
    }
}
