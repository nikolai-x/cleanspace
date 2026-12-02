package com.personal.storagecleaner.data.trash

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class MediaStoreTrashedItem(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val dateExpiresMillis: Long
)

/**
 * Layer 1 Reversible Trash for Gallery Media via MediaStore.createTrashRequest().
 *
 * Because MANAGE_MEDIA is intentionally omitted from AndroidManifest.xml,
 * every MediaStore Trash request automatically triggers Android's native system
 * confirmation popup on top of our 3-Gate Confirmation Flow.
 */
class MediaStoreTrashManager(private val context: Context) {

    fun createMoveToTrashIntentSender(uris: List<Uri>): IntentSender? {
        if (uris.isEmpty()) return null
        return MediaStore.createTrashRequest(context.contentResolver, uris, true).intentSender
    }

    fun createRestoreFromTrashIntentSender(uris: List<Uri>): IntentSender? {
        if (uris.isEmpty()) return null
        return MediaStore.createTrashRequest(context.contentResolver, uris, false).intentSender
    }

    /**
     * PERMANENT ERASURE — ONLY callable from the Built-In Trash & Restore screen
     * after the user confirms the second explicit warning dialog.
     */
    fun createPermanentDeleteIntentSender(uris: List<Uri>): IntentSender? {
        if (uris.isEmpty()) return null
        return MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
    }

    /**
     * Queries MediaStore with MATCH_ONLY for IS_TRASHED so the Built-In Trash & Restore
     * screen surfaces trashed gallery items even when Samsung Gallery hides them.
     */
    suspend fun queryTrashedMedia(): List<MediaStoreTrashedItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaStoreTrashedItem>()
        items += queryCollectionTrashed(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
        items += queryCollectionTrashed(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video/*")
        items.sortedByDescending { it.sizeBytes }
    }

    private fun queryCollectionTrashed(
        collection: Uri,
        fallbackMime: String
    ): List<MediaStoreTrashedItem> {
        val result = mutableListOf<MediaStoreTrashedItem>()
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_EXPIRES
        )
        val queryArgs = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            putString(
                ContentResolver.QUERY_ARG_SQL_SELECTION,
                "${MediaStore.MediaColumns.IS_TRASHED} = 1"
            )
        }
        context.contentResolver.query(collection, projection, queryArgs, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val expIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_EXPIRES)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val uri = ContentUris.withAppendedId(collection, id)
                val name = cursor.getString(nameIdx) ?: "Trashed media #$id"
                val size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                val mime = cursor.getString(mimeIdx) ?: fallbackMime
                val expiresSec = cursor.getLong(expIdx)
                result += MediaStoreTrashedItem(
                    uri = uri,
                    displayName = name,
                    sizeBytes = size,
                    mimeType = mime,
                    dateExpiresMillis = expiresSec * 1000L
                )
            }
        }
        return result
    }
}
