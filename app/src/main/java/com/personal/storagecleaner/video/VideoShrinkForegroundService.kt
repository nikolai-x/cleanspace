package com.personal.storagecleaner.video

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.media3.common.MediaItem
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
import com.personal.storagecleaner.StorageCleanerApp
import com.personal.storagecleaner.data.db.FileRecordEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/**
 * Phase 2 Foreground Video Shrinker (AndroidX Media3 Transformer).
 *
 * Runs as a Foreground Service with a live progress notification so Android never kills
 * long 4K -> 1080p HEVC hardware encodes mid-flight.
 *
 * Non-Destructive Flow:
 * - Writes `<name>_1080p_hevc.mp4` alongside the original.
 * - Preserves original capture date / GPS metadata.
 * - Detects Galaxy S23 HDR10+ clips and applies explicit HDR tone-mapping (or keep-HDR).
 * - NEVER deletes or trashes the original automatically; the user previews quality first
 *   and explicitly stages the original for Trash through the 3-Gate Confirmation Flow.
 */
@UnstableApi
class VideoShrinkForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeTransformer: Transformer? = null
    private var progressRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                cancelActiveEncode()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SHRINK -> {
                val fileKey = intent.getStringExtra(EXTRA_FILE_KEY) ?: run {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val toneMapHdrToSdr = intent.getBooleanExtra(EXTRA_TONE_MAP_HDR_TO_SDR, true)
                ensureNotificationChannel()
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification("Preparing video shrink…", 0, indeterminate = true)
                )
                startShrinkJob(fileKey, toneMapHdrToSdr)
            }
        }
        return START_NOT_STICKY
    }

    private fun startShrinkJob(fileKey: String, toneMapHdrToSdr: Boolean) {
        serviceScope.launch {
            val app = application as StorageCleanerApp
            val record = app.container.database.fileRecordDao().getByKey(fileKey)
            if (record == null) {
                VideoShrinkProgressBus.emit(
                    VideoShrinkJobState.Failed("Unknown video", "File record not found in database.")
                )
                stopSelf()
                return@launch
            }

            val sourceFile = File(record.absolutePath)
            if (!sourceFile.exists()) {
                VideoShrinkProgressBus.emit(
                    VideoShrinkJobState.Failed(record.displayName, "Original video file no longer exists.")
                )
                stopSelf()
                return@launch
            }

            // Pre-Flight Checks #1 & #2: Capture Date/GPS + S23 HDR10+ detection
            val preFlight = VideoMetadataPreserver.inspectPreFlight(
                sourcePath = record.absolutePath,
                fallbackDateTakenMillis = record.dateTakenMillis
            )
            val hdrMode = if (preFlight.isHdr10PlusOrHdr) {
                if (toneMapHdrToSdr) {
                    Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL
                } else {
                    Composition.HDR_MODE_KEEP_HDR
                }
            } else {
                Composition.HDR_MODE_KEEP_HDR
            }
            val hdrLabel = if (preFlight.isHdr10PlusOrHdr) {
                if (toneMapHdrToSdr) "${preFlight.colorTransferName} → OpenGL Tone-Mapped SDR"
                else "${preFlight.colorTransferName} Preserved"
            } else {
                preFlight.colorTransferName
            }

            val baseName = sourceFile.nameWithoutExtension
            val outputFile = File(sourceFile.parentFile, "${baseName}_1080p_hevc.mp4")
            if (outputFile.exists()) {
                outputFile.delete()
            }

            VideoShrinkProgressBus.emit(
                VideoShrinkJobState.Running(
                    originalFileKey = record.fileKey,
                    displayName = record.displayName,
                    progressPercent = 0,
                    isHdr10PlusDetected = preFlight.isHdr10PlusOrHdr,
                    hdrStrategyLabel = hdrLabel
                )
            )

            launchMedia3Transformer(
                record = record,
                sourceFile = sourceFile,
                outputFile = outputFile,
                hdrMode = hdrMode,
                hdrLabel = hdrLabel,
                preFlight = preFlight
            )
        }
    }

    private fun launchMedia3Transformer(
        record: FileRecordEntity,
        sourceFile: File,
        outputFile: File,
        hdrMode: Int,
        hdrLabel: String,
        preFlight: VideoPreFlightInfo
    ) {
        val videoEffects = listOf(Presentation.createForHeight(1080))
        val editedMediaItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(sourceFile)))
            .setEffects(Effects(/* audioProcessors = */ emptyList(), videoEffects))
            .build()

        val composition = Composition.Builder(listOf(androidx.media3.transformer.EditedMediaItemSequence(editedMediaItem)))
            .setHdrMode(hdrMode)
            .build()

        val transformer = Transformer.Builder(this)
            .setVideoMimeType(MimeTypes.VIDEO_H265)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    stopProgressPolling()
                    val metadataPreserved = VideoMetadataPreserver.applyMetadataToShrunkFile(
                        context = applicationContext,
                        shrunkFile = outputFile,
                        preFlight = preFlight
                    )
                    VideoShrinkProgressBus.emit(
                        VideoShrinkJobState.Completed(
                            originalFile = record,
                            shrunkFilePath = outputFile.absolutePath,
                            originalBytes = record.sizeBytes,
                            shrunkBytes = outputFile.length(),
                            isHdr10PlusDetected = preFlight.isHdr10PlusOrHdr,
                            hdrStrategyLabel = hdrLabel,
                            metadataPreserved = metadataPreserved
                        )
                    )
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    stopProgressPolling()
                    if (outputFile.exists()) outputFile.delete()
                    VideoShrinkProgressBus.emit(
                        VideoShrinkJobState.Failed(
                            displayName = record.displayName,
                            message = exportException.message ?: "Media3 hardware encode failed"
                        )
                    )
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            })
            .build()

        activeTransformer = transformer
        transformer.start(composition, outputFile.absolutePath)
        startProgressPolling(transformer, record, preFlight.isHdr10PlusOrHdr, hdrLabel)
    }

    private fun startProgressPolling(
        transformer: Transformer,
        record: FileRecordEntity,
        isHdr: Boolean,
        hdrLabel: String
    ) {
        val progressHolder = ProgressHolder()
        val manager = getSystemService(NotificationManager::class.java)
        val runnable = object : Runnable {
            override fun run() {
                val state = transformer.getProgress(progressHolder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    val pct = progressHolder.progress.coerceIn(0, 100)
                    VideoShrinkProgressBus.emit(
                        VideoShrinkJobState.Running(
                            originalFileKey = record.fileKey,
                            displayName = record.displayName,
                            progressPercent = pct,
                            isHdr10PlusDetected = isHdr,
                            hdrStrategyLabel = hdrLabel
                        )
                    )
                    manager.notify(
                        NOTIFICATION_ID,
                        buildNotification("Shrinking ${record.displayName} ($pct%)", pct, indeterminate = false)
                    )
                }
                mainHandler.postDelayed(this, 500L)
            }
        }
        progressRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    private fun cancelActiveEncode() {
        stopProgressPolling()
        activeTransformer?.cancel()
        activeTransformer = null
        VideoShrinkProgressBus.reset()
    }

    override fun onDestroy() {
        stopProgressPolling()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Video Shrinker Progress",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows live progress for hardware 4K → 1080p HEVC video shrinking."
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String, progress: Int, indeterminate: Boolean): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("S23 Video Shrinker (Media3 HEVC)")
            .setContentText(text)
            .setOngoing(true)
            .setProgress(100, progress, indeterminate)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "video_shrink_channel"
        private const val NOTIFICATION_ID = 2042
        private const val ACTION_SHRINK = "com.personal.storagecleaner.action.SHRINK_VIDEO"
        private const val ACTION_CANCEL = "com.personal.storagecleaner.action.CANCEL_SHRINK"
        private const val EXTRA_FILE_KEY = "extra_file_key"
        private const val EXTRA_TONE_MAP_HDR_TO_SDR = "extra_tone_map_hdr_to_sdr"

        fun startShrink(context: Context, fileKey: String, toneMapHdrToSdr: Boolean) {
            val intent = Intent(context, VideoShrinkForegroundService::class.java).apply {
                action = ACTION_SHRINK
                putExtra(EXTRA_FILE_KEY, fileKey)
                putExtra(EXTRA_TONE_MAP_HDR_TO_SDR, toneMapHdrToSdr)
            }
            context.startForegroundService(intent)
        }

        fun cancelShrink(context: Context) {
            val intent = Intent(context, VideoShrinkForegroundService::class.java).apply {
                action = ACTION_CANCEL
            }
            context.startService(intent)
        }
    }
}
