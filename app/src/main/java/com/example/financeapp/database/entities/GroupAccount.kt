package com.example.financeapp.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "group_accounts")
data class GroupAccount(
    @PrimaryKey val id: Long = 1,     // Fixed single row ID
    val name: String = "Group Treasury",
    val cashBalance: Double = 0.0,    // Cash on hand in treasury box
    val bankBalance: Double = 0.0,    // Balance in commercial bank account
    val bankName: String = "",
    val bankAccountNumber: String = "",
    val lastUpdated: Long = System.currentTimeMillis(),
    // --- Sync fields (Phase 1, issue #67) ---
    @ColumnInfo(name = "public_id") val publicId: String? = null,
    @ColumnInfo(name = "local_temp_id") val localTempId: String? = null,
    @ColumnInfo(name = "synced") val synced: Boolean = false,
    @ColumnInfo(name = "client_updated_at") val clientUpdatedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "lock_version") val lockVersion: Int = 0
)
