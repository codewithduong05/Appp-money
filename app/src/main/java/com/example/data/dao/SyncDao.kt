package com.example.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.SyncConflictEntity
import com.example.data.model.SyncRecordEntity
import kotlinx.coroutines.flow.Flow

data class SyncStateCount(val state: String, val count: Int)

@Dao
interface SyncDao {
    @Query("SELECT * FROM sync_records")
    suspend fun getAll(): List<SyncRecordEntity>

    @Query("SELECT * FROM sync_records WHERE kind = :kind AND localId = :localId")
    suspend fun find(kind: String, localId: Long): SyncRecordEntity?

    @Query("SELECT * FROM sync_records WHERE syncId = :syncId")
    suspend fun findBySyncId(syncId: String): SyncRecordEntity?

    /** For bookkeeping rows without a local record; real ids are always positive. */
    @Query("SELECT MIN(0, COALESCE(MIN(localId), 0)) - 1 FROM sync_records WHERE kind = :kind")
    suspend fun nextPlaceholderId(kind: String): Long

    @Query("SELECT * FROM sync_records WHERE state != 'SYNCED'")
    suspend fun getUnsynced(): List<SyncRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: SyncRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<SyncRecordEntity>)

    @Query("UPDATE sync_records SET state = :state, lastError = :error WHERE syncId IN (:syncIds)")
    suspend fun setState(syncIds: List<String>, state: String, error: String? = null)

    /** Recovers records left mid-upload by a killed process and retries earlier failures. */
    @Query("UPDATE sync_records SET state = 'PENDING' WHERE state IN ('SYNCING', 'FAILED', 'CONFLICT')")
    suspend fun requeueInterrupted()

    @Query("DELETE FROM sync_records WHERE kind = :kind AND localId = :localId")
    suspend fun delete(kind: String, localId: Long)

    @Query("DELETE FROM sync_records")
    suspend fun clear()

    /** Forgets everything known about the cloud copy; local records and their ids stay. */
    @Query("UPDATE sync_records SET state = 'PENDING', baseRev = 0, lastError = NULL")
    suspend fun detachFromRemote()

    @Query("DELETE FROM sync_records WHERE deleted = 1")
    suspend fun clearTombstones()

    @Query("SELECT state, COUNT(*) AS count FROM sync_records GROUP BY state")
    fun observeStateCounts(): Flow<List<SyncStateCount>>

    @Query("SELECT * FROM sync_conflicts WHERE acknowledged = 0 ORDER BY id DESC")
    fun observeOpenConflicts(): Flow<List<SyncConflictEntity>>

    @Query("SELECT * FROM sync_conflicts WHERE id = :id")
    suspend fun getConflict(id: Long): SyncConflictEntity?

    @Query("SELECT * FROM sync_conflicts")
    suspend fun getConflicts(): List<SyncConflictEntity>

    @Insert
    suspend fun insertConflict(conflict: SyncConflictEntity)

    @Query("UPDATE sync_conflicts SET acknowledged = 1 WHERE id = :id")
    suspend fun acknowledgeConflict(id: Long)
}
