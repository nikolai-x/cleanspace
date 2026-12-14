package com.cleanspace.platform.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.cleanspace.core.model.Batch
import com.cleanspace.core.model.BatchStatus
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.Decision
import com.cleanspace.core.model.DecisionState
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.model.TrashEntry

@Entity(
    tableName = "media_item",
    indices = [
        Index(value = ["sizeBytes"]),
        Index(value = ["fullSha256"]),
        Index(value = ["type"])
    ]
)
data class MediaItemEntity(
    @PrimaryKey val id: String,
    val uri: String,
    val path: String,
    val displayName: String,
    val mimeType: String,
    val type: String,
    val sizeBytes: Long,
    val dateTakenMillis: Long?,
    val dateModifiedMillis: Long,
    val width: Int,
    val height: Int,
    val durationMillis: Long,
    val cameraMake: String?,
    val cameraModel: String?,
    val source: String,
    val isFavorite: Boolean,
    val isTrashed: Boolean,
    val isInHiddenFolder: Boolean,
    val isMediaStoreIndexed: Boolean,
    val partialHash: String?,
    val fullSha256: String?,
    val dHash: Long?,
    val videoMidDHash: Long? = null,
    val videoEndDHash: Long? = null,
    val sharpness: Double?,
    val meanBrightness: Double?,
    val brightPixelRatio: Double?,
    val edgeDensity: Double?,
    val videoDarkOrBlurryFrames: Int?,
    val videoFrameDiffMean: Double?,
    val videoIsShaky: Boolean,
    val analysisFailed: Boolean
)

@Entity(tableName = "item_group")
data class ItemGroupEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val card: String,
    val title: String,
    val subtitle: String,
    val totalReclaimableBytes: Long,
    val preSelectedBytes: Long
)

@Entity(
    tableName = "group_member",
    primaryKeys = ["groupId", "itemId"],
    indices = [Index(value = ["itemId"])]
)
data class GroupMemberEntity(
    val groupId: String,
    val itemId: String,
    val rank: Int,
    val suggestedKeep: Boolean,
    val preSelectedRemove: Boolean,
    val chipsCsv: String
)

@Entity(tableName = "decision")
data class DecisionEntity(
    @PrimaryKey val itemId: String,
    val state: String,
    val decidedAtMillis: Long,
    val sizeBytesAtDecision: Long,
    val modifiedMillisAtDecision: Long
)

@Entity(tableName = "batch")
data class BatchEntity(
    @PrimaryKey val id: String,
    val createdAtMillis: Long,
    val card: String?,
    val label: String,
    val itemCount: Int,
    val totalBytes: Long,
    val status: String
)

@Entity(
    tableName = "trash_entry",
    indices = [Index(value = ["batchId"])]
)
data class TrashEntryEntity(
    @PrimaryKey val id: String,
    val itemId: String,
    val displayName: String,
    val originalPath: String,
    val uri: String,
    val holdingPath: String?,
    val isMediaStoreTrash: Boolean,
    val batchId: String,
    val sizeBytes: Long,
    val trashedAtMillis: Long,
    val expiresAtMillis: Long,
    val restored: Boolean,
    val permanentlyDeleted: Boolean
)

@Entity(tableName = "progress")
data class ProgressEntity(
    @PrimaryKey val stepKey: String,
    val completed: Boolean,
    val lastCursorItemId: String?,
    val updatedAtMillis: Long
)

@Entity(tableName = "month_status")
data class MonthStatusEntity(
    @PrimaryKey val monthKey: String,
    val isDone: Boolean,
    val updatedAtMillis: Long
)

fun MediaItemEntity.toCore(): MediaItem = MediaItem(
    id = id,
    uri = uri,
    path = path,
    displayName = displayName,
    mimeType = mimeType,
    type = runCatching { MediaType.valueOf(type) }.getOrDefault(MediaType.FILE),
    sizeBytes = sizeBytes,
    dateTakenMillis = dateTakenMillis,
    dateModifiedMillis = dateModifiedMillis,
    width = width,
    height = height,
    durationMillis = durationMillis,
    cameraMake = cameraMake,
    cameraModel = cameraModel,
    source = source,
    isFavorite = isFavorite,
    isTrashed = isTrashed,
    isInHiddenFolder = isInHiddenFolder,
    isMediaStoreIndexed = isMediaStoreIndexed,
    partialHash = partialHash,
    fullSha256 = fullSha256,
    dHash = dHash,
    videoMidDHash = videoMidDHash,
    videoEndDHash = videoEndDHash,
    sharpness = sharpness,
    meanBrightness = meanBrightness,
    brightPixelRatio = brightPixelRatio,
    edgeDensity = edgeDensity,
    videoDarkOrBlurryFrames = videoDarkOrBlurryFrames,
    videoFrameDiffMean = videoFrameDiffMean,
    videoIsShaky = videoIsShaky,
    analysisFailed = analysisFailed
)

