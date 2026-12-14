package com.cleanspace.platform.compressor

import android.content.ContentValues
import android.content.Context
import android.graphics.Matrix
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.Trace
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
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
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
        Trace.beginAsyncSection("CleanSpace shrink video", 1)
        try {
            val preFlight = inspectVideo(item)
            val source = item.copy(width = preFlight.width, height = preFlight.height, durationMillis = preFlight.durationMs)
            val videoBitrate = VideoCompressionEstimator.targetVideoBitrate(source, target, preFlight.fps)
            val estimatedOutput = maxOf(
                VideoCompressionEstimator.estimate(source, target, preFlight.fps).maxOutputBytes,
                (videoBitrate.toLong() + 256_000L) * source.durationMillis / 8_000L,
                10L * 1024L * 1024L
            )
            val outputDir = context.externalCacheDir ?: context.cacheDir
            val requiredBytes = estimatedOutput * 2 + SAFETY_BUFFER_BYTES
            val availableBytes = StatFs(outputDir.absolutePath).availableBytes
            if (availableBytes < requiredBytes) {
                return@withContext ShrinkResult(
                    success = false,
                    originalBytes = item.sizeBytes,
                    errorMessage = "Not enough space to prepare and save a smaller copy (need about ${requiredBytes / (1024 * 1024)} MB free)."
                )
            }

            val outputFile = File.createTempFile("shrink-", ".mp4", outputDir)
            unfinishedOutput = outputFile

            val transformError = runTransform(
                inputUri = Uri.parse(item.uri),
                outputPath = outputFile.absolutePath,
                targetHeightPx = target.heightPx,
                videoBitrate = videoBitrate,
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

            val outputInfo = inspectVideo(
                item.copy(path = outputFile.absolutePath, uri = Uri.fromFile(outputFile).toString())
            )
            if (target == ShrinkTarget.ORIGINAL && source.width > 0 && source.height > 0 &&
                (minOf(source.width, source.height) != minOf(outputInfo.width, outputInfo.height) ||
                    maxOf(source.width, source.height) != maxOf(outputInfo.width, outputInfo.height))
            ) {
                return@withContext ShrinkResult(
                    success = false,
                    originalBytes = item.sizeBytes,
                    errorMessage = "The phone's encoder could not keep the original dimensions. Try a smaller resolution."
                )
            }
            val stem = item.displayName.substringBeforeLast('.').take(100)
            val suffix = if (target == ShrinkTarget.ORIGINAL) "original_resolution" else "${target.heightPx}p"
            val shrunkBytes = outputFile.length()
            val savedUri = publishVideo(outputFile, "${stem}_${suffix}_hevc.mp4", item.dateTakenMillis ?: item.dateModifiedMillis)
            ShrinkResult(
                success = true,
                outputUri = savedUri.toString(),
                originalBytes = item.sizeBytes,
                shrunkBytes = shrunkBytes,
                isHdrToneMapped = preFlight.isHdr && !outputInfo.isHdr
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Exception) {
            ShrinkResult(
                success = false,
                originalBytes = item.sizeBytes,
                errorMessage = t.localizedMessage ?: "Video shrinking failed unexpectedly"
            )
        } finally {
            unfinishedOutput?.delete()
            Trace.endAsyncSection("CleanSpace shrink video", 1)
        }
    }

    private data class VideoPreFlight(
        val durationMs: Long,
        val isHdr: Boolean,
        val width: Int,
        val height: Int,
        val measuredFps: Double? = null,
        val hasAudio: Boolean = false
    ) {
        val fps: Double get() = measuredFps ?: 30.0
    }

    suspend fun readEstimateInput(item: MediaItem): Pair<MediaItem, Double?> = withContext(Dispatchers.IO) {
        val metadata = inspectVideo(item)
        item.copy(width = metadata.width, height = metadata.height, durationMillis = metadata.durationMs) to metadata.measuredFps
    }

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
            val fps = if (frames != null && frames > 0 && duration > 0) frames * 1000.0 / duration else null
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
        val thread = HandlerThread("CleanSpace video export").apply { start() }
        val exportHandler = Handler(thread.looper)
        exportHandler.post {
            if (!cont.isActive) {
                thread.quitSafely()
                return@post
            }
            var finished = false
            var transformer: Transformer? = null

            fun finish(message: String?) {
                if (finished) return
                finished = true
                exportHandler.removeCallbacksAndMessages(null)
                thread.quitSafely()
                if (cont.isActive) cont.resume(message)
            }

            try {
                val encoderFactory = DefaultEncoderFactory.Builder(context)
                    .setRequestedVideoEncoderSettings(
                        VideoEncoderSettings.Builder().setBitrate(videoBitrate).build()
                    )
                    .build()
                val listener = object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        finish(if (exportResult.videoMimeType == MimeTypes.VIDEO_H265) null
                            else "This device could not export an HEVC copy with these settings.")
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        finish(exportException.localizedMessage ?: "Video shrinking failed")
                    }
                }
                val exporter = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H265)
                    .setLooper(thread.looper)
                    .setEncoderFactory(encoderFactory)
                    .addListener(listener)
                    .build()
                transformer = exporter
                val effects = if (targetHeightPx == Int.MAX_VALUE) emptyList() else listOf(LimitVideoResolution(targetHeightPx))
                val edited = EditedMediaItem.Builder(Media3Item.fromUri(inputUri))
                    .setEffects(Effects(emptyList(), effects))
                    .build()
                val composition = Composition.Builder(
                    androidx.media3.transformer.EditedMediaItemSequence(edited)
                ).setHdrMode(Composition.HDR_MODE_KEEP_HDR).build()
                exporter.start(composition, outputPath)

                val progressHolder = ProgressHolder()
                val poller = object : Runnable {
                    override fun run() {
                        if (finished || !cont.isActive) return
                        try {
                            if (exporter.getProgress(progressHolder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                                onProgress(progressHolder.progress / 100f)
                            }
                            exportHandler.postDelayed(this, 400L)
                        } catch (error: Exception) {
                            runCatching { exporter.cancel() }
                            finish(error.localizedMessage ?: "Could not check export progress")
                        }
                    }
                }
                exportHandler.postDelayed(poller, 400L)
                cont.invokeOnCancellation {
                    exportHandler.post {
                        finished = true
                        exportHandler.removeCallbacks(poller)
                        runCatching { exporter.cancel() }
                        thread.quitSafely()
                    }
                }
            } catch (error: Exception) {
                runCatching { transformer?.cancel() }
                finish(error.localizedMessage ?: "Could not start video shrinker")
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
                val frame = retriever.getScaledFrameAtTime(
                    outDuration * 500L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160
                )
                if (frame == null) "Could not decode a frame from the smaller copy." else {
                    frame.recycle()
                    null
                }
            }
        } catch (e: Exception) {
            "Output video could not be verified: ${e.localizedMessage}"
        } finally {
            runCatching { retriever.release() }
        }
    }

    private suspend fun publishVideo(file: File, name: String, dateTakenMillis: Long): Uri {
        val resolver = context.contentResolver
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/CleanSpace/")
            put(MediaStore.Video.Media.IS_PENDING, 1)
            if (dateTakenMillis > 0) put(MediaStore.Video.Media.DATE_TAKEN, dateTakenMillis)
        }
        val uri = resolver.insert(collection, values) ?: error("Could not create the smaller copy in Movies.")
        var published = false
        try {
            val output = resolver.openOutputStream(uri, "w") ?: error("Could not write the smaller copy.")
            output.use { dest ->
                file.inputStream().use { source ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val size = source.read(buffer)
                        if (size < 0) break
                        dest.write(buffer, 0, size)
                    }
                }
            }
            coroutineContext.ensureActive()
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) == 1) { "Could not finish saving the smaller copy." }
            published = true
            return uri
        } finally {
            if (!published) runCatching { resolver.delete(uri, null, null) }
        }
    }
}
