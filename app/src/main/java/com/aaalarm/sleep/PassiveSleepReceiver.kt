package com.aaalarm.sleep

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.aaalarm.data.AlarmRepository
import com.aaalarm.data.SleepRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalTime
import javax.inject.Inject

/**
 * Ultra-light battery-friendly fallback sleep tracker:
 * - Zero continuous sensors, zero microphone, zero background timers.
 * - Records the last screen lock / power-connected event during 21:00–04:00 as bedtime candidate.
 * - Finalizes wake time on first morning unlock (04:30–12:00) or morning alarm dismissal.
 */
@AndroidEntryPoint
class PassiveSleepReceiver : BroadcastReceiver() {

    @Inject
    lateinit var passiveStateStore: PassiveSleepStateStore

    @Inject
    lateinit var sleepRepository: SleepRepository

    @Inject
    lateinit var alarmRepository: AlarmRepository

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val nowTime = LocalTime.now()
        val nowMinutes = nowTime.hour * 60 + nowTime.minute

        when (action) {
            Intent.ACTION_SCREEN_OFF, Intent.ACTION_POWER_CONNECTED -> {
                // Night bedtime window: 21:00..23:59 or 00:00..04:00
                val isNightWindow = nowMinutes >= 21 * 60 || nowMinutes <= 4 * 60
                if (isNightWindow) {
                    val charging = isDeviceCharging(context)
                    passiveStateStore.recordNightScreenOff(
                        epochMillis = System.currentTimeMillis(),
                        isCharging = charging,
                    )
                }
            }

            Intent.ACTION_USER_PRESENT -> {
                // Morning wake window: 04:30..12:00
                val isMorningWindow = nowMinutes in (4 * 60 + 30)..(12 * 60)
                if (isMorningWindow && passiveStateStore.getLastNightLockMillis() > 0L) {
                    val pendingResult = goAsync()
                    val wakeMillis = System.currentTimeMillis()
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            sleepRepository.recordPassiveFallbackWake(wakeMillis)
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
        }
    }

    private fun isDeviceCharging(context: Context): Boolean {
        val batteryStatus = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val plugged = batteryStatus?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        return plugged != 0
    }
}