fun MediaItem.toEntity(): MediaItemEntity = MediaItemEntity(
    id = id,
    uri = uri,
    path = path,
    displayName = displayName,
    mimeType = mimeType,
    type = type.name,
    sizeBytes = sizeBytes,
    dateTakenMillis = dateTakenMillis,
    dateModifiedMillis = dateModifiedMillis,
    width = width,
    height = height,
    durationMillis = durationMillis,
    cameraMake = cameraMake,
    cameraModel = cameraModel,
    source = source,
    isFavorite = isFavorite,
    isTrashed = isTrashed,
    isInHiddenFolder = isInHiddenFolder,
    isMediaStoreIndexed = isMediaStoreIndexed,
    partialHash = partialHash,
    fullSha256 = fullSha256,
    dHash = dHash,
    videoMidDHash = videoMidDHash,
    videoEndDHash = videoEndDHash,
    sharpness = sharpness,
    meanBrightness = meanBrightness,
    brightPixelRatio = brightPixelRatio,
    edgeDensity = edgeDensity,
    videoDarkOrBlurryFrames = videoDarkOrBlurryFrames,
    videoFrameDiffMean = videoFrameDiffMean,
    videoIsShaky = videoIsShaky,
    analysisFailed = analysisFailed
)

fun DecisionEntity.toCore(): Decision = Decision(
    itemId = itemId,
    state = runCatching { DecisionState.valueOf(state) }.getOrDefault(DecisionState.SKIPPED),
    decidedAtMillis = decidedAtMillis,
    sizeBytesAtDecision = sizeBytesAtDecision,
    modifiedMillisAtDecision = modifiedMillisAtDecision
)

fun Decision.toEntity(): DecisionEntity = DecisionEntity(
    itemId = itemId,
    state = state.name,
    decidedAtMillis = decidedAtMillis,
    sizeBytesAtDecision = sizeBytesAtDecision,
    modifiedMillisAtDecision = modifiedMillisAtDecision
)

fun BatchEntity.toCore(): Batch = Batch(
    id = id,
    createdAtMillis = createdAtMillis,
    card = card?.let { runCatching { CleanupCard.valueOf(it) }.getOrNull() },
    label = label,
    itemCount = itemCount,
    totalBytes = totalBytes,
    status = runCatching { BatchStatus.valueOf(status) }.getOrDefault(BatchStatus.ACTIVE)
)

fun Batch.toEntity(): BatchEntity = BatchEntity(
    id = id,
    createdAtMillis = createdAtMillis,
    card = card?.name,
    label = label,
    itemCount = itemCount,
    totalBytes = totalBytes,
    status = status.name
)

fun TrashEntryEntity.toCore(): TrashEntry = TrashEntry(
    id = id,
    itemId = itemId,
    displayName = displayName,
    originalPath = originalPath,
    uri = uri,
    holdingPath = holdingPath,
    isMediaStoreTrash = isMediaStoreTrash,
    batchId = batchId,
    sizeBytes = sizeBytes,
    trashedAtMillis = trashedAtMillis,
    expiresAtMillis = expiresAtMillis,
    restored = restored,
    permanentlyDeleted = permanentlyDeleted
)

fun TrashEntry.toEntity(): TrashEntryEntity = TrashEntryEntity(
    id = id,
    itemId = itemId,
    displayName = displayName,
    originalPath = originalPath,
    uri = uri,
    holdingPath = holdingPath,
    isMediaStoreTrash = isMediaStoreTrash,
    batchId = batchId,
    sizeBytes = sizeBytes,
    trashedAtMillis = trashedAtMillis,
    expiresAtMillis = expiresAtMillis,
    restored = restored,
    permanentlyDeleted = permanentlyDeleted
)
