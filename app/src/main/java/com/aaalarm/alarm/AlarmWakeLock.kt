package com.aaalarm.alarm

import android.content.Context
import android.os.PowerManager

/**
 * Managed partial WakeLock keeping CPU awake across BroadcastReceiver -> ForegroundService handoff
 * and during active dawn/alarm playback in Doze Mode.
 */
object AlarmWakeLock {
    private const val TAG = "AAALarm:WakeLock"
    private const val MAX_HOLD_MS = 45 * 60 * 1000L // 45-minute hard safety timeout

    @Volatile
    private var wakeLock: PowerManager.WakeLock? = null

    @Synchronized
    fun acquire(context: Context, timeoutMs: Long = MAX_HOLD_MS) {
        if (wakeLock?.isHeld == true) return
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, TAG).apply {
            setReferenceCounted(false)
            acquire(timeoutMs)
        }
    }

    @Synchronized
    fun release() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }
}
