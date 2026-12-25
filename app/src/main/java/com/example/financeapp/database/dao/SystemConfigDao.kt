package com.example.financeapp.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.financeapp.database.entities.SystemConfig
import kotlinx.coroutines.flow.Flow

@Dao
interface SystemConfigDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConfig(config: SystemConfig)

    @Update
    suspend fun updateConfig(config: SystemConfig)

    @Query("SELECT * FROM system_configs")
    fun getAllConfigs(): Flow<List<SystemConfig>>

    @Query("SELECT * FROM system_configs WHERE config_key = :key LIMIT 1")
    suspend fun getConfigByKey(key: String): SystemConfig?

    @Query("SELECT * FROM system_configs WHERE config_type = :type")
    fun getConfigsByType(type: String): Flow<List<SystemConfig>>

    @Query("SELECT * FROM system_configs WHERE synced = 0")
    fun getUnsyncedConfigs(): Flow<List<SystemConfig>>

    @Query("DELETE FROM system_configs WHERE config_key = :key")
    suspend fun deleteConfig(key: String)
}
