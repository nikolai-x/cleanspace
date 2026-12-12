package com.cleanspace.core.rules

import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.ports.ShrinkTarget
import kotlin.math.roundToInt

data class VideoCompressionEstimate(
    val target: ShrinkTarget,
    val originalBytes: Long,
    val estimatedOutputBytes: Long,
    val minOutputBytes: Long,
    val maxOutputBytes: Long,
    val estimatedSavedBytes: Long,
    val estimatedSavedPercent: Int,
    val originalBitrateMbps: Double?,
    val likelyWorthwhile: Boolean
)

data class LibraryCompressionSummary(
    val shrinkableVideoCount: Int,
    val totalOriginalBytes: Long,
    val totalEstimatedSavedBytes: Long
)

/**
 * Pure-Kotlin bitrate- and resolution-aware HEVC compression estimator matching
 * AndroidCompressor's Media3 Transformer H.265 (1080p / 720p / 480p) pipeline.
 */
object VideoCompressionEstimator {
    private const val MIN_WORTHWHILE_SAVINGS_PERCENT = 15
    private const val AUDIO_BPS = 128_000.0
    private const val MIN_OUTPUT_BYTES = 512L * 1024L

    // Typical Android hardware H.265 total bitrates (video + 128 kbps AAC audio)
    private fun targetTotalBps(target: ShrinkTarget): Double = when (target) {
        ShrinkTarget.P1080 -> 6_000_000.0 + AUDIO_BPS
        ShrinkTarget.P720 -> 2_900_000.0 + AUDIO_BPS
        ShrinkTarget.P480 -> 1_300_000.0 + AUDIO_BPS
    }

    /**
     * Picks the highest-quality ShrinkTarget that makes sense for the video's resolution
     * and still yields worthwhile savings (>= 15%).
     */
    fun recommendedTarget(item: MediaItem): ShrinkTarget {
        val shortSide = minOf(item.width, item.height)
        val preferred = when {
            shortSide > 1080 -> ShrinkTarget.P1080
            shortSide in 1..600 -> ShrinkTarget.P480
            else -> ShrinkTarget.P720
        }
        val prefEst = estimate(item, preferred)
        if (prefEst.likelyWorthwhile) return preferred

        // Try smaller target if preferred wouldn't save >= 15%
        for (candidate in listOf(ShrinkTarget.P720, ShrinkTarget.P480)) {
            if (estimate(item, candidate).likelyWorthwhile) return candidate
        }
        return preferred
    }

    fun estimate(item: MediaItem, target: ShrinkTarget): VideoCompressionEstimate {
        val orig = item.sizeBytes.coerceAtLeast(0L)
        if (orig == 0L || item.type != MediaType.VIDEO) {
            return VideoCompressionEstimate(
                target = target,
                originalBytes = orig,
                estimatedOutputBytes = orig,
                minOutputBytes = orig,
                maxOutputBytes = orig,
                estimatedSavedBytes = 0L,
                estimatedSavedPercent = 0,
                originalBitrateMbps = null,
                likelyWorthwhile = false
            )
        }

        val shortSide = minOf(item.width, item.height)
        val hasDuration = item.durationMillis >= 1_000L

        val (midOut, lowOut, highOut, origMbps) = if (hasDuration) {
            val durSec = item.durationMillis / 1000.0
            val currentBps = (orig * 8.0) / durSec
            val currentMbps = currentBps / 1_000_000.0

            // Effective target resolution cannot exceed source resolution (no pointless upscaling credit)
            val effectiveTargetBps = if (shortSide in 1 until target.heightPx) {
                val pixelRatio = (shortSide.toDouble() / target.heightPx.toDouble()).let { it * it }
                (targetTotalBps(target) * pixelRatio).coerceAtLeast(900_000.0)
            } else {
                targetTotalBps(target)
            }

            // Estimate output size from HEVC target bitrate; cap at 98% of original when already compact
            val rawOut = ((effectiveTargetBps / 8.0) * durSec).toLong()
            val clampedMid = rawOut.coerceIn(MIN_OUTPUT_BYTES.coerceAtMost(orig), orig)
            val clampedLow = (rawOut * 0.78).toLong().coerceIn(MIN_OUTPUT_BYTES.coerceAtMost(orig), clampedMid)
            val clampedHigh = (rawOut * 1.25).toLong().coerceIn(clampedMid, orig)
            Quad(clampedMid, clampedLow, clampedHigh, currentMbps)
        } else {
            // Fallback when duration metadata is unavailable
            val keepFraction = fallbackKeepFraction(shortSide, target)
            val mid = (orig * keepFraction).toLong().coerceIn(MIN_OUTPUT_BYTES.coerceAtMost(orig), orig)
            val low = (orig * (keepFraction * 0.80)).toLong().coerceIn(MIN_OUTPUT_BYTES.coerceAtMost(orig), mid)
            val high = (orig * (keepFraction * 1.22).coerceAtMost(0.98)).toLong().coerceIn(mid, orig)
            Quad(mid, low, high, null)
        }

        val saved = (orig - midOut).coerceAtLeast(0L)
        val savedPct = if (orig > 0L) ((saved * 100.0) / orig).roundToInt().coerceIn(0, 99) else 0
        val worthwhile = orig > 0L &&
            (saved * 100L) >= (orig * MIN_WORTHWHILE_SAVINGS_PERCENT) &&
            saved >= 1024L * 1024L

        return VideoCompressionEstimate(
            target = target,
            originalBytes = orig,
            estimatedOutputBytes = midOut,
            minOutputBytes = lowOut,
            maxOutputBytes = highOut,
            estimatedSavedBytes = saved,
            estimatedSavedPercent = savedPct,
            originalBitrateMbps = origMbps,
            likelyWorthwhile = worthwhile
        )
    }

    fun estimateAllTargets(item: MediaItem): List<VideoCompressionEstimate> =
        ShrinkTarget.entries.map { estimate(item, it) }

    fun estimateLibrarySavings(videos: Collection<MediaItem>): LibraryCompressionSummary {
        var count = 0
        var totalOrig = 0L
        var totalSaved = 0L
        for (v in videos) {
            if (v.type != MediaType.VIDEO || v.isTrashed) continue
            val rec = recommendedTarget(v)
            val est = estimate(v, rec)
            if (est.likelyWorthwhile) {
                count++
                totalOrig += v.sizeBytes
                totalSaved += est.estimatedSavedBytes
            }
        }
        return LibraryCompressionSummary(
            shrinkableVideoCount = count,
            totalOriginalBytes = totalOrig,
            totalEstimatedSavedBytes = totalSaved
        )
    }

    private fun fallbackKeepFraction(shortSide: Int, target: ShrinkTarget): Double = when {
        shortSide >= 2160 -> when (target) {
            ShrinkTarget.P1080 -> 0.28
            ShrinkTarget.P720 -> 0.16
            ShrinkTarget.P480 -> 0.08
        }
        shortSide >= 1080 -> when (target) {
            ShrinkTarget.P1080 -> 0.52
            ShrinkTarget.P720 -> 0.32
            ShrinkTarget.P480 -> 0.16
        }
        shortSide >= 720 -> when (target) {
            ShrinkTarget.P1080 -> 0.78
            ShrinkTarget.P720 -> 0.55
            ShrinkTarget.P480 -> 0.30
        }
        else -> when (target) {
            ShrinkTarget.P1080 -> 0.85
            ShrinkTarget.P720 -> 0.65
            ShrinkTarget.P480 -> 0.40
        }
    }

    private data class Quad(
        val mid: Long,
        val low: Long,
        val high: Long,
        val mbps: Double?
    )
}
