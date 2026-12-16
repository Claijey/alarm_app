package com.aaalarm.data

import com.aaalarm.alarm.AlarmScheduler
import com.aaalarm.alarm.ScheduledTimes
import com.aaalarm.data.local.AlarmDao
import com.aaalarm.data.local.AlarmEntity
import com.aaalarm.model.AlarmSchedule
import com.aaalarm.model.DEFAULT_STEP_MISSION_TARGET
import com.aaalarm.model.DawnDurationOption
import com.aaalarm.model.MissionType
import com.aaalarm.model.PRIMARY_ALARM_ID
import com.aaalarm.model.SoundProfile
import com.aaalarm.model.Weekday
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlarmRepository @Inject constructor(
    private val alarmDao: AlarmDao,
    private val alarmScheduler: AlarmScheduler,
    private val sleepRepository: SleepRepository,
) {
    private val defaultSchedule = AlarmSchedule(
        id = PRIMARY_ALARM_ID,
        bedtimeMinutes = 23 * 60 + 30, // 23:30
        wakeMinutes = 7 * 60,          // 07:00
        isEnabled = true,
        repeatDays = setOf(
            Weekday.MONDAY,
            Weekday.TUESDAY,
            Weekday.WEDNESDAY,
            Weekday.THURSDAY,
            Weekday.FRIDAY,
        ),
        dawnDuration = DawnDurationOption.FIFTEEN,
        soundProfile = SoundProfile.MORNING_PIANO,
        progressiveVibration = true,
        missionType = MissionType.STEP_COUNT,
        targetStepCount = DEFAULT_STEP_MISSION_TARGET,
        allowSnooze = false,
        wakeUpCheckEnabled = true,
    )

    fun observePrimaryAlarm(): Flow<AlarmSchedule> = alarmDao
        .observeAlarm(PRIMARY_ALARM_ID)
        .onStart { ensureDefaultSeeded() }
        .map { entity -> entity?.toDomain() ?: defaultSchedule }

    suspend fun getAlarmById(id: Long = PRIMARY_ALARM_ID): AlarmSchedule {
        ensureDefaultSeeded()
        return alarmDao.getAlarmById(id)?.toDomain() ?: defaultSchedule
    }

    suspend fun saveSchedule(schedule: AlarmSchedule): ScheduledTimes? {
        val scheduled = if (schedule.isEnabled) {
            alarmScheduler.schedule(schedule)
        } else {
            alarmScheduler.cancel(schedule.id)
            null
        }
        val persisted = schedule.copy(
            nextTriggerAtMillis = scheduled?.alarmTriggerAtMillis ?: 0L,
        )
        alarmDao.upsert(AlarmEntity.fromDomain(persisted))

        // Refresh coached 45-minute pre-bedtime WorkManager notification
        runCatching {
            sleepRepository.evaluateCoach(
                targetWakeMinutes = persisted.wakeMinutes,
                targetBedtimeMinutes = persisted.bedtimeMinutes,
            )
        }
        return scheduled
    }

    suspend fun toggleAlarm(id: Long = PRIMARY_ALARM_ID, enabled: Boolean): ScheduledTimes? {
        val current = alarmDao.getAlarmById(id)?.toDomain() ?: defaultSchedule
        val updated = current.copy(isEnabled = enabled)
        return saveSchedule(updated)
    }

    suspend fun onAlarmDismissed(alarmId: Long, scheduleWakeUpCheckIfEnabled: Boolean) {
        alarmScheduler.cancel(alarmId)
        val current = alarmDao.getAlarmById(alarmId)?.toDomain() ?: return

        // Record passive wake-up session if a valid night lock candidate exists (2h..15h)
        runCatching {
            sleepRepository.recordPassiveFallbackWake(System.currentTimeMillis())
        }

        if (scheduleWakeUpCheckIfEnabled && current.wakeUpCheckEnabled) {
            alarmScheduler.scheduleWakeUpCheck(current)
        }

        if (current.repeatDays.isEmpty()) {
            alarmDao.updateEnabled(id = alarmId, enabled = false, nextTriggerAtMillis = 0L)
        } else {
            val next = alarmScheduler.schedule(current.copy(isEnabled = true))
            alarmDao.updateEnabled(
                id = alarmId,
                enabled = true,
                nextTriggerAtMillis = next?.alarmTriggerAtMillis ?: 0L,
            )
        }
    }

    suspend fun rescheduleAllEnabled() {
        val enabledAlarms = alarmDao.getEnabledAlarms()
        for (entity in enabledAlarms) {
            val domain = entity.toDomain()
            val scheduled = alarmScheduler.schedule(domain)
            alarmDao.updateEnabled(
                id = domain.id,
                enabled = true,
                nextTriggerAtMillis = scheduled?.alarmTriggerAtMillis ?: 0L,
            )
        }
    }

    private suspend fun ensureDefaultSeeded() {
        if (alarmDao.getAlarmById(PRIMARY_ALARM_ID) == null) {
            val scheduled = alarmScheduler.schedule(defaultSchedule)
            val initial = defaultSchedule.copy(
                nextTriggerAtMillis = scheduled?.alarmTriggerAtMillis ?: 0L,
            )
            alarmDao.upsert(AlarmEntity.fromDomain(initial))
        }
    }
}
