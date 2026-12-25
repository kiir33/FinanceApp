package com.example.financeapp.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Local outbox of pending sync operations uploaded to Rails.
 *
 * Each row represents one create/update/delete operation for a record that has not yet
 * been acknowledged by the server. Rows are removed once the server acknowledges them.
 */
@Entity(tableName = "sync_outbox")
data class SyncOutboxEntry(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "record_type")
    val recordType: String, // e.g. "client", "loan", "savings_transaction"

    @ColumnInfo(name = "local_temp_id")
    val localTempId: String? = null, // Client-generated temp UUID for new unsynced records.

    @ColumnInfo(name = "public_id")
    val publicId: String? = null, // Server-assigned ID after sync (nullable until then).

    @ColumnInfo(name = "payload")
    val payload: String, // Full record data as JSON.

    @ColumnInfo(name = "op")
    val op: String, // "create", "update" or "delete"

    @ColumnInfo(name = "client_updated_at")
    val clientUpdatedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "attempts")
    val attempts: Int = 0 // Retry count for failed uploads.
)
