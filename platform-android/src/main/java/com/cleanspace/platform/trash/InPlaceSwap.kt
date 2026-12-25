package com.cleanspace.platform.trash

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.DigestInputStream
import java.security.MessageDigest

/**
 * Changes what a gallery entry contains without creating a new entry. Galleries may order videos by the
 * entry itself or by when they first saw it, which no app can set, so only the same entry keeps its place.
 * Plain file handling (no Android APIs), so it is covered by JVM tests.
 */
internal object InPlaceSwap {
    private const val PARTIAL_PREFIX = "partial_"
    private const val BUFFER = 1024 * 1024

    /**
     * Written before a file is touched and removed once its contents are settled. If the app is stopped in
     * between, [backupPath] holds the complete original to write back.
     */
    @Serializable
    data class Journal(
        val targetPath: String,
        val backupPath: String,
        val modifiedMillis: Long,
        /** Set while the original is being brought back, so this trash entry is finished as "restored". */
        val restoringEntryId: String? = null
    )

    fun canReplace(path: String): Boolean = path.substringAfterLast('.', "").equals("mp4", ignoreCase = true)

    /** Copies to [dest] under a temporary name, reads it back to compare, and only then gives it its name. */
    fun copyVerified(source: File, dest: File, modifiedMillis: Long) {
        val partial = File(dest.parentFile, PARTIAL_PREFIX + dest.name)
        try {
            val written = FileOutputStream(partial).use { out ->
                copy(source) { buffer, size -> out.write(buffer, 0, size) }.also { out.fd.sync() }
            }
            check(partial.length() == source.length() && written.contentEquals(digest(partial))) {
                "The copy of ${source.name} does not match."
            }
            if (modifiedMillis > 0L) partial.setLastModified(modifiedMillis)
            check(!dest.exists() && partial.renameTo(dest)) { "Could not save the copy of ${source.name}." }
        } finally {
            partial.delete()
        }
    }

    /** Overwrites [target] with [source], keeping the file itself, and compares the result. */
    fun overwrite(target: File, source: File, modifiedMillis: Long) {
        check(target.isFile && source.isFile && source.length() > 0L) { "A file needed for this is missing." }
        val written = RandomAccessFile(target, "rw").use { out ->
            copy(source) { buffer, size -> out.write(buffer, 0, size) }.also {
                out.setLength(source.length())
                out.fd.sync()
            }
        }
        check(target.length() == source.length() && written.contentEquals(digest(target))) {
            "${target.name} does not match after writing."
        }
        if (modifiedMillis > 0L) target.setLastModified(modifiedMillis)
    }

    /** Leftovers of [copyVerified] after the app was stopped; the source was not touched yet. */
    fun removePartialCopies(folder: File) {
        folder.listFiles().orEmpty().filter { it.name.startsWith(PARTIAL_PREFIX) }.forEach { it.delete() }
    }

    fun writeJournal(file: File, journal: Journal) {
        val temp = File(file.parentFile, "${file.name}.tmp")
        FileOutputStream(temp).use {
            it.write(Json.encodeToString(journal).encodeToByteArray())
            it.fd.sync()
        }
        check(temp.renameTo(file)) { "Could not prepare the replacement." }
    }

    fun readJournal(file: File): Journal? =
        if (!file.exists()) null else runCatching { Json.decodeFromString<Journal>(file.readText()) }.getOrNull()

    private fun digest(file: File): ByteArray = copy(file) { _, _ -> }

    private inline fun copy(source: File, write: (ByteArray, Int) -> Unit): ByteArray {
        val sha = MessageDigest.getInstance("SHA-256")
        DigestInputStream(source.inputStream(), sha).use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val size = input.read(buffer)
                if (size < 0) break
                write(buffer, size)
            }
        }
        return sha.digest()
    }
}
