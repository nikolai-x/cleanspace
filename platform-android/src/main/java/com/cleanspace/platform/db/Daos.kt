package com.cleanspace.platform.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class HashUpdate(
    val id: String,
    val partialHash: String?,
    val fullSha256: String?,
    val analysisFailed: Boolean
)

data class VisualUpdate(
    val id: String,
    val dHash: Long?,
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
)

@Dao
interface MediaItemDao {
    @Query("SELECT * FROM media_item")
    fun observeAll(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_item")
    suspend fun getAll(): List<MediaItemEntity>

    @Query("SELECT * FROM media_item WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<MediaItemEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM media_item LIMIT 1)")
    suspend fun hasItems(): Boolean

    @Query("SELECT path FROM media_item WHERE isMediaStoreIndexed = 1 AND isTrashed = 0 AND path IN (:paths)")
    suspend fun getIndexedPaths(paths: List<String>): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MediaItemEntity>)

    @Query("UPDATE media_item SET isTrashed = :trashed WHERE id IN (:ids)")
    suspend fun setTrashed(ids: List<String>, trashed: Boolean)

    @Query("DELETE FROM media_item WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query(
        "SELECT * FROM media_item " +
            "WHERE isTrashed = 0 AND dHash IS NULL AND analysisFailed = 0 AND type != 'FILE' " +
            "ORDER BY CASE WHEN type = 'PHOTO' THEN 0 ELSE 1 END, sizeBytes DESC " +
            "LIMIT :limit"
    )
    suspend fun getPendingMediaAnalysis(limit: Int): List<MediaItemEntity>

    @Query(
        "SELECT * FROM media_item " +
            "WHERE isTrashed = 0 AND type = 'VIDEO' AND analysisFailed = 0 " +
            "AND dHash IS NOT NULL AND videoMidDHash IS NULL AND durationMillis >= 2000 " +
            "ORDER BY sizeBytes DESC " +
            "LIMIT :limit"
    )
    suspend fun getPendingVideoMultiHash(limit: Int): List<MediaItemEntity>

    @Query("SELECT COUNT(*) FROM media_item WHERE isTrashed = 0 AND dHash IS NULL AND analysisFailed = 0 AND type != 'FILE'")
    fun observePendingAnalysisCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM media_item WHERE isTrashed = 0 AND type != 'FILE'")
    fun observeTotalMediaCount(): Flow<Int>

    @Query("SELECT sizeBytes FROM media_item WHERE isTrashed = 0 AND analysisFailed = 0 AND sizeBytes > 0 GROUP BY sizeBytes HAVING COUNT(*) > 1")
    suspend fun getDuplicateCandidateSizes(): List<Long>

    @Query("SELECT * FROM media_item WHERE isTrashed = 0 AND analysisFailed = 0 AND sizeBytes IN (:sizes)")
    suspend fun getBySizes(sizes: List<Long>): List<MediaItemEntity>

    @Query("UPDATE media_item SET partialHash = :partialHash, fullSha256 = :fullSha256, analysisFailed = :analysisFailed WHERE id = :id")
    suspend fun updateHashes(id: String, partialHash: String?, fullSha256: String?, analysisFailed: Boolean)

    @Query(
        "UPDATE media_item SET " +
            "dHash = :dHash, videoMidDHash = :videoMidDHash, videoEndDHash = :videoEndDHash, " +
            "sharpness = :sharpness, meanBrightness = :meanBrightness, " +
            "brightPixelRatio = :brightPixelRatio, edgeDensity = :edgeDensity, " +
            "videoDarkOrBlurryFrames = :videoDarkOrBlurryFrames, videoFrameDiffMean = :videoFrameDiffMean, " +
            "videoIsShaky = :videoIsShaky, analysisFailed = :analysisFailed " +
            "WHERE id = :id"
    )
    suspend fun updateVisualMetrics(
        id: String,
        dHash: Long?,
        videoMidDHash: Long?,
        videoEndDHash: Long?,
        sharpness: Double?,
        meanBrightness: Double?,
        brightPixelRatio: Double?,
        edgeDensity: Double?,
        videoDarkOrBlurryFrames: Int?,
        videoFrameDiffMean: Double?,
        videoIsShaky: Boolean,
        analysisFailed: Boolean
    )

