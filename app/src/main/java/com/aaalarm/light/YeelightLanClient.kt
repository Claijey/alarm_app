package com.aaalarm.light

import android.content.Context
import android.net.wifi.WifiManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local-network Yeelight LAN client (SSDP `wifi_bulb` discovery + TCP 55443 JSON-RPC).
 *
 * Includes automatic retry with short backoff because ESP8266-based `yeelink.light.colorc`
 * bulbs frequently time out on the first TCP SYN after Wi-Fi sleep before replying in ~80–150 ms.
 */
@Singleton
class YeelightLanClient @Inject constructor(
    @ApplicationContext private val context: Context,
    private val seedRepository: YeelightSeedRepository,
) {

    /**
     * Broadcasts SSDP `M-SEARCH` (`ST: wifi_bulb`) to `239.255.255.250:1982` and collects
     * unique responses keyed by normalized device ID.
     */
    suspend fun discoverBulbs(timeoutMs: Long = DEFAULT_SSDP_TIMEOUT_MS): List<YeelightDiscoveryRecord> =
        withContext(Dispatchers.IO) {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val multicastLock = runCatching {
                wifiManager?.createMulticastLock("aaalarm_yeelight_ssdp")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.getOrNull()

            val discovered = LinkedHashMap<String, YeelightDiscoveryRecord>()
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket().apply {
                    soTimeout = 500
                    reuseAddress = true
                }
                val payload = YeelightProtocol.buildMSearchPayload()
                val group = InetAddress.getByName(YeelightProtocol.SSDP_HOST)
                val packet = DatagramPacket(payload, payload.size, group, YeelightProtocol.SSDP_PORT)

                // Send twice to tolerate dropped UDP multicast packets on busy Wi-Fi.
                socket.send(packet)
                socket.send(packet)

                val deadline = System.currentTimeMillis() + timeoutMs
                val buffer = ByteArray(4096)
                while (System.currentTimeMillis() < deadline) {
                    val response = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(response)
                        val text = String(response.data, 0, response.length, Charsets.UTF_8)
                        val fallbackIp = response.address?.hostAddress.orEmpty()
                        val record = YeelightProtocol.parseSsdpResponse(text, fallbackIp)
                        if (record != null) {
                            discovered[record.id] = record
                        }
                    } catch (_: SocketTimeoutException) {
                        // Keep listening until overall deadline expires.
                    }
                }
            } catch (_: Exception) {
                // Return whatever was discovered so callers can fall back to cached seed IPs.
            } finally {
                runCatching { socket?.close() }
                runCatching {
                    if (multicastLock?.isHeld == true) multicastLock.release()
                }
            }
            discovered.values.toList()
        }

    /**
     * Discovers bulbs via SSDP, updates persisted IP overrides for any bulb whose DHCP lease
     * changed, and returns the refreshed bulb list.
     */
    suspend fun refreshBulbIps(timeoutMs: Long = DEFAULT_SSDP_TIMEOUT_MS): List<YeelightBulb> {
        val currentSeeds = seedRepository.loadBulbs()
        val discovered = discoverBulbs(timeoutMs)
        val updates = YeelightProtocol.resolveIpUpdates(currentSeeds, discovered)
        seedRepository.updateResolvedIps(updates)
        return seedRepository.loadBulbs()
    }

    /**
     * Sends a raw JSON-RPC command over TCP 55443 with automatic retries and backoff.
     */
    suspend fun sendCommand(
        ip: String,
        port: Int = YeelightProtocol.DEFAULT_PORT,
        command: String,
        maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
        connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    ): YeelightCommandResult = withContext(Dispatchers.IO) {
        var lastError: String? = null
        val attempts = maxAttempts.coerceAtLeast(1)

        for (attempt in 1..attempts) {
            val startedNs = System.nanoTime()
            var socket: Socket? = null
            try {
                socket = Socket()
                socket.connect(InetSocketAddress(ip, port), connectTimeoutMs)
                socket.soTimeout = readTimeoutMs

                val out = socket.getOutputStream()
                out.write(command.toByteArray(Charsets.UTF_8))
                out.flush()

                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val line = reader.readLine()
                val latencyMs = (System.nanoTime() - startedNs) / 1_000_000L

                if (line != null) {
                    val ok = YeelightProtocol.isOkResponse(line) ||
                        YeelightProtocol.parseGetPropResponse(line) != null
                    return@withContext YeelightCommandResult(
                        ok = ok,
                        rawResponse = line,
                        errorMessage = if (ok) null else "Unexpected response: $line",
                        latencyMs = latencyMs,
                    )
                }
                lastError = "Empty response from $ip:$port"
            } catch (e: Exception) {
                lastError = e.message ?: e::class.java.simpleName
            } finally {
                runCatching { socket?.close() }
            }

            if (attempt < attempts) {
                delay(RETRY_BASE_DELAY_MS * attempt)
            }
        }

        YeelightCommandResult(
            ok = false,
            errorMessage = lastError ?: "Failed to reach $ip:$port after $attempts attempts",
        )
    }

    /**
     * Queries live state (`power`, `bright`, `ct`, `rgb`), falling back to SSDP rediscovery
     * once if the bulb's IP appears stale after a DHCP renewal.
     */
    suspend fun getProp(bulb: YeelightBulb): Pair<YeelightBulb, YeelightCommandResult> =
        sendWithRediscovery(bulb, YeelightProtocol.buildGetPropCommand())

    suspend fun setPower(
        bulb: YeelightBulb,
        on: Boolean,
        durationMs: Int = 500,
    ): YeelightCommandResult =
        sendWithRediscovery(bulb, YeelightProtocol.buildSetPowerCommand(on, durationMs)).second

    suspend fun setBrightness(
        bulb: YeelightBulb,
        brightness: Int,
        durationMs: Int = 500,
    ): YeelightCommandResult =
        sendWithRediscovery(bulb, YeelightProtocol.buildSetBrightnessCommand(brightness, durationMs)).second

    suspend fun setColorTemp(
        bulb: YeelightBulb,
        colorTemp: Int,
        durationMs: Int = 500,
    ): YeelightCommandResult =
        sendWithRediscovery(bulb, YeelightProtocol.buildSetColorTempCommand(colorTemp, durationMs)).second

    suspend fun setRgb(
        bulb: YeelightBulb,
        rgb: Int,
        durationMs: Int = 500,
    ): YeelightCommandResult =
        sendWithRediscovery(bulb, YeelightProtocol.buildSetRgbCommand(rgb, durationMs)).second

    suspend fun applyScene(
        bulb: YeelightBulb,
        brightness: Int,
        colorTemp: Int,
        durationMs: Int = 500,
    ): YeelightCommandResult {
        val powerRes = setPower(bulb, on = true, durationMs = durationMs)
        if (!powerRes.ok) return powerRes
        val ctRes = setColorTemp(bulb, colorTemp, durationMs = durationMs)
        if (!ctRes.ok) return ctRes
        return setBrightness(bulb, brightness, durationMs = durationMs)
    }

    /**
     * Executes a scheduled light action on a single bulb using Yeelight hardware-timed
     * transitions (`start_cf` / `smooth`) so the phone can return to sleep immediately.
     */
    suspend fun executeScheduleAction(
        bulb: YeelightBulb,
        action: LightTaskAction,
        targetBrightness: Int,
        targetColorTemp: Int,
        transitionMinutes: Int,
    ): YeelightCommandResult {
        val smoothMs = if (transitionMinutes > 0) {
            (transitionMinutes * 60_000).coerceAtMost(3_600_000)
        } else {
            600
        }
        return when (action) {
            LightTaskAction.TURN_ON -> {
                val p = sendCommandFast(bulb, YeelightProtocol.buildSetPowerCommand(true, 500))
                if (!p.ok) return p
                sendCommandFast(bulb, YeelightProtocol.buildSetColorTempCommand(targetColorTemp, smoothMs))
                sendCommandFast(bulb, YeelightProtocol.buildSetBrightnessCommand(targetBrightness, smoothMs))
            }

            LightTaskAction.TURN_OFF -> {
                sendCommandFast(bulb, YeelightProtocol.buildSetPowerCommand(false, if (transitionMinutes > 0) smoothMs else 600))
            }

            LightTaskAction.APPLY_SCENE -> {
                val p = sendCommandFast(bulb, YeelightProtocol.buildSetPowerCommand(true, 400))
                if (!p.ok) return p
                val ct = sendCommandFast(bulb, YeelightProtocol.buildSetColorTempCommand(targetColorTemp, smoothMs))
                if (!ct.ok) return ct
                sendCommandFast(bulb, YeelightProtocol.buildSetBrightnessCommand(targetBrightness, smoothMs))
            }

            LightTaskAction.DAWN_RAMP -> {
                val p = sendCommandFast(bulb, YeelightProtocol.buildSetPowerCommand(true, 300))
                if (!p.ok) return p
                sendCommandFast(
                    bulb,
                    YeelightProtocol.buildDawnColorFlowCommand(
                        endBrightness = targetBrightness,
                        endColorTemp = targetColorTemp,
                        durationMinutes = transitionMinutes.coerceAtLeast(1),
                    ),
                )
            }

            LightTaskAction.SUNSET_DIM -> {
                sendCommandFast(
                    bulb,
                    YeelightProtocol.buildSunsetDimFlowCommand(
                        endBrightness = targetBrightness,
                        endColorTemp = targetColorTemp,
                        durationMinutes = transitionMinutes.coerceAtLeast(1),
                        turnOffAtEnd = targetBrightness <= 1,
                    ),
                )
            }
        }
    }

    /**
     * Fallback local `/24` TCP 55443 probe for routers that drop SSDP multicast packets.
     */
    suspend fun scanSubnetForBulbs(
        port: Int = YeelightProtocol.DEFAULT_PORT,
        connectTimeoutMs: Int = 320,
    ): List<YeelightDiscoveryRecord> = withContext(Dispatchers.IO) {
        val prefix = detectLocalIpv4Prefix() ?: return@withContext emptyList()
        val semaphore = kotlinx.coroutines.sync.Semaphore(32)
        coroutineScope {
            (1..254).map { host ->
                async {
                    semaphore.acquire()
                    try {
                        val ip = "$prefix.$host"
                        var socket: Socket? = null
                        try {
                            socket = Socket()
                            socket.connect(InetSocketAddress(ip, port), connectTimeoutMs)
                            socket.soTimeout = 1_200
                            socket.getOutputStream().write(
                                YeelightProtocol.buildGetPropCommand().toByteArray(Charsets.UTF_8),
                            )
                            socket.getOutputStream().flush()
                            val line = BufferedReader(
                                InputStreamReader(socket.getInputStream(), Charsets.UTF_8),
                            ).readLine()
                            val state = line?.let { YeelightProtocol.parseGetPropResponse(it) }
                            if (state != null) {
                                YeelightDiscoveryRecord(
                                    ip = ip,
                                    port = port,
                                    id = YeelightProtocol.normalizeHexId(ip.replace(".", "")),
                                    model = "yeelight_tcp",
                                    fwVer = "",
                                    state = state,
                                )
                            } else {
                                null
                            }
                        } catch (_: Exception) {
                            null
                        } finally {
                            runCatching { socket?.close() }
                        }
                    } finally {
                        semaphore.release()
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    /**
     * Applies a normalized sunrise progress (0.0 -> 1.0) across the provided bulbs in parallel.
     */
    suspend fun applyDawnProgress(
        bulbs: List<YeelightBulb> = seedRepository.loadBulbs(),
        progress: Float,
        durationMs: Int = 1_500,
    ): Map<String, YeelightCommandResult> = coroutineScope {
        val step = YeelightProtocol.computeDawnStep(progress)
        bulbs.map { bulb ->
            async {
                bulb.ad to applyScene(
                    bulb = bulb,
                    brightness = step.brightness,
                    colorTemp = step.colorTemp,
                    durationMs = durationMs,
                )
            }
        }.awaitAll().toMap()
    }

    private suspend fun sendCommandFast(
        bulb: YeelightBulb,
        command: String,
    ): YeelightCommandResult = sendCommand(
        ip = bulb.ip,
        port = bulb.port,
        command = command,
        maxAttempts = 2,
        connectTimeoutMs = 1_800,
        readTimeoutMs = 1_800,
    )

    private fun detectLocalIpv4Prefix(): String? {
        val ifaces = runCatching { java.net.NetworkInterface.getNetworkInterfaces() }.getOrNull() ?: return null
        while (ifaces.hasMoreElements()) {
            val iface = ifaces.nextElement()
            if (!iface.isUp || iface.isLoopback) continue
            val addrs = iface.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                val ip = addr.hostAddress ?: continue
                if (addr is java.net.Inet4Address && !addr.isLoopbackAddress && ip.count { it == '.' } == 3) {
                    return ip.substringBeforeLast('.')
                }
            }
        }
        return null
    }

    private suspend fun sendWithRediscovery(
        bulb: YeelightBulb,
        command: String,
    ): Pair<YeelightBulb, YeelightCommandResult> {
        val initial = sendCommand(bulb.ip, bulb.port, command)
        if (initial.ok) return bulb to initial

        val refreshed = refreshBulbIps()
        val updatedBulb = refreshed.firstOrNull {
            YeelightProtocol.normalizeHexId(it.id) == YeelightProtocol.normalizeHexId(bulb.id)
        } ?: return bulb to initial

        if (updatedBulb.ip == bulb.ip) return updatedBulb to initial
        return updatedBulb to sendCommand(updatedBulb.ip, updatedBulb.port, command)
    }

    companion object {
        const val DEFAULT_SSDP_TIMEOUT_MS = 2_500L
        const val DEFAULT_MAX_ATTEMPTS = 3
        const val DEFAULT_CONNECT_TIMEOUT_MS = 3_000
        const val DEFAULT_READ_TIMEOUT_MS = 3_000
        private const val RETRY_BASE_DELAY_MS = 250L
    }
}
