package com.aaalarm.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.aaalarm.model.DailySleepRecord
import com.aaalarm.model.SleepTrackingSource
import java.time.DayOfWeek
import java.time.LocalDate

@Entity(
    tableName = "sleep_sessions",
    indices = [Index(value = ["dateKey"], unique = true)],
)
data class SleepSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val dateKey: String, // ISO YYYY-MM-DD of wake morning
    val bedtimeEpochMillis: Long,
    val wakeEpochMillis: Long,
    val bedtimeMinutes: Int, // 0..1439 local clock minutes
    val wakeMinutes: Int,    // 0..1439 local clock minutes
    val durationMinutes: Int,
    val source: String,      // SLEEP_API | PASSIVE_FALLBACK | MANUAL
    val morningRating: Int? = null, // 1..5
    val createdAtMillis: Long = System.currentTimeMillis(),
) {
    fun toDailyRecord(): DailySleepRecord {
        val date = runCatching { LocalDate.parse(dateKey) }.getOrElse { LocalDate.now() }
        val (dayShort, dayFull) = turkishDayNames(date.dayOfWeek)
        val parsedSource = SleepTrackingSource.entries.firstOrNull { it.name == source }
            ?: SleepTrackingSource.PASSIVE_FALLBACK

        return DailySleepRecord(
            dateKey = dateKey,
            dayShort = dayShort,
            dayFull = dayFull,
            bedtimeMinutes = bedtimeMinutes,
            wakeMinutes = wakeMinutes,
            durationMinutes = durationMinutes,
            source = parsedSource,
            morningRating = morningRating,
        )
    }

    companion object {
        private fun turkishDayNames(dayOfWeek: DayOfWeek): Pair<String, String> = when (dayOfWeek) {
            DayOfWeek.MONDAY -> "Pzt" to "Pazartesi"
            DayOfWeek.TUESDAY -> "Sal" to "Salı"
            DayOfWeek.WEDNESDAY -> "Çar" to "Çarşamba"
            DayOfWeek.THURSDAY -> "Per" to "Perşembe"
            DayOfWeek.FRIDAY -> "Cum" to "Cuma"
            DayOfWeek.SATURDAY -> "Cmt" to "Cumartesi"
            DayOfWeek.SUNDAY -> "Paz" to "Pazar"
        }
    }
}
