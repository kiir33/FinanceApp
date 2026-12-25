package com.example.financeapp.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.financeapp.database.entities.AppSettings

@Dao
interface AppSettingsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSetting(setting: AppSettings)

    @Query("SELECT value FROM app_settings WHERE key = :key LIMIT 1")
    suspend fun getSettingValue(key: String): String?

    @Query("DELETE FROM app_settings WHERE key = :key")
    suspend fun deleteSetting(key: String)

    @Query("SELECT * FROM app_settings")
    suspend fun getAllSettings(): List<AppSettings>

    /**
     * Last successful sync timestamp (epoch ms). Stored in the app_settings key/value table
     * under the key `last_synced_at`. Returns null if no sync has occurred yet.
     */
    @Query("SELECT CAST(value AS INTEGER) FROM app_settings WHERE key = 'last_synced_at' LIMIT 1")
    suspend fun getLastSyncedAt(): Long?

    @Query("INSERT OR REPLACE INTO app_settings (key, value) VALUES ('last_synced_at', :value)")
    suspend fun setLastSyncedAt(value: Long)
}