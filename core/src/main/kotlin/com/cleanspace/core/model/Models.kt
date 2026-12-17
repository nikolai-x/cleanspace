package com.cleanspace.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaType {
    PHOTO,
    VIDEO,
    FILE
}

@Serializable
enum class Sensitivity {
    STRICT,
    BALANCED,
    BROAD
}

@Serializable
enum class DecisionState {
    KEEP,
    REMOVE,
    SKIPPED,
    PROTECTED
}

@Serializable
enum class GroupKind {
    DUPLICATE,
    SIMILAR_NEAR_IDENTICAL,
    SIMILAR_BROAD,
    VIDEO_TAKES,
    BIG_SERIES,
    MOMENT
}

@Serializable
enum class BatchStatus {
    ACTIVE,
    PARTIALLY_RESTORED,
    RESTORED,
    EMPTIED,
    EXPIRED
}

@Serializable
enum class CloudTestOutcome {
    NOT_TESTED,
    DELETES_CLOUD_TOO,
    PHONE_ONLY,
    UNSURE
}

@Serializable
enum class BackupAnswer {
    UNANSWERED,
    YES,
    NO,
    NOT_SURE
}

@Serializable
enum class CleanupCard(
    val orderIndex: Int,
    val title: String,
    val subtitle: String,
    val requiresFullFlavor: Boolean = false,
    val requiresImageModel: Boolean = false,
    val isReadOnly: Boolean = false
) {
    EXACT_DUPLICATES(1, "Exact duplicates", "Byte-identical copies anywhere on the phone"),
    LARGE_VIDEOS(2, "Large videos", "Big videos and multiple takes you can delete or shrink"),
    BIGGEST_APPS(3, "App files", "Pick individual files from WhatsApp, Telegram and other apps", requiresFullFlavor = true, isReadOnly = true),
    NOT_FROM_CAMERA(4, "Not from your camera", "WhatsApp, Telegram, Instagram, Downloads and saved images"),
    SCREENSHOTS(5, "Screenshots", "Oldest first, grouped by month"),
    PROBABLY_NOT_KEEPERS(6, "Probably not keepers", "Blurry, dark, empty, shaky, or accidental shots"),
    SIMILAR_SETS(7, "Similar sets", "Bursts and repeated shots of the same thing"),
    REFERENCE_PHOTOS(8, "Reference photos", "Documents, receipts, screens, whiteboards, signs", requiresImageModel = true),
    FILES(9, "Files", "Documents, audio, archives, and APKs sorted by size", requiresFullFlavor = true)
}

@Serializable
enum class ReviewViewType {
    LIST_AND_SWIPE,
    SET_VIEW,
    MONTH_VIEW,
    APP_LIST
}

fun CleanupCard.reviewViewType(): ReviewViewType = when (this) {
    CleanupCard.EXACT_DUPLICATES, CleanupCard.SIMILAR_SETS -> ReviewViewType.SET_VIEW
    CleanupCard.BIGGEST_APPS -> ReviewViewType.APP_LIST
    else -> ReviewViewType.LIST_AND_SWIPE
}

@Serializable
data class MediaItem(
    val id: String,
    val uri: String,
    val path: String,
    val displayName: String,
    val mimeType: String,
    val type: MediaType,
    val sizeBytes: Long,
    val dateTakenMillis: Long? = null,
    val dateModifiedMillis: Long,
    val width: Int = 0,
    val height: Int = 0,
    val durationMillis: Long = 0L,
    val cameraMake: String? = null,
    val cameraModel: String? = null,
    val source: String = "",
    val isFavorite: Boolean = false,
    val isTrashed: Boolean = false,
    val isInHiddenFolder: Boolean = false,
    val isMediaStoreIndexed: Boolean = true,
    // Analysis measurements (computed on 512px downscaled image / 6 video frames)
    val partialHash: String? = null,
    val fullSha256: String? = null,
    val dHash: Long? = null,
    val videoMidDHash: Long? = null,
    val videoEndDHash: Long? = null,
    val sharpness: Double? = null,
    val meanBrightness: Double? = null,
    val brightPixelRatio: Double? = null,
    val edgeDensity: Double? = null,
    val videoDarkOrBlurryFrames: Int? = null,
    val videoFrameDiffMean: Double? = null,
    val videoIsShaky: Boolean = false,
    val analysisFailed: Boolean = false
) {
    val megapixels: Double
        get() = if (width > 0 && height > 0) (width.toLong() * height.toLong()) / 1_000_000.0 else 0.0

    val folderPath: String
        get() {
            val normalized = path.replace('\\', '/')
            val idx = normalized.lastIndexOf('/')
            return if (idx > 0) normalized.substring(0, idx) else ""
        }
}

