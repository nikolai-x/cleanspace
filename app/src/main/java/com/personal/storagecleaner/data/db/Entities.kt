package com.personal.storagecleaner.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "file_records",
    indices = [
        Index(value = ["sizeBytes"]),
        Index(value = ["sha256"]),
        Index(value = ["reviewedState"]),
        Index(value = ["category"])
    ]
)
data class FileRecordEntity(
    /** Canonical absolute path (used as stable per-file primary key). */
    @PrimaryKey
    val fileKey: String,
    /** Content URI string if indexed by MediaStore; null for .nomedia / non-indexed files. */
    val mediaStoreUri: String?,
    val absolutePath: String,
    val displayName: String,
    val sizeBytes: Long,
    val dateTakenMillis: Long,
    val dateModifiedMillis: Long,
    val mimeType: String,
    val width: Int = 0,
    val height: Int = 0,
    val durationMillis: Long = 0L,
    val bucketName: String,
    val parentFolderPath: String,
    val category: FileCategory,
    /** Populated lazily ONLY for files that share an exact byte size with another file. */
    val sha256: String? = null,
    /** 64-bit difference hash (dHash) used for WhatsApp Sent <-> DCIM/Camera matching. */
    val dHash: Long? = null,
    val reviewedState: ReviewedState = ReviewedState.UNSEEN,
    val isFavorite: Boolean = false,
    val isEdited: Boolean = false,
    val lastScannedAtMillis: Long = System.currentTimeMillis()
) {
    val trashLayer: TrashLayer
        get() = if (!mediaStoreUri.isNullOrBlank()) TrashLayer.MEDIA_STORE else TrashLayer.HOLDING_FOLDER
}

/**
 * Layer 2 Reversible Trash metadata for non-indexed files moved to /.CleanerTrash/.
 * Stores originalPath so one-tap restore puts the file back in its exact original folder.
 */
@Entity(tableName = "trashed_holding_items")
data class TrashedHoldingEntity(
    @PrimaryKey
    val trashId: String,
    val fileKey: String,
    val originalPath: String,
    val holdingPath: String,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val trashedAtMillis: Long,
    val expiresAtMillis: Long
)

/**
 * Permanent "Keep in Both" exemption for intentional cross-album duplicates
 * (e.g., identical photo in DCIM/Camera and Pictures/Italy).
 */
@Entity(tableName = "cross_album_exemptions")
data class CrossAlbumExemptionEntity(
    @PrimaryKey
    val sha256: String,
    val exemptedPaths: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

/**
 * Protected folder prefixes excluded from automatic pre-selection and cleanup.
 */
@Entity(tableName = "protected_paths")
data class ProtectedPathEntity(
    @PrimaryKey
    val pathPrefix: String,
    val label: String,
    val isDefault: Boolean = false
)

/**
 * Lightweight personal preference learning: tracks how often the user keeps vs. removes
 * items in each (category, bucketName) pair. Never overrides uniqueness or explicit protection.
 */
@Entity(tableName = "preference_stats")
data class PreferenceStatEntity(
    @PrimaryKey
    val prefKey: String,
    val category: FileCategory,
    val bucketName: String,
    val keptCount: Int = 0,
    val removedCount: Int = 0,
    val updatedAtMillis: Long = System.currentTimeMillis()
)
