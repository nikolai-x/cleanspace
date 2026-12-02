package com.personal.storagecleaner.domain.phase3

import android.graphics.BitmapFactory
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.domain.PriorityRanker
import java.io.File
import kotlin.math.sqrt

data class InstantJunkItem(
    val file: FileRecordEntity,
    val reasonLabel: String,
    val deleteProbability: Double,
    val preSelected: Boolean,
    val sharpnessScore: Double
)

interface ImageMetricsAnalyzer {
    fun analyzeMetrics(path: String): ImageVisualMetrics?
}

data class ImageVisualMetrics(
    val meanLuminance: Double,
    val luminanceStdDev: Double,
    val laplacianVariance: Double
)

/**
 * Step 1 of every Quest: Instant Junk
 * Flags pitch-black pocket shots, blank/flat frames, and extreme motion blur.
 */
class InstantJunkDetector(
    private val metricsAnalyzer: ImageMetricsAnalyzer
) {

    fun evaluate(file: FileRecordEntity): InstantJunkItem? {
        val metrics = metricsAnalyzer.analyzeMetrics(file.absolutePath) ?: return null
        val (reason, prob) = when {
            metrics.meanLuminance < 14.0 && metrics.luminanceStdDev < 12.0 ->
                "Pitch-black pocket shot" to 0.96
            metrics.luminanceStdDev < 5.0 ->
                "Blank / solid frame" to 0.92
            metrics.laplacianVariance < 18.0 ->
                "Extreme motion blur" to 0.85
            else -> return null
        }
        return InstantJunkItem(
            file = file,
            reasonLabel = reason,
            deleteProbability = prob,
            preSelected = PriorityRanker.shouldPreSelect(prob),
            sharpnessScore = metrics.laplacianVariance
        )
    }
}

class AndroidImageMetricsAnalyzer : ImageMetricsAnalyzer {

    override fun analyzeMetrics(path: String): ImageVisualMetrics? {
        val file = File(path)
        if (!file.exists() || !file.canRead()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 160 && bounds.outHeight / (sample * 2) >= 160) {
                sample *= 2
            }
            val bitmap = BitmapFactory.decodeFile(
                path,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return null

            val w = bitmap.width
            val h = bitmap.height
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            bitmap.recycle()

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
            val mean = sum / gray.size
            var sqDiff = 0.0
            for (lum in gray) {
                val d = lum - mean
                sqDiff += d * d
            }
            val stdDev = sqrt(sqDiff / gray.size)

            // 4-neighbor Laplacian variance for sharpness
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

            ImageVisualMetrics(
                meanLuminance = mean,
                luminanceStdDev = stdDev,
                laplacianVariance = lapVar.coerceAtLeast(0.0)
            )
        }.getOrNull()
    }
}
