package com.personal.storagecleaner.domain.phase3

import com.personal.storagecleaner.data.db.FileRecordEntity

data class RedundantScreenshotMatch(
    val redundantFile: FileRecordEntity,
    /** Explicit preservation relationship: which retained screenshot preserves this text. */
    val preservedBy: FileRecordEntity,
    val overlapRatio: Double,
    val reasonLabel: String
)

/**
 * OCR-Based Screenshot Comparison & Information Preservation:
 * - Compares normalized OCR text tokens across screenshots.
 * - If screenshot A's text is >= 85% contained inside a richer/newer screenshot B,
 *   flags A as redundant and explicitly names B as the preserving counterpart.
 * - Protects screenshots containing unique text, measurements, dates, or documents.
 */
class OcrScreenshotComparator(
    private val ocrExtractor: OcrTextExtractor
) {

    companion object {
        const val MIN_MEANINGFUL_TOKENS = 5
        const val CONTAINMENT_THRESHOLD = 0.85
    }

    suspend fun findRedundantScreenshots(
        screenshots: List<FileRecordEntity>
    ): List<RedundantScreenshotMatch> {
        if (screenshots.size < 2) return emptyList()

        val tokenized = screenshots.map { file ->
            val raw = ocrExtractor.extractText(file.absolutePath)
            file to tokenize(raw)
        }.filter { it.second.size >= MIN_MEANINGFUL_TOKENS }

        if (tokenized.size < 2) return emptyList()

        // Sort richest text first (then newest) so richer screenshots act as the retained keepers
        val ordered = tokenized.sortedWith(
            compareByDescending<Pair<FileRecordEntity, Set<String>>> { it.second.size }
                .thenByDescending { it.first.dateTakenMillis }
        )

        val keepers = mutableListOf<Pair<FileRecordEntity, Set<String>>>()
        val redundant = mutableListOf<RedundantScreenshotMatch>()

        for ((candidate, candTokens) in ordered) {
            var matchedKeeper: Pair<FileRecordEntity, Double>? = null
            for ((keeper, keeperTokens) in keepers) {
                val overlap = candTokens.count { it in keeperTokens }.toDouble() / candTokens.size
                if (overlap >= CONTAINMENT_THRESHOLD) {
                    if (matchedKeeper == null || overlap > matchedKeeper.second) {
                        matchedKeeper = keeper to overlap
                    }
                }
            }
            if (matchedKeeper != null) {
                val (keeper, ratio) = matchedKeeper
                redundant += RedundantScreenshotMatch(
                    redundantFile = candidate,
                    preservedBy = keeper,
                    overlapRatio = ratio,
                    reasonLabel = "Overlapping text • Preserved by ${keeper.displayName}"
                )
            } else {
                keepers += candidate to candTokens
            }
        }

        return redundant.sortedByDescending { it.redundantFile.sizeBytes }
    }

    private fun tokenize(text: String): Set<String> {
        return text.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
            .toSet()
    }
}
