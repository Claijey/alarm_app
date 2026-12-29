package com.aaalarm.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AlarmEntity::class,
        SleepSessionEntity::class,
        LightScheduleEntity::class,
    ],
    version = 7,
    exportSchema = false,
)
abstract class AAALarmDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun sleepSessionDao(): SleepSessionDao
    abstract fun lightScheduleDao(): LightScheduleDao

    companion object {
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `light_schedules` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `label` TEXT NOT NULL,
                        `timeMinutes` INTEGER NOT NULL,
                        `repeatDaysMask` INTEGER NOT NULL,
                        `targetBulbIdsCsv` TEXT NOT NULL,
                        `actionTypeName` TEXT NOT NULL,
                        `targetBrightness` INTEGER NOT NULL,
                        `targetColorTemp` INTEGER NOT NULL,
                        `transitionMinutes` INTEGER NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `nextTriggerAtMillis` INTEGER NOT NULL,
                        `lastRunAtMillis` INTEGER NOT NULL,
                        `lastRunStatus` TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}
