package com.aaalarm.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aaalarm.data.AlarmRepository
import com.aaalarm.data.SleepRepository
import com.aaalarm.light.LightScheduleRepository
import com.aaalarm.sleep.SleepApiManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Restores active Room alarms, scheduled Yeelight bulb tasks, Google Sleep API registration,
 * and WorkManager wind-down reminder after device reboot, time/timezone shifts, or exact-alarm
 * permission changes.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject
    lateinit var alarmRepository: AlarmRepository

    @Inject
    lateinit var lightScheduleRepository: LightScheduleRepository

    @Inject
    lateinit var sleepRepository: SleepRepository

    @Inject
    lateinit var sleepApiManager: SleepApiManager

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val supported = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
        if (action !in supported) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                alarmRepository.rescheduleAllEnabled()
                lightScheduleRepository.rescheduleAllEnabled()
                sleepApiManager.registerIfPermitted()
                val primary = alarmRepository.getAlarmById()
                sleepRepository.evaluateCoach(
                    targetWakeMinutes = primary.wakeMinutes,
                    targetBedtimeMinutes = primary.bedtimeMinutes,
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