    @Transaction
    suspend fun applyHashUpdates(updates: List<HashUpdate>) {
        for (u in updates) {
            updateHashes(u.id, u.partialHash, u.fullSha256, u.analysisFailed)
        }
    }

    @Transaction
    suspend fun applyVisualUpdates(updates: List<VisualUpdate>) {
        for (u in updates) {
            updateVisualMetrics(
                id = u.id,
                dHash = u.dHash,
                videoMidDHash = u.videoMidDHash,
                videoEndDHash = u.videoEndDHash,
                sharpness = u.sharpness,
                meanBrightness = u.meanBrightness,
                brightPixelRatio = u.brightPixelRatio,
                edgeDensity = u.edgeDensity,
                videoDarkOrBlurryFrames = u.videoDarkOrBlurryFrames,
                videoFrameDiffMean = u.videoFrameDiffMean,
                videoIsShaky = u.videoIsShaky,
                analysisFailed = u.analysisFailed
            )
        }
    }
}

@Dao
interface DecisionDao {
    @Query("SELECT * FROM decision")
    fun observeAll(): Flow<List<DecisionEntity>>

    @Query("SELECT * FROM decision")
    suspend fun getAll(): List<DecisionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(decision: DecisionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(decisions: List<DecisionEntity>)

    @Query("DELETE FROM decision WHERE itemId = :itemId")
    suspend fun delete(itemId: String)
}

@Dao
interface BatchDao {
    @Query("SELECT * FROM batch ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<BatchEntity>>

    @Query("SELECT * FROM batch ORDER BY createdAtMillis DESC")
    suspend fun getAll(): List<BatchEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(batch: BatchEntity)

    @Query("SELECT label FROM batch WHERE id = :batchId")
    suspend fun labelOf(batchId: String): String?

    @Query("UPDATE batch SET status = :status WHERE id = :batchId")
    suspend fun updateStatus(batchId: String, status: String)
}

@Dao
interface TrashEntryDao {
    @Query("SELECT * FROM trash_entry WHERE restored = 0 AND permanentlyDeleted = 0 ORDER BY trashedAtMillis DESC")
    fun observeActive(): Flow<List<TrashEntryEntity>>

    @Query("SELECT * FROM trash_entry WHERE restored = 0 AND permanentlyDeleted = 0")
    suspend fun getActive(): List<TrashEntryEntity>

    @Query("SELECT * FROM trash_entry WHERE holdingPath IS NOT NULL")
    suspend fun getWithHoldingFile(): List<TrashEntryEntity>

    @Query("SELECT * FROM trash_entry WHERE batchId = :batchId")
    suspend fun getByBatch(batchId: String): List<TrashEntryEntity>

    @Query("SELECT * FROM trash_entry WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<TrashEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<TrashEntryEntity>)

    @Query("UPDATE trash_entry SET restored = 1 WHERE id IN (:ids)")
    suspend fun markRestored(ids: List<String>)

    @Query("UPDATE trash_entry SET permanentlyDeleted = 1 WHERE id IN (:ids)")
    suspend fun markPermanentlyDeleted(ids: List<String>)

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM trash_entry WHERE permanentlyDeleted = 1")
    fun observePermanentlyFreedBytes(): Flow<Long>
}

@Dao
interface ProgressDao {
    @Query("SELECT * FROM progress")
    fun observeProgress(): Flow<List<ProgressEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(progress: ProgressEntity)

    @Query("SELECT * FROM month_status")
    fun observeMonthStatus(): Flow<List<MonthStatusEntity>>

    @Query("SELECT monthKey FROM month_status WHERE isDone = 1")
    suspend fun getDoneMonths(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMonthStatus(status: MonthStatusEntity)
}
