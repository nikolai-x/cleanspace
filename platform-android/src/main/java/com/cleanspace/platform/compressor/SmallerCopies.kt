package com.cleanspace.platform.compressor

import android.content.Context
import com.cleanspace.core.model.MediaItem
import java.io.File
import java.util.UUID

/**
 * App-private storage for smaller copies the user has not decided on yet. Galleries cannot see them there,
 * so a copy first appears in the gallery when it is kept, already carrying the original's dates.
 */
object PrivateCopies {
    private const val FOLDER = "smaller_copies"
    private const val UNFINISHED_PREFIX = "unfinished-"
    private const val ID_PREFIX = "own_"

    fun folder(context: Context): File = File(context.noBackupFilesDir, FOLDER).apply { mkdirs() }

    fun newUnfinishedFile(folder: File): File = File.createTempFile(UNFINISHED_PREFIX, ".mp4", folder)

    /** Moves a verified export to its lasting private name. The name shown to the user stays [displayName]. */
    fun finish(unfinished: File, displayName: String, modifiedMillis: Long): Pair<String, File> {
        val token = UUID.randomUUID().toString().take(8)
        val file = File(unfinished.parentFile, "${token}_$displayName")
        check(unfinished.renameTo(file)) { "Could not save the smaller copy." }
        // Whole seconds, like MediaStore, so the date survives every later move unchanged.
        if (modifiedMillis > 0L) file.setLastModified(modifiedMillis / 1000L * 1000L)
        return "$ID_PREFIX$token" to file
    }

    fun isPrivate(item: MediaItem?): Boolean = item != null && item.id.startsWith(ID_PREFIX)

    fun contains(folder: File, path: String): Boolean =
        path.isNotBlank() && File(path).parentFile?.absolutePath == folder.absolutePath

    /**
     * Deletes exports that were interrupted, and copies no record points to any more. An empty
     * [referencedPaths] may mean the records could not be read, so finished copies are left alone then.
     */
    fun removeLeftovers(folder: File, referencedPaths: Set<String>) {
        for (file in folder.listFiles().orEmpty()) {
            val unfinished = file.name.startsWith(UNFINISHED_PREFIX)
            val orphaned = referencedPaths.isNotEmpty() && file.absolutePath !in referencedPaths
            if (unfinished || orphaned) file.delete()
        }
    }
}

enum class OriginalState { AVAILABLE, IN_TRASH, MISSING, UNKNOWN }

enum class SmallerCopyAction {
    /** Put the copy in the original's place and move the original to trash. */
    KEEP,

    /** Add the copy to the gallery without touching the original. */
    SAVE_TO_GALLERY,

    /** Bring the original back and move the copy to trash. */
    UNDO_KEEP,
    RESTORE_COPY,
    RESTORE_ORIGINAL,
    NONE
}

/** The main action to offer for a smaller copy. A private copy always has a way into the gallery. */
fun smallerCopyAction(
    hasCopy: Boolean,
    copyInTrash: Boolean,
    copyIsPrivate: Boolean,
    original: OriginalState,
    originalKeptOnPurpose: Boolean
): SmallerCopyAction = when {
    copyInTrash || !hasCopy -> when {
        original == OriginalState.IN_TRASH -> SmallerCopyAction.RESTORE_ORIGINAL
        copyInTrash -> SmallerCopyAction.RESTORE_COPY
        else -> SmallerCopyAction.NONE
    }
    original == OriginalState.UNKNOWN -> SmallerCopyAction.NONE
    original == OriginalState.AVAILABLE && !originalKeptOnPurpose -> SmallerCopyAction.KEEP
    copyIsPrivate -> SmallerCopyAction.SAVE_TO_GALLERY
    original == OriginalState.IN_TRASH -> SmallerCopyAction.UNDO_KEEP
    else -> SmallerCopyAction.NONE
}

/** Days left to undo, rounded up, so the last day still reads "1". */
fun daysLeft(expiresAtMillis: Long, nowMillis: Long): Int =
    ((expiresAtMillis - nowMillis + 86_399_999L) / 86_400_000L).toInt().coerceAtLeast(0)

/** Newest records first, but never drops one whose copy exists only in private storage. */
internal fun limitHistory(
    records: List<CompressedVideoRecord>,
    max: Int,
    copyIsOnlyPrivate: (CompressedVideoRecord) -> Boolean
): List<CompressedVideoRecord> = records.filterIndexed { index, record -> index < max || copyIsOnlyPrivate(record) }
