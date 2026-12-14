package com.aaalarm.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.aaalarm.MainActivity
import com.aaalarm.model.AlarmSchedule
import com.aaalarm.model.SoundProfile
import com.aaalarm.model.Weekday
import com.aaalarm.model.normalizeMinutes
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

data class ScheduledTimes(
    val alarmTriggerAtMillis: Long,
    val dawnTriggerAtMillis: Long?,
    val scheduledExact: Boolean,
)

/**
 * Schedules exact, Doze-Mode-exempt alarms, pre-alarm dawn simulations, snooze,
 * and 5-minute post-dismiss Wake-Up Checks using AlarmManager.setAlarmClock().
 */
@Singleton
class AlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alarmManager: AlarmManager,
) {

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun computeNextAlarmTriggerMillis(
        wakeMinutes: Int,
        repeatDays: Set<Weekday>,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): Long {
        val norm = normalizeMinutes(wakeMinutes)
        val hour = norm / 60
        val minute = norm % 60

        val todayCandidate = now
            .withHour(hour)
            .withMinute(minute)
            .withSecond(0)
            .withNano(0)

        if (repeatDays.isEmpty()) {
            val target = if (todayCandidate.isAfter(now)) todayCandidate else todayCandidate.plusDays(1)
            return target.toInstant().toEpochMilli()
        }

        val allowedDays = repeatDays.map { it.javaDayOfWeek }.toSet()
        for (offset in 0L..7L) {
            val candidate = todayCandidate.plusDays(offset)
            if (candidate.dayOfWeek in allowedDays && candidate.isAfter(now)) {
                return candidate.toInstant().toEpochMilli()
            }
        }
        return todayCandidate.plusDays(1).toInstant().toEpochMilli()
    }

    fun schedule(schedule: AlarmSchedule): ScheduledTimes? {
        cancel(schedule.id)
        if (!schedule.isEnabled) return null

        val nowMillis = System.currentTimeMillis()
        val alarmTriggerMillis = computeNextAlarmTriggerMillis(
            wakeMinutes = schedule.wakeMinutes,
            repeatDays = schedule.repeatDays,
        )

        val dawnLeadMillis = schedule.dawnDuration.minutes * 60_000L
        val dawnTriggerMillis: Long? = if (dawnLeadMillis > 0L) {
            val idealDawnStart = alarmTriggerMillis - dawnLeadMillis
            val remaining = alarmTriggerMillis - nowMillis
            when {
                idealDawnStart > nowMillis + 5_000L -> idealDawnStart
                // Short-lead test support (e.g. alarm set 2 min from now with 15 min dawn):
                remaining > 35_000L -> nowMillis + minOf(20_000L, remaining / 3L)
                else -> null
            }
        } else {
            null
        }

        if (!canScheduleExactAlarms()) {
            return ScheduledTimes(
                alarmTriggerAtMillis = alarmTriggerMillis,
                dawnTriggerAtMillis = dawnTriggerMillis,
                scheduledExact = false,
            )
        }

        val showIntent = buildShowIntent()

        if (dawnTriggerMillis != null) {
            val dawnPendingIntent = buildAlarmPendingIntent(
                alarmId = schedule.id,
                requestCode = dawnRequestCode(schedule.id),
                action = AlarmConstants.ACTION_START_DAWN,
                wakeMinutes = schedule.wakeMinutes,
                dawnStartMillis = dawnTriggerMillis,
                alarmTriggerMillis = alarmTriggerMillis,
                soundProfile = schedule.soundProfile,
                customSoundUri = schedule.customSoundUri,
                progressiveVibration = schedule.progressiveVibration,
                isSnooze = false,
            )
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(dawnTriggerMillis, showIntent),
                dawnPendingIntent,
            )
        }

        val alarmPendingIntent = buildAlarmPendingIntent(
            alarmId = schedule.id,
            requestCode = mainRequestCode(schedule.id),
            action = AlarmConstants.ACTION_TRIGGER_ALARM,
            wakeMinutes = schedule.wakeMinutes,
            dawnStartMillis = dawnTriggerMillis ?: alarmTriggerMillis,
            alarmTriggerMillis = alarmTriggerMillis,
            soundProfile = schedule.soundProfile,
            customSoundUri = schedule.customSoundUri,
            progressiveVibration = schedule.progressiveVibration,
            isSnooze = false,
        )
        alarmManager.setAlarmClock(
            AlarmManager.AlarmClockInfo(alarmTriggerMillis, showIntent),
            alarmPendingIntent,
        )

        return ScheduledTimes(
            alarmTriggerAtMillis = alarmTriggerMillis,
            dawnTriggerAtMillis = dawnTriggerMillis,
            scheduledExact = true,
        )
    }

    fun scheduleSnooze(
        alarmId: Long,
        wakeMinutes: Int,
        soundProfile: SoundProfile,
        customSoundUri: String?,
        progressiveVibration: Boolean,
        snoozeMinutes: Int = AlarmConstants.SNOOZE_DURATION_MINUTES,
    ) {
        if (!canScheduleExactAlarms()) return
        val triggerMillis = System.currentTimeMillis() + snoozeMinutes * 60_000L
        val pendingIntent = buildAlarmPendingIntent(
            alarmId = alarmId,
            requestCode = snoozeRequestCode(alarmId),
            action = AlarmConstants.ACTION_TRIGGER_ALARM,
            wakeMinutes = wakeMinutes,
            dawnStartMillis = triggerMillis,
            alarmTriggerMillis = triggerMillis,
            soundProfile = soundProfile,
            customSoundUri = customSoundUri,
            progressiveVibration = progressiveVibration,
            isSnooze = true,
        )
        alarmManager.setAlarmClock(
            AlarmManager.AlarmClockInfo(triggerMillis, buildShowIntent()),
            pendingIntent,
        )
    }

    /**
     * Schedules the 5-minute post-dismiss Wake-Up Check.
     * If the user does not confirm "Ayaktayım" within 30 seconds, the alarm restarts.
     */
    fun scheduleWakeUpCheck(
        schedule: AlarmSchedule,
        delayMillis: Long = AlarmConstants.WAKE_UP_CHECK_DELAY_MS,
    ) {
        if (!canScheduleExactAlarms()) return
        val triggerMillis = System.currentTimeMillis() + delayMillis
        val pendingIntent = buildAlarmPendingIntent(
            alarmId = schedule.id,
            requestCode = wakeUpCheckRequestCode(schedule.id),
            action = AlarmConstants.ACTION_WAKE_UP_CHECK,
            wakeMinutes = schedule.wakeMinutes,
            dawnStartMillis = triggerMillis,
            alarmTriggerMillis = triggerMillis,
            soundProfile = schedule.soundProfile,
            customSoundUri = schedule.customSoundUri,
            progressiveVibration = schedule.progressiveVibration,
            isSnooze = false,
        )
        alarmManager.setAlarmClock(
            AlarmManager.AlarmClockInfo(triggerMillis, buildShowIntent()),
            pendingIntent,
        )
    }

    fun cancelWakeUpCheck(alarmId: Long) {
        cancelRequestCode(wakeUpCheckRequestCode(alarmId), AlarmConstants.ACTION_WAKE_UP_CHECK)
    }

    fun cancel(alarmId: Long) {
        cancelRequestCode(mainRequestCode(alarmId), AlarmConstants.ACTION_TRIGGER_ALARM)
        cancelRequestCode(dawnRequestCode(alarmId), AlarmConstants.ACTION_START_DAWN)
        cancelRequestCode(snoozeRequestCode(alarmId), AlarmConstants.ACTION_TRIGGER_ALARM)
    }

    private fun cancelRequestCode(requestCode: Int, action: String) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = action
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    private fun buildShowIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            100,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildAlarmPendingIntent(
        alarmId: Long,
        requestCode: Int,
        action: String,
        wakeMinutes: Int,
        dawnStartMillis: Long,
        alarmTriggerMillis: Long,
        soundProfile: SoundProfile,
        customSoundUri: String?,
        progressiveVibration: Boolean,
        isSnooze: Boolean,
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = action
            putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmConstants.EXTRA_WAKE_MINUTES, wakeMinutes)
            putExtra(AlarmConstants.EXTRA_DAWN_START_MILLIS, dawnStartMillis)
            putExtra(AlarmConstants.EXTRA_ALARM_TRIGGER_MILLIS, alarmTriggerMillis)
            putExtra(AlarmConstants.EXTRA_SOUND_PROFILE, soundProfile.name)
            putExtra(AlarmConstants.EXTRA_CUSTOM_SOUND_URI, customSoundUri)
            putExtra(AlarmConstants.EXTRA_PROGRESSIVE_VIBRATION, progressiveVibration)
            putExtra(AlarmConstants.EXTRA_IS_SNOOZE, isSnooze)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun mainRequestCode(alarmId: Long): Int = (alarmId * 10L + 1L).toInt()
    private fun dawnRequestCode(alarmId: Long): Int = (alarmId * 10L + 2L).toInt()
    private fun snoozeRequestCode(alarmId: Long): Int = (alarmId * 10L + 3L).toInt()
    private fun wakeUpCheckRequestCode(alarmId: Long): Int = (alarmId * 10L + 4L).toInt()
}