@Serializable
data class GroupMember(
    val groupId: String,
    val itemId: String,
    val rank: Int,
    val suggestedKeep: Boolean,
    val preSelectedRemove: Boolean = false,
    val chips: List<String> = emptyList()
)

@Serializable
data class ItemGroup(
    val id: String,
    val kind: GroupKind,
    val card: CleanupCard,
    val title: String,
    val subtitle: String = "",
    val members: List<GroupMember>,
    val totalReclaimableBytes: Long = 0L,
    val preSelectedBytes: Long = 0L
)

@Serializable
data class SuggestedItem(
    val item: MediaItem,
    val card: CleanupCard,
    val subGroup: String = "",
    val chips: List<String>,
    val preSelectedRemove: Boolean = false,
    val strongReasons: Int = 0,
    val weakReasons: Int = 0
)

@Serializable
data class Decision(
    val itemId: String,
    val state: DecisionState,
    val decidedAtMillis: Long,
    val sizeBytesAtDecision: Long,
    val modifiedMillisAtDecision: Long
)

@Serializable
data class Batch(
    val id: String,
    val createdAtMillis: Long,
    val card: CleanupCard?,
    val label: String,
    val itemCount: Int,
    val totalBytes: Long,
    val status: BatchStatus = BatchStatus.ACTIVE
)

@Serializable
data class TrashEntry(
    val id: String,
    val itemId: String,
    val displayName: String,
    val originalPath: String,
    val uri: String,
    val holdingPath: String? = null,
    val isMediaStoreTrash: Boolean,
    val batchId: String,
    val sizeBytes: Long,
    val trashedAtMillis: Long,
    val expiresAtMillis: Long,
    val restored: Boolean = false,
    val permanentlyDeleted: Boolean = false
)

@Serializable
data class AppUsageInfo(
    val packageName: String,
    val appName: String,
    val appBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long,
    val lastOpenedMillis: Long?,
    val storageHint: String? = null,
    val chips: List<String> = emptyList(),
    val isSystemApp: Boolean = false,
    val hasExactStorageStats: Boolean = true
) {
    val totalBytes: Long get() = appBytes + dataBytes + cacheBytes
}

@Serializable
data class Moment(
    val id: String,
    val startMillis: Long,
    val endMillis: Long,
    val itemIds: List<String>,
    val totalBytes: Long,
    val hasLargeVideo: Boolean
)

@Serializable
data class MonthSummary(
    val key: String, // e.g. "2024-03" or "2019-Q1"
    val label: String, // e.g. "March 2024" or "Q1 2019"
    val year: Int,
    val monthStart: Int, // 1..12
    val monthEnd: Int,   // 1..12 (same as start for single month)
    val totalItems: Int,
    val unreviewedItems: Int,
    val totalBytes: Long,
    val unreviewedBytes: Long,
    val moments: List<Moment>,
    val isDone: Boolean = false
)

@Serializable
data class CardSummary(
    val card: CleanupCard,
    val totalItems: Int,
    val unreviewedItems: Int,
    val reclaimableBytes: Long,
    val preSelectedCount: Int,
    val preSelectedBytes: Long,
    val isDone: Boolean,
    val warningBanner: String? = null
)

@Serializable
data class PreventClutterItem(
    val id: String,
    val title: String,
    val description: String,
    val targetAction: String,
    val checked: Boolean = false
)

@Serializable
data class DecisionExport(
    val version: Int = 1,
    val exportedAtMillis: Long,
    val decisions: List<Decision>,
    val doneMonths: List<String>,
    val checkedClutterItems: List<String>
)
