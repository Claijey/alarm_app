package com.aaalarm.light

/**
 * Persistent configuration and identity record for a Yeelight LAN-enabled bulb.
 * Matching across DHCP IP changes uses [id] (from SSDP) and [mac].
 */
data class YeelightBulb(
    val ad: String,
    val xiaomiAd: String = ad,
    val ip: String,
    val port: Int = YeelightProtocol.DEFAULT_PORT,
    val id: String,
    val did: String = "",
    val mac: String,
    val model: String = "",
    val ssdpModel: String = "",
    val fwVer: String = "",
    val ssdpFwVer: String = "",
)

data class YeelightBulbState(
    val powerOn: Boolean,
    val brightness: Int,
    val colorTemp: Int,
    val rgb: Int,
)

data class YeelightDiscoveryRecord(
    val ip: String,
    val port: Int,
    val id: String,
    val model: String,
    val fwVer: String,
    val state: YeelightBulbState?,
)

data class YeelightCommandResult(
    val ok: Boolean,
    val rawResponse: String? = null,
    val errorMessage: String? = null,
    val latencyMs: Long = 0L,
    val udpAlive: Boolean = false,
)

data class YeelightDawnStep(
    val brightness: Int,
    val colorTemp: Int,
)
