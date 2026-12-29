package com.aaalarm.light

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Fires scheduled Yeelight bulb tasks reliably even while the device sleeps.
 * Hardware-timed transitions (`start_cf` / `smooth`) run inside the bulbs themselves so the
 * receiver finishes quickly inside `goAsync()` with a short partial WakeLock.
 */
@AndroidEntryPoint
class LightScheduleReceiver : BroadcastReceiver() {

    @Inject
    lateinit var scheduleRepository: LightScheduleRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != LightScheduleScheduler.ACTION_EXECUTE_LIGHT_SCHEDULE) return
        val scheduleId = intent.getLongExtra(LightScheduleScheduler.EXTRA_SCHEDULE_ID, -1L)
        if (scheduleId <= 0L) return

        val pendingResult = goAsync()
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "aaalarm:light_schedule_$scheduleId",
        )?.apply {
            setReferenceCounted(false)
            runCatching { acquire(9_000L) }
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_500L) {
                    val schedule = scheduleRepository.getById(scheduleId)
                    if (schedule != null && schedule.isEnabled) {
                        scheduleRepository.executeSchedule(schedule, triggeredByAlarm = true)
                    }
                }
            } finally {
                runCatching {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                }
                pendingResult.finish()
            }
        }
    }
}
