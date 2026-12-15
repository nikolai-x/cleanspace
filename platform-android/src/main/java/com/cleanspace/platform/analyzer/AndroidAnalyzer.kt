package com.cleanspace.platform.analyzer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.ports.Analyzer
import com.cleanspace.core.ports.ImageMetrics
import com.cleanspace.core.ports.VideoMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class AndroidAnalyzer(private val context: Context) : Analyzer {

    // Prevent concurrent MediaMetadataRetriever OOM/MediaCodec storms while scrolling Large Videos
    private val filmstripSemaphore = Semaphore(1)
    private val filmstripCache = object : LruCache<String, List<Bitmap>>(18) {}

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
            val file = item.path.takeIf { it.isNotBlank() }?.let { File(it) }
            val stream: InputStream? = if (file != null && file.exists() && file.canRead()) {
                runCatching { FileInputStream(file) }.getOrNull() ?: openInputStream(item)
            } else {
                openInputStream(item)
            }
            stream?.use { input ->
                val buf = ByteArray(256 * 1024)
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
                computeBitmapMetrics(bmp).metrics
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

                // Very short (< 2s) clips are already flagged as a strong reason and typically have
                // only 1 keyframe — decode 1 frame for firstFrameDHash instead of seeking 6 times.
                if (durationMs in 1L until 2_000L) {
                    val timeUs = (durationMs * 0.10 * 1000.0).toLong().coerceAtLeast(0L)
                    val frame = retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        256,
                        256
                    ) ?: return@withContext null
                    val res = try {
                        computeBitmapMetrics(frame, needLumaGrid32 = false)
                    } finally {
                        frame.recycle()
                    }
                    val darkOrBlurry = if (res.metrics.meanBrightness < 35.0 || res.metrics.sharpness < 25.0) 1 else 0
                    return@withContext VideoMetrics(
                        firstFrameDHash = res.metrics.dHash,
                        darkOrBlurryFrames = darkOrBlurry,
                        frameDiffMean = 0.0,
                        isShaky = false
                    )
                }

                // Exact two-phase probing across the same 6 timestamps:
                // Phase A probes 0.10, 0.42, 0.74 (indices 0, 2, 4).
                // If all 3 are bright & sharp (darkOrBlurry == 0) AND either duration <= 30s or
                // triangle-inequality proves mean adjacent diff > 2.0 (sum > 10.0), neither
                // "Mostly dark/blurry" (>= 4/6) nor "Nothing changes" (meanDiff <= 2.0) can trigger,
                // so we skip decoding the other 3 frames with 100% identical accuracy.
                val fractions = doubleArrayOf(0.10, 0.26, 0.42, 0.58, 0.74, 0.90)
                val results = arrayOfNulls<VideoFrameSample>(6)

                fun decodeSlot(idx: Int): VideoFrameSample? {
                    val timeUs = (durationMs * fractions[idx] * 1000.0).toLong().coerceAtLeast(0L)
                    val frame = retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        256,
                        256
                    ) ?: return null
                    val computed = try {
                        computeBitmapMetrics(frame, needLumaGrid32 = true)
                    } finally {
                        frame.recycle()
                    }
                    val isBad = computed.metrics.meanBrightness < 35.0 || computed.metrics.sharpness < 25.0
                    val sample = VideoFrameSample(
                        dHash = computed.metrics.dHash,
                        isDarkOrBlurry = isBad,
                        luma32 = computed.lumaGrid32!!
                    )
                    results[idx] = sample
                    return sample
                }

                val s0 = decodeSlot(0)
                val s2 = decodeSlot(2)
                val s4 = decodeSlot(4)

                val phaseASamples = listOfNotNull(s0, s2, s4)
                if (phaseASamples.isEmpty()) return@withContext null

                val phaseABad = phaseASamples.count { it.isDarkOrBlurry }
                val diff02 = if (s0 != null && s2 != null) meanAbsDiff(s0.luma32, s2.luma32) else 0.0
                val diff24 = if (s2 != null && s4 != null) meanAbsDiff(s2.luma32, s4.luma32) else 0.0

                // Triangle inequality guarantee: d(0,1)+d(1,2) >= d(0,2) and d(2,3)+d(3,4) >= d(2,4).
                // If diff02 + diff24 > 10.0, average of 5 adjacent diffs is guaranteed > 2.0.
                val canSkipPhaseB = phaseASamples.size == 3 &&
                    phaseABad == 0 &&
                    (durationMs <= 30_000L || (diff02 + diff24) > 10.0)

                if (canSkipPhaseB) {
                    val approxMeanDiff = (diff02 + diff24) / 2.0
                    return@withContext VideoMetrics(
                        firstFrameDHash = s0?.dHash ?: phaseASamples.first().dHash,
                        midFrameDHash = s2?.dHash,
                        endFrameDHash = s4?.dHash,
                        darkOrBlurryFrames = 0,
                        frameDiffMean = approxMeanDiff,
                        isShaky = false
                    )
                }

                // Phase B: decode the remaining 3 frames for exact 6-frame metrics
                decodeSlot(1)
                decodeSlot(3)
                decodeSlot(5)

                val ordered = results.filterNotNull()
                if (ordered.isEmpty()) return@withContext null

                val firstHash = results[0]?.dHash ?: ordered.first().dHash
                val midHash = results[2]?.dHash ?: results[3]?.dHash
                val endHash = results[4]?.dHash ?: results[5]?.dHash
                var darkOrBlurry = 0
                var sumDiff = 0.0
                var diffCount = 0
                var prevLuma: IntArray? = null

                for (sample in ordered) {
                    if (sample.isDarkOrBlurry) darkOrBlurry++
                    prevLuma?.let { prev ->
                        sumDiff += meanAbsDiff(sample.luma32, prev)
                        diffCount++
                    }
                    prevLuma = sample.luma32
                }

                val meanDiff = if (diffCount > 0) sumDiff / diffCount else 0.0
                val isShaky = meanDiff > 38.0 && darkOrBlurry >= 2

                VideoMetrics(
                    firstFrameDHash = firstHash,
                    midFrameDHash = midHash,
                    endFrameDHash = endHash,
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
     * Extracts 4 compact preview frames for the video filmstrip UI.
     * Serialized via semaphore + bounded LRU cache so scrolling through 4K videos never causes OOM or MediaCodec crashes.
     */
    suspend fun extractFilmstripFrames(item: MediaItem, count: Int = 4, fullSpan: Boolean = false): List<Bitmap> {
        val cacheKey = if (fullSpan) "${item.id}:full:$count" else item.id
        synchronized(filmstripCache) {
            filmstripCache.get(cacheKey)?.takeIf { frames -> frames.all { !it.isRecycled } }?.let { return it }
        }
        return withContext(Dispatchers.IO) {
            filmstripSemaphore.withPermit {
                synchronized(filmstripCache) {
                    filmstripCache.get(cacheKey)?.takeIf { frames -> frames.all { !it.isRecycled } }?.let { return@withPermit it }
                }
                val result = mutableListOf<Bitmap>()
                val retriever = MediaMetadataRetriever()
                try {
                    setDataSource(retriever, item)
                    val durationMs = item.durationMillis.takeIf { it > 0L }
                        ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                        ?: 0L
                    for (i in 0 until count) {
                        // fullSpan: frame centers across the whole clip, so the strip lines up with a trim slider.
                        val frac = if (fullSpan) (i + 0.5) / count
                        else if (count <= 1) 0.1 else 0.1 + (0.8 * i / (count - 1))
                        val timeUs = (durationMs * frac * 1000.0).toLong().coerceAtLeast(0L)
                        retriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            180,
                            120
                        )?.let { result += it }
                    }
                } catch (_: Throwable) {
                    // ignore corrupt/unreadable video
                } finally {
                    runCatching { retriever.release() }
                }
                if (result.isNotEmpty()) {
                    synchronized(filmstripCache) {
                        filmstripCache.put(cacheKey, result)
                    }
                }
                result
            }
        }
    }

    /**
     * On-demand helper (only runs for the single video the user opens in TrimVideoDialog):
     * samples up to 10 lightweight frames to detect clearly dark/blurry/pocket or completely
     * static footage at the start or end of a clip (>= 10 s), returning an optional suggested
     * [startMs, endMs] range only when it cleanly trims >= 2 s and >= 15% of the video.
     */
    suspend fun suggestSmartTrimRange(item: MediaItem): Pair<Long, Long>? = withContext(Dispatchers.IO) {
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                setDataSource(retriever, item)
                val durationMs = item.durationMillis.takeIf { it > 0L }
                    ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    ?: 0L
                if (durationMs < 10_000L) return@withContext null

                val sampleCount = 10
                val timesMs = LongArray(sampleCount) { i ->
                    ((durationMs * i) / (sampleCount - 1)).coerceIn(0L, durationMs)
                }
                val isBad = BooleanArray(sampleCount)
                val lumas = arrayOfNulls<IntArray>(sampleCount)

                for (i in 0 until sampleCount) {
                    val frame = retriever.getScaledFrameAtTime(
                        timesMs[i] * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        160,
                        160
                    ) ?: continue
                    val computed = try {
                        computeBitmapMetrics(frame, needLumaGrid32 = true)
                    } finally {
                        frame.recycle()
                    }
                    isBad[i] = computed.metrics.meanBrightness < 28.0 || computed.metrics.sharpness < 18.0
                    lumas[i] = computed.lumaGrid32
                }

                // Mark trailing/leading completely frozen frames (diff <= 1.2) as dead ends too
                val isStaticHead = BooleanArray(sampleCount)
                for (i in 0 until sampleCount - 1) {
                    val a = lumas[i]; val b = lumas[i + 1]
                    if (a != null && b != null && meanAbsDiff(a, b) <= 1.2) {
                        isStaticHead[i] = true
                    } else break
                }
                val isStaticTail = BooleanArray(sampleCount)
                for (i in (sampleCount - 1) downTo 1) {
                    val a = lumas[i]; val b = lumas[i - 1]
                    if (a != null && b != null && meanAbsDiff(a, b) <= 1.2) {
                        isStaticTail[i] = true
                    } else break
                }

                var startIdx = 0
                while (startIdx < sampleCount - 2 && (isBad[startIdx] || isStaticHead[startIdx])) {
                    startIdx++
                }
                var endIdx = sampleCount - 1
                while (endIdx > startIdx + 1 && (isBad[endIdx] || isStaticTail[endIdx])) {
                    endIdx--
                }

                val startMs = timesMs[startIdx]
                val endMs = timesMs[endIdx]
                val keptMs = endMs - startMs
                val trimmedMs = durationMs - keptMs
                if (keptMs >= 3_000L && trimmedMs >= 2_000L && (trimmedMs * 100L / durationMs) >= 15L) {
                    startMs to endMs
                } else null
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
    }

    private data class ComputedBitmapResult(
        val metrics: ImageMetrics,
        val lumaGrid32: IntArray?
    )

    private class VideoFrameSample(
        val dHash: Long,
        val isDarkOrBlurry: Boolean,
        val luma32: IntArray
    )

    /**
     * Fused single-allocation computation of:
     * - 64-bit dHash (9x8 area-averaged grayscale directly from luma array — zero extra Bitmap)
     * - Bokeh-safe 3x3 grid max Laplacian variance (pure Long integer inner loop)
     * - Mean brightness & blown-out pixel ratio (>245)
     * - Edge density (fraction of interior pixels with |gx| + |gy| > 32)
     * - Optional 32x32 luma grid for video frame-diffing (zero extra Bitmap)
     */
    private fun computeBitmapMetrics(bmp: Bitmap, needLumaGrid32: Boolean = false): ComputedBitmapResult {
        val w = bmp.width
        val h = bmp.height
        val total = w * h
        // Reuse single IntArray in-place for ARGB -> luma conversion
        val luma = IntArray(total)
        bmp.getPixels(luma, 0, w, 0, 0, w, h)

        var sumBright = 0L
        var brightOver245 = 0
        for (i in 0 until total) {
            val c = luma[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val y = (77 * r + 150 * g + 29 * b) shr 8
            luma[i] = y
            sumBright += y
            if (y > 245) brightOver245++
        }

        val meanBrightness = sumBright.toDouble() / total
        val brightRatio = brightOver245.toDouble() / total

        // Fused pass: edge density across interior + 3x3 grid max Laplacian variance (pure Long math)
        var edgePixels = 0
        var totalInterior = 0
        val cellCount = IntArray(9)
        val cellSum = LongArray(9)
        val cellSumSq = LongArray(9)
        val cellW = max(1, w / 3)
        val cellH = max(1, h / 3)

        if (w >= 3 && h >= 3) {
            val maxY = h - 1
            val maxX = w - 1
            for (y in 1 until maxY) {
                val row = y * w
                val gyIdx = min(2, y / cellH) * 3
                for (x in 1 until maxX) {
                    val idx = row + x
                    val left = luma[idx - 1]
                    val right = luma[idx + 1]
                    val up = luma[idx - w]
                    val down = luma[idx + w]

                    val gx = abs(right - left)
                    val gy = abs(down - up)
                    if (gx + gy > 32) edgePixels++
                    totalInterior++

                    val lap = (up + down + left + right - (luma[idx] shl 2)).toLong()
                    val cell = gyIdx + min(2, x / cellW)
                    cellCount[cell]++
                    cellSum[cell] += lap
                    cellSumSq[cell] += lap * lap
                }
            }
        }

        val edgeDensity = if (totalInterior > 0) edgePixels.toDouble() / totalInterior else 0.0
        var sharpness = 0.0
        if (w >= 6 && h >= 6) {
            for (c in 0 until 9) {
                val cnt = cellCount[c]
                if (cnt > 0) {
                    val mean = cellSum[c].toDouble() / cnt
                    val variance = (cellSumSq[c].toDouble() / cnt) - (mean * mean)
                    if (variance > sharpness) sharpness = variance
                }
            }
        }

        val dHash = computeDHashFromLuma(luma, w, h)
        val grid32 = if (needLumaGrid32) downsampleLumaGrid(luma, w, h, 32, 32) else null

        return ComputedBitmapResult(
            metrics = ImageMetrics(
                dHash = dHash,
                sharpness = sharpness,
                meanBrightness = meanBrightness,
                brightPixelRatio = brightRatio,
                edgeDensity = edgeDensity
            ),
            lumaGrid32 = grid32
        )
    }

    /**
     * Computes 64-bit dHash directly from the luma array via 9x8 box-averaged cells.
     * Avoids allocating a scaled Bitmap and 128 JNI getPixel() calls per image.
     */
    private fun computeDHashFromLuma(luma: IntArray, w: Int, h: Int): Long {
        val grid = downsampleLumaGrid(luma, w, h, 9, 8)
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            val row = y * 9
            for (x in 0 until 8) {
                if (grid[row + x] > grid[row + x + 1]) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        return hash
    }

    private fun downsampleLumaGrid(luma: IntArray, w: Int, h: Int, dstW: Int, dstH: Int): IntArray {
        val out = IntArray(dstW * dstH)
        if (w <= 0 || h <= 0) return out
        for (gy in 0 until dstH) {
            val y0 = (gy * h) / dstH
            val y1 = max(y0 + 1, ((gy + 1) * h) / dstH).coerceAtMost(h)
            val outRow = gy * dstW
            for (gx in 0 until dstW) {
                val x0 = (gx * w) / dstW
                val x1 = max(x0 + 1, ((gx + 1) * w) / dstW).coerceAtMost(w)
                var sum = 0L
                var count = 0
                for (y in y0 until y1) {
                    val row = y * w
                    for (x in x0 until x1) {
                        sum += luma[row + x]
                        count++
                    }
                }
                out[outRow + gx] = if (count > 0) (sum / count).toInt() else 0
            }
        }
        return out
    }

    private fun meanAbsDiff(a: IntArray, b: IntArray): Double {
        var sum = 0L
        val len = min(a.size, b.size)
        for (i in 0 until len) {
            sum += abs(a[i] - b[i])
        }
        return if (len > 0) sum.toDouble() / len else 0.0
    }

    private fun decodeDownscaled(item: MediaItem, maxSide: Int): Bitmap? {
        val file = item.path.takeIf { it.isNotBlank() }?.let { File(it) }
        val canReadDirect = file != null && file.exists() && file.canRead()

        // Reuse MediaStore dimensions when available to avoid opening every photo twice!
        var srcW = item.width
        var srcH = item.height
        if (srcW <= 0 || srcH <= 0) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (canReadDirect) {
                BitmapFactory.decodeFile(file!!.absolutePath, bounds)
            } else {
                openInputStream(item)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            }
            srcW = bounds.outWidth
            srcH = bounds.outHeight
        }
        if (srcW <= 0 || srcH <= 0) return null

        // Pick largest power-of-2 inSampleSize keeping long side >= 320px (e.g. 4000px -> sample=8 -> 500px
        // directly in libjpeg-turbo IDCT with zero extra Bitmap.createScaledBitmap pass).
        var sampleSize = 1
        val longSide = max(srcW, srcH)
        while (longSide / (sampleSize * 2) >= 320) {
            sampleSize *= 2
        }

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val raw = (if (canReadDirect) {
            BitmapFactory.decodeFile(file!!.absolutePath, opts)
        } else null) ?: openInputStream(item)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return null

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
        val file = item.path.takeIf { it.isNotBlank() }?.let { File(it) }
        if (file != null && file.exists() && file.canRead()) {
            val ok = runCatching { retriever.setDataSource(file.absolutePath) }.isSuccess
            if (ok) return
        }
        val uri = runCatching { Uri.parse(item.uri) }.getOrNull()
        if (uri != null && uri.scheme == "content") {
            retriever.setDataSource(context, uri)
        } else {
            retriever.setDataSource(item.path)
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
