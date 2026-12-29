package com.aaalarm.light

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.aaalarm.alarm.AlarmScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules Yeelight bulb tasks using AlarmManager with `setExactAndAllowWhileIdle`
 * (falling back cleanly to `setAndAllowWhileIdle` if exact-alarm permission is unavailable).
 */
@Singleton
class LightScheduleScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alarmManager: AlarmManager,
    private val alarmScheduler: AlarmScheduler,
) {

    fun schedule(schedule: LightSchedule): Long? {
        cancel(schedule.id)
        if (!schedule.isEnabled || schedule.id <= 0L) return null

        val triggerAtMillis = alarmScheduler.computeNextAlarmTriggerMillis(
            wakeMinutes = schedule.timeMinutes,
            repeatDays = schedule.repeatDays,
        )
        val pendingIntent = buildPendingIntent(schedule.id)

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent,
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent,
            )
        }
        return triggerAtMillis
    }

    fun cancel(scheduleId: Long) {
        if (scheduleId <= 0L) return
        alarmManager.cancel(buildPendingIntent(scheduleId))
    }

    private fun buildPendingIntent(scheduleId: Long): PendingIntent {
        val intent = Intent(context, LightScheduleReceiver::class.java).apply {
            action = ACTION_EXECUTE_LIGHT_SCHEDULE
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_BASE + scheduleId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val ACTION_EXECUTE_LIGHT_SCHEDULE = "com.aaalarm.action.EXECUTE_LIGHT_SCHEDULE"
        const val EXTRA_SCHEDULE_ID = "extra_light_schedule_id"
        private const val REQUEST_CODE_BASE = 40_000
    }
}
