package com.cleanspace.platform.trash

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.cleanspace.core.model.Batch
import com.cleanspace.core.model.BatchStatus
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.TrashEntry
import com.cleanspace.core.ports.Trash
import com.cleanspace.core.ports.TrashOperationResult
import com.cleanspace.platform.compressor.CompressionQueueStore
import com.cleanspace.platform.compressor.PrivateCopies
import com.cleanspace.platform.db.CleanSpaceDatabase
import com.cleanspace.platform.db.toCore
import com.cleanspace.platform.db.toEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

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

        /**
         * The app and the daily worker share the holding folder. Without this lock, a file that was just
         * moved there but is not in the database yet could be mistaken for a leftover.
         */
        private val trashLock = Mutex()
    }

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
        trashLock.withLock { moveToTrashLocked(items, card, label) }
    }

    private suspend fun moveToTrashLocked(
        items: List<MediaItem>,
        card: CleanupCard?,
        label: String
    ): TrashOperationResult {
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
            val destName = HoldingFiles.heldFileName(now, UUID.randomUUID().toString().take(6), src.name)
            val dest = File(holdDir, destName)
            val modified = src.lastModified()
            val moved = runCatching {
                src.renameTo(dest) || run {
                    val copied = src.copyTo(dest, overwrite = true).exists()
                    dest.setLastModified(modified)
                    copied && src.delete()
                }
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

        return TrashOperationResult(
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
        trashLock.withLock { recordTrashedEntries(batchId, card, label, entries, now) }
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
        trashLock.withLock { restoreEntriesLocked(entryIds) }
    }

    private suspend fun restoreEntriesLocked(entryIds: List<String>): Int {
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
        return restoredIds.size
    }

    override suspend fun restoreBatch(batchId: String): Int {
        val ids = db.trashEntryDao().getByBatch(batchId)
            .filter { !it.restored && !it.permanentlyDeleted }
            .map { it.id }
        return restoreEntries(ids)
    }

    override suspend fun emptyEntries(entryIds: List<String>): Long = withContext(Dispatchers.IO) {
        trashLock.withLock { emptyEntriesLocked(entryIds) }
    }

    private suspend fun emptyEntriesLocked(entryIds: List<String>): Long {
        val entries = entryIds.chunked(400).flatMap { chunk ->
            db.trashEntryDao().getByIds(chunk)
        }.map { it.toCore() }.filter { !it.restored && !it.permanentlyDeleted }
        val states = mediaTrashStates(entries.filter { it.isMediaStoreTrash })
        val deleted = mutableListOf<TrashEntry>()
        val restoredElsewhere = mutableListOf<TrashEntry>()

        for (entry in entries) {
            if (!entry.isMediaStoreTrash) {
                if (HoldingFiles.delete(entry.holdingPath)) deleted += entry
                continue
            }
            when (states[entry.id]) {
                // The user took it out of the trash in another app: it is a normal file again.
                MediaTrashState.RESTORED -> restoredElsewhere += entry
                MediaTrashState.GONE -> deleted += entry
                else -> {
                    val ok = runCatching {
                        context.contentResolver.delete(Uri.parse(entry.uri), null, null) > 0
                    }.getOrDefault(false)
                    if (ok) deleted += entry
                }
            }
        }

        markDeleted(deleted)
        markRestoredElsewhere(restoredElsewhere)
        finishChanges(deleted + restoredElsewhere)
        return deleted.sumOf { it.sizeBytes }
    }

    /** Bytes of the given entries that are now permanently deleted, whoever cleared them. */
    suspend fun permanentlyDeletedBytes(entryIds: List<String>): Long = withContext(Dispatchers.IO) {
        entryIds.chunked(400).flatMap { db.trashEntryDao().getByIds(it) }
            .filter { it.permanentlyDeleted }
            .sumOf { it.sizeBytes }
    }

    /** Adopts leftover files, drops entries the phone already cleared, and deletes expired held files. */
    suspend fun runMaintenance(nowMillis: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        trashLock.withLock {
            runCatching { if (recoverHeldFiles(nowMillis)) syncHoldingManifest() }
            syncWithMediaTrash()
            expireHeldFiles(nowMillis)
        }
        Unit
    }

    /** Updates entries for photos and videos that were deleted or restored outside CleanSpace. */
    suspend fun reconcileMediaTrash() = withContext(Dispatchers.IO) {
        trashLock.withLock { syncWithMediaTrash() }
    }

    private suspend fun syncWithMediaTrash() {
        val active = db.trashEntryDao().getActive().map { it.toCore() }.filter { it.isMediaStoreTrash }
        val states = mediaTrashStates(active)
        val gone = active.filter { states[it.id] == MediaTrashState.GONE }
        val restoredElsewhere = active.filter { states[it.id] == MediaTrashState.RESTORED }
        markDeleted(gone)
        markRestoredElsewhere(restoredElsewhere)
        finishChanges(gone + restoredElsewhere)
    }

    private fun mediaTrashStates(entries: List<TrashEntry>): Map<String, MediaTrashState> {
        if (entries.isEmpty()) return emptyMap()
        val canSeeAll = canSeeAllMedia()
        val mounted = runCatching { MediaStore.getExternalVolumeNames(context) }.getOrDefault(emptySet())
        val states = HashMap<String, MediaTrashState>()
        val idByEntry = entries.mapNotNull { entry ->
            runCatching { ContentUris.parseId(Uri.parse(entry.uri)) }.getOrNull()?.takeIf { it > 0L }?.let { entry to it }
        }
        for (chunk in idByEntry.chunked(400)) {
            val rows = queryTrashedFlags(chunk.map { it.second }) ?: continue
            for ((entry, mediaId) in chunk) {
                states[entry.id] = mediaTrashState(
                    isTrashed = rows[mediaId],
                    canSeeAllMedia = canSeeAll,
                    volumeMounted = mediaVolumeOf(entry.originalPath) in mounted
                )
            }
        }
        return states
    }

    /** Null when the query itself failed, which says nothing about the files. */
    private fun queryTrashedFlags(mediaIds: List<Long>): Map<Long, Boolean>? = runCatching {
        val args = Bundle().apply {
            putString(
                android.content.ContentResolver.QUERY_ARG_SQL_SELECTION,
                "${MediaStore.MediaColumns._ID} IN (${mediaIds.joinToString(",")})"
            )
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
        }
        val columns = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.IS_TRASHED)
        context.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), columns, args, null)?.use {
            buildMap<Long, Boolean> { while (it.moveToNext()) put(it.getLong(0), it.getInt(1) == 1) }
        }
    }.getOrNull()

    private fun canSeeAllMedia(): Boolean {
        if (Environment.isExternalStorageManager()) return true
        val needed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        } else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        return needed.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }

    private suspend fun markDeleted(entries: List<TrashEntry>) {
        entries.chunked(400).forEach { chunk ->
            db.trashEntryDao().markPermanentlyDeleted(chunk.map { it.id })
            db.mediaItemDao().deleteByIds(chunk.map { it.itemId })
        }
    }

    private suspend fun markRestoredElsewhere(entries: List<TrashEntry>) {
        entries.chunked(400).forEach { chunk ->
            db.trashEntryDao().markRestored(chunk.map { it.id })
            db.mediaItemDao().setTrashed(chunk.map { it.itemId }, false)
        }
    }

    private suspend fun finishChanges(entries: List<TrashEntry>) {
        if (entries.isEmpty()) return
        refreshBatchStatuses(entries.mapTo(HashSet()) { it.batchId })
        syncHoldingManifest()
    }

    override suspend fun expireOldHoldingEntries(nowMillis: Long): Int = withContext(Dispatchers.IO) {
        trashLock.withLock { expireHeldFiles(nowMillis) }
    }

    private suspend fun expireHeldFiles(nowMillis: Long): Int {
        // Entries whose file could not be deleted stay listed and are tried again the next day.
        val deleted = db.trashEntryDao().getActive().map { it.toCore() }
            .filter { !it.isMediaStoreTrash && it.expiresAtMillis <= nowMillis }
            .filter { HoldingFiles.delete(it.holdingPath) }
        markDeleted(deleted)
        finishChanges(deleted)
        return deleted.size
    }

    /** Lists files left in the holding folder by an earlier install, so they can be restored or deleted. */
    private suspend fun recoverHeldFiles(nowMillis: Long): Boolean {
        if (!Environment.isExternalStorageManager()) return false
        val rows = db.trashEntryDao().getWithHoldingFile()
        val found = HoldingFiles.findRecoverable(
            folder = holdingFolder(),
            knownIds = rows.mapTo(HashSet()) { it.id },
            // A file that is still there although its entry says "deleted" is a leftover too.
            knownPaths = rows.filter { !it.permanentlyDeleted }.mapNotNullTo(HashSet()) { it.holdingPath },
            nowMillis = nowMillis,
            retentionMillis = RETENTION_MS
        )
        if (found.isEmpty()) return false
        db.trashEntryDao().upsertAll(found.map { it.toEntity() })
        val all = db.trashEntryDao().getByBatch(HoldingFiles.RECOVERED_BATCH_ID)
        db.batchDao().upsert(
            Batch(
                id = HoldingFiles.RECOVERED_BATCH_ID,
                createdAtMillis = nowMillis,
                card = null,
                label = "Recovered files",
                itemCount = all.size,
                totalBytes = all.sumOf { it.sizeBytes },
                status = BatchStatus.ACTIVE
            ).toEntity()
        )
        return true
    }

    suspend fun batchLabel(batchId: String): String? = withContext(Dispatchers.IO) {
        db.batchDao().labelOf(batchId)
    }

    override suspend fun listActiveTrash(): List<TrashEntry> = withContext(Dispatchers.IO) {
        db.trashEntryDao().getActive().map { it.toCore() }
    }

    private fun restoreHoldingFile(entry: TrashEntry): Boolean =
        entry.holdingPath?.let { HoldingFiles.restore(File(it), restoreTarget(entry)) } ?: false

    /** A private smaller copy that is no longer listed would be unreachable, so it goes to the gallery instead. */
    private fun restoreTarget(entry: TrashEntry): String {
        if (!PrivateCopies.contains(PrivateCopies.folder(context), entry.originalPath)) return entry.originalPath
        val isListed = CompressionQueueStore.getInstance(context).history.value.any { it.outputPath == entry.originalPath }
        if (isListed) return entry.originalPath
        val movies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        return File(File(movies, "CleanSpace"), entry.displayName).absolutePath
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
            // Saving replaces the old list, so first adopt anything an earlier install left in it.
            recoverHeldFiles(System.currentTimeMillis())
            val holdingEntries = db.trashEntryDao().getActive()
                .map { it.toCore() }
                .filter { !it.isMediaStoreTrash }
            HoldingFiles.writeManifest(holdingFolder(), holdingEntries, System.currentTimeMillis())
        }
    }
}
