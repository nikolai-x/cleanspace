package com.personal.storagecleaner.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.inspector.frame.FrameExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Extracts 4 representative keyframes (start, ~35%, ~65%, end) for Multi-Take Video rows
 * using AndroidX Media3's FrameExtractor (with MediaMetadataRetriever fallback) so users
 * can compare takes in 1-2 seconds without playing five 4K videos.
 */
@UnstableApi
object VideoKeyframeExtractor {

    suspend fun extractKeyframes(
        context: Context,
        videoPath: String,
        durationMillis: Long,
        frameCount: Int = 4
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val file = File(videoPath)
        if (!file.exists()) return@withContext emptyList()

        val safeDuration = durationMillis.takeIf { it > 0L } ?: probeDurationMs(videoPath)
        val fractions = when (frameCount) {
            3 -> listOf(0.05, 0.50, 0.92)
            else -> listOf(0.05, 0.35, 0.65, 0.92)
        }
        val timestampsMs = fractions.map { frac ->
            (safeDuration * frac).toLong().coerceAtLeast(0L)
        }

        // Try Media3 FrameExtractor first
        val media3Frames = runCatching {
            val extractor = FrameExtractor.Builder(context, MediaItem.fromUri(Uri.fromFile(file))).build()
            try {
                timestampsMs.mapNotNull { tsMs ->
                    runCatching {
                        val frame = extractor.getFrame(tsMs).get()
                        scaleDown(frame.bitmap, maxWidth = 240)
                    }.getOrNull()
                }
            } finally {
                extractor.close()
            }
        }.getOrDefault(emptyList())

        if (media3Frames.isNotEmpty()) return@withContext media3Frames

        // Safe fallback via MediaMetadataRetriever
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(videoPath)
            timestampsMs.mapNotNull { tsMs ->
                retriever.getScaledFrameAtTime(
                    tsMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    240,
                    160
                )
            }
        } catch (_: Exception) {
            emptyList()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun probeDurationMs(path: String): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5_000L
        } catch (_: Exception) {
            5_000L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleDown(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth) return src
        val ratio = maxWidth.toFloat() / src.width.toFloat()
        val targetH = (src.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, maxWidth, targetH, true)
        if (scaled !== src) src.recycle()
        return scaled
    }
}
