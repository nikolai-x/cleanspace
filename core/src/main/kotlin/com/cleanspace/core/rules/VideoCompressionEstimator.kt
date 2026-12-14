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
 * AndroidCompressor's Media3 Transformer HEVC pipeline.
 */
object VideoCompressionEstimator {
    private const val MIN_WORTHWHILE_SAVINGS_PERCENT = 15
    private const val AUDIO_BPS = 128_000.0
    private const val MIN_OUTPUT_BYTES = 512L * 1024L

    fun outputShortSide(item: MediaItem, target: ShrinkTarget): Int =
        minOf(item.width, item.height).takeIf { it > 0 }?.coerceAtMost(target.heightPx)
            ?: if (target == ShrinkTarget.ORIGINAL) 1080 else target.heightPx

    /**
     * HEVC variable bitrate budget. Scale by pixel count and give high frame rate
     * footage more headroom. Unknown frame rates use 30 fps for the estimate.
     */
    fun targetVideoBitrate(item: MediaItem, target: ShrinkTarget, fps: Double = 30.0): Int {
        val shortSide = outputShortSide(item, target).toDouble()
        val sourceShortSide = minOf(item.width, item.height)
        val aspectRatio = if (sourceShortSide > 0) {
            maxOf(item.width, item.height).toDouble() / sourceShortSide
        } else 16.0 / 9.0
        val pixelRatio = shortSide * shortSide * aspectRatio / (1920.0 * 1080.0)
        val frameRate = (fps.takeIf { it.isFinite() } ?: 30.0).coerceIn(24.0, 120.0)
        val budget = 9_000_000.0 * pixelRatio * (frameRate / 30.0)
        val adjusted = if (target == ShrinkTarget.ORIGINAL && item.durationMillis > 0 && item.sizeBytes > 0) {
            val sourceTotalBps = item.sizeBytes * 8000.0 / item.durationMillis
            minOf(budget, sourceTotalBps * 0.78 - AUDIO_BPS)
        } else budget
        return adjusted.roundToInt().coerceAtLeast(250_000)
    }

    /** Default to a 1080p cap without reducing already smaller clips to a lower tier. */
    fun recommendedTarget(item: MediaItem): ShrinkTarget = when {
        minOf(item.width, item.height) in 1..480 -> ShrinkTarget.P480
        minOf(item.width, item.height) in 481..720 -> ShrinkTarget.P720
        else -> ShrinkTarget.P1080
    }

    fun estimate(item: MediaItem, target: ShrinkTarget, fps: Double = 30.0): VideoCompressionEstimate {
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

            val totalBps = targetVideoBitrate(item, target, fps) + AUDIO_BPS
            val rawOut = (totalBps * durSec / 8.0).toLong()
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

    fun estimateAllTargets(item: MediaItem, fps: Double = 30.0): List<VideoCompressionEstimate> =
        ShrinkTarget.entries
            .filter {
                it.heightPx <= recommendedTarget(item).heightPx ||
                    (it == ShrinkTarget.P1440 && minOf(item.width, item.height) > 1080) ||
                    (it == ShrinkTarget.ORIGINAL && minOf(item.width, item.height) > 1440)
            }
            .map { estimate(item, it, fps) }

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
            ShrinkTarget.ORIGINAL -> 0.78
            ShrinkTarget.P1440 -> 0.48
            ShrinkTarget.P1080 -> 0.28
            ShrinkTarget.P720 -> 0.16
            ShrinkTarget.P480 -> 0.08
        }
        shortSide >= 1080 -> when (target) {
            ShrinkTarget.ORIGINAL -> 0.78
            ShrinkTarget.P1440 -> 0.70
            ShrinkTarget.P1080 -> 0.52
            ShrinkTarget.P720 -> 0.32
            ShrinkTarget.P480 -> 0.16
        }
        shortSide >= 720 -> when (target) {
            ShrinkTarget.ORIGINAL, ShrinkTarget.P1440, ShrinkTarget.P1080 -> 0.78
            ShrinkTarget.P720 -> 0.55
            ShrinkTarget.P480 -> 0.30
        }
        else -> when (target) {
            ShrinkTarget.ORIGINAL, ShrinkTarget.P1440, ShrinkTarget.P1080 -> 0.85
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
