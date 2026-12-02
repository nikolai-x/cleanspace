package com.personal.storagecleaner.data.scanner

import android.content.ContentUris
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordDao
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.data.db.ProtectedPathDao
import com.personal.storagecleaner.data.db.ReviewedState
import com.personal.storagecleaner.data.trash.HoldingTrashManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

data class FastScanSummary(
    val totalFilesIndexed: Int,
    val totalBytesScanned: Long,
    val scanDurationMillis: Long
)

/**
 * Fast-Start Metadata-Only Scanner:
 * Pass 1 reads ONLY file metadata (size, date, folder, favorite flag, URI) so Quick Wins
 * appear within seconds on first launch—no heavy ML or full-file hashing up front.
 */
class FastMetadataScanner(
    private val context: Context,
    private val fileRecordDao: FileRecordDao,
    private val protectedPathDao: ProtectedPathDao
) {

    suspend fun runFastMetadataScan(recentProtectionHours: Int = 48): FastScanSummary =
        withContext(Dispatchers.IO) {
            val startedAt = System.currentTimeMillis()
            val existingByKey = fileRecordDao.getAll().associateBy { it.fileKey }
            val protectedPrefixes = protectedPathDao.getAll().map {
                normalizePath(it.pathPrefix)
            }
            val recentCutoffMillis = startedAt - TimeUnit.HOURS.toMillis(recentProtectionHours.toLong())
            val trashDirNorm = normalizePath(HoldingTrashManager.defaultTrashDir().absolutePath)

            val discovered = LinkedHashMap<String, FileRecordEntity>()

            // 1. Query MediaStore Images & Videos (fast SQLite cursor)
            queryMediaStore(
                isVideo = false,
                nowMillis = startedAt,
                recentCutoffMillis = recentCutoffMillis,
                protectedPrefixes = protectedPrefixes,
                trashDirNorm = trashDirNorm,
                existingByKey = existingByKey,
                out = discovered
            )
            queryMediaStore(
                isVideo = true,
                nowMillis = startedAt,
                recentCutoffMillis = recentCutoffMillis,
                protectedPrefixes = protectedPrefixes,
                trashDirNorm = trashDirNorm,
                existingByKey = existingByKey,
                out = discovered
            )

            // 2. Direct traversal of Download/, Recordings/, Telegram/Viber/Messenger, and .nomedia WhatsApp folders
            val root = Environment.getExternalStorageDirectory()
            val directDirs = listOf(
                File(root, "Download"),
                File(root, "Recordings/Voice Recorder"),
                File(root, "DCIM/Screen recordings"),
                File(root, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent"),
                File(root, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video/Sent"),
                File(root, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Private"),
                File(root, "Android/media/com.whatsapp/WhatsApp/Media/.Statuses"),
                File(root, "WhatsApp/Media/WhatsApp Images/Sent"),
                File(root, "WhatsApp/Media/WhatsApp Video/Sent"),
                File(root, "Android/media/org.telegram.messenger/Telegram/Telegram Video"),
                File(root, "Android/media/org.telegram.messenger/Telegram/Telegram Images"),
                File(root, "Telegram/Telegram Video"),
                File(root, "Pictures/Messenger"),
                File(root, "Viber/media")
            )

            for (dir in directDirs) {
                if (!dir.exists() || !dir.isDirectory) continue
                scanDirectoryMetadata(
                    dir = dir,
                    nowMillis = startedAt,
                    recentCutoffMillis = recentCutoffMillis,
                    protectedPrefixes = protectedPrefixes,
                    trashDirNorm = trashDirNorm,
                    existingByKey = existingByKey,
                    out = discovered
                )
            }

            val records = discovered.values.toList()
            fileRecordDao.upsertAll(records)
            fileRecordDao.pruneMissingFiles(startedAt)

            FastScanSummary(
                totalFilesIndexed = records.size,
                totalBytesScanned = records.sumOf { it.sizeBytes },
                scanDurationMillis = System.currentTimeMillis() - startedAt
            )
        }

    private fun queryMediaStore(
        isVideo: Boolean,
        nowMillis: Long,
        recentCutoffMillis: Long,
        protectedPrefixes: List<String>,
        trashDirNorm: String,
        existingByKey: Map<String, FileRecordEntity>,
        out: MutableMap<String, FileRecordEntity>
    ) {
        val collection = if (isVideo) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.IS_FAVORITE,
            MediaStore.MediaColumns.IS_TRASHED
        )

        context.contentResolver.query(
            collection,
            projection,
            "${MediaStore.MediaColumns.IS_TRASHED} = 0",
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val dataIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA)
            val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val takenIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
            val modIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val widthIdx = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
            val heightIdx = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
            val durationIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DURATION)
            val bucketIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            val favIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_FAVORITE)

            while (cursor.moveToNext()) {
                val path = cursor.getString(dataIdx) ?: continue
                val normPath = normalizePath(path)
                if (normPath.startsWith(trashDirNorm)) continue

                val size = cursor.getLong(sizeIdx)
                if (size <= 0L) continue

                val id = cursor.getLong(idIdx)
                val uri = ContentUris.withAppendedId(collection, id).toString()
                val displayName = cursor.getString(nameIdx) ?: File(path).name
                val dateModMillis = cursor.getLong(modIdx) * 1000L
                val dateTaken = cursor.getLong(takenIdx).takeIf { it > 0L } ?: dateModMillis
                val mime = cursor.getString(mimeIdx) ?: if (isVideo) "video/*" else "image/*"
                val width = if (widthIdx >= 0) cursor.getInt(widthIdx) else 0
                val height = if (heightIdx >= 0) cursor.getInt(heightIdx) else 0
                val durationMs = if (durationIdx >= 0) cursor.getLong(durationIdx) else 0L
                val bucket = cursor.getString(bucketIdx) ?: File(path).parentFile?.name.orEmpty()
                val isFavorite = cursor.getInt(favIdx) == 1
                val parentPath = File(path).parent.orEmpty()

                val category = classifyCategory(normPath, mime, isVideo)
                val isEdited = looksEdited(displayName, normPath)
                val isProtectedByDefault = isFavorite ||
                    isEdited ||
                    protectedPrefixes.any { normPath.startsWith(it) } ||
                    (category == FileCategory.PHOTO && dateModMillis >= recentCutoffMillis)

                val existing = existingByKey[normPath]
                val preservedState = resolveReviewedState(existing, isProtectedByDefault)

                // Preserve cached hashes if size and mtime haven't changed
                val unchanged = existing != null &&
                    existing.sizeBytes == size &&
                    existing.dateModifiedMillis == dateModMillis

                out[normPath] = FileRecordEntity(
                    fileKey = normPath,
                    mediaStoreUri = uri,
                    absolutePath = path,
                    displayName = displayName,
                    sizeBytes = size,
                    dateTakenMillis = dateTaken,
                    dateModifiedMillis = dateModMillis,
                    mimeType = mime,
                    width = width,
                    height = height,
                    durationMillis = durationMs,
                    bucketName = bucket,
                    parentFolderPath = parentPath,
                    category = category,
                    sha256 = if (unchanged) existing?.sha256 else null,
                    dHash = if (unchanged) existing?.dHash else null,
                    reviewedState = preservedState,
                    isFavorite = isFavorite,
                    isEdited = isEdited,
                    lastScannedAtMillis = nowMillis
                )
            }
        }
    }

    private fun scanDirectoryMetadata(
        dir: File,
        nowMillis: Long,
        recentCutoffMillis: Long,
        protectedPrefixes: List<String>,
        trashDirNorm: String,
        existingByKey: Map<String, FileRecordEntity>,
        out: MutableMap<String, FileRecordEntity>
    ) {
        dir.walkTopDown()
            .maxDepth(4)
            .filter { it.isFile && !it.name.equals(".nomedia", ignoreCase = true) }
            .forEach { file ->
                val normPath = normalizePath(file.absolutePath)
                if (normPath.startsWith(trashDirNorm)) return@forEach
                if (out.containsKey(normPath)) return@forEach // Already indexed via MediaStore

                val size = file.length()
                if (size <= 0L) return@forEach

                val ext = file.extension.lowercase()
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                    ?: "application/octet-stream"
                val isVideo = mime.startsWith("video/")
                val dateModMillis = file.lastModified()
                val category = classifyCategory(normPath, mime, isVideo)
                val isProtected = protectedPrefixes.any { normPath.startsWith(it) } ||
                    (category == FileCategory.DOWNLOAD && dateModMillis >= recentCutoffMillis)

                val existing = existingByKey[normPath]
                val preservedState = resolveReviewedState(existing, isProtected)
                val unchanged = existing != null &&
                    existing.sizeBytes == size &&
                    existing.dateModifiedMillis == dateModMillis

                out[normPath] = FileRecordEntity(
                    fileKey = normPath,
                    mediaStoreUri = null, // Non-indexed -> Layer 2 /.CleanerTrash/
                    absolutePath = file.absolutePath,
                    displayName = file.name,
                    sizeBytes = size,
                    dateTakenMillis = dateModMillis,
                    dateModifiedMillis = dateModMillis,
                    mimeType = mime,
                    bucketName = file.parentFile?.name.orEmpty(),
                    parentFolderPath = file.parent.orEmpty(),
                    category = category,
                    sha256 = if (unchanged) existing?.sha256 else null,
                    dHash = if (unchanged) existing?.dHash else null,
                    reviewedState = preservedState,
                    isFavorite = false,
                    isEdited = false,
                    lastScannedAtMillis = nowMillis
                )
            }
    }

    private fun resolveReviewedState(
        existing: FileRecordEntity?,
        isProtectedByDefault: Boolean
    ): ReviewedState {
        if (existing != null) {
            return when (existing.reviewedState) {
                ReviewedState.PROTECTED,
                ReviewedState.KEEP,
                ReviewedState.STAGED -> existing.reviewedState
                ReviewedState.TRASHED -> ReviewedState.UNSEEN // File re-appeared / restored
                ReviewedState.UNSEEN -> if (isProtectedByDefault) ReviewedState.PROTECTED else ReviewedState.UNSEEN
            }
        }
        return if (isProtectedByDefault) ReviewedState.PROTECTED else ReviewedState.UNSEEN
    }

    private fun classifyCategory(normPath: String, mime: String, isVideo: Boolean): FileCategory {
        return when {
            normPath.contains("/whatsapp") && normPath.contains("/sent/") -> FileCategory.WHATSAPP_SENT
            normPath.contains("/screenshots/") -> FileCategory.SCREENSHOT
            normPath.contains("/download/") -> FileCategory.DOWNLOAD
            isVideo -> FileCategory.VIDEO
            mime.startsWith("image/") -> FileCategory.PHOTO
            else -> FileCategory.OTHER
        }
    }

    private fun looksEdited(displayName: String, normPath: String): Boolean {
        val lower = displayName.lowercase()
        return lower.contains("_edited") ||
            lower.contains("snapseed") ||
            lower.contains("lightroom") ||
            normPath.contains("/snapseed/") ||
            normPath.contains("/lightroom/")
    }

    private fun normalizePath(path: String): String =
        path.replace('\\', '/').trimEnd('/').lowercase()
}
