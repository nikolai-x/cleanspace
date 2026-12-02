package com.personal.storagecleaner.domain

import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.data.db.ReviewedState

data class DuplicateGroup(
    val sha256: String,
    val keeper: FileRecordEntity,
    val duplicates: List<FileRecordEntity>,
    val isCrossAlbum: Boolean,
    val deleteProbability: Double,
    val preSelected: Boolean,
    val reasonLabel: String,
    val reclaimableBytes: Long,
    val priorityScore: Double
) {
    val allFiles: List<FileRecordEntity>
        get() = listOf(keeper) + duplicates
}

data class DuplicateScanResult(
    val exactDuplicates: List<DuplicateGroup>,
    val crossAlbumCopies: List<DuplicateGroup>,
    val newlyComputedHashes: Map<String, String>
)

/**
 * Size-First SHA-256 Duplicate Detector:
 * 1. Groups candidate files by EXACT byte size first (never hashes unique-sized files).
 * 2. Never relies on filenames.
 * 3. Separates clear exact duplicates (pre-selected, P >= 0.80) from intentional
 *    Cross-Album Copies (unchecked by default, with permanent "Keep in Both" exemption).
 */
class SizeFirstDuplicateDetector(
    private val hasher: Sha256Hasher
) {

    fun detect(
        files: List<FileRecordEntity>,
        exemptedSha256s: Set<String>,
        minSizeBytes: Long = 50L * 1024L
    ): DuplicateScanResult {
        // Only consider non-protected, non-trashed, non-kept files above minSizeBytes
        val candidates = files.filter {
            it.sizeBytes >= minSizeBytes &&
                !it.isFavorite &&
                !it.isEdited &&
                (it.reviewedState == ReviewedState.UNSEEN || it.reviewedState == ReviewedState.STAGED)
        }

        // Step 1: Group by exact byte size — unique sizes are skipped immediately!
        val sizeCollisionGroups = candidates
            .groupBy { it.sizeBytes }
            .values
            .filter { it.size >= 2 }

        val newlyComputedHashes = mutableMapOf<String, String>()
        val bySha256 = mutableMapOf<String, MutableList<FileRecordEntity>>()

        // Step 2: Hash only size-collision candidates (reusing cached sha256 when present)
        for (group in sizeCollisionGroups) {
            for (file in group) {
                val hash = file.sha256 ?: hasher.sha256(file.absolutePath)?.also {
                    newlyComputedHashes[file.fileKey] = it
                }
                if (hash != null) {
                    bySha256.getOrPut(hash) { mutableListOf() }.add(file.copy(sha256 = hash))
                }
            }
        }

        val exactDuplicates = mutableListOf<DuplicateGroup>()
        val crossAlbumCopies = mutableListOf<DuplicateGroup>()

        for ((sha256, matchedFiles) in bySha256) {
            if (matchedFiles.size < 2) continue
            if (sha256 in exemptedSha256s) continue

            val sorted = matchedFiles.sortedWith(
                compareByDescending<FileRecordEntity> { isCameraFolder(it.parentFolderPath) }
                    .thenBy { it.dateTakenMillis }
                    .thenBy { it.absolutePath.length }
            )
            val keeper = sorted.first()
            val duplicates = sorted.drop(1)
            val reclaimableBytes = duplicates.sumOf { it.sizeBytes }

            val distinctUserAlbums = matchedFiles
                .map { normalizeFolder(it.parentFolderPath) }
                .filter { isUserAlbumFolder(it) }
                .toSet()

            val isCrossAlbum = distinctUserAlbums.size >= 2

            if (isCrossAlbum) {
                // Cross-Album Copies: Unchecked by default, requires user eyes
                val prob = 0.45
                crossAlbumCopies += DuplicateGroup(
                    sha256 = sha256,
                    keeper = keeper,
                    duplicates = duplicates,
                    isCrossAlbum = true,
                    deleteProbability = prob,
                    preSelected = false,
                    reasonLabel = "Cross-Album Copy • Review Manually",
                    reclaimableBytes = reclaimableBytes,
                    priorityScore = PriorityRanker.computePriority(
                        reclaimableBytes = reclaimableBytes,
                        deleteProbability = prob,
                        estimatedReviewSeconds = 6.0
                    )
                )
            } else {
                // Clear exact duplicate: Pre-selected by default (P >= 0.80)
                val prob = 0.95
                exactDuplicates += DuplicateGroup(
                    sha256 = sha256,
                    keeper = keeper,
                    duplicates = duplicates,
                    isCrossAlbum = false,
                    deleteProbability = prob,
                    preSelected = PriorityRanker.shouldPreSelect(prob),
                    reasonLabel = "Exact SHA-256 match (${matchedFiles.size} copies)",
                    reclaimableBytes = reclaimableBytes,
                    priorityScore = PriorityRanker.computePriority(
                        reclaimableBytes = reclaimableBytes,
                        deleteProbability = prob,
                        estimatedReviewSeconds = 1.5
                    )
                )
            }
        }

        return DuplicateScanResult(
            exactDuplicates = exactDuplicates.sortedByDescending { it.priorityScore },
            crossAlbumCopies = crossAlbumCopies.sortedByDescending { it.priorityScore },
            newlyComputedHashes = newlyComputedHashes
        )
    }

    private fun normalizeFolder(path: String): String =
        path.replace('\\', '/').trimEnd('/').lowercase()

    private fun isCameraFolder(path: String): Boolean {
        val norm = normalizeFolder(path)
        return norm.endsWith("/dcim/camera") || norm.contains("/dcim/camera/")
    }

    /**
     * User-created gallery albums live under DCIM/ or Pictures/ (excluding Screenshots & Downloads & WhatsApp Sent).
     */
    private fun isUserAlbumFolder(normalizedPath: String): Boolean {
        if (normalizedPath.contains("/download")) return false
        if (normalizedPath.contains("/whatsapp")) return false
        if (normalizedPath.contains("/screenshots")) return false
        return normalizedPath.contains("/dcim/") || normalizedPath.contains("/pictures/")
    }
}
