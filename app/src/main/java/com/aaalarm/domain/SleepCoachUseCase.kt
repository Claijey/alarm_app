package com.aaalarm.domain

import com.aaalarm.model.DailySleepRecord
import com.aaalarm.model.FALL_ASLEEP_BUFFER_MINUTES
import com.aaalarm.model.MINUTES_PER_DAY
import com.aaalarm.model.SLEEP_CYCLE_MINUTES
import com.aaalarm.model.SleepCoachRecommendation
import com.aaalarm.model.WeeklySleepSummary
import com.aaalarm.model.buildBedtimeRecommendations
import com.aaalarm.model.normalizeMinutes
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class SleepCoachOutput(
    val summary: WeeklySleepSummary,
    val recommendation: SleepCoachRecommendation,
)

/**
 * Pure, deterministic Circadian Sleep Coach engine:
 * 1. Computes 7-day average sleep duration, midnight-safe average bedtime/wake time,
 *    and Circadian Consistency Score (0..100).
 * 2. Calculates ideal 90-minute cycle bedtime (+15 min fall-asleep latency) from target wake time.
 * 3. Applies gradual bedtime coaching: if current average bedtime is >45 minutes later than ideal,
 *    pulls bedtime earlier by 15-30 minutes per 3-day adaptation block without overshooting ideal.
 * 4. Computes the calm wind-down notification time (45 minutes prior to coached bedtime).
 */
@Singleton
class SleepCoachUseCase @Inject constructor() {

    fun evaluate(
        recentSessions: List<DailySleepRecord>,
        targetWakeMinutes: Int,
        targetBedtimeMinutes: Int,
        preferredCycles: Int = 5,
        fallAsleepLatencyMinutes: Int = FALL_ASLEEP_BUFFER_MINUTES,
        daysSinceShiftStart: Int = 0,
        dateRangeLabel: String = "SON 7 GÜN",
    ): SleepCoachOutput {
        val window = recentSessions.takeLast(7)
        val safeCycles = preferredCycles.coerceIn(3, 7)

        val avgDuration: Int? = if (window.isNotEmpty()) {
            window.map { it.durationMinutes }.average().roundToInt()
        } else {
            null
        }

        val bedtimeOffsets = window.map { toOvernightOffset(it.bedtimeMinutes) }
        val wakeOffsets = window.map { toOvernightOffset(it.wakeMinutes) }

        val avgBedtimeOffset: Double? = if (bedtimeOffsets.isNotEmpty()) {
            bedtimeOffsets.average()
        } else {
            null
        }
        val avgWakeOffset: Double? = if (wakeOffsets.isNotEmpty()) {
            wakeOffsets.average()
        } else {
            null
        }

        val avgBedtimeMinutes: Int? = avgBedtimeOffset?.let { fromOvernightOffset(it.roundToInt()) }
        val avgWakeMinutes: Int? = avgWakeOffset?.let { fromOvernightOffset(it.roundToInt()) }

        val deviationMinutes = computeCombinedDeviation(bedtimeOffsets, wakeOffsets)
        val consistencyScore = computeConsistencyScore(window.size, deviationMinutes)
        val consistencyStatus = resolveConsistencyStatus(window.size, consistencyScore)

        val ratings = window.mapNotNull { it.morningRating }
        val avgRating = if (ratings.isNotEmpty()) ratings.average().toFloat() else null

        val recommendation = buildRecommendation(
            targetWakeMinutes = targetWakeMinutes,
            preferredCycles = safeCycles,
            fallAsleepLatencyMinutes = fallAsleepLatencyMinutes,
            averageBedtimeOffset = avgBedtimeOffset,
            daysSinceShiftStart = daysSinceShiftStart,
        )

        val summary = WeeklySleepSummary(
            dateRangeLabel = dateRangeLabel,
            consistencyScore = consistencyScore,
            consistencyStatus = consistencyStatus,
            averageBedtimeMinutes = avgBedtimeMinutes,
            averageWakeMinutes = avgWakeMinutes,
            averageDurationMinutes = avgDuration,
            deviationMinutes = deviationMinutes,
            targetBedtimeMinutes = targetBedtimeMinutes,
            targetWakeMinutes = targetWakeMinutes,
            records = window,
            averageMorningRating = avgRating,
        )

        return SleepCoachOutput(
            summary = summary,
            recommendation = recommendation,
        )
    }

    fun calculateIdealBedtimeMinutes(
        targetWakeMinutes: Int,
        cycles: Int = 5,
        fallAsleepLatencyMinutes: Int = FALL_ASLEEP_BUFFER_MINUTES,
    ): Int {
        val sleepMinutes = cycles * SLEEP_CYCLE_MINUTES
        return normalizeMinutes(targetWakeMinutes - sleepMinutes - fallAsleepLatencyMinutes)
    }

    fun calculateWindDownNotificationMinutes(coachedBedtimeMinutes: Int): Int =
        normalizeMinutes(coachedBedtimeMinutes - WIND_DOWN_LEAD_MINUTES)

