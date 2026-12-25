package com.cleanspace.platform.media

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.os.storage.StorageManager
import androidx.exifinterface.media.ExifInterface
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.ports.FileVerification
import com.cleanspace.core.ports.MediaLibrary
import com.cleanspace.core.rules.DateAndSourceRules
import com.cleanspace.platform.compressor.PrivateCopies
import com.cleanspace.platform.crash.CrashLogStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import java.io.InputStream
import kotlin.coroutines.coroutineContext
import java.io.File

/** Lets Android read a changed file again and waits a moment for it. */
internal suspend fun rescanVideo(context: Context, path: String) {
    withTimeoutOrNull(10_000L) {
        suspendCancellableCoroutine<Unit> { cont ->
            MediaScannerConnection.scanFile(context, arrayOf(path), arrayOf("video/mp4")) { _, _ ->
                if (cont.isActive) cont.resume(Unit)
            }
        }
    }
}

class AndroidMediaLibrary(private val context: Context) : MediaLibrary {

    @Volatile
    var lastScanError: String? = null
        private set

    fun getDeviceStorageStats(): Pair<Long, Long> = runCatching {
        val stat = StatFs(Environment.getExternalStorageDirectory().path)
        stat.totalBytes to stat.availableBytes
    }.getOrDefault(0L to 0L)

    override suspend fun scanIncremental(
        sinceEpochSeconds: Long,
        includeAllFiles: Boolean,
        includeHiddenFolders: Boolean
    ): List<MediaItem> = scanIncremental(sinceEpochSeconds, includeAllFiles, includeHiddenFolders) {}
        .map { addCameraMetadata(it) }

    suspend fun scanIncremental(
        sinceEpochSeconds: Long,
        includeAllFiles: Boolean,
        includeHiddenFolders: Boolean,
        onEarlyItems: suspend (List<MediaItem>) -> Unit
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        lastScanError = null
        val items = LinkedHashMap<String, MediaItem>()
        val videos = queryMediaCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, MediaType.VIDEO, sinceEpochSeconds)
        videos.forEach { items[it.id] = it }
        if (videos.isNotEmpty()) onEarlyItems(videos)

