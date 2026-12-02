package com.personal.storagecleaner.data.trash

import android.content.IntentSender
import android.net.Uri
import com.personal.storagecleaner.data.db.FileRecordDao
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.data.db.ReviewedState
import com.personal.storagecleaner.data.db.TrashLayer
import com.personal.storagecleaner.data.db.TrashedHoldingDao
import com.personal.storagecleaner.data.db.TrashedHoldingEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

data class StagingExecutionPlan(
    val holdingMovedCount: Int,
    val holdingMovedBytes: Long,
    val holdingFailures: List<String>,
    val mediaStorePendingKeys: List<String>,
    val mediaStoreTrashIntentSender: IntentSender?
)

/**
 * Coordinates the 2-layer reversible Trash & Restore architecture:
 * - Layer 1: MediaStore.createTrashRequest() for Gallery media
 * - Layer 2: /.CleanerTrash/ holding folder for non-indexed files
 *
 * Cleanup execution NEVER permanently deletes files. Permanent erasure methods
 * exist strictly for the Built-In Trash & Restore screen behind a 2nd explicit warning.
 */
class TrashRestoreRepository(
    private val fileRecordDao: FileRecordDao,
    private val trashedHoldingDao: TrashedHoldingDao,
    private val mediaStoreTrashManager: MediaStoreTrashManager,
    private val holdingTrashManager: HoldingTrashManager
) {

    val holdingTrashFlow: Flow<List<TrashedHoldingEntity>> = trashedHoldingDao.observeAll()

    suspend fun loadMediaStoreTrash(): List<MediaStoreTrashedItem> =
        mediaStoreTrashManager.queryTrashedMedia()

    /**
     * Executes Gate 3 ("Move to Trash") for all currently STAGED files:
     * 1. Moves Layer 2 (non-indexed) files immediately into /.CleanerTrash/.
     * 2. Builds the MediaStore.createTrashRequest() IntentSender for Layer 1 files so the UI
     *    can launch Android's native confirmation popup.
     */
    suspend fun executeMoveStagedToTrash(stagedFiles: List<FileRecordEntity>): StagingExecutionPlan =
        withContext(Dispatchers.IO) {
            val layer1Media = stagedFiles.filter { it.trashLayer == TrashLayer.MEDIA_STORE }
            val layer2Holding = stagedFiles.filter { it.trashLayer == TrashLayer.HOLDING_FOLDER }

            var movedCount = 0
            var movedBytes = 0L
            val failures = mutableListOf<String>()
            val movedKeys = mutableListOf<String>()

            for (record in layer2Holding) {
                holdingTrashManager.moveToHoldingTrash(record)
                    .onSuccess { entity ->
                        trashedHoldingDao.insert(entity)
                        movedKeys += record.fileKey
                        movedCount++
                        movedBytes += record.sizeBytes
                    }
                    .onFailure { err ->
                        failures += "${record.displayName}: ${err.message}"
                    }
            }

            if (movedKeys.isNotEmpty()) {
                fileRecordDao.updateReviewedState(movedKeys, ReviewedState.TRASHED)
            }

            val mediaUris = layer1Media.mapNotNull { it.mediaStoreUri?.let(Uri::parse) }
            val intentSender = mediaStoreTrashManager.createMoveToTrashIntentSender(mediaUris)

            StagingExecutionPlan(
                holdingMovedCount = movedCount,
                holdingMovedBytes = movedBytes,
                holdingFailures = failures,
                mediaStorePendingKeys = layer1Media.map { it.fileKey },
                mediaStoreTrashIntentSender = intentSender
            )
        }

    /** Called after the user confirms Android's native MediaStore Trash popup. */
    suspend fun markMediaStoreItemsTrashed(fileKeys: List<String>) = withContext(Dispatchers.IO) {
        if (fileKeys.isNotEmpty()) {
            fileRecordDao.updateReviewedState(fileKeys, ReviewedState.TRASHED)
        }
    }

    /** Restores Layer 2 holding trash items back to their original paths. */
    suspend fun restoreHoldingItems(items: List<TrashedHoldingEntity>): Pair<Int, List<String>> =
        withContext(Dispatchers.IO) {
            var restored = 0
            val errors = mutableListOf<String>()
            val restoredTrashIds = mutableListOf<String>()
            val restoredFileKeys = mutableListOf<String>()

            for (item in items) {
                holdingTrashManager.restoreFromHoldingTrash(item)
                    .onSuccess {
                        restored++
                        restoredTrashIds += item.trashId
                        restoredFileKeys += item.fileKey
                    }
                    .onFailure { err ->
                        errors += "${item.displayName}: ${err.message}"
                    }
            }

            if (restoredTrashIds.isNotEmpty()) {
                trashedHoldingDao.deleteByIds(restoredTrashIds)
            }
            if (restoredFileKeys.isNotEmpty()) {
                fileRecordDao.updateReviewedState(restoredFileKeys, ReviewedState.KEEP)
            }
            restored to errors
        }

    fun createMediaStoreRestoreIntent(uris: List<Uri>): IntentSender? =
        mediaStoreTrashManager.createRestoreFromTrashIntentSender(uris)

    /**
     * PERMANENT ERASURE — ONLY invoked from the Trash & Restore screen after the
     * user confirms the second explicit warning dialog.
     */
    suspend fun permanentlyEraseHoldingItems(items: List<TrashedHoldingEntity>): Pair<Int, List<String>> =
        withContext(Dispatchers.IO) {
            var erased = 0
            val errors = mutableListOf<String>()
            val erasedIds = mutableListOf<String>()

            for (item in items) {
                holdingTrashManager.permanentlyEraseHoldingItem(item)
                    .onSuccess {
                        erased++
                        erasedIds += item.trashId
                    }
                    .onFailure { err ->
                        errors += "${item.displayName}: ${err.message}"
                    }
            }
            if (erasedIds.isNotEmpty()) {
                trashedHoldingDao.deleteByIds(erasedIds)
            }
            erased to errors
        }

    /**
     * PERMANENT ERASURE — ONLY invoked from the Trash & Restore screen after the
     * user confirms the second explicit warning dialog.
     */
    fun createMediaStorePermanentDeleteIntent(uris: List<Uri>): IntentSender? =
        mediaStoreTrashManager.createPermanentDeleteIntentSender(uris)
}
