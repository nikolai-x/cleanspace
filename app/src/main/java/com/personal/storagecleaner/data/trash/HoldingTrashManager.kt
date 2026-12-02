package com.personal.storagecleaner.data.trash

import android.os.Environment
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.data.db.TrashedHoldingEntity
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Layer 2 Reversible Trash (/.CleanerTrash/) for non-indexed files
 * (Downloads, .nomedia WhatsApp Sent/Private/Status folders).
 *
 * Moves files safely while preserving original path metadata for one-tap restore.
 * Never permanently deletes during any cleanup flow.
 */
class HoldingTrashManager(
    private val trashRootDir: File = defaultTrashDir()
) {

    companion object {
        const val TRASH_FOLDER_NAME = ".CleanerTrash"
        val EXPIRY_WINDOW_MILLIS: Long = TimeUnit.DAYS.toMillis(30)

        fun defaultTrashDir(): File =
            File(Environment.getExternalStorageDirectory(), TRASH_FOLDER_NAME)
    }

    private fun ensureTrashDirReady() {
        if (!trashRootDir.exists()) {
            trashRootDir.mkdirs()
        }
        val noMedia = File(trashRootDir, ".nomedia")
        if (!noMedia.exists()) {
            runCatching { noMedia.createNewFile() }
        }
    }

    /**
     * Moves a non-indexed file into /.CleanerTrash/ and returns its restore metadata.
     */
    fun moveToHoldingTrash(
        record: FileRecordEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<TrashedHoldingEntity> = runCatching {
        ensureTrashDirReady()
        val source = File(record.absolutePath)
        if (!source.exists()) {
            throw IOException("Source file no longer exists: ${record.absolutePath}")
        }

        val trashId = UUID.randomUUID().toString()
        val safeName = source.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val destination = File(trashRootDir, "${trashId}_$safeName")

        moveFileSafely(source, destination)

        TrashedHoldingEntity(
            trashId = trashId,
            fileKey = record.fileKey,
            originalPath = record.absolutePath,
            holdingPath = destination.absolutePath,
            displayName = record.displayName,
            sizeBytes = record.sizeBytes,
            mimeType = record.mimeType,
            trashedAtMillis = nowMillis,
            expiresAtMillis = nowMillis + EXPIRY_WINDOW_MILLIS
        )
    }

    /**
     * One-tap restore from /.CleanerTrash/ back to the exact original path.
     * If a newer file already exists at originalPath, appends a _restored suffix to avoid clobbering.
     */
    fun restoreFromHoldingTrash(item: TrashedHoldingEntity): Result<File> = runCatching {
        val holdingFile = File(item.holdingPath)
        if (!holdingFile.exists()) {
            throw IOException("Holding trash file missing: ${item.holdingPath}")
        }

        var target = File(item.originalPath)
        target.parentFile?.let { parent ->
            if (!parent.exists()) parent.mkdirs()
        }

        if (target.exists()) {
            val baseName = target.nameWithoutExtension
            val ext = target.extension
            val suffix = if (ext.isNotEmpty()) "_restored.$ext" else "_restored"
            target = File(target.parentFile, "$baseName$suffix")
        }

        moveFileSafely(holdingFile, target)
        target
    }

    /**
     * PERMANENT ERASURE — ONLY callable from the Built-In Trash & Restore screen
     * after the user confirms the second explicit warning dialog.
     */
    fun permanentlyEraseHoldingItem(item: TrashedHoldingEntity): Result<Unit> = runCatching {
        val holdingFile = File(item.holdingPath)
        if (holdingFile.exists() && !holdingFile.delete()) {
            throw IOException("Failed to permanently erase ${item.holdingPath}")
        }
    }

    private fun moveFileSafely(source: File, destination: File) {
        if (source.renameTo(destination)) return

        // Cross-filesystem fallback: copy, verify exact byte length, then remove original
        source.inputStream().use { input ->
            destination.outputStream().use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        }
        if (!destination.exists() || destination.length() != source.length()) {
            destination.delete()
            throw IOException("Copy verification failed while moving ${source.name}")
        }
        if (!source.delete()) {
            // Keep source intact and roll back copy so we don't duplicate silently
            destination.delete()
            throw IOException("Could not remove original after verified move: ${source.name}")
        }
    }
}
