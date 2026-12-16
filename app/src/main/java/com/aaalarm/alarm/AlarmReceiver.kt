package com.aaalarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * Receives AlarmManager.setAlarmClock() broadcasts for Dawn Simulation, Pre-Wake Nature Sound,
 * Main Alarm, and 5-minute Wake-Up Check, immediately acquiring CPU & Screen WakeLocks and
 * elevating to AlarmForegroundService.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val supported = setOf(
            AlarmConstants.ACTION_START_DAWN,
            AlarmConstants.ACTION_START_PRE_WAKE_NATURE,
            AlarmConstants.ACTION_TRIGGER_ALARM,
            AlarmConstants.ACTION_WAKE_UP_CHECK,
        )
        if (action !in supported) return

        // Keep CPU awake across BroadcastReceiver -> ForegroundService handoff
        AlarmWakeLock.acquire(context)

        // Physically energize a turned-off locked screen for visual Dawn / Alarm / Wake-Up triggers
        if (action != AlarmConstants.ACTION_START_PRE_WAKE_NATURE) {
            AlarmWakeLock.acquireScreenWake(context)
        }

        val serviceIntent = Intent(context, AlarmForegroundService::class.java).apply {
            this.action = action
            putExtras(intent)
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }
}
