package com.aaalarm.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.aaalarm.model.PRIMARY_ALARM_ID
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {

    @Query("SELECT * FROM alarms WHERE id = :id LIMIT 1")
    fun observeAlarm(id: Long = PRIMARY_ALARM_ID): Flow<AlarmEntity?>

    @Query("SELECT * FROM alarms ORDER BY id ASC")
    fun observeAllAlarms(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms WHERE id = :id LIMIT 1")
    suspend fun getAlarmById(id: Long = PRIMARY_ALARM_ID): AlarmEntity?

    @Query("SELECT * FROM alarms WHERE isEnabled = 1")
    suspend fun getEnabledAlarms(): List<AlarmEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(alarm: AlarmEntity): Long

    @Query("UPDATE alarms SET isEnabled = :enabled, nextTriggerAtMillis = :nextTriggerAtMillis WHERE id = :id")
    suspend fun updateEnabled(id: Long, enabled: Boolean, nextTriggerAtMillis: Long)
}
