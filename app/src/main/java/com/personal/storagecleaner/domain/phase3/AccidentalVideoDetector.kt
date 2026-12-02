package com.personal.storagecleaner.domain.phase3

import android.content.Context
import android.graphics.Bitmap
import androidx.media3.common.util.UnstableApi
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.video.VideoKeyframeExtractor
import kotlin.math.sqrt

data class AccidentalVideoItem(
    val file: FileRecordEntity,
    val reasonLabel: String,
    /** Accidental recordings are suggested for review (not blindly pre-selected unless pitch-dark). */
    val preSelected: Boolean
)

interface VideoFrameMetricsSampler {
    suspend fun sampleFrameMetrics(file: FileRecordEntity): List<ImageVisualMetrics>
}

/**
 * Analyzes sampled frames and duration to identify potentially unintended recordings
 * (pocket darkness, flat/covered lens, or erratic < 2.5s blurry micro-clips).
 */
class AccidentalVideoDetector(
    private val sampler: VideoFrameMetricsSampler
) {

    suspend fun evaluate(file: FileRecordEntity): AccidentalVideoItem? {
        val frames = sampler.sampleFrameMetrics(file)
        if (frames.isEmpty()) return null

        val avgLum = frames.map { it.meanLuminance }.average()
        val avgStd = frames.map { it.luminanceStdDev }.average()
        val avgLap = frames.map { it.laplacianVariance }.average()

        return when {
            avgLum < 16.0 && avgStd < 14.0 -> AccidentalVideoItem(
                file = file,
                reasonLabel = "Likely pocket recording • Dark covered lens",
                preSelected = true
            )
            avgStd < 6.0 -> AccidentalVideoItem(
                file = file,
                reasonLabel = "Likely accidental recording • Blank/flat frames",
                preSelected = false
            )
            file.durationMillis in 1L..2_500L && avgLap < 22.0 -> AccidentalVideoItem(
                file = file,
                reasonLabel = "Very short blurry clip (${file.durationMillis / 1000.0}s)",
                preSelected = false
            )
            else -> null
        }
    }
}

@UnstableApi
class Media3VideoFrameMetricsSampler(private val context: Context) : VideoFrameMetricsSampler {

    override suspend fun sampleFrameMetrics(file: FileRecordEntity): List<ImageVisualMetrics> {
        val bitmaps = VideoKeyframeExtractor.extractKeyframes(
            context = context,
            videoPath = file.absolutePath,
            durationMillis = file.durationMillis,
            frameCount = 3
        )
        return bitmaps.map { bmp ->
            val metrics = computeBitmapMetrics(bmp)
            bmp.recycle()
            metrics
        }
    }

    private fun computeBitmapMetrics(bitmap: Bitmap): ImageVisualMetrics {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val gray = DoubleArray(w * h)
        var sum = 0.0
        for (i in pixels.indices) {
            val px = pixels[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val lum = 0.299 * r + 0.587 * g + 0.114 * b
            gray[i] = lum
            sum += lum
        }
        val mean = if (gray.isNotEmpty()) sum / gray.size else 0.0
        var sq = 0.0
        for (lum in gray) {
            val d = lum - mean
            sq += d * d
        }
        val stdDev = if (gray.isNotEmpty()) sqrt(sq / gray.size) else 0.0

        var lapSum = 0.0
        var lapSqSum = 0.0
        var count = 0
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val lap = -4.0 * gray[row + x] +
                    gray[row + x - 1] +
                    gray[row + x + 1] +
                    gray[row - w + x] +
                    gray[row + w + x]
                lapSum += lap
                lapSqSum += lap * lap
                count++
            }
        }
        val lapMean = if (count > 0) lapSum / count else 0.0
        val lapVar = if (count > 0) (lapSqSum / count) - (lapMean * lapMean) else 0.0
        return ImageVisualMetrics(mean, stdDev, lapVar.coerceAtLeast(0.0))
    }
}
