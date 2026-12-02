package com.personal.storagecleaner.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FileRecordDao {

    @Query("SELECT * FROM file_records WHERE fileKey = :fileKey LIMIT 1")
    suspend fun getByKey(fileKey: String): FileRecordEntity?

    @Query("SELECT * FROM file_records WHERE fileKey IN (:keys)")
    suspend fun getByKeys(keys: List<String>): List<FileRecordEntity>

    @Query("SELECT * FROM file_records")
    suspend fun getAll(): List<FileRecordEntity>

    @Query("SELECT * FROM file_records WHERE reviewedState != 'TRASHED'")
    fun observeActiveFiles(): Flow<List<FileRecordEntity>>

    @Query("SELECT * FROM file_records WHERE reviewedState = 'STAGED' ORDER BY sizeBytes DESC")
    fun observeStagedFiles(): Flow<List<FileRecordEntity>>

    @Query("SELECT * FROM file_records WHERE reviewedState = 'STAGED'")
    suspend fun getStagedFiles(): List<FileRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<FileRecordEntity>)

    @Query("UPDATE file_records SET reviewedState = :state WHERE fileKey IN (:keys)")
    suspend fun updateReviewedState(keys: List<String>, state: ReviewedState)

    @Query("UPDATE file_records SET sha256 = :sha256 WHERE fileKey = :fileKey")
    suspend fun updateSha256(fileKey: String, sha256: String)

    @Query("UPDATE file_records SET dHash = :dHash WHERE fileKey = :fileKey")
    suspend fun updateDHash(fileKey: String, dHash: Long)

    @Query("DELETE FROM file_records WHERE lastScannedAtMillis < :cutoffMillis AND reviewedState != 'TRASHED'")
    suspend fun pruneMissingFiles(cutoffMillis: Long)
}

@Dao
interface TrashedHoldingDao {

    @Query("SELECT * FROM trashed_holding_items ORDER BY trashedAtMillis DESC")
    fun observeAll(): Flow<List<TrashedHoldingEntity>>

    @Query("SELECT * FROM trashed_holding_items ORDER BY trashedAtMillis DESC")
    suspend fun getAll(): List<TrashedHoldingEntity>

    @Query("SELECT * FROM trashed_holding_items WHERE trashId IN (:trashIds)")
    suspend fun getByIds(trashIds: List<String>): List<TrashedHoldingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: TrashedHoldingEntity)

    @Query("DELETE FROM trashed_holding_items WHERE trashId IN (:trashIds)")
    suspend fun deleteByIds(trashIds: List<String>)
}

@Dao
interface CrossAlbumExemptionDao {

    @Query("SELECT * FROM cross_album_exemptions")
    fun observeAll(): Flow<List<CrossAlbumExemptionEntity>>

    @Query("SELECT * FROM cross_album_exemptions")
    suspend fun getAll(): List<CrossAlbumExemptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(exemption: CrossAlbumExemptionEntity)

    @Query("DELETE FROM cross_album_exemptions WHERE sha256 = :sha256")
    suspend fun delete(sha256: String)
}

@Dao
interface ProtectedPathDao {

    @Query("SELECT * FROM protected_paths ORDER BY isDefault DESC, label ASC")
    fun observeAll(): Flow<List<ProtectedPathEntity>>

    @Query("SELECT * FROM protected_paths")
    suspend fun getAll(): List<ProtectedPathEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(path: ProtectedPathEntity)

    @Query("DELETE FROM protected_paths WHERE pathPrefix = :pathPrefix")
    suspend fun delete(pathPrefix: String)
}

@Dao
interface PreferenceStatDao {

    @Query("SELECT * FROM preference_stats")
    suspend fun getAll(): List<PreferenceStatEntity>

    @Query("SELECT * FROM preference_stats WHERE prefKey = :prefKey LIMIT 1")
    suspend fun getByKey(prefKey: String): PreferenceStatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stat: PreferenceStatEntity)
}
