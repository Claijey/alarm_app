package com.aaalarm.light

import android.content.Context
import android.net.wifi.WifiManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.EOFException
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * High-speed local Yeelight LAN client using:
 * 1. An unauthenticated MiIO UDP 54321 wake ping (~100 ms) before cold TCP connects to wake
 *    ESP8266-based `yeelink.light.colorc` bulbs out of Wi-Fi modem sleep.
 * 2. A per-bulb persistent TCP 55443 connection pool (`tcpNoDelay = true`) so subsequent commands
 *    execute in ~10–25 ms instead of suffering multi-second cold-SYN timeouts.
 * 3. JSON-RPC `id`-matched response reading so unsolicited `props` pushes or delayed replies
 *    never desynchronize command results.
 * 4. Atomic `set_scene` packets for instant scene and RGB updates (1 round-trip instead of 2–3).
 */
@Singleton
class YeelightLanClient @Inject constructor(
    @ApplicationContext private val context: Context,
    private val seedRepository: YeelightSeedRepository,
) {

    private class BulbConnection(
        val ip: String,
        val port: Int,
        val socket: Socket,
        val reader: BufferedReader,
        val writer: OutputStream,
    ) {
        fun isUsable(targetIp: String, targetPort: Int): Boolean =
            ip == targetIp && port == targetPort && !socket.isClosed && socket.isConnected

        fun closeQuietly() {
            runCatching { socket.close() }
        }
    }

    private val connections = ConcurrentHashMap<String, BulbConnection>()
    private val mutexes = ConcurrentHashMap<String, Mutex>()
    private val cmdIdGen = AtomicInteger(100)

    private fun mutexFor(key: String): Mutex = mutexes.computeIfAbsent(key) { Mutex() }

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
                    soTimeout = 450
                    reuseAddress = true
                }
                val payload = YeelightProtocol.buildMSearchPayload()
                val group = InetAddress.getByName(YeelightProtocol.SSDP_HOST)
                val packet = DatagramPacket(payload, payload.size, group, YeelightProtocol.SSDP_PORT)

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
     * Sends an unauthenticated MiIO UDP 54321 hello packet to wake the bulb's ESP8266 Wi-Fi
     * modem before connecting over TCP 55443. Returns the normalized device ID when reachable.
     */
    suspend fun wakeViaUdp(
        ip: String,
        timeoutMs: Int = UDP_WAKE_TIMEOUT_MS,
    ): String? = withContext(Dispatchers.IO) {
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply { soTimeout = timeoutMs }
            val hello = YeelightProtocol.buildMiioWakePacket()
            val address = InetAddress.getByName(ip)
            socket.send(DatagramPacket(hello, hello.size, address, YeelightProtocol.MIIO_WAKE_PORT))

            val buffer = ByteArray(128)
            val reply = DatagramPacket(buffer, buffer.size)
            socket.receive(reply)
            YeelightProtocol.parseMiioWakeResponseId(reply.data, reply.length)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { socket?.close() }
        }
    }

    /**
     * Closes all cached persistent TCP sockets (e.g., when leaving the Lights screen or cleanup).
     */
    fun closeAllConnections() {
        connections.values.forEach { it.closeQuietly() }
        connections.clear()
    }

    /**
     * Standalone one-shot probe for manual IP pairing. Wakes via UDP first for fast connect.
     */
    suspend fun sendCommand(
        ip: String,
        port: Int = YeelightProtocol.DEFAULT_PORT,
        command: String,
        maxAttempts: Int = 2,
        connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = READ_TIMEOUT_MS,
    ): YeelightCommandResult = withContext(Dispatchers.IO) {
        val expectedId = YeelightProtocol.extractResponseId(command) ?: 1
        var lastError: String? = null
        var udpAlive = false

        for (attempt in 1..maxAttempts.coerceAtLeast(1)) {
            if (wakeViaUdp(ip) != null) udpAlive = true
            val startedNs = System.nanoTime()
            var socket: Socket? = null
            try {
                socket = Socket().apply {
                    tcpNoDelay = true
                    connect(InetSocketAddress(ip, port), connectTimeoutMs)
                    soTimeout = readTimeoutMs
                }
                val writer = socket.getOutputStream()
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val line = writeAndReadMatching(writer, reader, command, expectedId, readTimeoutMs)
                val latencyMs = (System.nanoTime() - startedNs) / 1_000_000L
                val ok = YeelightProtocol.isOkResponse(line) ||
                    YeelightProtocol.parseGetPropResponse(line) != null
                return@withContext YeelightCommandResult(
                    ok = ok,
                    rawResponse = line,
                    errorMessage = if (ok) null else "Unexpected response: $line",
                    latencyMs = latencyMs,
                    udpAlive = true,
                )
            } catch (e: Exception) {
                lastError = e.message ?: e::class.java.simpleName
            } finally {
                runCatching { socket?.close() }
            }
            if (attempt < maxAttempts) delay(RECONNECT_DELAY_MS)
        }

        YeelightCommandResult(
            ok = false,
            errorMessage = lastError ?: "Failed to reach $ip:$port",
            udpAlive = udpAlive,
        )
    }

    /**
     * Queries live state (`power`, `bright`, `ct`, `rgb`) using persistent TCP + UDP wake.
     * Falls back to SSDP rediscovery only when both UDP wake and TCP fail.
     */
    suspend fun getProp(bulb: YeelightBulb): Pair<YeelightBulb, YeelightCommandResult> =
        executeWithRediscovery(bulb) { id -> YeelightProtocol.buildGetPropCommand(id) }

    suspend fun setPower(
        bulb: YeelightBulb,
        on: Boolean,
        durationMs: Int = 350,
    ): YeelightCommandResult =
        executeWithRediscovery(bulb) { id ->
            YeelightProtocol.buildSetPowerCommand(on = on, durationMs = durationMs, id = id)
        }.second

    suspend fun setBrightness(
        bulb: YeelightBulb,
        brightness: Int,
        durationMs: Int = 250,
    ): YeelightCommandResult =
        executeWithRediscovery(bulb) { id ->
            YeelightProtocol.buildSetBrightnessCommand(brightness = brightness, durationMs = durationMs, id = id)
        }.second

    suspend fun setColorTemp(
        bulb: YeelightBulb,
        colorTemp: Int,
        durationMs: Int = 250,
    ): YeelightCommandResult =
        executeWithRediscovery(bulb) { id ->
            YeelightProtocol.buildSetColorTempCommand(colorTemp = colorTemp, durationMs = durationMs, id = id)
        }.second

    /**
     * Atomic RGB scene update: powers bulb on and applies [rgb] + [brightness] in 1 packet.
     */
    suspend fun setRgb(
        bulb: YeelightBulb,
        rgb: Int,
        brightness: Int = 100,
    ): YeelightCommandResult =
        executeWithRediscovery(bulb) { id ->
            YeelightProtocol.buildSetSceneRgbCommand(rgb = rgb, brightness = brightness, id = id)
        }.second

    /**
     * Atomic color-temperature scene update: powers bulb on and applies [colorTemp] +
     * [brightness] in a single TCP round-trip (~15–20 ms on warm socket).
     */
    suspend fun applyScene(
        bulb: YeelightBulb,
        brightness: Int,
        colorTemp: Int,
    ): YeelightCommandResult =
        executeWithRediscovery(bulb) { id ->
            YeelightProtocol.buildSetSceneCtCommand(colorTemp = colorTemp, brightness = brightness, id = id)
        }.second

    /**
     * Executes a scheduled light action on a single bulb using Yeelight hardware-timed
     * transitions (`start_cf` / `smooth` / `set_scene`) so the phone can return to sleep right away.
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
            500
        }
        return when (action) {
            LightTaskAction.TURN_ON -> {
                if (transitionMinutes == 0) {
                    executeRpc(bulb) { id ->
                        YeelightProtocol.buildSetSceneCtCommand(targetColorTemp, targetBrightness, id)
                    }
                } else {
                    val p = executeRpc(bulb) { id -> YeelightProtocol.buildSetPowerCommand(true, 400, id) }
                    if (!p.ok) return p
                    executeRpc(bulb) { id -> YeelightProtocol.buildSetColorTempCommand(targetColorTemp, smoothMs, id) }
                    executeRpc(bulb) { id -> YeelightProtocol.buildSetBrightnessCommand(targetBrightness, smoothMs, id) }
                }
            }

            LightTaskAction.TURN_OFF -> {
                executeRpc(bulb) { id ->
                    YeelightProtocol.buildSetPowerCommand(false, if (transitionMinutes > 0) smoothMs else 500, id)
                }
            }

            LightTaskAction.APPLY_SCENE -> {
                if (transitionMinutes == 0) {
                    executeRpc(bulb) { id ->
                        YeelightProtocol.buildSetSceneCtCommand(targetColorTemp, targetBrightness, id)
                    }
                } else {
                    val p = executeRpc(bulb) { id -> YeelightProtocol.buildSetPowerCommand(true, 350, id) }
                    if (!p.ok) return p
                    val ct = executeRpc(bulb) { id -> YeelightProtocol.buildSetColorTempCommand(targetColorTemp, smoothMs, id) }
                    if (!ct.ok) return ct
                    executeRpc(bulb) { id -> YeelightProtocol.buildSetBrightnessCommand(targetBrightness, smoothMs, id) }
                }
            }

            LightTaskAction.DAWN_RAMP -> {
                val p = executeRpc(bulb) { id -> YeelightProtocol.buildSetPowerCommand(true, 300, id) }
                if (!p.ok) return p
                executeRpc(bulb) { id ->
                    YeelightProtocol.buildDawnColorFlowCommand(
                        endBrightness = targetBrightness,
                        endColorTemp = targetColorTemp,
                        durationMinutes = transitionMinutes.coerceAtLeast(1),
                        id = id,
                    )
                }
            }

            LightTaskAction.SUNSET_DIM -> {
                executeRpc(bulb) { id ->
                    YeelightProtocol.buildSunsetDimFlowCommand(
                        endBrightness = targetBrightness,
                        endColorTemp = targetColorTemp,
                        durationMinutes = transitionMinutes.coerceAtLeast(1),
                        turnOffAtEnd = targetBrightness <= 1,
                        id = id,
                    )
                }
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
        val semaphore = Semaphore(32)
        coroutineScope {
            (1..254).map { host ->
                async {
                    semaphore.acquire()
                    try {
                        val ip = "$prefix.$host"
                        val wakeId = wakeViaUdp(ip, timeoutMs = 220)
                        var socket: Socket? = null
                        try {
                            socket = Socket().apply {
                                tcpNoDelay = true
                                connect(InetSocketAddress(ip, port), connectTimeoutMs)
                                soTimeout = 1_000
                            }
                            val req = YeelightProtocol.buildGetPropCommand(1)
                            val line = writeAndReadMatching(
                                socket.getOutputStream(),
                                BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8)),
                                req,
                                expectedId = 1,
                                timeoutMs = 1_000,
                            )
                            val state = YeelightProtocol.parseGetPropResponse(line)
                            if (state != null) {
                                YeelightDiscoveryRecord(
                                    ip = ip,
                                    port = port,
                                    id = wakeId ?: YeelightProtocol.normalizeHexId(ip.replace(".", "")),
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
    ): Map<String, YeelightCommandResult> = coroutineScope {
        val step = YeelightProtocol.computeDawnStep(progress)
        bulbs.map { bulb ->
            async {
                bulb.ad to applyScene(
                    bulb = bulb,
                    brightness = step.brightness,
                    colorTemp = step.colorTemp,
                )
            }
        }.awaitAll().toMap()
    }

    private suspend fun executeRpc(
        bulb: YeelightBulb,
        buildCommand: (id: Int) -> String,
    ): YeelightCommandResult = withContext(Dispatchers.IO) {
        val key = YeelightProtocol.normalizeHexId(bulb.id)
        mutexFor(key).withLock {
            var lastError: String? = null
            var udpAlive = false

            // Attempt 1: reuse warm socket if open; Attempt 2: wake via UDP + fresh TCP socket.
            for (attempt in 1..2) {
                var conn = connections[key]
                val reused = conn != null && conn.isUsable(bulb.ip, bulb.port)
                if (!reused) {
                    conn?.closeQuietly()
                    connections.remove(key)
                    if (wakeViaUdp(bulb.ip) != null) udpAlive = true
                    conn = openConnection(bulb.ip, bulb.port)
                    if (conn == null) {
                        lastError = "Bağlantı zaman aşımı"
                        if (attempt == 1) delay(RECONNECT_DELAY_MS)
                        continue
                    }
                    connections[key] = conn
                }

                val cmdId = cmdIdGen.getAndIncrement()
                val command = buildCommand(cmdId)
                val startedNs = System.nanoTime()
                try {
                    val line = writeAndReadMatching(
                        writer = conn.writer,
                        reader = conn.reader,
                        command = command,
                        expectedId = cmdId,
                        timeoutMs = READ_TIMEOUT_MS,
                    )
                    val latencyMs = (System.nanoTime() - startedNs) / 1_000_000L
                    val ok = YeelightProtocol.isOkResponse(line) ||
                        YeelightProtocol.parseGetPropResponse(line) != null
                    return@withLock YeelightCommandResult(
                        ok = ok,
                        rawResponse = line,
                        errorMessage = if (ok) null else "Beklenmeyen yanıt: $line",
                        latencyMs = latencyMs,
                        udpAlive = true,
                    )
                } catch (e: Exception) {
                    lastError = e.message ?: e::class.java.simpleName
                    conn.closeQuietly()
                    connections.remove(key)
                    // If a warm socket dropped or timed out, immediately wake & retry once cleanly.
                    if (attempt == 1) {
                        delay(RECONNECT_DELAY_MS)
                    }
                }
            }

            YeelightCommandResult(
                ok = false,
                errorMessage = lastError ?: "Ulaşılamadı",
                udpAlive = udpAlive,
            )
        }
    }

    private fun openConnection(ip: String, port: Int): BulbConnection? {
        var socket: Socket? = null
        return try {
            socket = Socket().apply {
                tcpNoDelay = true
                keepAlive = true
                connect(InetSocketAddress(ip, port), CONNECT_TIMEOUT_MS)
                soTimeout = READ_TIMEOUT_MS
            }
            BulbConnection(
                ip = ip,
                port = port,
                socket = socket,
                reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8)),
                writer = socket.getOutputStream(),
            )
        } catch (_: Exception) {
            runCatching { socket?.close() }
            null
        }
    }

    private fun writeAndReadMatching(
        writer: OutputStream,
        reader: BufferedReader,
        command: String,
        expectedId: Int,
        timeoutMs: Int,
    ): String {
        writer.write(command.toByteArray(Charsets.UTF_8))
        writer.flush()

        val deadline = System.currentTimeMillis() + timeoutMs.toLong()
        repeat(MAX_READ_LINES) {
            val line = reader.readLine() ?: throw EOFException("Socket closed")
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@repeat
            val respId = YeelightProtocol.extractResponseId(trimmed)
            if (respId == expectedId) {
                return trimmed
            }
            // Skip unsolicited `{"method":"props",...}` notifications and stale late replies.
            if (System.currentTimeMillis() >= deadline) {
                throw SocketTimeoutException("Response timeout for id=$expectedId")
            }
        }
        throw SocketTimeoutException("No matching reply for id=$expectedId")
    }

    private suspend fun executeWithRediscovery(
        bulb: YeelightBulb,
        buildCommand: (id: Int) -> String,
    ): Pair<YeelightBulb, YeelightCommandResult> {
        val initial = executeRpc(bulb, buildCommand)
        if (initial.ok || initial.udpAlive) {
            // Do not waste 2.5s on SSDP if the bulb is alive on its current IP.
            return bulb to initial
        }

        val refreshed = refreshBulbIps(timeoutMs = 1_800L)
        val updatedBulb = refreshed.firstOrNull {
            YeelightProtocol.normalizeHexId(it.id) == YeelightProtocol.normalizeHexId(bulb.id)
        } ?: return bulb to initial

        if (updatedBulb.ip == bulb.ip) return updatedBulb to initial
        return updatedBulb to executeRpc(updatedBulb, buildCommand)
    }

    private fun detectLocalIpv4Prefix(): String? {
        val ifaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull() ?: return null
        while (ifaces.hasMoreElements()) {
            val iface = ifaces.nextElement()
            if (!iface.isUp || iface.isLoopback) continue
            val addrs = iface.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                val ip = addr.hostAddress ?: continue
                if (addr is Inet4Address && !addr.isLoopbackAddress && ip.count { it == '.' } == 3) {
                    return ip.substringBeforeLast('.')
                }
            }
        }
        return null
    }

    companion object {
        const val DEFAULT_SSDP_TIMEOUT_MS = 2_200L
        private const val UDP_WAKE_TIMEOUT_MS = 650
        private const val CONNECT_TIMEOUT_MS = 1_500
        private const val READ_TIMEOUT_MS = 1_800
        private const val RECONNECT_DELAY_MS = 80L
        private const val MAX_READ_LINES = 12
    }
}