    private fun buildRecommendation(
        targetWakeMinutes: Int,
        preferredCycles: Int,
        fallAsleepLatencyMinutes: Int,
        averageBedtimeOffset: Double?,
        daysSinceShiftStart: Int,
    ): SleepCoachRecommendation {
        val targetSleepMinutes = preferredCycles * SLEEP_CYCLE_MINUTES
        val idealBedtimeMinutes = calculateIdealBedtimeMinutes(
            targetWakeMinutes = targetWakeMinutes,
            cycles = preferredCycles,
            fallAsleepLatencyMinutes = fallAsleepLatencyMinutes,
        )
        val idealOffset = toOvernightOffset(idealBedtimeMinutes)
        val cycleOptions = buildBedtimeRecommendations(targetWakeMinutes, fallAsleepLatencyMinutes)

        if (averageBedtimeOffset == null) {
            return SleepCoachRecommendation(
                idealBedtimeMinutes = idealBedtimeMinutes,
                coachedBedtimeMinutes = idealBedtimeMinutes,
                windDownNotificationMinutes = calculateWindDownNotificationMinutes(idealBedtimeMinutes),
                targetCycles = preferredCycles,
                targetSleepMinutes = targetSleepMinutes,
                isGradualShiftActive = false,
                shiftStepMinutes = 0,
                latenessFromIdealMinutes = 0,
                cycleOptions = cycleOptions,
            )
        }

        val latenessMinutes = (averageBedtimeOffset - idealOffset).roundToInt()

        // Gradual shift rule: only engage when current average bedtime is >45 min later than ideal
        if (latenessMinutes <= GRADUAL_SHIFT_THRESHOLD_MINUTES) {
            return SleepCoachRecommendation(
                idealBedtimeMinutes = idealBedtimeMinutes,
                coachedBedtimeMinutes = idealBedtimeMinutes,
                windDownNotificationMinutes = calculateWindDownNotificationMinutes(idealBedtimeMinutes),
                targetCycles = preferredCycles,
                targetSleepMinutes = targetSleepMinutes,
                isGradualShiftActive = false,
                shiftStepMinutes = 0,
                latenessFromIdealMinutes = latenessMinutes.coerceAtLeast(0),
                cycleOptions = cycleOptions,
            )
        }

        // Step size in 15..30 min every 3-4 days proportional to how late the current habit is
        val stepMinutes = when {
            latenessMinutes <= 75 -> 15
            latenessMinutes <= 120 -> 20
            else -> 30
        }

        val blockNumber = (daysSinceShiftStart.coerceAtLeast(0) / SHIFT_CADENCE_DAYS) + 1
        val totalPullEarlier = (stepMinutes * blockNumber).coerceAtMost(latenessMinutes)
        val coachedOffset = averageBedtimeOffset.roundToInt() - totalPullEarlier
        val coachedBedtimeMinutes = fromOvernightOffset(coachedOffset)

        val stillShifting = coachedOffset > idealOffset

        return SleepCoachRecommendation(
            idealBedtimeMinutes = idealBedtimeMinutes,
            coachedBedtimeMinutes = coachedBedtimeMinutes,
            windDownNotificationMinutes = calculateWindDownNotificationMinutes(coachedBedtimeMinutes),
            targetCycles = preferredCycles,
            targetSleepMinutes = targetSleepMinutes,
            isGradualShiftActive = stillShifting,
            shiftStepMinutes = if (stillShifting) stepMinutes else 0,
            latenessFromIdealMinutes = latenessMinutes,
            cycleOptions = cycleOptions,
        )
    }

    private fun computeCombinedDeviation(
        bedtimeOffsets: List<Int>,
        wakeOffsets: List<Int>,
    ): Int {
        if (bedtimeOffsets.size < 2 || wakeOffsets.size < 2) return 0
        val bedStd = stdDev(bedtimeOffsets)
        val wakeStd = stdDev(wakeOffsets)
        return ((bedStd + wakeStd) / 2.0).roundToInt()
    }

    private fun computeConsistencyScore(sessionCount: Int, combinedDeviationMinutes: Int): Int {
        if (sessionCount == 0) return 0
        if (sessionCount == 1) return 100
        return (100.0 - combinedDeviationMinutes * 0.9).roundToInt().coerceIn(0, 100)
    }

    private fun resolveConsistencyStatus(sessionCount: Int, score: Int): String = when {
        sessionCount == 0 -> "Veri Bekleniyor"
        sessionCount == 1 -> "Başlangıç Kaydı"
        score >= 90 -> "Mükemmel Ritim"
        score >= 75 -> "Dengeli Ritim"
        score >= 55 -> "Gelişebilir"
        else -> "Düzensiz Ritim"
    }

    private fun stdDev(values: List<Int>): Double {
        if (values.size < 2) return 0.0
        val mean = values.average()
        val variance = values.sumOf { (it - mean).pow(2) } / values.size.toDouble()
        return sqrt(variance)
    }

    companion object {
        const val GRADUAL_SHIFT_THRESHOLD_MINUTES = 45
        const val SHIFT_CADENCE_DAYS = 3
        const val WIND_DOWN_LEAD_MINUTES = 45

        /**
         * Maps 24h clock minutes (0..1439) to continuous overnight offset around midnight:
         * 18:00..23:59 -> -360..-1, 00:00..17:59 -> 0..1079.
         */
        fun toOvernightOffset(clockMinutes: Int): Int {
            val norm = normalizeMinutes(clockMinutes)
            return if (norm >= 18 * 60) norm - MINUTES_PER_DAY else norm
        }

        fun fromOvernightOffset(offsetMinutes: Int): Int = normalizeMinutes(offsetMinutes)
    }
}
