package com.cleanspace.platform.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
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
import com.cleanspace.platform.db.CleanSpaceDatabase
import com.cleanspace.platform.db.HashUpdate
import com.cleanspace.platform.db.VisualUpdate
import com.cleanspace.platform.db.toCore
import com.cleanspace.platform.trash.AndroidTrash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.TimeUnit

object CleanSpaceWorkScheduler {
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

        // Step 2: Visual analysis — separate concurrency pools for fast CPU/IO photos (4-6)
        // vs hardware-decoder videos (2, prevents MediaCodec contention/software fallback).
        // Screenshots are skipped in 0 ms since DetectionEngine never uses visual metrics on them.
        val photoPermits = Semaphore(Runtime.getRuntime().availableProcessors().coerceIn(4, 6))
        val videoPermits = Semaphore(2)
        var firstBatch = true
        while (!isStopped) {
            val batchSize = if (firstBatch) 60 else 200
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
        trash.expireOldHoldingEntries(System.currentTimeMillis())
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