        // Collect paths before walking the filesystem to avoid indexing the same file twice.
        val photos = queryMediaCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaType.PHOTO, sinceEpochSeconds)
        photos.forEach { items[it.id] = it }
        if (includeAllFiles && Environment.isExternalStorageManager()) {
            val root = Environment.getExternalStorageDirectory()
            if (root.exists()) {
                val additions = LinkedHashMap<String, MediaItem>()
                val existingPaths = items.values.mapNotNull { it.path.takeIf(String::isNotBlank) }.toHashSet()
                scanFilesystem(root, existingPaths, includeHiddenFolders, sinceEpochSeconds * 1000L, additions)
                items.putAll(additions)
                val early = additions.values.filter { it.type != MediaType.PHOTO }
                if (early.isNotEmpty()) onEarlyItems(early)
            }
        }
        items.values.toList()
    }

    suspend fun readPublishedVideo(uri: Uri): MediaItem? = withContext(Dispatchers.IO) {
        if (uri.scheme != "content" || uri.authority != MediaStore.AUTHORITY) return@withContext null
        queryMediaCollection(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, MediaType.VIDEO, 0,
            itemUri = uri, recordScanError = false
        ).singleOrNull()
    }

    data class VideoPlacement(val item: MediaItem, val copiedAcrossFolders: Boolean)

    private data class VideoFolder(val volume: String, val relativePath: String)

    /**
     * Adds a private smaller copy to the gallery in one step: next to its original, carrying the original's
     * dates from the first moment other apps can see it. If the original is gone and its folder cannot be
     * used, the copy goes to Movies/CleanSpace.
     */
    private suspend fun publishPrivateCopy(
        original: MediaItem,
        copy: MediaItem,
        rememberedDateAdded: Long?
    ): MediaItem {
        val source = File(copy.path)
        check(source.isFile && source.length() == copy.sizeBytes) { "Could not read the smaller copy." }
        val originalUri = Uri.parse(original.uri)
        val originalFolder = videoFolder(originalUri)
        val dateAdded = dateAddedSeconds(originalUri) ?: rememberedDateAdded
            ?: (original.dateModifiedMillis / 1000L).takeIf { it > 0L }

        suspend fun publishTo(folder: VideoFolder): MediaItem {
            val uri = publishVideo(
                folder = folder,
                name = copy.displayName,
                dateTakenMillis = copy.dateTakenMillis ?: original.dateTakenMillis ?: original.dateModifiedMillis,
                expectedBytes = copy.sizeBytes,
                openSource = source::inputStream,
                relatedUri = originalUri.takeIf { originalFolder != null },
                isFavorite = original.isFavorite,
                modifiedMillis = original.dateModifiedMillis,
                dateAddedSeconds = dateAdded
            )
            return try {
                verifyPlacement(uri, folder, copy.sizeBytes)
            } catch (error: Exception) {
                runCatching { context.contentResolver.delete(uri, null, null) }
                throw error
            }
        }

        val folder = originalFolder ?: folderForFile(original.path)
        val fallback = VideoFolder(MediaStore.VOLUME_EXTERNAL_PRIMARY, "${Environment.DIRECTORY_MOVIES}/CleanSpace/")
        if (folder == null) return publishTo(fallback)
        return try {
            publishTo(folder)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // While the original exists, the copy must replace it in its own folder or not at all.
            if (originalFolder != null || File(original.path).exists()) throw error
            publishTo(fallback)
        }
    }

    /** Places the verified output alongside its original, retaining a recovery copy if a transfer is needed. */
    suspend fun placeVideoBesideOriginal(
        original: MediaItem,
        output: MediaItem,
        rememberedDateAdded: Long? = null
    ): VideoPlacement =
        withContext(Dispatchers.IO) {
            require(original.id != output.id && original.uri != output.uri)
            if (PrivateCopies.isPrivate(output)) {
                return@withContext VideoPlacement(publishPrivateCopy(original, output, rememberedDateAdded), true)
            }
            val originalUri = Uri.parse(original.uri)
            val outputUri = Uri.parse(output.uri)
            val folder = videoFolder(originalUri) ?: folderForFile(original.path)
                ?: error("Android could not access the original folder.")
            val sourceFolder = videoFolder(outputUri) ?: folderForFile(output.path)
            if (sourceFolder == folder) {
                val placed = if (output.isMediaStoreIndexed) {
                    keepAddedDate(outputUri, dateAddedSeconds(originalUri))
                    verifyPlacement(outputUri, folder, output.sizeBytes)
                } else {
                    val verification = verifySingle(output)
                    check(verification.existsAndReadable && verification.currentSizeBytes == output.sizeBytes) {
                        "Could not read the smaller copy in the original folder."
                    }
                    output
                }
                return@withContext VideoPlacement(placed, false)
            }
            check(output.isMediaStoreIndexed) { "Android cannot move this copy into the original folder." }

            val resolver = context.contentResolver
            if (sourceFolder?.volume == folder.volume) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, folder.relativePath)
                    if (original.isFavorite) put(MediaStore.MediaColumns.IS_FAVORITE, 1)
                }
                val moved = runCatching { resolver.update(outputUri, values, null, null) == 1 }.getOrDefault(false)
                if (moved || videoFolder(outputUri) == folder) {
                    keepAddedDate(outputUri, dateAddedSeconds(originalUri))
                    return@withContext VideoPlacement(verifyPlacement(outputUri, folder, output.sizeBytes), false)
                }
                check(videoFolder(outputUri) == sourceFolder) { "Android could not verify the current location of the smaller copy." }
            }

            // MediaStore cannot relocate a row across volumes. A related insert also supports
            // existing folders where Android normally restricts creation of video files.
            val placedUri = publishVideo(
                folder = folder,
                name = output.displayName,
                dateTakenMillis = output.dateTakenMillis ?: original.dateTakenMillis ?: original.dateModifiedMillis,
                expectedBytes = output.sizeBytes,
                openSource = { resolver.openInputStream(outputUri) ?: error("Could not read the smaller copy.") },
                relatedUri = originalUri.takeIf { it.scheme == "content" && it.authority == MediaStore.AUTHORITY },
                isFavorite = original.isFavorite,
                modifiedMillis = original.dateModifiedMillis,
                dateAddedSeconds = dateAddedSeconds(originalUri)
            )
            try {
                VideoPlacement(verifyPlacement(placedUri, folder, output.sizeBytes), true)
            } catch (error: Exception) {
                runCatching { resolver.delete(placedUri, null, null) }
                throw error
            }
        }

    private suspend fun verifyPlacement(uri: Uri, folder: VideoFolder, expectedBytes: Long): MediaItem {
        val item = readPublishedVideo(uri) ?: error("Could not read the smaller copy in the original folder.")
        val problem = placementProblem(
            inOriginalFolder = videoFolder(uri) == folder,
            isPending = readColumn(uri, MediaStore.MediaColumns.IS_PENDING)?.let { it != "0" },
            isTrashed = item.isTrashed,
            fileBytes = context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize },
            indexedBytes = item.sizeBytes,
            expectedBytes = expectedBytes
        )
        check(problem == null) { problem.orEmpty() }
        return item
    }

    private fun videoFolder(uri: Uri): VideoFolder? {
        if (uri.scheme != "content" || uri.authority != MediaStore.AUTHORITY) return null
        val columns = arrayOf(MediaStore.MediaColumns.VOLUME_NAME, MediaStore.MediaColumns.RELATIVE_PATH)
        return context.contentResolver.query(uri, columns, null, null, null)?.use {
            if (!it.moveToFirst()) return@use null
            val volume = it.getString(0)?.takeIf(String::isNotBlank) ?: return@use null
            val path = it.getString(1)?.trim('/') ?: return@use null
            VideoFolder(volume, if (path.isEmpty()) "/" else "$path/")
        }
    }

    private fun folderForFile(path: String): VideoFolder? {
        if (path.isBlank()) return null
        val folder = File(path).canonicalFile.parentFile?.toPath() ?: return null
        val manager = context.getSystemService(StorageManager::class.java) ?: return null
        for (volume in manager.storageVolumes) {
            val root = volume.directory?.canonicalFile?.toPath() ?: continue
            val name = volume.mediaStoreVolumeName ?: continue
            if (!folder.startsWith(root)) continue
            val relative = root.relativize(folder).toString().trim('/')
            return VideoFolder(name, if (relative.isEmpty()) "/" else "$relative/")
        }
        return null
    }

    private suspend fun publishVideo(
        folder: VideoFolder,
        name: String,
        dateTakenMillis: Long,
        expectedBytes: Long,
        openSource: () -> InputStream,
        relatedUri: Uri? = null,
        isFavorite: Boolean = false,
        modifiedMillis: Long = 0L,
        dateAddedSeconds: Long? = null
    ): Uri {
        val resolver = context.contentResolver
        val collection = MediaStore.Video.Media.getContentUri(folder.volume)
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, folder.relativePath)
            put(MediaStore.Video.Media.IS_PENDING, 1)
            if (dateTakenMillis > 0) put(MediaStore.Video.Media.DATE_TAKEN, dateTakenMillis)
        }
        val extras = relatedUri?.let { Bundle().apply { putParcelable(MediaStore.QUERY_ARG_RELATED_URI, it) } }
        val uri = resolver.insert(collection, values, extras) ?: error("Android could not create the smaller copy in that folder.")
        var published = false
        try {
            val output = resolver.openOutputStream(uri, "w") ?: error("Could not write the smaller copy.")
            var written = 0L
            output.use { dest ->
                openSource().use { source ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val size = source.read(buffer)
                        if (size < 0) break
                        dest.write(buffer, 0, size)
                        written += size
                    }
                }
            }
            coroutineContext.ensureActive()
            check(expectedBytes > 0 && written == expectedBytes) { "The smaller copy changed during the transfer." }
            // Publishing makes Android read the file's own date, so it has to be right before that.
            if (modifiedMillis > 0L) setFileDate(uri, modifiedMillis)
            check(publishPending(uri, dateAddedSeconds)) { "Could not finish saving the smaller copy." }
            if (isFavorite) {
                runCatching {
                    val favValues = ContentValues().apply { put(MediaStore.MediaColumns.IS_FAVORITE, 1) }
                    resolver.update(uri, favValues, null, null)
                }
            }
            val modifiedSeconds = (modifiedMillis / 1000L).takeIf { it > 0L }
            if (modifiedSeconds != null && readSeconds(uri, MediaStore.MediaColumns.DATE_MODIFIED) != modifiedSeconds) {
                keepModifiedDate(uri, modifiedMillis)
            }
            positionProblem(
                expectedAdded = dateAddedSeconds,
                actualAdded = dateAddedSeconds(uri),
                expectedModified = modifiedSeconds,
                actualModified = readSeconds(uri, MediaStore.MediaColumns.DATE_MODIFIED)
            )?.let { CrashLogStore.recordProblem("Gallery position", message = it) }
            published = true
            return uri
        } finally {
            if (!published) runCatching { resolver.delete(uri, null, null) }
        }
    }

    /** When the gallery first got this video, or null if Android does not know it. */
    fun dateAddedSeconds(uri: Uri): Long? {
        if (uri.scheme != "content" || uri.authority != MediaStore.AUTHORITY) return null
        return readSeconds(uri, MediaStore.MediaColumns.DATE_ADDED)
    }

    private fun readSeconds(uri: Uri, column: String): Long? =
        readColumn(uri, column)?.toLongOrNull()?.takeIf { it > 0L }

    /** Best effort: sets the file's own "last modified" time. Returns its path, or null if that failed. */
    private fun setFileDate(uri: Uri, modifiedMillis: Long): String? = runCatching {
        readColumn(uri, MediaStore.MediaColumns.DATA)?.takeIf { File(it).setLastModified(modifiedMillis) }
    }.getOrNull()

    private fun readColumn(uri: Uri, column: String): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(column), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()

    /**
     * Publishes a pending video. MediaStore only accepts a "date added" while the row is still pending,
     * so it must be part of this update. This is undocumented: if it is refused, publish without it.
     */
    private fun publishPending(uri: Uri, dateAddedSeconds: Long?): Boolean =
        publishKeepingDateAdded(dateAddedSeconds) { dateAdded ->
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
                if (dateAdded != null) put(MediaStore.MediaColumns.DATE_ADDED, dateAdded)
            }
            context.contentResolver.update(uri, values, null, null)
        }

    /**
     * Best effort: gives an already published copy the original's "date added", so galleries that sort
     * by it keep the video in place. The row is briefly pending (hidden); callers must verify the copy
     * afterwards and before touching the original.
     */
    private fun keepAddedDate(uri: Uri, dateAddedSeconds: Long?) {
        if (dateAddedSeconds == null || dateAddedSeconds(uri) == dateAddedSeconds) return
        // Only the owner of a pending row can publish it again, so leave copies from an earlier install alone.
        if (readColumn(uri, MediaStore.MediaColumns.OWNER_PACKAGE_NAME) != context.packageName) return
        val pending = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 1) }
        runCatching { context.contentResolver.update(uri, pending, null, null) }
        // Always publish, even if the update above reported a failure, so the copy does not stay hidden.
        runCatching { publishPending(uri, dateAddedSeconds) }
    }

    /**
     * Second attempt at the original's "last modified" time, for a video that is already published.
     * Needs direct file access; does nothing without it.
     */
    private suspend fun keepModifiedDate(uri: Uri, modifiedMillis: Long) {
        runCatching {
            val path = setFileDate(uri, modifiedMillis) ?: return
            rescanVideo(context, path)
        }
    }

    suspend fun addCameraMetadata(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        if (item.type != MediaType.PHOTO || !item.isMediaStoreIndexed ||
            DateAndSourceRules.isInCameraFolder(item.path) || isKnownFolderPath(item.path) ||
            item.displayName.startsWith("screenshot", ignoreCase = true)
        ) return@withContext item
        val (make, model) = readExifCamera(Uri.parse(item.uri))
        item.copy(cameraMake = make, cameraModel = model)
    }

    private fun queryMediaCollection(
        collection: Uri,
        type: MediaType,
        sinceEpochSeconds: Long,
        itemUri: Uri? = null,
        recordScanError: Boolean = true
    ): List<MediaItem> {
        val result = mutableListOf<MediaItem>()
        val projection = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.IS_FAVORITE,
            MediaStore.MediaColumns.IS_TRASHED
        )
        if (type == MediaType.VIDEO) {
            projection += MediaStore.Video.VideoColumns.DURATION
        }

        val selection = if (sinceEpochSeconds > 0L) {
            "${MediaStore.MediaColumns.DATE_MODIFIED} >= ?"
        } else null
        val selectionArgs = if (sinceEpochSeconds > 0L) {
            arrayOf(sinceEpochSeconds.toString())
        } else null

        runCatching {
            context.contentResolver.query(
                itemUri ?: collection,
                projection.toTypedArray(),
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                check(idIdx >= 0) { "MediaStore did not return media IDs." }
                val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val takenIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                val modIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val widthIdx = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val heightIdx = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                val relPathIdx = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                val favIdx = cursor.getColumnIndex(MediaStore.MediaColumns.IS_FAVORITE)
                val trashIdx = cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                val durIdx = if (type == MediaType.VIDEO) {
                    cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
                } else -1

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idIdx)
                    val uri = itemUri ?: ContentUris.withAppendedId(collection, mediaId)
                    val rawName = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    val rawData = if (dataIdx >= 0) cursor.getString(dataIdx) else null
                    val relPath = if (relPathIdx >= 0) cursor.getString(relPathIdx) else null
                    val path = when {
                        !rawData.isNullOrBlank() -> rawData
                        !relPath.isNullOrBlank() -> "/storage/emulated/0/${relPath.trimEnd('/')}/${rawName ?: mediaId}"
                        else -> ""
                    }
                    if (path.contains(".CleanSpaceTrash")) continue
                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx).coerceAtLeast(0L) else 0L
                    if (size == 0L) continue

                    val name = rawName ?: path.substringAfterLast('/', "item_$mediaId")
                    val mime = (if (mimeIdx >= 0) cursor.getString(mimeIdx) else null)
                        ?: if (type == MediaType.PHOTO) "image/*" else "video/*"
                    val taken = if (takenIdx >= 0) cursor.getLong(takenIdx).takeIf { it > 0L } else null
                    val modMillis = if (modIdx >= 0) cursor.getLong(modIdx) * 1000L else 0L
                    val width = if (widthIdx >= 0) cursor.getInt(widthIdx) else 0
                    val height = if (heightIdx >= 0) cursor.getInt(heightIdx) else 0
                    val duration = if (durIdx >= 0) cursor.getLong(durIdx).coerceAtLeast(0L) else 0L
                    val isFav = favIdx >= 0 && cursor.getInt(favIdx) == 1
                    val isTrashed = trashIdx >= 0 && cursor.getInt(trashIdx) == 1

                    result += MediaItem(
                        id = "ms_${type.name.lowercase()}_$mediaId",
                        uri = uri.toString(),
                        path = path,
                        displayName = name,
                        mimeType = mime,
                        type = type,
                        sizeBytes = size,
                        dateTakenMillis = taken,
                        dateModifiedMillis = modMillis,
                        width = width,
                        height = height,
                        durationMillis = duration,
                        isFavorite = isFav,
                        isTrashed = isTrashed,
                        isInHiddenFolder = false,
                        isMediaStoreIndexed = true
                    )
                }
            } ?: error("Android could not read the media collection.")
        }.onFailure { err ->
            if (recordScanError) lastScanError = err.message ?: err.javaClass.simpleName
        }
        return result
    }

    private fun isKnownFolderPath(path: String): Boolean {
        val lower = path.replace('\\', '/').lowercase()
        return lower.contains("screenshots") ||
            lower.contains("whatsapp") ||
            lower.contains("telegram") ||
            lower.contains("instagram") ||
            lower.contains("/download/") ||
            lower.contains("/downloads/") ||
            lower.contains("reddit") ||
            lower.contains("messenger") ||
            lower.contains("viber")
    }

    private fun readExifCamera(uri: Uri): Pair<String?, String?> {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.takeIf { it.isNotBlank() }
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.takeIf { it.isNotBlank() }
                make to model
            } ?: (null to null)
        }.getOrDefault(null to null)
    }

    private fun scanFilesystem(
        root: File,
        existingPaths: Set<String>,
        includeHiddenFolders: Boolean,
        sinceEpochMillis: Long,
        out: MutableMap<String, MediaItem>
    ) {
        val stack = ArrayDeque<Triple<File, Boolean, Int>>()
        val visitedDirs = HashSet<String>()
        stack.add(Triple(root, false, 0))

        while (stack.isNotEmpty()) {
            val (dir, parentHidden, depth) = stack.removeLast()
            if (depth > 14) continue
            val dirPath = runCatching { dir.canonicalPath }.getOrElse { dir.absolutePath }
            if (!visitedDirs.add(dirPath)) continue
            if (dirPath.contains(".CleanSpaceTrash") || dirPath.endsWith("/Android/data") || dirPath.endsWith("/Android/obb")) {
                continue
            }
            val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
            val hasNoMedia = children.any { it.name == ".nomedia" }
            val isHidden = parentHidden || hasNoMedia || dir.name.startsWith(".")

            if (isHidden && !includeHiddenFolders && !DateAndSourceRules.isKnownMessengerFolder(dirPath)) {
                continue
            }

            for (child in children) {
                if (child.isDirectory) {
                    stack.add(Triple(child, isHidden, depth + 1))
                } else if (child.isFile) {
                    val abs = child.absolutePath
                    if (abs in existingPaths) continue
                    val size = child.length()
                    if (size <= 0L) continue
                    val mod = child.lastModified()
                    if (sinceEpochMillis > 0L && mod < sinceEpochMillis) continue

                    val ext = child.extension.lowercase()
                    val type = when (ext) {
                        "jpg", "jpeg", "png", "webp", "heic", "heif" -> MediaType.PHOTO
                        "mp4", "mkv", "mov", "webm", "3gp" -> MediaType.VIDEO
                        else -> MediaType.FILE
                    }
                    // Scan known user documents/PDFs/APKs/archives/audio down to 100 KB; skip tiny < 1 MB unknown files
                    if (type == MediaType.FILE) {
                        val isKnownUserFile = ext in KNOWN_USER_FILE_EXTENSIONS
                        val minBytes = if (isKnownUserFile) 100L * 1024L else 1024L * 1024L
                        if (size < minBytes) continue
                    }

                    val id = "fs_${abs.hashCode().toUInt().toString(16)}_${size}"
                    out[id] = MediaItem(
                        id = id,
                        uri = Uri.fromFile(child).toString(),
                        path = abs,
                        displayName = child.name,
                        mimeType = guessMime(ext, type),
                        type = type,
                        sizeBytes = size,
                        dateTakenMillis = null,
                        dateModifiedMillis = mod,
                        isFavorite = false,
                        isTrashed = false,
                        isInHiddenFolder = isHidden,
                        isMediaStoreIndexed = false
                    )
                }
            }
        }
    }

    override suspend fun verifyItems(items: List<MediaItem>): Map<String, FileVerification> =
        withContext(Dispatchers.IO) {
            val result = mutableMapOf<String, FileVerification>()
            for (item in items) {
                result[item.id] = verifySingle(item)
            }
            result
        }

    private fun verifySingle(item: MediaItem): FileVerification {
        if (item.path.isNotBlank()) {
            val file = File(item.path)
            if (file.exists() && file.canRead()) {
                val modified = file.lastModified()
                return FileVerification(
                    itemId = item.id,
                    existsAndReadable = true,
                    currentSizeBytes = file.length(),
                    // MediaStore items are scanned with whole-second timestamps, while the file
                    // system reports milliseconds. Compare like with like.
                    currentModifiedMillis = if (item.dateModifiedMillis % 1000L == 0L) {
                        modified / 1000L * 1000L
                    } else modified
                )
            }
        }
        // Fallback to ContentResolver check for MediaStore URIs
        val uri = runCatching { Uri.parse(item.uri) }.getOrNull()
        if (uri != null && uri.scheme == "content") {
            val projection = arrayOf(
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
                MediaStore.MediaColumns.IS_TRASHED
            )
            val verified = runCatching {
                context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val size = c.getLong(0)
                        val modMillis = c.getLong(1) * 1000L
                        val trashed = c.getInt(2) == 1
                        FileVerification(
                            itemId = item.id,
                            existsAndReadable = !trashed && size > 0L,
                            currentSizeBytes = size,
                            currentModifiedMillis = modMillis
                        )
                    } else null
                }
            }.getOrNull()
            if (verified != null) return verified
        }

        return FileVerification(
            itemId = item.id,
            existsAndReadable = false,
            currentSizeBytes = 0L,
            currentModifiedMillis = 0L
        )
    }

    private fun guessMime(ext: String, type: MediaType): String = when (ext) {
        "apk" -> "application/vnd.android.package-archive"
        "pdf" -> "application/pdf"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "txt" -> "text/plain"
        "csv" -> "text/csv"
        "epub" -> "application/epub+zip"
        "zip" -> "application/zip"
        "rar" -> "application/vnd.rar"
        "7z" -> "application/x-7z-compressed"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        else -> when (type) {
            MediaType.PHOTO -> "image/$ext"
            MediaType.VIDEO -> "video/$ext"
            MediaType.FILE -> "application/octet-stream"
        }
    }

    companion object {
        private val KNOWN_USER_FILE_EXTENSIONS = setOf(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub",
            "apk", "zip", "rar", "7z", "tar", "gz",
            "mp3", "m4a", "wav", "ogg", "flac", "aac"
        )
    }
}
