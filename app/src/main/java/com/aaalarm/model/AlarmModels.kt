package com.aaalarm.model

import androidx.annotation.RawRes
import androidx.compose.runtime.Immutable
import com.aaalarm.R
import java.time.DayOfWeek

const val MINUTES_PER_DAY = 24 * 60
const val SLEEP_CYCLE_MINUTES = 90
const val FALL_ASLEEP_BUFFER_MINUTES = 15
const val PRIMARY_ALARM_ID = 1L
const val DEFAULT_STEP_MISSION_TARGET = 15
const val DEFAULT_SHAKE_MISSION_TARGET = 20

enum class Weekday(
    val shortLabel: String,
    val singleLetter: String,
    val bit: Int,
    val javaDayOfWeek: DayOfWeek,
) {
    MONDAY("Pzt", "P", 1 shl 0, DayOfWeek.MONDAY),
    TUESDAY("Sal", "S", 1 shl 1, DayOfWeek.TUESDAY),
    WEDNESDAY("Çar", "Ç", 1 shl 2, DayOfWeek.WEDNESDAY),
    THURSDAY("Per", "P", 1 shl 3, DayOfWeek.THURSDAY),
    FRIDAY("Cum", "C", 1 shl 4, DayOfWeek.FRIDAY),
    SATURDAY("Cmt", "C", 1 shl 5, DayOfWeek.SATURDAY),
    SUNDAY("Paz", "P", 1 shl 6, DayOfWeek.SUNDAY),
}

enum class DawnDurationOption(val minutes: Int, val label: String) {
    ONE_TEST(1, "1 dk"),
    FIVE(5, "5 dk"),
    TEN(10, "10 dk"),
    FIFTEEN(15, "15 dk"),
    TWENTY(20, "20 dk"),
    THIRTY(30, "30 dk");

    companion object {
        fun fromMinutes(minutes: Int): DawnDurationOption =
            entries.firstOrNull { it.minutes == minutes } ?: FIFTEEN
    }
}

enum class PreWakeDurationOption(val minutes: Int, val label: String) {
    FIFTEEN(15, "15 dk"),
    TWENTY(20, "20 dk");

    companion object {
        fun fromMinutes(minutes: Int): PreWakeDurationOption =
            entries.firstOrNull { it.minutes == minutes } ?: FIFTEEN
    }
}

/**
 * Real acoustic nature recordings stored in res/raw/ for the 15-20 min subconscious pre-wake layer.
 */
enum class PreWakeNatureSound(
    val label: String,
    val subtitle: String,
    @RawRes val rawResId: Int,
) {
    FOREST_BIRDS(
        label = "Orman Kuşları",
        subtitle = "Sabah ormanında yumuşak kuş cıvıltıları",
        rawResId = R.raw.prewake_forest_birds,
    ),
    GENTLE_STREAM(
        label = "Hafif Dere",
        subtitle = "Sakin akan dere ve doğa ambiyansı",
        rawResId = R.raw.prewake_gentle_stream,
    );

    companion object {
        fun fromName(name: String): PreWakeNatureSound =
            entries.firstOrNull { it.name == name } ?: FOREST_BIRDS
    }
}

/**
 * Real royalty-free acoustic main alarm recordings stored in res/raw/, plus local file picker.
 */
enum class SoundProfile(
    val label: String,
    val subtitle: String,
    @RawRes val rawResId: Int?,
) {
    MORNING_PIANO(
        label = "Sabah Piyanosu",
        subtitle = "Yumuşak akustik piyano melodisi",
        rawResId = R.raw.alarm_morning_piano,
    ),
    WARM_KALIMBA(
        label = "Sıcak Kalimba",
        subtitle = "Doğal ahşap akustik kalimba tınısı",
        rawResId = R.raw.alarm_warm_kalimba,
    ),
    DAWN_HARP(
        label = "Şafak Arpı",
        subtitle = "Sakin akustik arp ezgisi",
        rawResId = R.raw.alarm_dawn_harp,
    ),
    CUSTOM_LOCAL(
        label = "Cihazdan Ses",
        subtitle = "Yerel ses dosyası seç",
        rawResId = null,
    );

    companion object {
        fun fromName(name: String): SoundProfile =
            entries.firstOrNull { it.name == name } ?: MORNING_PIANO
    }
}

enum class MissionType(val label: String, val shortLabel: String) {
    QR_BARCODE("QR / Barkod", "Barkod"),
    STEP_COUNT("Adım Atma", "Adım"),
    SHAKE("Sallama", "Sallama"),
    NONE("Görev Yok", "Kapalı");

    companion object {
        fun fromName(name: String): MissionType =
            entries.firstOrNull { it.name == name } ?: STEP_COUNT
    }
}

