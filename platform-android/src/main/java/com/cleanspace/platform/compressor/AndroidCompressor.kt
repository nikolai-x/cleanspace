package com.cleanspace.platform.compressor

import android.content.ContentValues
import android.content.Context
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.ports.Compressor
import com.cleanspace.core.ports.ShrinkResult
import com.cleanspace.core.ports.ShrinkTarget
import com.cleanspace.core.rules.VideoCompressionEstimator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * Shrinks large videos to 1080p HEVC using AndroidX Media3 Transformer.
 * Safety checks enforced:
 * 1. Free space >= estimated output (50% of input) + 500 MB.
 * 2. Detects S23 HDR10+/HLG and applies safe HDR -> SDR tone-mapping when needed.
 * 3. Verifies output plays, duration within +-1 second of original, and size < 85% of original.
 * 4. Copies capture date & updates MediaStore before caller trashes original.
 */
class AndroidCompressor(private val context: Context) : Compressor {

    companion object {
        private const val SAFETY_BUFFER_BYTES = 500L * 1024L * 1024L
        private const val MAX_SAVED_RATIO = 0.85
    }

    @OptIn(UnstableApi::class)
    override suspend fun shrinkVideo(
        item: MediaItem,
        target: ShrinkTarget,
        onProgress: (Float) -> Unit
    ): ShrinkResult = withContext(Dispatchers.IO) {
        try {
            val srcFile = File(item.path)
            val outputDir = srcFile.parentFile?.takeIf { it.exists() || it.mkdirs() }
                ?: Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            if (!outputDir.exists()) outputDir.mkdirs()

            // 1. Free space check: upper-bound estimated output + 500 MB
            val est = VideoCompressionEstimator.estimate(item, target)
            val estimatedOutput = est.maxOutputBytes.coerceAtLeast(10L * 1024L * 1024L)
            val requiredBytes = estimatedOutput + SAFETY_BUFFER_BYTES
            val availableBytes = runCatching { StatFs(outputDir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
            if (availableBytes < requiredBytes) {
                return@withContext ShrinkResult(
                    success = false,
                    originalBytes = item.sizeBytes,
                    errorMessage = "Not enough free space (need ${(requiredBytes / (1024 * 1024))} MB free including 500 MB safety buffer)."
                )
            }

            // 2. Inspect HDR & original duration/date
            val preFlight = inspectVideo(item)
            val baseName = srcFile.nameWithoutExtension.ifBlank { item.displayName.substringBeforeLast('.') }
            val outputFile = File(outputDir, "${baseName}_${target.heightPx}p_hevc.mp4")
            if (outputFile.exists()) outputFile.delete()

            // 3. Run Media3 Transformer on Main Looper
            val transformError = runTransform(
                inputUri = Uri.parse(item.uri),
                outputPath = outputFile.absolutePath,
                targetHeightPx = target.heightPx,
                toneMapHdr = preFlight.isHdr,
                onProgress = onProgress
            )
            if (transformError != null) {
                outputFile.delete()
                return@withContext ShrinkResult(
                    success = false,
                    originalBytes = item.sizeBytes,
                    errorMessage = transformError
                )
            }

            // 4. Verify output plays, duration within +-1s, and meaningful size reduction (<85%)
            val verification = verifyOutput(outputFile, preFlight.durationMs, item.sizeBytes)
            if (verification != null) {
                outputFile.delete()
                return@withContext ShrinkResult(
                    success = false,
                    originalBytes = item.sizeBytes,
                    errorMessage = verification
                )
            }

            // 5. Copy capture date & notify MediaStore
            val dateToPreserve = item.dateTakenMillis ?: item.dateModifiedMillis
            if (dateToPreserve > 0L) {
                outputFile.setLastModified(dateToPreserve)
            }
            val scannedUri = scanAndApplyMetadata(outputFile, dateToPreserve)

            ShrinkResult(
                success = true,
                outputPath = outputFile.absolutePath,
                outputUri = scannedUri?.toString() ?: Uri.fromFile(outputFile).toString(),
                originalBytes = item.sizeBytes,
                shrunkBytes = outputFile.length(),
                isHdrToneMapped = preFlight.isHdr
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ShrinkResult(
                success = false,
                originalBytes = item.sizeBytes,
                errorMessage = t.localizedMessage ?: "Video shrinking failed unexpectedly"
            )
        }
    }

    private data class VideoPreFlight(val durationMs: Long, val isHdr: Boolean)

    private fun inspectVideo(item: MediaItem): VideoPreFlight {
        val retriever = MediaMetadataRetriever()
        return try {
            val uri = Uri.parse(item.uri)
            if (uri.scheme == "content") retriever.setDataSource(context, uri)
            else retriever.setDataSource(item.path)

            val duration = item.durationMillis.takeIf { it > 0L }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: 0L
            val transfer = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)?.toIntOrNull()
            val isHdr = transfer == MediaFormat.COLOR_TRANSFER_ST2084 || transfer == MediaFormat.COLOR_TRANSFER_HLG
            VideoPreFlight(duration, isHdr)
        } catch (_: Exception) {
            VideoPreFlight(item.durationMillis, false)
        } finally {
            runCatching { retriever.release() }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun runTransform(
        inputUri: Uri,
        outputPath: String,
        targetHeightPx: Int,
        toneMapHdr: Boolean,
        onProgress: (Float) -> Unit
    ): String? = suspendCancellableCoroutine { cont ->
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            val builder = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H265)
            val progressHolder = ProgressHolder()
            var finished = false

            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    finished = true
                    onProgress(1f)
                    if (cont.isActive) cont.resume(null)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    finished = true
                    if (cont.isActive) cont.resume(exportException.localizedMessage ?: "Video shrinking failed")
                }
            }

            val transformer = builder.addListener(listener).build()
            val videoEffects = listOf(Presentation.createForHeight(targetHeightPx))
            val edited = EditedMediaItem.Builder(Media3Item.fromUri(inputUri))
                .setEffects(Effects(emptyList(), videoEffects))
                .build()

            val compBuilder = Composition.Builder(
                androidx.media3.transformer.EditedMediaItemSequence(edited)
            )
            if (toneMapHdr) {
                compBuilder.setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            }

            try {
                transformer.start(compBuilder.build(), outputPath)
            } catch (e: Exception) {
                finished = true
                if (cont.isActive) cont.resume(e.localizedMessage ?: "Could not start video shrinker")
                return@post
            }

            val poller = object : Runnable {
                override fun run() {
                    if (finished) return
                    val state = transformer.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(progressHolder.progress / 100f)
                    }
                    mainHandler.postDelayed(this, 400L)
                }
            }
            mainHandler.postDelayed(poller, 400L)

            cont.invokeOnCancellation {
                finished = true
                mainHandler.post { runCatching { transformer.cancel() } }
            }
        }
    }

    private fun verifyOutput(outputFile: File, expectedDurationMs: Long, originalBytes: Long): String? {
        if (!outputFile.exists() || outputFile.length() == 0L) {
            return "Output file was not created."
        }
        if (originalBytes > 0L && outputFile.length() >= (originalBytes * MAX_SAVED_RATIO).toLong()) {
            return "Shrunk file did not save enough space (<15% reduction). Original kept."
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(outputFile.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            val outDuration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (hasVideo != "yes") {
                "Output video track verification failed."
            } else if (expectedDurationMs > 0L && abs(outDuration - expectedDurationMs) > 1_000L) {
                "Output duration differed by more than 1 second. Original kept."
            } else {
                null
            }
        } catch (e: Exception) {
            "Output video could not be verified: ${e.localizedMessage}"
        } finally {
            runCatching { retriever.release() }
        }
    }

    private suspend fun scanAndApplyMetadata(file: File, dateMillis: Long): Uri? =
        suspendCancellableCoroutine { cont ->
            MediaScannerConnection.scanFile(
                context,
                arrayOf(file.absolutePath),
                arrayOf("video/mp4")
            ) { _, uri ->
                if (uri != null && dateMillis > 0L) {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DATE_TAKEN, dateMillis)
                        put(MediaStore.Video.Media.DATE_MODIFIED, dateMillis / 1000L)
                    }
                    runCatching { context.contentResolver.update(uri, values, null, null) }
                }
                if (cont.isActive) cont.resume(uri)
            }
        }
}
