package com.example.financeapp.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.financeapp.database.entities.SyncOutboxEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncOutboxDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEntry(entry: SyncOutboxEntry): Long

    /**
     * All outbox rows that have not yet been acknowledged by the server.
     * (The outbox itself has no `synced` column: a row is pending until removed after ACK.)
     */
    @Query("SELECT * FROM sync_outbox ORDER BY id ASC")
    fun getUnsyncedChanges(): Flow<List<SyncOutboxEntry>>

    @Query("UPDATE sync_outbox SET public_id = :publicId WHERE local_temp_id = :localTempId")
    suspend fun markSynced(localTempId: String, publicId: String)

    @Query("UPDATE sync_outbox SET attempts = attempts + 1 WHERE id = :id")
    suspend fun incrementAttempts(id: Long)

    @Query("DELETE FROM sync_outbox WHERE id = :id")
    suspend fun deleteEntry(id: Long)

    @Query("SELECT * FROM sync_outbox ORDER BY id ASC")
    fun getAllEntries(): Flow<List<SyncOutboxEntry>>
}
