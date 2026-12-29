package com.aaalarm.light

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages paired Yeelight bulbs, seeded initially from `assets/yeelight_bulbs.json` and
 * persisted in SharedPreferences once paired/edited/removed.
 * Dynamic SSDP IP updates are overlaid by normalized bulb [YeelightBulb.id] so DHCP renewals
 * do not break control.
 */
@Singleton
class YeelightSeedRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _bulbsFlow = MutableStateFlow(readBulbsLocked())
    val bulbsFlow: StateFlow<List<YeelightBulb>> = _bulbsFlow.asStateFlow()

    fun loadBulbs(): List<YeelightBulb> = synchronized(lock) {
        readBulbsLocked().also { _bulbsFlow.value = it }
    }

    fun upsertBulb(bulb: YeelightBulb): List<YeelightBulb> = synchronized(lock) {
        val normId = YeelightProtocol.normalizeHexId(bulb.id)
        val normalized = bulb.copy(
            id = normId,
            mac = YeelightProtocol.normalizeMac(bulb.mac),
            ad = bulb.ad.trim().ifEmpty { bulb.ip },
            xiaomiAd = bulb.xiaomiAd.trim().ifEmpty { bulb.ad.trim().ifEmpty { bulb.ip } },
        )
        val current = readBulbsLocked().toMutableList()
        val idx = current.indexOfFirst { YeelightProtocol.normalizeHexId(it.id) == normId }
        if (idx >= 0) {
            current[idx] = normalized
        } else {
            current.add(normalized)
        }
        persistBulbsLocked(current)
        prefs.edit().putString(ipKey(normId), normalized.ip).apply()
        current
    }

    fun renameBulb(bulbId: String, newName: String): List<YeelightBulb> = synchronized(lock) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return readBulbsLocked()
        val normId = YeelightProtocol.normalizeHexId(bulbId)
        val updated = readBulbsLocked().map { bulb ->
            if (YeelightProtocol.normalizeHexId(bulb.id) == normId) bulb.copy(ad = trimmed) else bulb
        }
        persistBulbsLocked(updated)
        updated
    }

    fun removeBulb(bulbId: String): List<YeelightBulb> = synchronized(lock) {
        val normId = YeelightProtocol.normalizeHexId(bulbId)
        val updated = readBulbsLocked().filterNot {
            YeelightProtocol.normalizeHexId(it.id) == normId
        }
        persistBulbsLocked(updated)
        prefs.edit().remove(ipKey(normId)).apply()
        updated
    }

    fun restoreDefaultSeeds(): List<YeelightBulb> = synchronized(lock) {
        val defaults = readAssetSeeds()
        persistBulbsLocked(defaults)
        val editor = prefs.edit()
        defaults.forEach { editor.remove(ipKey(it.id)) }
        editor.apply()
        defaults
    }

    fun updateResolvedIps(updates: Map<String, String>) = synchronized(lock) {
        if (updates.isEmpty()) return@synchronized
        val editor = prefs.edit()
        updates.forEach { (id, ip) ->
            if (ip.isNotBlank()) {
                editor.putString(ipKey(id), ip.trim())
            }
        }
        editor.apply()
        _bulbsFlow.value = readBulbsLocked()
    }

    fun getResolvedIp(bulbId: String): String? =
        prefs.getString(ipKey(bulbId), null)

    private fun readBulbsLocked(): List<YeelightBulb> {
        val hasCustomList = prefs.contains(KEY_PAIRED_BULBS_JSON)
        val base = if (hasCustomList) {
            val savedJson = prefs.getString(KEY_PAIRED_BULBS_JSON, "").orEmpty()
            YeelightProtocol.parseSeedJson(savedJson)
        } else {
            readAssetSeeds()
        }
        return base.map { bulb ->
            val savedIp = prefs.getString(ipKey(bulb.id), null)
            if (!savedIp.isNullOrBlank()) bulb.copy(ip = savedIp) else bulb
        }
    }

    private fun persistBulbsLocked(bulbs: List<YeelightBulb>) {
        prefs.edit()
            .putString(KEY_PAIRED_BULBS_JSON, YeelightProtocol.encodeBulbsJson(bulbs))
            .apply()
        _bulbsFlow.value = bulbs
    }

    private fun readAssetSeeds(): List<YeelightBulb> =
        try {
            context.assets.open(ASSET_FILE).bufferedReader(Charsets.UTF_8).use { reader ->
                YeelightProtocol.parseSeedJson(reader.readText())
            }
        } catch (e: Exception) {
            android.util.Log.e("YeelightSeedRepo", "Failed to read $ASSET_FILE", e)
            emptyList()
        }

    private fun ipKey(bulbId: String): String =
        KEY_IP_PREFIX + YeelightProtocol.normalizeHexId(bulbId)

    companion object {
        const val ASSET_FILE = "yeelight_bulbs.json"
        private const val PREFS_NAME = "aaalarm_yeelight"
        private const val KEY_PAIRED_BULBS_JSON = "paired_bulbs_json"
        private const val KEY_IP_PREFIX = "resolved_ip_"
    }
}
