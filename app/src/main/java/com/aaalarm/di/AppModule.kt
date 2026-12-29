package com.aaalarm.di

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import com.aaalarm.data.local.AAALarmDatabase
import com.aaalarm.data.local.AlarmDao
import com.aaalarm.data.local.LightScheduleDao
import com.aaalarm.data.local.SleepSessionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AAALarmDatabase =
        Room.databaseBuilder(
            context,
            AAALarmDatabase::class.java,
            "aaalarm.db",
        )
            .addMigrations(AAALarmDatabase.MIGRATION_6_7)
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    @Singleton
    fun provideAlarmDao(database: AAALarmDatabase): AlarmDao = database.alarmDao()

    @Provides
    @Singleton
    fun provideSleepSessionDao(database: AAALarmDatabase): SleepSessionDao =
        database.sleepSessionDao()

    @Provides
    @Singleton
    fun provideLightScheduleDao(database: AAALarmDatabase): LightScheduleDao =
        database.lightScheduleDao()

    @Provides
    @Singleton
    fun provideAlarmManager(@ApplicationContext context: Context): AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
}
