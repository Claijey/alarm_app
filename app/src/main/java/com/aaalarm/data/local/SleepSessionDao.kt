package com.aaalarm.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SleepSessionDao {

    @Query("SELECT * FROM sleep_sessions ORDER BY dateKey DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int = 7): Flow<List<SleepSessionEntity>>

    @Query("SELECT * FROM sleep_sessions ORDER BY dateKey DESC LIMIT :limit")
    suspend fun getRecentSessions(limit: Int = 7): List<SleepSessionEntity>

    @Query("SELECT * FROM sleep_sessions WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getByDateKey(dateKey: String): SleepSessionEntity?

    @Query("SELECT * FROM sleep_sessions ORDER BY dateKey DESC LIMIT 1")
    fun observeLatestSession(): Flow<SleepSessionEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: SleepSessionEntity): Long

    @Query("UPDATE sleep_sessions SET morningRating = :rating WHERE dateKey = :dateKey")
    suspend fun updateMorningRating(dateKey: String, rating: Int)
}
