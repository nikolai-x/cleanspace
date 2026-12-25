package com.cleanspace.platform.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.util.Log
import android.content.pm.ServiceInfo
import android.os.Build
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.rules.DateAndSourceRules
import com.cleanspace.platform.analyzer.AndroidAnalyzer
import com.cleanspace.platform.compressor.AndroidCompressor
import com.cleanspace.platform.compressor.CompressedVideoRecord
import com.cleanspace.platform.compressor.CompressionJobStatus
import com.cleanspace.platform.compressor.CompressionQueueStore
import com.cleanspace.platform.db.CleanSpaceDatabase
import com.cleanspace.platform.db.HashUpdate
import com.cleanspace.platform.db.VisualUpdate
import com.cleanspace.platform.db.toCore
import com.cleanspace.platform.db.toEntity
import com.cleanspace.platform.media.AndroidMediaLibrary
import com.cleanspace.platform.trash.AndroidTrash
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.TimeUnit

object CleanSpaceWorkScheduler {
    const val EXTRA_REVIEW_COMPRESSION = "com.cleanspace.REVIEW_COMPRESSION"
    const val CHANNEL_BACKGROUND = "cleanspace_background"
    const val CHANNEL_REMINDER = "cleanspace_reminder"

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_BACKGROUND,
                "CleanSpace analysis & shrinking",
                NotificationManager.IMPORTANCE_LOW
            )
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_REMINDER,
                "Monthly cleanup reminder",
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
    }

    fun scheduleChargingAnalysis(context: Context, requireCharging: Boolean = true) {
        val constraints = Constraints.Builder()
            .setRequiresCharging(requireCharging)
            .build()
        val request = OneTimeWorkRequestBuilder<ChargingAnalysisWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "cleanspace_analysis",
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun enqueueVideoCompression(context: Context) {
        val request = OneTimeWorkRequestBuilder<VideoCompressionWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "cleanspace_video_compression",
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    fun scheduleDailyTrashMaintenance(context: Context) {
        val request = PeriodicWorkRequestBuilder<DailyTrashMaintenanceWorker>(1, TimeUnit.DAYS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "cleanspace_daily_trash",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun updateMonthlyReminder(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork("cleanspace_monthly_reminder")
            return
        }
        val request = PeriodicWorkRequestBuilder<MonthlyReminderWorker>(30, TimeUnit.DAYS)
            .build()
        wm.enqueueUniquePeriodicWork(
            "cleanspace_monthly_reminder",
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}

/**
 * Incremental, resumable background analysis worker:
 * 1. Computes partial + full SHA-256 ONLY for files that share a file size (exact duplicate candidates).
 * 2. Computes 512px dHash, bokeh-safe sharpness, brightness, edge density, and 6-frame video metrics.
 */
class ChargingAnalysisWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            runAnalysis()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            Result.retry()
        }
    }

    private suspend fun runAnalysis(): Result {
        CleanSpaceWorkScheduler.ensureChannels(applicationContext)
        runCatching { setForeground(createForegroundInfo("Analyzing media library…")) }

        val db = CleanSpaceDatabase.getInstance(applicationContext)
        val analyzer = AndroidAnalyzer(applicationContext)
        val dao = db.mediaItemDao()

        // Step 1: Parallel size-first duplicate hashing
        val dupSizes = dao.getDuplicateCandidateSizes()
        if (dupSizes.isNotEmpty() && !isStopped) {
            val partialPermits = Semaphore(4)
            val fullHashPermits = Semaphore(3)

            for (sizeChunk in dupSizes.chunked(200)) {
                if (isStopped) break
                val candidates = dao.getBySizes(sizeChunk).map { it.toCore() }

                // Parallel partial hash for items that don't have one yet
                val withPartial = coroutineScope {
                    candidates.map { item ->
                        if (item.partialHash != null) {
                            async { item }
                        } else {
                            async(Dispatchers.IO) {
                                partialPermits.withPermit {
                                    val ph = analyzer.computePartialHash(item)
                                    if (ph != null) item.copy(partialHash = ph) else item.copy(analysisFailed = true)
                                }
                            }
                        }
                    }.awaitAll()
                }

                // Full SHA-256 ONLY when >= 2 items share size + partialHash (parallelized)
                val byPartial = withPartial
                    .filter { it.partialHash != null }
                    .groupBy { "${it.sizeBytes}:${it.partialHash}" }
                    .filterValues { it.size >= 2 }

                val finalItems = coroutineScope {
                    withPartial.map { item ->
                        val key = "${item.sizeBytes}:${item.partialHash}"
                        val needsFull = item.partialHash != null && key in byPartial && item.fullSha256 == null
                        if (!needsFull) {
                            async { item }
                        } else {
                            async(Dispatchers.IO) {
                                fullHashPermits.withPermit {
                                    val sha = analyzer.computeFullSha256(item)
                                    if (sha != null) item.copy(fullSha256 = sha) else item.copy(analysisFailed = true)
                                }
                            }
                        }
                    }.awaitAll()
                }

                val updates = mutableListOf<HashUpdate>()
                for (i in candidates.indices) {
                    val orig = candidates[i]
                    val finalItem = finalItems[i]
                    if (finalItem.partialHash != orig.partialHash ||
                        finalItem.fullSha256 != orig.fullSha256 ||
                        finalItem.analysisFailed != orig.analysisFailed
                    ) {
                        updates += HashUpdate(
                            id = finalItem.id,
                            partialHash = finalItem.partialHash,
                            fullSha256 = finalItem.fullSha256,
                            analysisFailed = finalItem.analysisFailed
                        )
                    }
                }
                if (updates.isNotEmpty()) dao.applyHashUpdates(updates)
            }
        }

        // Step 2: Visual analysis — bounded concurrency (3 photos, 1 video) keeps RAM low
        // and prevents MediaCodec / OOM crashes on huge phone libraries while staying fast.
        // Larger steady-state batch size (300) minimizes SQLite invalidation & UI recomposition churn.
        val photoPermits = Semaphore(3)
        val videoPermits = Semaphore(1)
        var firstBatch = true
        while (!isStopped) {
            val batchSize = if (firstBatch) 50 else 300
            firstBatch = false
            val batch = dao.getPendingMediaAnalysis(batchSize).map { it.toCore() }
            if (batch.isEmpty()) break

            val updates = coroutineScope {
                batch.mapNotNull { item ->
                    when (item.type) {
                        MediaType.PHOTO -> {
                            // Screenshots are excluded from SimilarSets, ProbablyNotKeepers, and
                            // WhatsApp-Sent matching in DetectionEngine — mark done without decoding!
                            if (DateAndSourceRules.isScreenshot(item)) {
                                async { VisualUpdate(id = item.id, dHash = 0L) }
                            } else {
                                async(Dispatchers.Default) {
                                    photoPermits.withPermit {
                                        val m = analyzer.analyzePhoto(item)
                                        if (m != null) {
                                            VisualUpdate(
                                                id = item.id,
                                                dHash = m.dHash,
                                                sharpness = m.sharpness,
                                                meanBrightness = m.meanBrightness,
                                                brightPixelRatio = m.brightPixelRatio,
                                                edgeDensity = m.edgeDensity
                                            )
                                        } else {
                                            VisualUpdate(id = item.id, dHash = null, analysisFailed = true)
                                        }
                                    }
                                }
                            }
                        }
                        MediaType.VIDEO -> {
                            async(Dispatchers.IO) {
                                videoPermits.withPermit {
                                    val v = analyzer.analyzeVideo(item)
                                    if (v != null) {
                                        VisualUpdate(
                                            id = item.id,
                                            dHash = v.firstFrameDHash ?: 0L,
                                            videoMidDHash = v.midFrameDHash ?: 0L,
                                            videoEndDHash = v.endFrameDHash ?: 0L,
                                            videoDarkOrBlurryFrames = v.darkOrBlurryFrames,
                                            videoFrameDiffMean = v.frameDiffMean,
                                            videoIsShaky = v.isShaky
                                        )
                                    } else {
                                        VisualUpdate(id = item.id, dHash = null, analysisFailed = true)
                                    }
                                }
                            }
                        }
                        MediaType.FILE -> null
                    }
                }.awaitAll()
            }
            if (updates.isNotEmpty()) dao.applyVisualUpdates(updates)
        }

        // Step 2b: Lightweight backfill of multi-frame fingerprints for already-indexed videos
        // so upgraded Similar Videos matching works on existing libraries without re-scanning photos.
        while (!isStopped) {
            val videoBatch = dao.getPendingVideoMultiHash(40).map { it.toCore() }
            if (videoBatch.isEmpty()) break
            val videoUpdates = coroutineScope {
                videoBatch.map { item ->
                    async(Dispatchers.IO) {
                        videoPermits.withPermit {
                            val v = analyzer.analyzeVideo(item)
                            if (v != null) {
                                VisualUpdate(
                                    id = item.id,
                                    dHash = v.firstFrameDHash ?: item.dHash ?: 0L,
                                    videoMidDHash = v.midFrameDHash ?: 0L,
                                    videoEndDHash = v.endFrameDHash ?: 0L,
                                    videoDarkOrBlurryFrames = v.darkOrBlurryFrames,
                                    videoFrameDiffMean = v.frameDiffMean,
                                    videoIsShaky = v.isShaky
                                )
                            } else {
                                VisualUpdate(
                                    id = item.id,
                                    dHash = item.dHash ?: 0L,
                                    videoMidDHash = 0L,
                                    videoEndDHash = 0L,
                                    videoDarkOrBlurryFrames = item.videoDarkOrBlurryFrames,
                                    videoFrameDiffMean = item.videoFrameDiffMean,
                                    videoIsShaky = item.videoIsShaky
                                )
                            }
                        }
                    }
                }.awaitAll()
            }
            if (videoUpdates.isNotEmpty()) dao.applyVisualUpdates(videoUpdates)
        }

        return Result.success()
    }

    private fun createForegroundInfo(text: String): ForegroundInfo {
        val notification = NotificationCompat.Builder(
            applicationContext,
            CleanSpaceWorkScheduler.CHANNEL_BACKGROUND
        )
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle("CleanSpace")
            .setContentText(text)
            .setOngoing(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(1001, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(1001, notification)
        }
    }
}

class DailyTrashMaintenanceWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val db = CleanSpaceDatabase.getInstance(applicationContext)
        val trash = AndroidTrash(applicationContext, db)
        trash.runMaintenance()
        return Result.success()
    }
}

class MonthlyReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        CleanSpaceWorkScheduler.ensureChannels(applicationContext)
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val notification = NotificationCompat.Builder(
            applicationContext,
            CleanSpaceWorkScheduler.CHANNEL_REMINDER
        )
            .setSmallIcon(android.R.drawable.ic_menu_delete)
            .setContentTitle("Time for a 5-minute CleanSpace check")
            .setContentText("Review new photos, videos, and duplicates added this month.")
            .setAutoCancel(true)
            .build()
        runCatching { nm?.notify(1002, notification) }
        return Result.success()
    }
}

/**
 * Foreground-service WorkManager worker that drains CleanSpace's persistent video compression
 * queue reliably even when the user switches apps or locks the screen.
 */
class VideoCompressionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        CleanSpaceWorkScheduler.ensureChannels(applicationContext)
        val store = CompressionQueueStore.getInstance(applicationContext)
        val compressor = AndroidCompressor(applicationContext)
        val library = AndroidMediaLibrary(applicationContext)
        val dao = CleanSpaceDatabase.getInstance(applicationContext).mediaItemDao()
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

        var completedCount = 0
        var latestRecordId: String? = null
        var indexedNewVideo = false

        while (!isStopped) {
            val next = store.nextQueuedJob() ?: break
            val queuedTotal = store.queue.value.count {
                it.status == CompressionJobStatus.QUEUED || it.status == CompressionJobStatus.RUNNING
            }.coerceAtLeast(1)

            store.markRunning(next.id)
            val actionVerb = if (next.isTrim) "Trimming" else "Compressing"
            runCatching {
                setForeground(
                    createCompressionForegroundInfo(
                        title = "$actionVerb ${next.item.displayName}",
                        subtitle = "${next.targetLabel} · 0%" + if (queuedTotal > 1) " · ${queuedTotal - 1} more queued" else "",
                        progressPct = 0
                    )
                )
            }

            var lastNotifiedPct = -1
            val result = try {
                coroutineScope {
                    val work = async {
                        compressor.shrinkVideo(
                            item = next.item,
                            target = next.resolveTarget(),
                            trimStartMs = next.trimStartMs,
                            trimEndMs = next.trimEndMs
                        ) { progress ->
                            store.updateProgress(next.id, progress)
                            val pct = (progress * 100f).toInt().coerceIn(0, 100)
                            if (pct >= lastNotifiedPct + 3 || pct == 100) {
                                lastNotifiedPct = pct
                                val remaining = store.queue.value.count { it.status == CompressionJobStatus.QUEUED }
                                val sub = "${next.targetLabel} · $pct%" + if (remaining > 0) " · $remaining queued" else ""
                                runCatching {
                                    nm?.notify(
                                        1003,
                                        buildCompressionNotification(
                                            title = "$actionVerb ${next.item.displayName}",
                                            subtitle = sub,
                                            progressPct = pct
                                        )
                                    )
                                }
                            }
                        }
                    }
                    store.registerActiveCancel(next.id) { work.cancel() }
                    try {
                        work.await()
                    } finally {
                        store.clearActiveCancel(next.id)
                    }
                }
            } catch (ce: CancellationException) {
                if (store.isCancelled(next.id)) {
                    store.removeJob(next.id)
                    continue
                } else {
                    throw ce
                }
            } catch (t: Throwable) {
                com.cleanspace.core.ports.ShrinkResult(
                    success = false,
                    originalBytes = next.item.sizeBytes,
                    errorMessage = t.localizedMessage ?: "Video compression failed unexpectedly"
                )
            }

            if (store.isCancelled(next.id)) {
                result.outputUri?.let { uri ->
                    runCatching { applicationContext.contentResolver.delete(Uri.parse(uri), null, null) }
                }
                store.removeJob(next.id)
                continue
            }

            if (result.success) {
                completedCount++
                val saved = (result.originalBytes - result.shrunkBytes).coerceAtLeast(0L)
                val output = result.outputUri?.let { library.readPublishedVideo(Uri.parse(it)) }
                val record = CompressedVideoRecord(
                    id = next.id,
                    originalItemId = next.item.id,
                    displayName = next.item.displayName,
                    targetLabel = next.targetLabel,
                    originalBytes = result.originalBytes,
                    shrunkBytes = result.shrunkBytes,
                    savedBytes = saved,
                    outputUri = result.outputUri.orEmpty(),
                    outputPath = result.outputPath.orEmpty(),
                    completedAtMillis = System.currentTimeMillis(),
                    isHdrToneMapped = result.isHdrToneMapped,
                    originalUri = next.item.uri,
                    originalPath = next.item.path,
                    originalItem = next.item,
                    outputItem = output
                )
                store.markCompleted(next.id, record)
                latestRecordId = record.id
                if (output != null) {
                    try {
                        dao.upsertAll(listOf(output.toEntity()))
                        indexedNewVideo = true
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        Log.w("CleanSpace", "Could not index the exported copy", error)
                        com.cleanspace.platform.crash.CrashLogStore.recordProblem("Index exported copy", error)
                    }
                }
            } else {
                store.markFailed(next.id, result.errorMessage ?: "Video compression failed")
            }
        }

        if (indexedNewVideo) {
            CleanSpaceWorkScheduler.scheduleChargingAnalysis(applicationContext, requireCharging = false)
        }
        if (completedCount > 0) {
            val reviewIntent = applicationContext.packageManager
                .getLaunchIntentForPackage(applicationContext.packageName)
                ?.putExtra(CleanSpaceWorkScheduler.EXTRA_REVIEW_COMPRESSION, latestRecordId)
                ?.let {
                    PendingIntent.getActivity(applicationContext, 1004, it,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                }
            val doneNotification = NotificationCompat.Builder(
                applicationContext,
                CleanSpaceWorkScheduler.CHANNEL_BACKGROUND
            )
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Compression complete")
                .setContentIntent(reviewIntent)
                .setContentText("Compressed $completedCount video${if (completedCount == 1) "" else "s"} · Compare in CleanSpace")
                .setAutoCancel(true)
                .build()
            runCatching { nm?.notify(1004, doneNotification) }
        }

        return Result.success()
    }

    private fun buildCompressionNotification(
        title: String,
        subtitle: String,
        progressPct: Int
    ) = NotificationCompat.Builder(
        applicationContext,
        CleanSpaceWorkScheduler.CHANNEL_BACKGROUND
    )
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle(title)
        .setContentText(subtitle)
        .setProgress(100, progressPct, progressPct == 0)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .build()

    private fun createCompressionForegroundInfo(
        title: String,
        subtitle: String,
        progressPct: Int
    ): ForegroundInfo {
        val notification = buildCompressionNotification(title, subtitle, progressPct)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(1003, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(1003, notification)
        }
    }
}
