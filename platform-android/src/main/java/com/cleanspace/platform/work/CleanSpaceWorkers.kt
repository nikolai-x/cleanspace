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
import com.cleanspace.platform.analyzer.AndroidAnalyzer
import com.cleanspace.platform.db.CleanSpaceDatabase
import com.cleanspace.platform.db.toCore
import com.cleanspace.platform.db.toEntity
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

        // Step 1: Size-first duplicate hashing
        val dupSizes = dao.getDuplicateCandidateSizes()
        if (dupSizes.isNotEmpty()) {
            for (sizeChunk in dupSizes.chunked(200)) {
                val candidates = dao.getBySizes(sizeChunk).map { it.toCore() }
                // Partial hash first
                val withPartial = candidates.map { item ->
                    if (item.partialHash != null) item
                    else {
                        val ph = analyzer.computePartialHash(item)
                        if (ph != null) item.copy(partialHash = ph) else item.copy(analysisFailed = true)
                    }
                }
                // Full SHA-256 only when >= 2 items share size + partialHash
                val byPartial = withPartial
                    .filter { it.partialHash != null }
                    .groupBy { "${it.sizeBytes}:${it.partialHash}" }
                    .filterValues { it.size >= 2 }

                val updated = mutableListOf<com.cleanspace.platform.db.MediaItemEntity>()
                for (i in candidates.indices) {
                    val orig = candidates[i]
                    val item = withPartial[i]
                    val key = "${item.sizeBytes}:${item.partialHash}"
                    val needsFull = item.partialHash != null && key in byPartial && item.fullSha256 == null
                    val finalItem = if (needsFull) {
                        val sha = analyzer.computeFullSha256(item)
                        if (sha != null) item.copy(fullSha256 = sha) else item.copy(analysisFailed = true)
                    } else item
                    if (finalItem != orig) {
                        updated += finalItem.toEntity()
                    }
                }
                if (updated.isNotEmpty()) dao.upsertAll(updated)
            }
        }

        // Step 2: Visual analysis — small first batch (40) for fast initial results, then 120 to keep UI smooth
        val permits = Semaphore(4)
        var firstBatch = true
        while (!isStopped) {
            val batchSize = if (firstBatch) 40 else 120
            firstBatch = false
            val batch = dao.getPendingMediaAnalysis(batchSize).map { it.toCore() }
            if (batch.isEmpty()) break

            val analyzed = coroutineScope {
                batch.map { item ->
                    async(Dispatchers.Default) {
                        permits.withPermit {
                            when (item.type) {
                                MediaType.PHOTO -> {
                                    val m = analyzer.analyzePhoto(item)
                                    if (m != null) {
                                        item.copy(
                                            dHash = m.dHash,
                                            sharpness = m.sharpness,
                                            meanBrightness = m.meanBrightness,
                                            brightPixelRatio = m.brightPixelRatio,
                                            edgeDensity = m.edgeDensity
                                        )
                                    } else {
                                        item.copy(analysisFailed = true)
                                    }
                                }
                                MediaType.VIDEO -> {
                                    val v = analyzer.analyzeVideo(item)
                                    if (v != null) {
                                        item.copy(
                                            dHash = v.firstFrameDHash,
                                            videoDarkOrBlurryFrames = v.darkOrBlurryFrames,
                                            videoFrameDiffMean = v.frameDiffMean,
                                            videoIsShaky = v.isShaky
                                        )
                                    } else {
                                        item.copy(analysisFailed = true)
                                    }
                                }
                                MediaType.FILE -> item
                            }.toEntity()
                        }
                    }
                }.awaitAll()
            }
            dao.upsertAll(analyzed)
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
