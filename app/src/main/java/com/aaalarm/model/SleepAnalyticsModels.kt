package com.aaalarm.model

import androidx.compose.runtime.Immutable

enum class SleepTrackingSource(val label: String) {
    SLEEP_API("Google Sleep API"),
    PASSIVE_FALLBACK("Pasif Ekran & Şarj"),
    MANUAL("Manuel"),
}

@Immutable
data class DailySleepRecord(
    val dateKey: String,
    val dayShort: String,
    val dayFull: String,
    val bedtimeMinutes: Int, // 0..1439 (e.g., 23:25 = 1405, 00:15 = 15)
    val wakeMinutes: Int,    // 0..1439 (e.g., 07:00 = 420)
    val durationMinutes: Int = computeDurationMinutes(bedtimeMinutes, wakeMinutes),
    val source: SleepTrackingSource = SleepTrackingSource.PASSIVE_FALLBACK,
    val morningRating: Int? = null, // 1..5 ("Nasıl uyandın?")
) {
    val completedCycles: Int
        get() = (durationMinutes + SLEEP_CYCLE_MINUTES / 2) / SLEEP_CYCLE_MINUTES
}

@Immutable
data class SleepCoachRecommendation(
    val idealBedtimeMinutes: Int,
    val coachedBedtimeMinutes: Int,
    val windDownNotificationMinutes: Int, // 45 minutes before coachedBedtimeMinutes
    val targetCycles: Int,
    val targetSleepMinutes: Int,
    val isGradualShiftActive: Boolean,
    val shiftStepMinutes: Int,
    val latenessFromIdealMinutes: Int,
    val cycleOptions: List<BedtimeRecommendation>,
)

@Immutable
data class WeeklySleepSummary(
    val dateRangeLabel: String,
    val consistencyScore: Int,
    val consistencyStatus: String,
    val averageBedtimeMinutes: Int?,
    val averageWakeMinutes: Int?,
    val averageDurationMinutes: Int?,
    val deviationMinutes: Int,
    val targetBedtimeMinutes: Int,
    val targetWakeMinutes: Int,
    val records: List<DailySleepRecord>,
    val averageMorningRating: Float? = null,
)
