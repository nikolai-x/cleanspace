package com.cleanspace.platform.compressor

import android.content.Context
import android.graphics.Matrix
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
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
import androidx.media3.container.MdtaMetadataEntry
import androidx.media3.container.Mp4LocationData
import androidx.media3.container.Mp4TimestampData
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.InAppMuxer
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.rules.DateAndSourceRules
import com.cleanspace.core.ports.Compressor
import com.cleanspace.core.ports.ShrinkResult
import com.cleanspace.core.ports.ShrinkTarget
import com.cleanspace.core.rules.VideoCompressionEstimator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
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
        trimStartMs: Long?,
        trimEndMs: Long?,
        onProgress: (Float) -> Unit
    ): ShrinkResult = withContext(Dispatchers.IO) {
        var unfinishedOutput: File? = null
        Trace.beginAsyncSection("CleanSpace shrink video", 1)
        try {
            val preFlight = inspectVideo(item, includeCaptureMetadata = true)
            val source = item.copy(width = preFlight.width, height = preFlight.height, durationMillis = preFlight.durationMs)
            val safeTrimRange = if (trimStartMs != null && trimEndMs != null && preFlight.durationMs > 0L) {
                val start = trimStartMs.coerceIn(0L, preFlight.durationMs)
                val end = trimEndMs.coerceIn(start, preFlight.durationMs)
                if (end - start >= 500L && (preFlight.durationMs - (end - start)) >= 500L) start to end else null
            } else null
            val isTrimmed = safeTrimRange != null
            val expectedDurationMs = safeTrimRange?.let { (s, e) -> e - s } ?: preFlight.durationMs

            val videoBitrate = VideoCompressionEstimator.targetVideoBitrate(source, target, preFlight.fps)
            val estimatedOutput = maxOf(
                VideoCompressionEstimator.estimate(source, target, preFlight.fps).maxOutputBytes,
                (videoBitrate.toLong() + 256_000L) * expectedDurationMs / 8_000L,
                10L * 1024L * 1024L
            )
            val outputDir = PrivateCopies.folder(context)
            // Room for the private copy and for the one that keeping it adds to the gallery.
            val requiredBytes = estimatedOutput * 2 + SAFETY_BUFFER_BYTES
            val availableBytes = StatFs(outputDir.absolutePath).availableBytes
            if (availableBytes < requiredBytes) {
                return@withContext ShrinkResult(
                    success = false,
                    originalBytes = item.sizeBytes,
                    errorMessage = "Not enough space to prepare and save a smaller copy (need about ${requiredBytes / (1024 * 1024)} MB free)."
                )
            }

            val outputFile = PrivateCopies.newUnfinishedFile(outputDir)
            unfinishedOutput = outputFile

            val transformError = runTransform(
                inputUri = Uri.parse(item.uri),
                outputPath = outputFile.absolutePath,
                targetHeightPx = target.heightPx,
                videoBitrate = videoBitrate,
                captureMetadata = preFlight.captureMetadata,
                trimStartMs = safeTrimRange?.first,
                trimEndMs = safeTrimRange?.second,
                onProgress = onProgress
            )
            if (transformError != null) {
                return@withContext ShrinkResult(
                    success = false,
                    originalBytes = item.sizeBytes,
                    errorMessage = transformError
                )
            }

            // 4. Verify output plays, duration matches (full or trimmed), and saves space
            val verification = verifyOutput(
                outputFile = outputFile,
                source = preFlight,
                originalBytes = item.sizeBytes,
                expectedDurationMs = expectedDurationMs,
                isTrimmed = isTrimmed
            )
            if (verification != null) {
                return@withContext ShrinkResult(
                    success = false,
                    originalBytes = item.sizeBytes,
                    errorMessage = verification
                )
            }

            val capture = preFlight.captureMetadata
            val outputInfo = inspectVideo(
                item.copy(path = outputFile.absolutePath, uri = Uri.fromFile(outputFile).toString(), dateTakenMillis = null),
                includeCaptureMetadata = capture != null
            )
            val sourceDate = capture?.recordedAtMillis
            val outputDate = outputInfo.captureMetadata?.recordedAtMillis
            if (sourceDate != null && (outputDate == null || abs(sourceDate - outputDate) >= 1_000L)) {
                return@withContext ShrinkResult(
                    success = false,
                    originalBytes = item.sizeBytes,
                    errorMessage = "The smaller copy did not preserve the recording date. Original kept."
                )
            }
            if (capture?.location?.matchesMp4Location(outputInfo.captureMetadata?.location) == false) {
                return@withContext ShrinkResult(
                    success = false,
                    originalBytes = item.sizeBytes,
                    errorMessage = "The smaller copy did not preserve the recording location. Original kept."
                )
            }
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
            val suffix = when {
                isTrimmed && target == ShrinkTarget.ORIGINAL -> "trimmed"
                isTrimmed -> "trimmed_${target.heightPx}p_hevc"
                target == ShrinkTarget.ORIGINAL -> "original_resolution_hevc"
                else -> "${target.heightPx}p_hevc"
            }
            val shrunkBytes = outputFile.length()
            val name = "${stem}_${suffix}.mp4"
            val (copyId, copy) = PrivateCopies.finish(outputFile, name, item.dateModifiedMillis)
            ShrinkResult(
                success = true,
                output = MediaItem(
                    id = copyId,
                    uri = Uri.fromFile(copy).toString(),
                    path = copy.absolutePath,
                    displayName = name,
                    mimeType = "video/mp4",
                    type = MediaType.VIDEO,
                    sizeBytes = shrunkBytes,
                    dateTakenMillis = preFlight.captureMetadata?.recordedAtMillis ?: item.dateTakenMillis ?: item.dateModifiedMillis,
                    dateModifiedMillis = copy.lastModified(),
                    width = outputInfo.width,
                    height = outputInfo.height,
                    durationMillis = outputInfo.durationMs,
                    isMediaStoreIndexed = false
                ),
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
        val hasAudio: Boolean = false,
        val captureMetadata: CaptureMetadata? = null
    ) {
        val fps: Double get() = measuredFps ?: 30.0
    }

    suspend fun readEstimateInput(item: MediaItem): Pair<MediaItem, Double?> = withContext(Dispatchers.IO) {
        val metadata = inspectVideo(item)
        item.copy(width = metadata.width, height = metadata.height, durationMillis = metadata.durationMs) to metadata.measuredFps
    }

    private data class CaptureMetadata(
        val recordedAtMillis: Long?,
        val location: VideoCaptureLocation?,
        val tags: Map<String, String>
    )

    private fun inspectVideo(item: MediaItem, includeCaptureMetadata: Boolean = false): VideoPreFlight {
        val retriever = MediaMetadataRetriever()
        return try {
            val uri = Uri.parse(item.uri)
            if (uri.scheme == "content") {
                val originalUri = runCatching { MediaStore.setRequireOriginal(uri) }.getOrDefault(uri)
                val openedOriginal = runCatching { retriever.setDataSource(context, originalUri) }.isSuccess
                if (!openedOriginal) retriever.setDataSource(context, uri)
            } else {
                retriever.setDataSource(item.path)
            }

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
            val capture = if (includeCaptureMetadata) {
                val date = parseCaptureDate(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE))
                    ?: originalDateOf(item)
                val location = parseCaptureLocation(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION))
                val tags = buildMap {
                    val fields = mapOf(
                        MediaMetadataRetriever.METADATA_KEY_TITLE to "com.apple.quicktime.title",
                        MediaMetadataRetriever.METADATA_KEY_ARTIST to "com.apple.quicktime.artist",
                        MediaMetadataRetriever.METADATA_KEY_AUTHOR to "com.apple.quicktime.author",
                        MediaMetadataRetriever.METADATA_KEY_ALBUM to "com.apple.quicktime.album",
                        MediaMetadataRetriever.METADATA_KEY_COMPOSER to "com.apple.quicktime.composer",
                        MediaMetadataRetriever.METADATA_KEY_GENRE to "com.apple.quicktime.genre",
                        MediaMetadataRetriever.METADATA_KEY_WRITER to "com.apple.quicktime.writer"
                    )
                    for ((key, name) in fields) {
                        retriever.extractMetadata(key)?.takeIf { it.isNotBlank() && it.length <= 4096 }?.let {
                            put(name, it)
                        }
                    }
                }
                CaptureMetadata(date, location, tags)
                    .takeIf { date != null || location != null || tags.isNotEmpty() }
            } else null
            VideoPreFlight(duration, isHdr, width, height, fps, hasAudio, capture)
        } catch (_: Exception) {
            VideoPreFlight(
                item.durationMillis, false, item.width, item.height,
                captureMetadata = if (includeCaptureMetadata) {
                    CaptureMetadata(originalDateOf(item), null, emptyMap())
                } else null
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Date to stamp on the copy when the video has no embedded recording date (common for messenger
     * videos): date taken, else the file's modified time, else the date in the file name if that
     * clearly differs (the file was copied or re-saved later).
     */
    private fun originalDateOf(item: MediaItem): Long? {
        item.dateTakenMillis?.takeIf { it > 0 }?.let { return it }
        val modified = item.dateModifiedMillis
        val named = DateAndSourceRules.parseDateFromFilename(item.displayName)
        val best = if (named != null && abs(modified - named) > 2 * 86_400_000L) named else modified
        return best.takeIf { it > 0 }
    }

    @OptIn(UnstableApi::class)
    private suspend fun runTransform(
        inputUri: Uri,
        outputPath: String,
        targetHeightPx: Int,
        videoBitrate: Int,
        captureMetadata: CaptureMetadata?,
        trimStartMs: Long? = null,
        trimEndMs: Long? = null,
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
                val transformerBuilder = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H265)
                    .setLooper(thread.looper)
                    .setEncoderFactory(encoderFactory)
                    .addListener(listener)
                if (captureMetadata != null) {
                    transformerBuilder.setMuxerFactory(recordingMuxer(captureMetadata))
                }
                val exporter = transformerBuilder.build()
                transformer = exporter
                val effects = if (targetHeightPx == Int.MAX_VALUE) emptyList() else listOf(LimitVideoResolution(targetHeightPx))
                val media3ItemBuilder = Media3Item.Builder().setUri(inputUri)
                if (trimStartMs != null && trimEndMs != null && trimEndMs > trimStartMs) {
                    media3ItemBuilder.setClippingConfiguration(
                        Media3Item.ClippingConfiguration.Builder()
                            .setStartPositionMs(trimStartMs)
                            .setEndPositionMs(trimEndMs)
                            .build()
                    )
                }
                val edited = EditedMediaItem.Builder(media3ItemBuilder.build())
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

    @OptIn(UnstableApi::class)
    private fun recordingMuxer(capture: CaptureMetadata): InAppMuxer.Factory =
        InAppMuxer.Factory.Builder()
            .setMetadataProvider { entries ->
                val tags = capture.tags.toMutableMap()
                capture.recordedAtMillis?.let { time ->
                    val mp4Time = Mp4TimestampData.unixTimeToMp4TimeSeconds(time)
                    if (mp4Time in 1..0xffff_ffffL) {
                        entries.removeAll { it is Mp4TimestampData }
                        entries.add(Mp4TimestampData(mp4Time, mp4Time))
                    }
                    tags["com.apple.quicktime.creationdate"] = Instant.ofEpochMilli(time).toString()
                }
                capture.location?.let { location ->
                    entries.removeAll { it is Mp4LocationData }
                    entries.add(Mp4LocationData(location.latitude, location.longitude))
                    tags["com.apple.quicktime.location.ISO6709"] = location.iso6709
                }
                val existingKeys = entries.filterIsInstance<MdtaMetadataEntry>().map { it.key }.toSet()
                for ((key, value) in tags) {
                    if (key in existingKeys) continue
                    entries.add(
                        MdtaMetadataEntry(key, value.encodeToByteArray(),
                            MdtaMetadataEntry.DEFAULT_LOCALE_INDICATOR, MdtaMetadataEntry.TYPE_INDICATOR_STRING)
                    )
                }
            }
            .build()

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

    private fun verifyOutput(
        outputFile: File,
        source: VideoPreFlight,
        originalBytes: Long,
        expectedDurationMs: Long,
        isTrimmed: Boolean
    ): String? {
        if (!outputFile.exists() || outputFile.length() == 0L) {
            return "Output file was not created."
        }
        if (originalBytes > 0L) {
            if (isTrimmed) {
                if (outputFile.length() >= originalBytes) {
                    return "Trimmed video was not smaller than the original. Original kept."
                }
            } else if (outputFile.length() > (originalBytes * MAX_SAVED_RATIO).toLong()) {
                return "Shrunk file did not save enough space (<15% reduction). Original kept."
            }
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(outputFile.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            val outDuration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            val allowedDurationDelta = if (isTrimmed) 1_800L else 1_000L
            if (hasVideo != "yes") {
                "Output video track verification failed."
            } else if (source.hasAudio && !hasAudio) {
                "Output audio track verification failed."
            } else if (expectedDurationMs > 0L && abs(outDuration - expectedDurationMs) > allowedDurationDelta) {
                "Output duration did not match expected length. Original kept."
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
}
