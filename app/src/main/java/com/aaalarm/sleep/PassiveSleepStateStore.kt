package com.aaalarm.sleep

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight SharedPreferences cache for passive bedtime heuristics (21:00-04:00 screen lock & charging)
 * and gradual bedtime-shift start tracking. Uses zero continuous sensors or background loops.
 */
@Singleton
class PassiveSleepStateStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("aaalarm_passive_sleep", Context.MODE_PRIVATE)

    fun recordNightScreenOff(epochMillis: Long, isCharging: Boolean) {
        prefs.edit()
            .putLong(KEY_LAST_NIGHT_LOCK_MILLIS, epochMillis)
            .putBoolean(KEY_LAST_NIGHT_CHARGING, isCharging)
            .apply()
    }

    fun getLastNightLockMillis(): Long = prefs.getLong(KEY_LAST_NIGHT_LOCK_MILLIS, 0L)

    fun wasLastNightCharging(): Boolean = prefs.getBoolean(KEY_LAST_NIGHT_CHARGING, false)

    fun clearNightLockCandidate() {
        prefs.edit()
            .remove(KEY_LAST_NIGHT_LOCK_MILLIS)
            .remove(KEY_LAST_NIGHT_CHARGING)
            .apply()
    }

    fun getOrInitDaysSinceShiftStart(today: LocalDate = LocalDate.now()): Int {
        val stored = prefs.getString(KEY_SHIFT_START_DATE, null)
        val startDate = stored?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (startDate == null) {
            prefs.edit().putString(KEY_SHIFT_START_DATE, today.toString()).apply()
            return 0
        }
        return ChronoUnit.DAYS.between(startDate, today).toInt().coerceAtLeast(0)
    }

    fun resetShiftStartDate(today: LocalDate = LocalDate.now()) {
        prefs.edit().putString(KEY_SHIFT_START_DATE, today.toString()).apply()
    }

    companion object {
        private const val KEY_LAST_NIGHT_LOCK_MILLIS = "last_night_lock_millis"
        private const val KEY_LAST_NIGHT_CHARGING = "last_night_charging"
        private const val KEY_SHIFT_START_DATE = "shift_start_date"
    }
}
