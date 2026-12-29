package com.aaalarm.light

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Loads default Yeelight bulbs from `assets/yeelight_bulbs.json` and overlays the latest
 * SSDP-discovered IP addresses keyed by normalized bulb [YeelightBulb.id] so DHCP lease changes
 * do not require router reservations.
 */
@Singleton
class YeelightSeedRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var cachedSeeds: List<YeelightBulb>? = null

    fun loadBulbs(): List<YeelightBulb> {
        val seeds = cachedSeeds ?: readAssetSeeds().also { cachedSeeds = it }
        return seeds.map { bulb ->
            val savedIp = prefs.getString(ipKey(bulb.id), null)
            if (!savedIp.isNullOrBlank()) bulb.copy(ip = savedIp) else bulb
        }
    }

    fun updateResolvedIps(updates: Map<String, String>) {
        if (updates.isEmpty()) return
        val editor = prefs.edit()
        updates.forEach { (id, ip) ->
            if (ip.isNotBlank()) {
                editor.putString(ipKey(id), ip.trim())
            }
        }
        editor.apply()
    }

    fun getResolvedIp(bulbId: String): String? =
        prefs.getString(ipKey(bulbId), null)

    private fun readAssetSeeds(): List<YeelightBulb> =
        runCatching {
            context.assets.open(ASSET_FILE).bufferedReader(Charsets.UTF_8).use { reader ->
                YeelightProtocol.parseSeedJson(reader.readText())
            }
        }.getOrDefault(emptyList())

    private fun ipKey(bulbId: String): String =
        KEY_IP_PREFIX + YeelightProtocol.normalizeHexId(bulbId)

    companion object {
        const val ASSET_FILE = "yeelight_bulbs.json"
        private const val PREFS_NAME = "aaalarm_yeelight"
        private const val KEY_IP_PREFIX = "resolved_ip_"
    }
}
