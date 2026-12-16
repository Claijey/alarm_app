package com.aaalarm.alarm

import android.content.Context
import android.os.PowerManager

/**
 * Managed WakeLocks for Doze-safe alarm/dawn execution:
 * 1. Partial CPU WakeLock across BroadcastReceiver -> ForegroundService handoff and active session.
 * 2. Short-lived Screen WakeLock (SCREEN_BRIGHT_WAKE_LOCK | ACQUIRE_CAUSES_WAKEUP) to physically
 *    energize a locked/off display when Dawn Simulation or Alarm triggers, released once Activity is visible.
 */
object AlarmWakeLock {
    private const val CPU_TAG = "AAALarm:CpuWakeLock"
    private const val SCREEN_TAG = "AAALarm:ScreenWakeLock"
    private const val MAX_CPU_HOLD_MS = 45 * 60 * 1000L
    private const val MAX_SCREEN_WAKE_MS = 10_000L

    @Volatile
    private var cpuWakeLock: PowerManager.WakeLock? = null

    @Volatile
    private var screenWakeLock: PowerManager.WakeLock? = null

    @Synchronized
    fun acquire(context: Context, timeoutMs: Long = MAX_CPU_HOLD_MS) {
        if (cpuWakeLock?.isHeld == true) return
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        cpuWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, CPU_TAG).apply {
            setReferenceCounted(false)
            acquire(timeoutMs)
        }
    }

    /**
     * Physically wakes a turned-off locked screen so Dawn Simulation / Alarm Activity
     * appears and begins brightening immediately without manual user unlock.
     */
    @Suppress("DEPRECATION")
    @Synchronized
    fun acquireScreenWake(context: Context, timeoutMs: Long = MAX_SCREEN_WAKE_MS) {
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        runCatching {
            if (screenWakeLock?.isHeld == true) {
                screenWakeLock?.release()
            }
            screenWakeLock = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                SCREEN_TAG,
            ).apply {
                setReferenceCounted(false)
                acquire(timeoutMs)
            }
        }
    }

    @Synchronized
    fun releaseScreenWake() {
        runCatching {
            if (screenWakeLock?.isHeld == true) {
                screenWakeLock?.release()
            }
        }
        screenWakeLock = null
    }

    @Synchronized
    fun release() {
        releaseScreenWake()
        runCatching {
            if (cpuWakeLock?.isHeld == true) {
                cpuWakeLock?.release()
            }
        }
        cpuWakeLock = null
    }
}
