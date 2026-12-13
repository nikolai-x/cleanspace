package com.cleanspace.platform.compressor

import android.content.ContentValues
import android.content.Context
import android.graphics.Matrix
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
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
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

/** Exports a smaller HEVC copy for the user to review against the original. */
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
        var unfinishedOutput: File? = null
        try {
            val srcFile = File(item.path)
            val outputDir = srcFile.parentFile?.takeIf { it.exists() || it.mkdirs() }
                ?: Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            if (!outputDir.exists()) outputDir.mkdirs()

            val preFlight = inspectVideo(item)
            val source = item.copy(width = preFlight.width, height = preFlight.height, durationMillis = preFlight.durationMs)
            val est = VideoCompressionEstimator.estimate(source, target, preFlight.fps)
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

            val baseName = srcFile.nameWithoutExtension.ifBlank { item.displayName.substringBeforeLast('.') }
            val stem = "${baseName.take(100)}_${target.heightPx}p_hevc"
            val outputFile = generateSequence(1) { it + 1 }
                .map { File(outputDir, if (it == 1) "$stem.mp4" else "${stem}_$it.mp4") }
                .first { it.createNewFile() }
            unfinishedOutput = outputFile

            val transformError = runTransform(
                inputUri = Uri.parse(item.uri),
                outputPath = outputFile.absolutePath,
                targetHeightPx = target.heightPx,
                videoBitrate = VideoCompressionEstimator.targetVideoBitrate(source, target, preFlight.fps),
                onProgress = onProgress
            )
            if (transformError != null) {
                return@withContext ShrinkResult(
                    success = false,
                    originalBytes = item.sizeBytes,
                    errorMessage = transformError
                )
            }

            // 4. Verify output plays, duration within +-1s, and meaningful size reduction (at least 15%)
            val verification = verifyOutput(outputFile, preFlight, item.sizeBytes)
            if (verification != null) {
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

            val outputInfo = inspectVideo(
                item.copy(path = outputFile.absolutePath, uri = Uri.fromFile(outputFile).toString())
            )
            unfinishedOutput = null
            ShrinkResult(
                success = true,
                outputPath = outputFile.absolutePath,
                outputUri = scannedUri?.toString() ?: Uri.fromFile(outputFile).toString(),
                originalBytes = item.sizeBytes,
                shrunkBytes = outputFile.length(),
                isHdrToneMapped = preFlight.isHdr && !outputInfo.isHdr
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ShrinkResult(
                success = false,
                originalBytes = item.sizeBytes,
                errorMessage = t.localizedMessage ?: "Video shrinking failed unexpectedly"
            )
        } finally {
            unfinishedOutput?.delete()
        }
    }

    private data class VideoPreFlight(
        val durationMs: Long,
        val isHdr: Boolean,
        val width: Int,
        val height: Int,
        val fps: Double = 30.0,
        val hasAudio: Boolean = false
    )

    private fun inspectVideo(item: MediaItem): VideoPreFlight {
        val retriever = MediaMetadataRetriever()
        return try {
            val uri = Uri.parse(item.uri)
            if (uri.scheme == "content") retriever.setDataSource(context, uri)
            else retriever.setDataSource(item.path)

            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?.takeIf { it > 0L } ?: item.durationMillis
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                ?: item.width
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                ?: item.height
            val frames = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toLongOrNull()
            val fps = if (frames != null && frames > 0 && duration > 0) frames * 1000.0 / duration else 30.0
            val transfer = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)?.toIntOrNull()
            val isHdr = transfer == MediaFormat.COLOR_TRANSFER_ST2084 || transfer == MediaFormat.COLOR_TRANSFER_HLG
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            VideoPreFlight(duration, isHdr, width, height, fps, hasAudio)
        } catch (_: Exception) {
            VideoPreFlight(item.durationMillis, false, item.width, item.height)
        } finally {
            runCatching { retriever.release() }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun runTransform(
        inputUri: Uri,
        outputPath: String,
        targetHeightPx: Int,
        videoBitrate: Int,
        onProgress: (Float) -> Unit
    ): String? = suspendCancellableCoroutine { cont ->
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            if (!cont.isActive) return@post
            val encoderFactory = DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder().setBitrate(videoBitrate).build()
                )
                .build()
            val builder = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H265)
                .setEncoderFactory(encoderFactory)
            val progressHolder = ProgressHolder()
            var finished = false

            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    finished = true
                    onProgress(1f)
                    if (cont.isActive) {
                        val error = if (exportResult.videoMimeType == MimeTypes.VIDEO_H265) null
                            else "This device could not export an HEVC copy with these settings."
                        cont.resume(error)
                    }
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
            val videoEffects = listOf(LimitVideoResolution(targetHeightPx))
            val edited = EditedMediaItem.Builder(Media3Item.fromUri(inputUri))
                .setEffects(Effects(emptyList(), videoEffects))
                .build()

            val compBuilder = Composition.Builder(
                androidx.media3.transformer.EditedMediaItemSequence(edited)
            ).setHdrMode(Composition.HDR_MODE_KEEP_HDR)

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
                mainHandler.post {
                    finished = true
                    runCatching { transformer.cancel() }
                }
            }
        }
    }

    /** Cap the displayed short edge for both portrait and landscape, without upscaling. */
    @OptIn(UnstableApi::class)
    private class LimitVideoResolution(private val shortSideLimit: Int) : MatrixTransformation {
        private var presentation: Presentation? = null

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            val scale = (shortSideLimit.toDouble() / minOf(inputWidth, inputHeight)).coerceAtMost(1.0)
            val width = ((inputWidth * scale / 2).toInt() * 2).coerceAtLeast(minOf(2, inputWidth))
            val height = ((inputHeight * scale / 2).toInt() * 2).coerceAtLeast(minOf(2, inputHeight))
            return Presentation.createForWidthAndHeight(width, height, Presentation.LAYOUT_SCALE_TO_FIT)
                .also { presentation = it }
                .configure(inputWidth, inputHeight)
        }

        override fun getMatrix(presentationTimeUs: Long): Matrix =
            checkNotNull(presentation).getMatrix(presentationTimeUs)
    }

    private fun verifyOutput(outputFile: File, source: VideoPreFlight, originalBytes: Long): String? {
        if (!outputFile.exists() || outputFile.length() == 0L) {
            return "Output file was not created."
        }
        if (originalBytes > 0L && outputFile.length() > (originalBytes * MAX_SAVED_RATIO).toLong()) {
            return "Shrunk file did not save enough space (<15% reduction). Original kept."
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(outputFile.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            val outDuration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            if (hasVideo != "yes") {
                "Output video track verification failed."
            } else if (source.hasAudio && !hasAudio) {
                "Output audio track verification failed."
            } else if (source.durationMs > 0L && abs(outDuration - source.durationMs) > 1_000L) {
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
