package com.cleanspace.platform.analyzer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.ports.Analyzer
import com.cleanspace.core.ports.ImageMetrics
import com.cleanspace.core.ports.VideoMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class AndroidAnalyzer(private val context: Context) : Analyzer {

    override suspend fun computePartialHash(item: MediaItem): String? = withContext(Dispatchers.IO) {
        runCatching {
            val chunkSize = 64 * 1024
            val digest = MessageDigest.getInstance("SHA-256")
            val file = item.path.takeIf { it.isNotBlank() }?.let { File(it) }
            if (file != null && file.exists() && file.canRead()) {
                RandomAccessFile(file, "r").use { raf ->
                    val len = raf.length()
                    val head = ByteArray(min(chunkSize.toLong(), len).toInt())
                    raf.readFully(head)
                    digest.update(head)
                    if (len > chunkSize) {
                        val tailLen = min(chunkSize.toLong(), len - chunkSize).toInt()
                        raf.seek(len - tailLen)
                        val tail = ByteArray(tailLen)
                        raf.readFully(tail)
                        digest.update(tail)
                    }
                }
                digest.digest().toHex()
            } else {
                // ContentResolver fallback: hash first 64 KB
                openInputStream(item)?.use { input ->
                    val buf = ByteArray(chunkSize)
                    val read = input.read(buf)
                    if (read > 0) digest.update(buf, 0, read)
                    digest.digest().toHex()
                }
            }
        }.getOrNull()
    }

    override suspend fun computeFullSha256(item: MediaItem): String? = withContext(Dispatchers.IO) {
        runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            openInputStream(item)?.use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    digest.update(buf, 0, n)
                }
                digest.digest().toHex()
            }
        }.getOrNull()
    }

    override suspend fun analyzePhoto(item: MediaItem): ImageMetrics? = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = decodeDownscaled(item, maxSide = 512) ?: return@withContext null
            try {
                computeBitmapMetrics(bmp)
            } finally {
                bmp.recycle()
            }
        }.getOrNull()
    }

    override suspend fun analyzeVideo(item: MediaItem): VideoMetrics? = withContext(Dispatchers.IO) {
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                setDataSource(retriever, item)
                val durationMs = item.durationMillis.takeIf { it > 0L }
                    ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    ?: 0L

                // Sample 6 frames spread from 10% to 90% of video length
                val fractions = listOf(0.10, 0.26, 0.42, 0.58, 0.74, 0.90)
                val frames = mutableListOf<Bitmap>()
                for (f in fractions) {
                    val timeUs = (durationMs * f * 1000.0).toLong().coerceAtLeast(0L)
                    val frame = retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        256,
                        256
                    )
                    if (frame != null) frames += frame
                }
                if (frames.isEmpty()) return@withContext null

                val firstHash = computeDHash(frames.first())
                var darkOrBlurry = 0
                val diffs = mutableListOf<Double>()
                var prevLuma: IntArray? = null

                for (frame in frames) {
                    val metrics = computeBitmapMetrics(frame)
                    if (metrics.meanBrightness < 35.0 || metrics.sharpness < 25.0) {
                        darkOrBlurry++
                    }
                    val luma = extractLumaGrid32(frame)
                    prevLuma?.let { prev ->
                        var sumDiff = 0.0
                        for (i in luma.indices) sumDiff += abs(luma[i] - prev[i])
                        diffs += sumDiff / luma.size
                    }
                    prevLuma = luma
                    frame.recycle()
                }

                val meanDiff = if (diffs.isNotEmpty()) diffs.average() else 0.0
                val isShaky = meanDiff > 38.0 && darkOrBlurry >= 2

                VideoMetrics(
                    firstFrameDHash = firstHash,
                    darkOrBlurryFrames = darkOrBlurry,
                    frameDiffMean = meanDiff,
                    isShaky = isShaky
                )
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
    }

    /**
     * Extracts 4 preview frames for the video filmstrip UI.
     */
    suspend fun extractFilmstripFrames(item: MediaItem, count: Int = 4): List<Bitmap> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf<Bitmap>()
            val retriever = MediaMetadataRetriever()
            try {
                setDataSource(retriever, item)
                val durationMs = item.durationMillis.takeIf { it > 0L }
                    ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    ?: 0L
                for (i in 0 until count) {
                    val frac = if (count <= 1) 0.1 else 0.1 + (0.8 * i / (count - 1))
                    val timeUs = (durationMs * frac * 1000.0).toLong().coerceAtLeast(0L)
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        240,
                        160
                    )?.let { result += it }
                }
            } catch (_: Exception) {
                // ignore
            } finally {
                runCatching { retriever.release() }
            }
            result
        }

    /**
     * Computes:
     * - 64-bit dHash (9x8 grayscale gradient)
     * - Bokeh-safe 3x3 grid max Laplacian variance (prevents Portrait mode false positives)
     * - Mean brightness & blown-out pixel ratio (>245)
     * - Edge density (fraction of pixels with gradient > 25)
     */
    private fun computeBitmapMetrics(bmp: Bitmap): ImageMetrics {
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)

        val luma = IntArray(w * h)
        var sumBright = 0L
        var brightOver245 = 0
        for (i in pixels.indices) {
            val c = pixels[i]
            val y = (77 * Color.red(c) + 150 * Color.green(c) + 29 * Color.blue(c)) shr 8
            luma[i] = y
            sumBright += y
            if (y > 245) brightOver245++
        }

        val meanBrightness = sumBright.toDouble() / pixels.size
        val brightRatio = brightOver245.toDouble() / pixels.size

        // Edge density across whole image
        var edgePixels = 0
        var totalInterior = 0
        for (y in 1 until (h - 1)) {
            val row = y * w
            for (x in 1 until (w - 1)) {
                val gx = abs(luma[row + x + 1] - luma[row + x - 1])
                val gy = abs(luma[row + w + x] - luma[row - w + x])
                if (gx + gy > 32) edgePixels++
                totalInterior++
            }
        }
        val edgeDensity = if (totalInterior > 0) edgePixels.toDouble() / totalInterior else 0.0

        // Bokeh-safe 3x3 grid max Laplacian variance
        val sharpness = computeGridMaxLaplacianVariance(luma, w, h)
        val dHash = computeDHash(bmp)

        return ImageMetrics(
            dHash = dHash,
            sharpness = sharpness,
            meanBrightness = meanBrightness,
            brightPixelRatio = brightRatio,
            edgeDensity = edgeDensity
        )
    }

    private fun computeGridMaxLaplacianVariance(luma: IntArray, w: Int, h: Int): Double {
        if (w < 6 || h < 6) return 0.0
        val cellW = w / 3
        val cellH = h / 3
        var maxVar = 0.0

        for (gy in 0 until 3) {
            for (gx in 0 until 3) {
                val x0 = max(1, gx * cellW)
                val x1 = min(w - 2, (gx + 1) * cellW)
                val y0 = max(1, gy * cellH)
                val y1 = min(h - 2, (gy + 1) * cellH)

                var count = 0
                var sum = 0.0
                var sumSq = 0.0
                for (y in y0..y1) {
                    val row = y * w
                    for (x in x0..x1) {
                        val lap = (luma[row - w + x] + luma[row + w + x] + luma[row + x - 1] + luma[row + x + 1] - 4 * luma[row + x]).toDouble()
                        sum += lap
                        sumSq += lap * lap
                        count++
                    }
                }
                if (count > 0) {
                    val mean = sum / count
                    val variance = (sumSq / count) - (mean * mean)
                    if (variance > maxVar) maxVar = variance
                }
            }
        }
        return maxVar
    }

    private fun computeDHash(bmp: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(bmp, 9, 8, true)
        try {
            var hash = 0L
            var bit = 0
            for (y in 0 until 8) {
                for (x in 0 until 8) {
                    val left = lumaOf(scaled.getPixel(x, y))
                    val right = lumaOf(scaled.getPixel(x + 1, y))
                    if (left > right) {
                        hash = hash or (1L shl bit)
                    }
                    bit++
                }
            }
            return hash
        } finally {
            scaled.recycle()
        }
    }

    private fun extractLumaGrid32(bmp: Bitmap): IntArray {
        val scaled = Bitmap.createScaledBitmap(bmp, 32, 32, true)
        try {
            val out = IntArray(32 * 32)
            for (y in 0 until 32) {
                for (x in 0 until 32) {
                    out[y * 32 + x] = lumaOf(scaled.getPixel(x, y))
                }
            }
            return out
        } finally {
            scaled.recycle()
        }
    }

    private fun lumaOf(c: Int): Int =
        (77 * Color.red(c) + 150 * Color.green(c) + 29 * Color.blue(c)) shr 8

    private fun decodeDownscaled(item: MediaItem, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openInputStream(item)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        val longSide = max(bounds.outWidth, bounds.outHeight)
        while (longSide / sampleSize > maxSide * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = openInputStream(item)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val curLong = max(raw.width, raw.height)
        if (curLong <= maxSide) return raw
        val scale = maxSide.toFloat() / curLong.toFloat()
        val resized = Bitmap.createScaledBitmap(
            raw,
            max(1, (raw.width * scale).toInt()),
            max(1, (raw.height * scale).toInt()),
            true
        )
        if (resized != raw) raw.recycle()
        return resized
    }

    private fun openInputStream(item: MediaItem): InputStream? {
        val uri = runCatching { Uri.parse(item.uri) }.getOrNull()
        if (uri != null && uri.scheme == "content") {
            return context.contentResolver.openInputStream(uri)
        }
        val file = File(item.path)
        return if (file.exists() && file.canRead()) file.inputStream() else null
    }

    private fun setDataSource(retriever: MediaMetadataRetriever, item: MediaItem) {
        val uri = runCatching { Uri.parse(item.uri) }.getOrNull()
        if (uri != null && uri.scheme == "content") {
            retriever.setDataSource(context, uri)
        } else {
            retriever.setDataSource(item.path)
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
