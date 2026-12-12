package com.cleanspace.platform.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaItemDao {
    @Query("SELECT * FROM media_item")
    fun observeAll(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_item")
    suspend fun getAll(): List<MediaItemEntity>

    @Query("SELECT * FROM media_item WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<MediaItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MediaItemEntity>)

    @Query("UPDATE media_item SET isTrashed = :trashed WHERE id IN (:ids)")
    suspend fun setTrashed(ids: List<String>, trashed: Boolean)

    @Query("DELETE FROM media_item WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("SELECT * FROM media_item WHERE isTrashed = 0 AND dHash IS NULL AND analysisFailed = 0 AND type != 'FILE' LIMIT :limit")
    suspend fun getPendingMediaAnalysis(limit: Int): List<MediaItemEntity>

    @Query("SELECT COUNT(*) FROM media_item WHERE isTrashed = 0 AND dHash IS NULL AND analysisFailed = 0 AND type != 'FILE'")
    fun observePendingAnalysisCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM media_item WHERE isTrashed = 0 AND type != 'FILE'")
    fun observeTotalMediaCount(): Flow<Int>

    @Query("SELECT sizeBytes FROM media_item WHERE isTrashed = 0 AND sizeBytes > 0 GROUP BY sizeBytes HAVING COUNT(*) > 1")
    suspend fun getDuplicateCandidateSizes(): List<Long>

    @Query("SELECT * FROM media_item WHERE isTrashed = 0 AND sizeBytes IN (:sizes)")
    suspend fun getBySizes(sizes: List<Long>): List<MediaItemEntity>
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

    @Query("UPDATE batch SET status = :status WHERE id = :batchId")
    suspend fun updateStatus(batchId: String, status: String)
}

@Dao
interface TrashEntryDao {
    @Query("SELECT * FROM trash_entry WHERE restored = 0 AND permanentlyDeleted = 0 ORDER BY trashedAtMillis DESC")
    fun observeActive(): Flow<List<TrashEntryEntity>>

    @Query("SELECT * FROM trash_entry WHERE restored = 0 AND permanentlyDeleted = 0")
    suspend fun getActive(): List<TrashEntryEntity>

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
