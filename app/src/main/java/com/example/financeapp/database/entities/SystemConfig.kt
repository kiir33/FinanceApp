package com.example.financeapp.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Persisted system / savings / loan configs delivered via delta sync.
 *
 * Columns mirror the backend `system_configs` table so config changes flow through
 * `GET /api/v1/sync?since=` like any other record type.
 */
@Entity(tableName = "system_configs")
data class SystemConfig(
    @PrimaryKey
    @ColumnInfo(name = "config_key")
    val configKey: String,

    @ColumnInfo(name = "config_value")
    val configValue: String,

    @ColumnInfo(name = "config_type")
    val configType: String, // "savings" or "loan" -- used for grouping and UI filtering.

    @ColumnInfo(name = "description")
    val description: String = "",

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "lock_version")
    val lockVersion: Int = 0,

    @ColumnInfo(name = "synced")
    val synced: Boolean = false
)
