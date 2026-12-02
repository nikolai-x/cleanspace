package com.personal.storagecleaner.work

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.personal.storagecleaner.StorageCleanerApp
import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.ReviewedState
import java.util.concurrent.TimeUnit

/**
 * Progressive, charging-only gallery indexer:
 * Computes perceptual dHash values for unindexed photos while the Galaxy S23 is charging
 * and idle, powering cross-gallery resized copy detection without slowing down app launch.
 */
@UnstableApi
class GalleryIndexingWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? StorageCleanerApp ?: return Result.failure()
        val dao = app.container.database.fileRecordDao()
        val dHasher = app.container.imageDHasher

        val unindexedPhotos = dao.getAll().filter {
            it.dHash == null &&
                it.reviewedState != ReviewedState.TRASHED &&
                it.mimeType.startsWith("image/") &&
                (it.category == FileCategory.PHOTO || it.category == FileCategory.WHATSAPP_SENT)
        }.take(MAX_BATCH_PER_RUN)

        for (photo in unindexedPhotos) {
            if (isStopped) return Result.retry()
            val hash = dHasher.computeDHash(photo.absolutePath)
            if (hash != null) {
                dao.updateDHash(photo.fileKey, hash)
            }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "cleanspace_charging_gallery_indexer"
        private const val MAX_BATCH_PER_RUN = 400

        fun scheduleChargingIndex(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresCharging(true)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<GalleryIndexingWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
