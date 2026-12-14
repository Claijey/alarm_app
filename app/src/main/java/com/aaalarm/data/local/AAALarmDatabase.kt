package com.aaalarm.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        AlarmEntity::class,
        SleepSessionEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class AAALarmDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun sleepSessionDao(): SleepSessionDao
}
