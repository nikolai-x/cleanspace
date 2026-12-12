package com.cleanspace.platform.trash

import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.cleanspace.core.model.Batch
import com.cleanspace.core.model.BatchStatus
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.TrashEntry
import com.cleanspace.core.ports.Trash
import com.cleanspace.core.ports.TrashOperationResult
import com.cleanspace.platform.db.CleanSpaceDatabase
import com.cleanspace.platform.db.toCore
import com.cleanspace.platform.db.toEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
private data class HoldingManifest(
    val entries: List<TrashEntry> = emptyList()
)

/**
 * Two-layer reversible trash:
 * - Layer 1: System MediaStore Trash (chunked in batches of 150 URIs to prevent Binder overflow).
 *   When MANAGE_MEDIA is granted (full flavor), trashes directly without system popup; otherwise
 *   exposes IntentSender chunks for Activity confirmation.
 * - Layer 2: Documents/.CleanSpaceTrash holding folder with .nomedia + manifest.json backup
 *   so non-media files survive app reinstalls and remain restorable for 30 days.
 */
class AndroidTrash(
    private val context: Context,
    private val db: CleanSpaceDatabase
) : Trash {

    companion object {
        const val TRASH_RETENTION_DAYS = 30L
        const val RETENTION_MS = TRASH_RETENTION_DAYS * 86_400_000L
        const val MEDIA_STORE_CHUNK_SIZE = 150
    }

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    fun holdingFolder(): File {
        val docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        val dir = File(docs, ".CleanSpaceTrash")
        if (!dir.exists()) dir.mkdirs()
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        return dir
    }

    fun hasManageMediaPermission(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            MediaStore.canManageMedia(context)
    }

    /**
     * Creates chunked IntentSenders (<= 150 URIs each) when user confirmation is needed.
     */
    fun createMediaTrashIntentSenders(uris: List<Uri>, toTrash: Boolean): List<IntentSender> {
        return uris.chunked(MEDIA_STORE_CHUNK_SIZE).mapNotNull { chunk ->
            runCatching {
                MediaStore.createTrashRequest(context.contentResolver, chunk, toTrash).intentSender
            }.getOrNull()
        }
    }

    fun createPermanentDeleteIntentSenders(uris: List<Uri>): List<IntentSender> {
        return uris.chunked(MEDIA_STORE_CHUNK_SIZE).mapNotNull { chunk ->
            runCatching {
                MediaStore.createDeleteRequest(context.contentResolver, chunk).intentSender
            }.getOrNull()
        }
    }

    override suspend fun moveToTrash(
        items: List<MediaItem>,
        card: CleanupCard?,
        label: String
    ): TrashOperationResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val expires = now + RETENTION_MS
        val batchId = "batch_${UUID.randomUUID().toString().take(8)}"

        val mediaStoreItems = items.filter { it.isMediaStoreIndexed && it.uri.startsWith("content://") }
        val fileSystemItems = items.filter { !it.isMediaStoreIndexed || !it.uri.startsWith("content://") }

        val entries = mutableListOf<TrashEntry>()
        val skipped = mutableMapOf<String, String>()
        val needConfirmationUris = mutableListOf<String>()

        // Layer 1: MediaStore items
        if (mediaStoreItems.isNotEmpty()) {
            if (hasManageMediaPermission()) {
                // Full flavor with MANAGE_MEDIA: trash directly via ContentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_TRASHED, 1)
                }
                for (item in mediaStoreItems) {
                    val updated = runCatching {
                        context.contentResolver.update(Uri.parse(item.uri), values, null, null)
                    }.getOrDefault(0)
                    if (updated > 0) {
                        entries += TrashEntry(
                            id = "tr_${UUID.randomUUID().toString().take(10)}",
                            itemId = item.id,
                            displayName = item.displayName,
                            originalPath = item.path,
                            uri = item.uri,
                            holdingPath = null,
                            isMediaStoreTrash = true,
                            batchId = batchId,
                            sizeBytes = item.sizeBytes,
                            trashedAtMillis = now,
                            expiresAtMillis = expires
                        )
                    } else {
                        needConfirmationUris += item.uri
                    }
                }
            } else {
                // Play flavor or MANAGE_MEDIA not granted -> UI launches chunked createTrashRequest
                needConfirmationUris += mediaStoreItems.map { it.uri }
            }
        }

        // Layer 2: Non-MediaStore files -> Documents/.CleanSpaceTrash
        val holdDir = holdingFolder()
        for (item in fileSystemItems) {
            val src = File(item.path)
            if (!src.exists()) {
                skipped[item.id] = "File missing"
                continue
            }
            val destName = "${now}_${UUID.randomUUID().toString().take(6)}_${src.name}"
            val dest = File(holdDir, destName)
            val moved = runCatching {
                src.renameTo(dest) || (src.copyTo(dest, overwrite = true).exists() && src.delete())
            }.getOrDefault(false)

            if (moved) {
                entries += TrashEntry(
                    id = "tr_${UUID.randomUUID().toString().take(10)}",
                    itemId = item.id,
                    displayName = item.displayName,
                    originalPath = item.path,
                    uri = item.uri,
                    holdingPath = dest.absolutePath,
                    isMediaStoreTrash = false,
                    batchId = batchId,
                    sizeBytes = item.sizeBytes,
                    trashedAtMillis = now,
                    expiresAtMillis = expires
                )
            } else {
                skipped[item.id] = "Could not move to holding trash"
            }
        }

        if (entries.isNotEmpty()) {
            recordTrashedEntries(batchId, card, label, entries, now)
        }

        TrashOperationResult(
            batchId = batchId,
            trashedCount = entries.size,
            trashedBytes = entries.sumOf { it.sizeBytes },
            skippedReasons = skipped,
            requiresUserConfirmationUris = needConfirmationUris
        )
    }

    /**
     * Called after the user approves MediaStore.createTrashRequest() in the UI.
     */
    suspend fun recordUserConfirmedMediaTrash(
        items: List<MediaItem>,
        card: CleanupCard?,
        label: String
    ): TrashOperationResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val expires = now + RETENTION_MS
        val batchId = "batch_${UUID.randomUUID().toString().take(8)}"
        val entries = items.map { item ->
            TrashEntry(
                id = "tr_${UUID.randomUUID().toString().take(10)}",
                itemId = item.id,
                displayName = item.displayName,
                originalPath = item.path,
                uri = item.uri,
                holdingPath = null,
                isMediaStoreTrash = true,
                batchId = batchId,
                sizeBytes = item.sizeBytes,
                trashedAtMillis = now,
                expiresAtMillis = expires
            )
        }
        recordTrashedEntries(batchId, card, label, entries, now)
        TrashOperationResult(
            batchId = batchId,
            trashedCount = entries.size,
            trashedBytes = entries.sumOf { it.sizeBytes }
        )
    }

    private suspend fun recordTrashedEntries(
        batchId: String,
        card: CleanupCard?,
        label: String,
        entries: List<TrashEntry>,
        now: Long
    ) {
        val batch = Batch(
            id = batchId,
            createdAtMillis = now,
            card = card,
            label = label,
            itemCount = entries.size,
            totalBytes = entries.sumOf { it.sizeBytes },
            status = BatchStatus.ACTIVE
        )
        db.batchDao().upsert(batch.toEntity())
        entries.chunked(400).forEach { chunk ->
            db.trashEntryDao().upsertAll(chunk.map { it.toEntity() })
            db.mediaItemDao().setTrashed(chunk.map { it.itemId }, true)
        }
        syncHoldingManifest()
    }

    override suspend fun restoreEntries(entryIds: List<String>): Int = withContext(Dispatchers.IO) {
        val entries = entryIds.chunked(400).flatMap { chunk ->
            db.trashEntryDao().getByIds(chunk)
        }.map { it.toCore() }
        val restoredIds = mutableListOf<String>()
        val restoredItemIds = mutableListOf<String>()
        val affectedBatches = mutableSetOf<String>()

        for (entry in entries) {
            if (entry.restored || entry.permanentlyDeleted) continue
            val ok = if (entry.isMediaStoreTrash) {
                val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, 0) }
                runCatching {
                    context.contentResolver.update(Uri.parse(entry.uri), values, null, null) > 0
                }.getOrDefault(false)
            } else {
                restoreHoldingFile(entry)
            }
            if (ok) {
                restoredIds += entry.id
                restoredItemIds += entry.itemId
                affectedBatches += entry.batchId
            }
        }

        if (restoredIds.isNotEmpty()) {
            restoredIds.chunked(400).forEach { chunk ->
                db.trashEntryDao().markRestored(chunk)
            }
            restoredItemIds.chunked(400).forEach { chunk ->
                db.mediaItemDao().setTrashed(chunk, false)
            }
            refreshBatchStatuses(affectedBatches)
            syncHoldingManifest()
        }
        restoredIds.size
    }

    override suspend fun restoreBatch(batchId: String): Int {
        val ids = db.trashEntryDao().getByBatch(batchId)
            .filter { !it.restored && !it.permanentlyDeleted }
            .map { it.id }
        return restoreEntries(ids)
    }

    override suspend fun emptyEntries(entryIds: List<String>): Long = withContext(Dispatchers.IO) {
        val entries = entryIds.chunked(400).flatMap { chunk ->
            db.trashEntryDao().getByIds(chunk)
        }.map { it.toCore() }
        val deletedIds = mutableListOf<String>()
        val deletedItemIds = mutableListOf<String>()
        val affectedBatches = mutableSetOf<String>()
        var freedBytes = 0L

        for (entry in entries) {
            if (entry.restored || entry.permanentlyDeleted) continue
            val ok = if (entry.isMediaStoreTrash) {
                runCatching {
                    context.contentResolver.delete(Uri.parse(entry.uri), null, null) > 0
                }.getOrDefault(false)
            } else {
                val file = entry.holdingPath?.let { File(it) }
                file == null || !file.exists() || file.delete()
            }
            if (ok) {
                deletedIds += entry.id
                deletedItemIds += entry.itemId
                affectedBatches += entry.batchId
                freedBytes += entry.sizeBytes
            }
        }

        if (deletedIds.isNotEmpty()) {
            deletedIds.chunked(400).forEach { chunk ->
                db.trashEntryDao().markPermanentlyDeleted(chunk)
            }
            deletedItemIds.chunked(400).forEach { chunk ->
                db.mediaItemDao().deleteByIds(chunk)
            }
            refreshBatchStatuses(affectedBatches)
            syncHoldingManifest()
        }
        freedBytes
    }

    override suspend fun expireOldHoldingEntries(nowMillis: Long): Int = withContext(Dispatchers.IO) {
        val active = db.trashEntryDao().getActive().map { it.toCore() }
        val expired = active.filter { !it.isMediaStoreTrash && it.expiresAtMillis <= nowMillis }
        if (expired.isEmpty()) return@withContext 0

        val deletedIds = mutableListOf<String>()
        val affectedBatches = mutableSetOf<String>()
        for (entry in expired) {
            entry.holdingPath?.let { File(it).delete() }
            deletedIds += entry.id
            affectedBatches += entry.batchId
        }
        deletedIds.chunked(400).forEach { chunk ->
            db.trashEntryDao().markPermanentlyDeleted(chunk)
        }
        refreshBatchStatuses(affectedBatches)
        syncHoldingManifest()
        deletedIds.size
    }

    override suspend fun listActiveTrash(): List<TrashEntry> = withContext(Dispatchers.IO) {
        db.trashEntryDao().getActive().map { it.toCore() }
    }

    private fun restoreHoldingFile(entry: TrashEntry): Boolean {
        val holding = entry.holdingPath?.let { File(it) } ?: return false
        if (!holding.exists()) return false
        val target = File(entry.originalPath)
        target.parentFile?.mkdirs()
        return runCatching {
            holding.renameTo(target) || (holding.copyTo(target, overwrite = true).exists() && holding.delete())
        }.getOrDefault(false)
    }

    private suspend fun refreshBatchStatuses(batchIds: Set<String>) {
        for (batchId in batchIds) {
            val all = db.trashEntryDao().getByBatch(batchId)
            if (all.isEmpty()) continue
            val status = when {
                all.all { it.restored } -> BatchStatus.RESTORED
                all.all { it.permanentlyDeleted } -> BatchStatus.EMPTIED
                all.any { it.restored } -> BatchStatus.PARTIALLY_RESTORED
                else -> BatchStatus.ACTIVE
            }
            db.batchDao().updateStatus(batchId, status.name)
        }
    }

    private suspend fun syncHoldingManifest() {
        runCatching {
            val holdingEntries = db.trashEntryDao().getActive()
                .map { it.toCore() }
                .filter { !it.isMediaStoreTrash }
            val manifestFile = File(holdingFolder(), "manifest.json")
            manifestFile.writeText(json.encodeToString(HoldingManifest(holdingEntries)))
        }
    }
}
