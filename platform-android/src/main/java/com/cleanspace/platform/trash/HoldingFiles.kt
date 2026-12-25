package com.cleanspace.platform.trash

import com.cleanspace.core.model.TrashEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class HoldingManifest(
    val entries: List<TrashEntry> = emptyList()
)

/** Plain file handling for the holding folder (no Android APIs, so it is covered by JVM tests). */
internal object HoldingFiles {
    const val MANIFEST_NAME = "manifest.json"
    const val RECOVERED_FOLDER = "CleanSpace restored"
    const val RECOVERED_BATCH_ID = "batch_recovered"

    /** Recovered files stay restorable at least this long, even if their 30 days already passed. */
    const val RECOVERY_GRACE_MS = 7L * 86_400_000L

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val heldName = Regex("""(\d{13})_[0-9a-f]{6}_(.+)""")

    fun heldFileName(nowMillis: Long, token: String, originalName: String): String =
        "${nowMillis}_${token}_$originalName"

    /** Null means the manifest exists but could not be read. */
    private fun readManifest(folder: File): List<TrashEntry>? {
        val file = File(folder, MANIFEST_NAME)
        if (!file.exists()) return emptyList()
        return runCatching { json.decodeFromString<HoldingManifest>(file.readText()).entries }.getOrNull()
    }

    /** Replaces the manifest in one step, and keeps an unreadable one instead of overwriting it. */
    fun writeManifest(folder: File, entries: List<TrashEntry>, nowMillis: Long) {
        val file = File(folder, MANIFEST_NAME)
        if (readManifest(folder) == null) {
            check(file.renameTo(File(folder, "manifest-unreadable-$nowMillis.json"))) { "Could not keep the unreadable manifest." }
        }
        val temp = File(folder, "$MANIFEST_NAME.tmp")
        temp.writeText(json.encodeToString(HoldingManifest(entries)))
        check(temp.renameTo(file)) { "Could not save the trash manifest." }
    }

    /**
     * Finds files in the holding folder that the database does not know, for example after a reinstall.
     * Details come from the manifest; files missing there are still offered, using their stored name.
     */
    fun findRecoverable(
        folder: File,
        knownIds: Set<String>,
        knownPaths: Set<String>,
        nowMillis: Long,
        retentionMillis: Long
    ): List<TrashEntry> {
        val held = folder.listFiles().orEmpty()
            .filter { it.isFile && heldName.matches(it.name) && it.absolutePath !in knownPaths }
        if (held.isEmpty()) return emptyList()

        // The manifest is on shared storage, so it may only ever describe files that are in the folder.
        val described = readManifest(folder).orEmpty()
            .filter { !it.isMediaStoreTrash && it.id !in knownIds }
            .associateBy { it.holdingPath }

        return held.map { file ->
            val entry = described[file.absolutePath]
            if (entry != null) {
                entry.copy(
                    batchId = RECOVERED_BATCH_ID,
                    sizeBytes = file.length(),
                    expiresAtMillis = maxOf(entry.expiresAtMillis, nowMillis + RECOVERY_GRACE_MS),
                    restored = false,
                    permanentlyDeleted = false
                )
            } else {
                val (trashedAt, name) = heldName.matchEntire(file.name)!!.destructured
                TrashEntry(
                    id = "found_${file.name}",
                    itemId = "found_${file.name}",
                    displayName = name,
                    originalPath = File(File(folder.parentFile, RECOVERED_FOLDER), name).absolutePath,
                    uri = "",
                    holdingPath = file.absolutePath,
                    isMediaStoreTrash = false,
                    batchId = RECOVERED_BATCH_ID,
                    sizeBytes = file.length(),
                    trashedAtMillis = trashedAt.toLong(),
                    expiresAtMillis = nowMillis + retentionMillis
                )
            }
        }
    }

    /** Puts a held file back without ever replacing a file that now has the same name. */
    fun restore(holding: File, originalPath: String): Boolean {
        if (!holding.isFile) return false
        val target = freeTarget(File(originalPath))
        target.parentFile?.mkdirs()
        if (holding.renameTo(target)) return true
        return runCatching {
            val modified = holding.lastModified()
            holding.copyTo(target, overwrite = false)
            target.setLastModified(modified)
            if (target.length() != holding.length()) {
                target.delete()
                false
            } else {
                holding.delete()
                true
            }
        }.getOrDefault(false)
    }

    private fun freeTarget(wanted: File): File {
        if (!wanted.exists()) return wanted
        val dot = wanted.name.lastIndexOf('.').takeIf { it > 0 } ?: wanted.name.length
        val stem = wanted.name.substring(0, dot)
        val extension = wanted.name.substring(dot)
        return generateSequence(1) { it + 1 }
            .map { File(wanted.parentFile, "$stem ($it)$extension") }
            .first { !it.exists() }
    }

    /** True when the file is really gone afterwards. */
    fun delete(path: String?): Boolean {
        val file = path?.let(::File) ?: return true
        return file.delete() || !file.exists()
    }
}
