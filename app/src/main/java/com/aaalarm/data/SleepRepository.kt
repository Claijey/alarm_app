package com.aaalarm.data

import com.aaalarm.data.local.SleepSessionDao
import com.aaalarm.data.local.SleepSessionEntity
import com.aaalarm.domain.SleepCoachOutput
import com.aaalarm.domain.SleepCoachUseCase
import com.aaalarm.model.DailySleepRecord
import com.aaalarm.model.SleepTrackingSource
import com.aaalarm.sleep.PassiveSleepStateStore
import com.aaalarm.sleep.WindDownScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SleepRepository @Inject constructor(
    private val sleepSessionDao: SleepSessionDao,
    private val passiveStateStore: PassiveSleepStateStore,
    private val sleepCoachUseCase: SleepCoachUseCase,
    private val windDownScheduler: WindDownScheduler,
) {
    fun observeRecentSessions(limit: Int = 7): Flow<List<DailySleepRecord>> =
        sleepSessionDao.observeRecentSessions(limit).map { entities ->
            // Room returns DESC (newest first); reverse to chronological (oldest -> newest) for chart
            entities.reversed().map { it.toDailyRecord() }
        }

    fun observeLatestSession(): Flow<DailySleepRecord?> =
        sleepSessionDao.observeLatestSession().map { it?.toDailyRecord() }

    suspend fun evaluateCoach(
        targetWakeMinutes: Int,
        targetBedtimeMinutes: Int,
        preferredCycles: Int = 5,
    ): SleepCoachOutput {
        val records = sleepSessionDao.getRecentSessions(7).reversed().map { it.toDailyRecord() }
        val daysSinceShift = passiveStateStore.getOrInitDaysSinceShiftStart()
        val output = sleepCoachUseCase.evaluate(
            recentSessions = records,
            targetWakeMinutes = targetWakeMinutes,
            targetBedtimeMinutes = targetBedtimeMinutes,
            preferredCycles = preferredCycles,
            daysSinceShiftStart = daysSinceShift,
            dateRangeLabel = formatDateRangeLabel(records),
        )
        windDownScheduler.schedule(output.recommendation)
        return output
    }

    fun evaluateFromRecords(
        records: List<DailySleepRecord>,
        targetWakeMinutes: Int,
        targetBedtimeMinutes: Int,
        preferredCycles: Int = 5,
    ): SleepCoachOutput {
        val daysSinceShift = passiveStateStore.getOrInitDaysSinceShiftStart()
        return sleepCoachUseCase.evaluate(
            recentSessions = records,
            targetWakeMinutes = targetWakeMinutes,
            targetBedtimeMinutes = targetBedtimeMinutes,
            preferredCycles = preferredCycles,
            daysSinceShiftStart = daysSinceShift,
            dateRangeLabel = formatDateRangeLabel(records),
        )
    }

    /**
     * Primary source: Google Play Services Sleep API (SleepSegmentEvent).
     * Always upgrades any lower-priority PASSIVE_FALLBACK session for the same date,
     * while preserving an existing morning 1-5 rating if already recorded.
     */
    suspend fun recordSleepApiSegment(startEpochMillis: Long, endEpochMillis: Long) {
        val durationMin = ((endEpochMillis - startEpochMillis) / 60_000L).toInt()
        if (durationMin !in MIN_VALID_SLEEP_MINUTES..MAX_VALID_SLEEP_MINUTES) return

        val zone = ZoneId.systemDefault()
        val startLocal = Instant.ofEpochMilli(startEpochMillis).atZone(zone)
        val endLocal = Instant.ofEpochMilli(endEpochMillis).atZone(zone)
        val dateKey = endLocal.toLocalDate().toString()

        val existing = sleepSessionDao.getByDateKey(dateKey)
        val entity = SleepSessionEntity(
            id = existing?.id ?: 0L,
            dateKey = dateKey,
            bedtimeEpochMillis = startEpochMillis,
            wakeEpochMillis = endEpochMillis,
            bedtimeMinutes = startLocal.hour * 60 + startLocal.minute,
            wakeMinutes = endLocal.hour * 60 + endLocal.minute,
            durationMinutes = durationMin,
            source = SleepTrackingSource.SLEEP_API.name,
            morningRating = existing?.morningRating,
        )
        sleepSessionDao.upsert(entity)
        passiveStateStore.clearNightLockCandidate()
    }

    /**
     * Fallback passive heuristic: pairs the last 21:00-04:00 screen lock/charging event
     * with morning alarm dismissal or first morning screen unlock (04:30-12:00).
     */
    suspend fun recordPassiveFallbackWake(wakeEpochMillis: Long = System.currentTimeMillis()) {
        val bedtimeMillis = passiveStateStore.getLastNightLockMillis()
        if (bedtimeMillis <= 0L) return

        val durationMin = ((wakeEpochMillis - bedtimeMillis) / 60_000L).toInt()
        if (durationMin !in MIN_VALID_SLEEP_MINUTES..MAX_VALID_SLEEP_MINUTES) return

        val zone = ZoneId.systemDefault()
        val startLocal = Instant.ofEpochMilli(bedtimeMillis).atZone(zone)
        val endLocal = Instant.ofEpochMilli(wakeEpochMillis).atZone(zone)
        val dateKey = endLocal.toLocalDate().toString()

        val existing = sleepSessionDao.getByDateKey(dateKey)
        // Never overwrite an authoritative Google Sleep API segment with fallback estimate
        if (existing != null && existing.source == SleepTrackingSource.SLEEP_API.name) {
            passiveStateStore.clearNightLockCandidate()
            return
        }

        val entity = SleepSessionEntity(
            id = existing?.id ?: 0L,
            dateKey = dateKey,
            bedtimeEpochMillis = bedtimeMillis,
            wakeEpochMillis = wakeEpochMillis,
            bedtimeMinutes = startLocal.hour * 60 + startLocal.minute,
            wakeMinutes = endLocal.hour * 60 + endLocal.minute,
            durationMinutes = durationMin,
            source = SleepTrackingSource.PASSIVE_FALLBACK.name,
            morningRating = existing?.morningRating,
        )
        sleepSessionDao.upsert(entity)
        passiveStateStore.clearNightLockCandidate()
    }

    suspend fun rateMorning(dateKey: String, rating: Int) {
        val clamped = rating.coerceIn(1, 5)
        sleepSessionDao.updateMorningRating(dateKey = dateKey, rating = clamped)
    }

    fun formatDateRangeLabel(records: List<DailySleepRecord>): String {
        if (records.isEmpty()) return "SON 7 GÜN"
        val first = runCatching { LocalDate.parse(records.first().dateKey) }.getOrNull()
        val last = runCatching { LocalDate.parse(records.last().dateKey) }.getOrNull()
        if (first == null || last == null) return "SON 7 GÜN"
        return if (first == last) {
            "${first.dayOfMonth} ${turkishMonth(first.month)}"
        } else if (first.month == last.month) {
            "${first.dayOfMonth} – ${last.dayOfMonth} ${turkishMonth(last.month)}"
        } else {
            "${first.dayOfMonth} ${turkishMonth(first.month)} – ${last.dayOfMonth} ${turkishMonth(last.month)}"
        }
    }

    private fun turkishMonth(month: Month): String = when (month) {
        Month.JANUARY -> "OCAK"
        Month.FEBRUARY -> "ŞUBAT"
        Month.MARCH -> "MART"
        Month.APRIL -> "NİSAN"
        Month.MAY -> "MAYIS"
        Month.JUNE -> "HAZİRAN"
        Month.JULY -> "TEMMUZ"
        Month.AUGUST -> "AĞUSTOS"
        Month.SEPTEMBER -> "EYLÜL"
        Month.OCTOBER -> "EKİM"
        Month.NOVEMBER -> "KASIM"
        Month.DECEMBER -> "ARALIK"
    }

    companion object {
        private const val MIN_VALID_SLEEP_MINUTES = 120 // >= 2h avoids short daytime tests polluting sleep log
        private const val MAX_VALID_SLEEP_MINUTES = 15 * 60
    }
}
