package com.aaalarm.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LightScheduleDao {

    @Query("SELECT * FROM light_schedules ORDER BY timeMinutes ASC, id ASC")
    fun observeAll(): Flow<List<LightScheduleEntity>>

    @Query("SELECT * FROM light_schedules ORDER BY timeMinutes ASC, id ASC")
    suspend fun getAll(): List<LightScheduleEntity>

    @Query("SELECT * FROM light_schedules WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): LightScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LightScheduleEntity): Long

    @Query("DELETE FROM light_schedules WHERE id = :id")
    suspend fun deleteById(id: Long)
}
