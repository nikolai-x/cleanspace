package com.cleanspace.core.config

import com.cleanspace.core.model.Sensitivity
import kotlinx.serialization.Serializable

@Serializable
data class DetectionThresholds(
    val sensitivity: Sensitivity,
    // Similar sets
    val nearIdenticalMaxGapSeconds: Long,
    val nearIdenticalMaxDHashDistance: Int,
    val similarMaxGapSeconds: Long,
    val similarMaxDHashDistance: Int,
    // Large videos & takes
    val largeVideoMinBytes: Long,
    val videoTakeMaxGapSeconds: Long,
    val videoTakeMaxDHashDistance: Int,
    // Files card
    val minFileBytes: Long,
    val oldApkMinAgeDays: Long,
    val largeFileChipBytes: Long,
    // Biggest apps
    val unusedAppDays: Long,
    // Probably not keepers — Photo
    val veryBlurryPercentile: Double,
    val veryBlurryRelativeToBestRatio: Double,
    val pocketMaxBrightness: Double,
    val pocketMaxEdgeDensity: Double,
    val tinyImageMaxMegapixels: Double,
    val somewhatBlurryPercentile: Double,
    val darkMaxBrightness: Double,
    val blownOutMinBrightRatio: Double,
    val almostEmptyMaxEdgeDensity: Double,
    val bigSeriesMinSize: Int,
    val bigSeriesKeepTop: Int,
    val minBaselinePhotosForPercentile: Int,
    // Probably not keepers — Video
    val veryShortVideoMaxMillis: Long,
    val darkOrBlurryVideoMinFrames: Int,
    val nothingChangesMinDurationMillis: Long,
    val nothingChangesMaxFrameDiff: Double,
    // Scan rules
    val recentExcludeDays: Long,
    val momentGapMillis: Long,
    val onlyPhotoWindowMillis: Long,
    val smallMonthMergeMaxItems: Int
)

object ThresholdsConfig {
    private const val MB = 1024L * 1024L
    private const val MIN_MS = 60_000L
    private const val HOUR_MS = 60L * MIN_MS

    val BROAD = DetectionThresholds(
        sensitivity = Sensitivity.BROAD,
        nearIdenticalMaxGapSeconds = 60L,
        nearIdenticalMaxDHashDistance = 8,
        similarMaxGapSeconds = 600L,
        similarMaxDHashDistance = 14,
        largeVideoMinBytes = 50L * MB,
        videoTakeMaxGapSeconds = 600L,
        videoTakeMaxDHashDistance = 14,
        minFileBytes = 1L * MB,
        oldApkMinAgeDays = 7L,
        largeFileChipBytes = 50L * MB,
        unusedAppDays = 90L,
        veryBlurryPercentile = 0.10,
        veryBlurryRelativeToBestRatio = 0.40,
        pocketMaxBrightness = 30.0,
        pocketMaxEdgeDensity = 0.015,
        tinyImageMaxMegapixels = 0.5,
        somewhatBlurryPercentile = 0.25,
        darkMaxBrightness = 50.0,
        blownOutMinBrightRatio = 0.50,
        almostEmptyMaxEdgeDensity = 0.02,
        bigSeriesMinSize = 8,
        bigSeriesKeepTop = 3,
        minBaselinePhotosForPercentile = 200,
        veryShortVideoMaxMillis = 2_000L,
        darkOrBlurryVideoMinFrames = 4,
        nothingChangesMinDurationMillis = 30_000L,
        nothingChangesMaxFrameDiff = 2.0,
        recentExcludeDays = 3L,
        momentGapMillis = 2L * HOUR_MS,
        onlyPhotoWindowMillis = 30L * MIN_MS,
        smallMonthMergeMaxItems = 30
    )

    val BALANCED = BROAD.copy(
        sensitivity = Sensitivity.BALANCED,
        nearIdenticalMaxDHashDistance = 6,
        similarMaxDHashDistance = 11,
        largeVideoMinBytes = 75L * MB,
        veryBlurryPercentile = 0.07,
        veryBlurryRelativeToBestRatio = 0.35,
        somewhatBlurryPercentile = 0.18,
        darkMaxBrightness = 42.0,
        blownOutMinBrightRatio = 0.60,
        almostEmptyMaxEdgeDensity = 0.015
    )

    val STRICT = BROAD.copy(
        sensitivity = Sensitivity.STRICT,
        nearIdenticalMaxDHashDistance = 4,
        similarMaxDHashDistance = 8,
        largeVideoMinBytes = 100L * MB,
        veryBlurryPercentile = 0.04,
        veryBlurryRelativeToBestRatio = 0.28,
        somewhatBlurryPercentile = 0.10,
        darkMaxBrightness = 35.0,
        blownOutMinBrightRatio = 0.70,
        almostEmptyMaxEdgeDensity = 0.01
    )

    fun forSensitivity(sensitivity: Sensitivity): DetectionThresholds = when (sensitivity) {
        Sensitivity.STRICT -> STRICT
        Sensitivity.BALANCED -> BALANCED
        Sensitivity.BROAD -> BROAD
    }
}
