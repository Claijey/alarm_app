package com.aaalarm.light

import com.aaalarm.model.Weekday

enum class LightTaskAction(
    val label: String,
    val subtitle: String,
    val usesTransition: Boolean,
    val usesColorAndBright: Boolean,
) {
    TURN_ON(
        label = "Aç",
        subtitle = "Ampulleri belirlenen ayarda açar",
        usesTransition = false,
        usesColorAndBright = true,
    ),
    TURN_OFF(
        label = "Kapat",
        subtitle = "Ampulleri yumuşak biçimde kapatır",
        usesTransition = true,
        usesColorAndBright = false,
    ),
    DAWN_RAMP(
        label = "Şafak Rampası",
        subtitle = "Sıcak kehribardan aydınlığa donanımsal geçiş",
        usesTransition = true,
        usesColorAndBright = true,
    ),
    SUNSET_DIM(
        label = "Gece Kısma",
        subtitle = "Işıkları kademeli olarak kısar (1% ise kapatır)",
        usesTransition = true,
        usesColorAndBright = true,
    ),
    APPLY_SCENE(
        label = "Sahne",
        subtitle = "Sıcaklık ve parlaklık profilini uygular",
        usesTransition = true,
        usesColorAndBright = true,
    );

    companion object {
        fun fromName(name: String): LightTaskAction =
            entries.firstOrNull { it.name == name } ?: TURN_ON
    }
}

data class LightSchedule(
    val id: Long = 0L,
    val label: String = "Işık Görevi",
    val timeMinutes: Int = 7 * 60,
    val repeatDays: Set<Weekday> = Weekday.entries.toSet(),
    /** Empty set targets all paired bulbs. */
    val targetBulbIds: Set<String> = emptySet(),
    val action: LightTaskAction = LightTaskAction.DAWN_RAMP,
    val targetBrightness: Int = 100,
    val targetColorTemp: Int = 4000,
    val transitionMinutes: Int = 15,
    val isEnabled: Boolean = true,
    val nextTriggerAtMillis: Long = 0L,
    val lastRunAtMillis: Long = 0L,
    val lastRunStatus: String = "",
) {
    fun resolveTargets(allBulbs: List<YeelightBulb>): List<YeelightBulb> {
        if (targetBulbIds.isEmpty()) return allBulbs
        val normalizedTargets = targetBulbIds.map { YeelightProtocol.normalizeHexId(it) }.toSet()
        return allBulbs.filter { YeelightProtocol.normalizeHexId(it.id) in normalizedTargets }
    }

    fun formatTargetSummary(allBulbs: List<YeelightBulb>): String {
        if (targetBulbIds.isEmpty() || targetBulbIds.size >= allBulbs.size && allBulbs.isNotEmpty()) {
            return "Tüm ampuller"
        }
        val names = resolveTargets(allBulbs).map { it.ad }
        return if (names.isEmpty()) "Seçili ampul yok" else names.joinToString(", ")
    }

    companion object {
        fun parseBulbIdsCsv(csv: String): Set<String> =
            csv.split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { YeelightProtocol.normalizeHexId(it) }
                .toSet()

        fun encodeBulbIdsCsv(ids: Set<String>): String =
            ids.map { YeelightProtocol.normalizeHexId(it) }
                .distinct()
                .sorted()
                .joinToString(",")
    }
}