@Immutable
data class AlarmSchedule(
    val id: Long = PRIMARY_ALARM_ID,
    val bedtimeMinutes: Int, // 0..1439 (e.g., 23:30 = 1410)
    val wakeMinutes: Int,    // 0..1439 (e.g., 07:00 = 420)
    val isEnabled: Boolean,
    val repeatDays: Set<Weekday>,
    val dawnEnabled: Boolean = true,
    val dawnDuration: DawnDurationOption = DawnDurationOption.FIFTEEN,
    val preWakeNatureEnabled: Boolean = true,
    val preWakeDuration: PreWakeDurationOption = PreWakeDurationOption.FIFTEEN,
    val preWakeNatureSound: PreWakeNatureSound = PreWakeNatureSound.FOREST_BIRDS,
    val soundProfile: SoundProfile = SoundProfile.MORNING_PIANO,
    val customSoundUri: String? = null,
    val customSoundTitle: String? = null,
    val progressiveVibration: Boolean = true,
    val missionType: MissionType = MissionType.STEP_COUNT,
    val targetStepCount: Int = DEFAULT_STEP_MISSION_TARGET,
    val targetShakeCount: Int = DEFAULT_SHAKE_MISSION_TARGET,
    val registeredBarcodeValue: String? = null,
    val registeredBarcodeFormat: String? = null,
    val allowSnooze: Boolean = false,
    val wakeUpCheckEnabled: Boolean = true,
    val nextTriggerAtMillis: Long = 0L,
) {
    val durationMinutes: Int
        get() = computeDurationMinutes(bedtimeMinutes, wakeMinutes)

    val cycleCount: Float
        get() = durationMinutes / SLEEP_CYCLE_MINUTES.toFloat()

    val nearestWholeCycles: Int
        get() = ((durationMinutes + SLEEP_CYCLE_MINUTES / 2) / SLEEP_CYCLE_MINUTES).coerceAtLeast(1)

    val isAlignedToCycle: Boolean
        get() {
            val remainder = durationMinutes % SLEEP_CYCLE_MINUTES
            val distance = minOf(remainder, SLEEP_CYCLE_MINUTES - remainder)
            return distance <= 10
        }

    val activeSoundDisplayLabel: String
        get() = if (soundProfile == SoundProfile.CUSTOM_LOCAL && !customSoundTitle.isNullOrBlank()) {
            customSoundTitle
        } else {
            soundProfile.label
        }

    val missionSummaryLabel: String
        get() = when (missionType) {
            MissionType.QR_BARCODE -> if (!registeredBarcodeValue.isNullOrBlank()) {
                "Barkod (${registeredBarcodeFormat ?: "QR"})"
            } else {
                "Barkod (Kod bekleniyor)"
            }
            MissionType.STEP_COUNT -> "$targetStepCount Adım"
            MissionType.SHAKE -> "$targetShakeCount Sallama"
            MissionType.NONE -> "Görev yok"
        }
}

@Immutable
data class BedtimeRecommendation(
    val cycles: Int,
    val sleepMinutes: Int,
    val bedtimeMinutes: Int, // Includes 15-min fall-asleep latency
)

fun repeatDaysToMask(days: Set<Weekday>): Int =
    days.fold(0) { acc, day -> acc or day.bit }

fun maskToRepeatDays(mask: Int): Set<Weekday> =
    Weekday.entries.filter { (mask and it.bit) != 0 }.toSet()

fun computeDurationMinutes(bedtimeMinutes: Int, wakeMinutes: Int): Int {
    val diff = (wakeMinutes - bedtimeMinutes + MINUTES_PER_DAY) % MINUTES_PER_DAY
    return if (diff == 0) MINUTES_PER_DAY else diff
}

fun normalizeMinutes(minutes: Int): Int =
    ((minutes % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY

fun formatClockTime(totalMinutes: Int): String {
    val normalized = normalizeMinutes(totalMinutes)
    val hours = normalized / 60
    val mins = normalized % 60
    return "%02d:%02d".format(hours, mins)
}

fun formatDuration(durationMinutes: Int): String {
    val hours = durationMinutes / 60
    val mins = durationMinutes % 60
    return when {
        mins == 0 -> "$hours sa"
        hours == 0 -> "$mins dk"
        else -> "$hours sa $mins dk"
    }
}

fun formatCompactDuration(durationMinutes: Int): String {
    val hours = durationMinutes / 60
    val mins = durationMinutes % 60
    return if (mins == 0) "${hours}s" else "${hours}s ${mins}d"
}

fun formatRemainingUntil(triggerAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): String? {
    val diffMillis = triggerAtMillis - nowMillis
    if (diffMillis <= 0L) return null
    val totalMinutes = ((diffMillis + 59_999L) / 60_000L).toInt()
    val days = totalMinutes / MINUTES_PER_DAY
    val hours = (totalMinutes % MINUTES_PER_DAY) / 60
    val mins = totalMinutes % 60
    return when {
        days > 0 -> "$days gün $hours sa sonra"
        hours > 0 && mins > 0 -> "$hours sa $mins dk sonra"
        hours > 0 -> "$hours sa sonra"
        else -> "$mins dk sonra"
    }
}

fun formatRepeatDays(days: Set<Weekday>): String {
    if (days.isEmpty()) return "Tek sefer"
    if (days.size == 7) return "Her gün"
    val weekdays = setOf(
        Weekday.MONDAY,
        Weekday.TUESDAY,
        Weekday.WEDNESDAY,
        Weekday.THURSDAY,
        Weekday.FRIDAY,
    )
    val weekend = setOf(Weekday.SATURDAY, Weekday.SUNDAY)
    return when (days) {
        weekdays -> "Pzt – Cum"
        weekend -> "Hafta sonu"
        else -> Weekday.entries.filter { it in days }.joinToString(", ") { it.shortLabel }
    }
}

fun buildBedtimeRecommendations(
    wakeMinutes: Int,
    latencyMinutes: Int = FALL_ASLEEP_BUFFER_MINUTES,
): List<BedtimeRecommendation> {
    return listOf(4, 5, 6).map { cycles ->
        val sleepMins = cycles * SLEEP_CYCLE_MINUTES
        val bedtime = normalizeMinutes(wakeMinutes - sleepMins - latencyMinutes)
        BedtimeRecommendation(
            cycles = cycles,
            sleepMinutes = sleepMins,
            bedtimeMinutes = bedtime,
        )
    }
}
