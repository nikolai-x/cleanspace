package com.cleanspace.core.rules

import com.cleanspace.core.model.MediaItem

enum class MediaSort(val label: String) {
    LARGEST("Largest first"),
    NEWEST("Newest first"),
    OLDEST("Oldest first");

    val isByDate: Boolean get() = this != LARGEST
}

/**
 * Sorts [items]. The date of every item is worked out once, not once per comparison: finding a date
 * searches the file name, and doing that for each comparison froze the app on large libraries.
 */
fun <T> sortMedia(items: List<T>, sort: MediaSort, itemOf: (T) -> MediaItem): List<T> {
    if (sort == MediaSort.LARGEST) return items.sortedByDescending { itemOf(it).sizeBytes }
    val dated = items.map { DateAndSourceRules.effectiveDateMillis(itemOf(it)) to it }
    val sorted = if (sort == MediaSort.NEWEST) dated.sortedByDescending { it.first } else dated.sortedBy { it.first }
    return sorted.map { it.second }
}

/** Where a file came from, in the words a person would use. */
object MediaSources {
    const val CAMERA = "Camera"
    const val SCREENSHOTS = "Screenshots"
    const val DOWNLOADS = "Downloads"
    const val OTHER = "Other folders"

    /** Sources that are apps, for the "App files" screen. */
    private val APPS = listOf(
        "whatsapp" to "WhatsApp",
        "telegram" to "Telegram",
        "instagram" to "Instagram",
        "snapchat" to "Snapchat",
        "tiktok" to "TikTok",
        "musically" to "TikTok",
        "reddit" to "Reddit",
        "viber" to "Viber",
        "securesms" to "Signal",
        "signal" to "Signal",
        "facebook" to "Facebook",
        "messenger" to "Messenger"
    )
    private val APP_NAMES = APPS.map { it.second }.toSet()
    private val APP_FOLDER = Regex("/android/(?:media|data|obb)/([^/]+)/")

    fun isApp(source: String): Boolean = source in APP_NAMES || source.startsWith(APP_PREFIX)

    /** Other apps' own folders are named after the package, e.g. "App: com.spotify.music". */
    const val APP_PREFIX = "App: "

    fun of(item: MediaItem): String {
        // Only folders count: a file merely called "whatsapp-backup.pdf" in Downloads is a download.
        val path = item.folderPath.ifBlank { item.path.replace('\\', '/').substringBeforeLast('/', "") }
        val folder = "/" + path.replace('\\', '/').trim('/').lowercase() + "/"
        val pkg = APP_FOLDER.find(folder)?.groupValues?.get(1)
        APPS.firstOrNull { (key, _) -> if (pkg != null) key in pkg || "/$key/" in folder else folder.hasSegmentStarting(key) }
            ?.let { return it.second }
        if (pkg != null) return APP_PREFIX + pkg
        return when {
            "screenshots" in folder -> SCREENSHOTS
            "/dcim/" in folder -> CAMERA
            "/download/" in folder || "/downloads/" in folder -> DOWNLOADS
            else -> OTHER
        }
    }

    /** Sources of many files; each folder is looked at only once. */
    fun lookup(): (MediaItem) -> String {
        val byFolder = HashMap<String, String>()
        return { item -> byFolder.getOrPut(item.folderPath) { of(item) } }
    }

    private fun String.hasSegmentStarting(key: String) = contains("/$key")
}

/** One folder with everything below it. */
data class FolderEntry(
    val path: String,
    /** Folder names from the parent to here; several when folders with only one subfolder are skipped. */
    val name: String,
    val itemCount: Int,
    val totalBytes: Long,
    val hasSubfolders: Boolean
)

data class FolderListing(val folders: List<FolderEntry>, val filesHere: List<MediaItem>)

object FolderBrowser {
    const val ROOT = "/storage/emulated/0"

    fun normalize(path: String): String {
        val clean = path.replace('\\', '/').trimEnd('/')
        return if (clean == "/sdcard" || clean.startsWith("/sdcard/")) ROOT + clean.removePrefix("/sdcard") else clean
    }

    /** The folders and files directly in [parent], biggest folder first. */
    fun list(items: Collection<MediaItem>, parent: String): FolderListing {
        val base = normalize(parent)
        val inside = ArrayList<Pair<List<String>, MediaItem>>()
        val here = ArrayList<MediaItem>()
        for (item in items) {
            val folder = normalize(item.folderPath)
            when {
                folder.equals(base, ignoreCase = true) -> here += item
                folder.startsWith("$base/", ignoreCase = true) ->
                    inside += folder.substring(base.length + 1).split('/') to item
            }
        }
        val folders = inside.groupBy { it.first.first() }.map { (_, members) ->
            // Skip folders that hold nothing but one other folder, e.g. Android › media › com.whatsapp.
            var depth = 1
            while (members.all { it.first.size > depth } && members.all { it.first[depth] == members[0].first[depth] }) depth++
            val names = members[0].first.take(depth)
            FolderEntry(
                path = "$base/" + names.joinToString("/"),
                name = names.joinToString(" › "),
                itemCount = members.size,
                totalBytes = members.sumOf { it.second.sizeBytes },
                hasSubfolders = members.any { it.first.size > depth }
            )
        }.sortedByDescending { it.totalBytes }
        return FolderListing(folders, here)
    }
}

/** Works out what a file is when Android's own label for it is missing or too general. */
object FileKinds {
    private val GENERIC = setOf("", "*/*", "application/octet-stream", "binary/octet-stream", "application/unknown", "file/*")
    private val BY_EXTENSION = mapOf(
        "pdf" to "application/pdf",
        "apk" to "application/vnd.android.package-archive",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "txt" to "text/plain",
        "log" to "text/plain",
        "csv" to "text/csv",
        "epub" to "application/epub+zip",
        "zip" to "application/zip",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "opus" to "audio/ogg",
        "ogg" to "audio/ogg",
        "wav" to "audio/x-wav",
        "flac" to "audio/flac"
    )

    fun isGeneric(mimeType: String) = mimeType.trim().lowercase() in GENERIC

    /**
     * The type to open a file with, or null when nothing is known. [head] is the start of the file;
     * a PDF is recognised by its content even when its name or label says something else.
     */
    fun mimeType(fileName: String, storedMimeType: String, head: ByteArray?): String? {
        if (head != null && startsLikePdf(head)) return "application/pdf"
        BY_EXTENSION[fileName.substringAfterLast('.', "").lowercase()]?.let { return it }
        return storedMimeType.trim().takeUnless(::isGeneric)
    }

    /** The PDF marker may follow a few stray bytes, which PDF readers accept. */
    private fun startsLikePdf(head: ByteArray): Boolean =
        String(head, 0, minOf(head.size, 1024), Charsets.ISO_8859_1).contains("%PDF-")
}
