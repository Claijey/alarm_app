package com.aaalarm.light

import kotlin.math.roundToInt

/**
 * Pure-Kotlin protocol utilities for Yeelight LAN Control (SSDP + JSON-RPC over TCP 55443).
 * Zero Android dependencies so all parsing, matching, and serialization are JVM unit-testable.
 */
object YeelightProtocol {

    const val SSDP_HOST = "239.255.255.250"
    const val SSDP_PORT = 1982
    const val SSDP_ST = "wifi_bulb"
    const val DEFAULT_PORT = 55443
    const val MIIO_WAKE_PORT = 54321

    const val MIN_BRIGHTNESS = 1
    const val MAX_BRIGHTNESS = 100
    const val MIN_COLOR_TEMP = 1700
    const val MAX_COLOR_TEMP = 6500
    const val MIN_DURATION_MS = 30

    private const val DAWN_START_CT = 2000
    private const val DAWN_END_CT = 4500

    private val LOCATION_REGEX = Regex("""yeelight://([^:/\s]+):(\d+)""", RegexOption.IGNORE_CASE)
    private val GET_PROP_RESULT_REGEX = Regex(""""result"\s*:\s*\[\s*"([^"]*)"\s*,\s*"([^"]*)"\s*,\s*"([^"]*)"\s*,\s*"([^"]*)"\s*\]""")
    private val OK_RESULT_REGEX = Regex(""""result"\s*:\s*\[\s*"ok"\s*\]""", RegexOption.IGNORE_CASE)
    private val RESPONSE_ID_REGEX = Regex(""""id"\s*:\s*(\d+)""")

    /**
     * Unauthenticated 32-byte MiIO hello packet sent to UDP 54321 to wake sleeping ESP8266
     * Yeelight bulbs before opening/reconnecting TCP 55443.
     */
    fun buildMiioWakePacket(): ByteArray = ByteArray(32) { idx ->
        when (idx) {
            0 -> 0x21.toByte()
            1 -> 0x31.toByte()
            2 -> 0x00.toByte()
            3 -> 0x20.toByte()
            else -> 0xFF.toByte()
        }
    }

    /**
     * Extracts the normalized hex device ID from a MiIO UDP 54321 hello reply (bytes 8..11).
     */
    fun parseMiioWakeResponseId(packet: ByteArray, length: Int = packet.size): String? {
        if (length < 16) return null
        val b0 = packet[0].toInt() and 0xFF
        val b1 = packet[1].toInt() and 0xFF
        if (b0 != 0x21 || b1 != 0x31) return null
        val idUnsigned = ((packet[8].toLong() and 0xFF) shl 24) or
            ((packet[9].toLong() and 0xFF) shl 16) or
            ((packet[10].toLong() and 0xFF) shl 8) or
            (packet[11].toLong() and 0xFF)
        if (idUnsigned == 0L || idUnsigned == 0xFFFFFFFFL) return null
        return normalizeHexId(java.lang.Long.toHexString(idUnsigned))
    }

    fun extractResponseId(line: String): Int? =
        RESPONSE_ID_REGEX.find(line)?.groupValues?.get(1)?.toIntOrNull()

    fun buildMSearchPayload(): ByteArray {
        val msg = buildString {
            append("M-SEARCH * HTTP/1.1\r\n")
            append("HOST: ").append(SSDP_HOST).append(':').append(SSDP_PORT).append("\r\n")
            append("MAN: \"ssdp:discover\"\r\n")
            append("ST: ").append(SSDP_ST).append("\r\n")
            append("\r\n")
        }
        return msg.toByteArray(Charsets.UTF_8)
    }

    /**
     * Normalizes Yeelight hex IDs (e.g. "0x1b18b401" and "0x000000001b18b401") into a canonical
     * lowercase 16-digit "0x..." form so comparisons remain reliable across protocols.
     */
    fun normalizeHexId(rawId: String): String {
        val cleaned = rawId.trim().lowercase().removePrefix("0x").trimStart('0')
        if (cleaned.isEmpty()) return "0x0000000000000000"
        return "0x" + cleaned.padStart(16, '0')
    }

    fun normalizeMac(rawMac: String): String =
        rawMac.trim().uppercase().replace('-', ':')

    fun parseSsdpResponse(raw: String, fallbackIp: String = ""): YeelightDiscoveryRecord? {
        val headers = HashMap<String, String>()
        raw.lineSequence().forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim().lowercase()
                val value = line.substring(idx + 1).trim()
                headers[key] = value
            }
        }

        val location = headers["location"].orEmpty()
        val locMatch = LOCATION_REGEX.find(location)
        val ip = locMatch?.groupValues?.get(1) ?: fallbackIp.trim()
        val port = locMatch?.groupValues?.get(2)?.toIntOrNull() ?: DEFAULT_PORT
        val rawId = headers["id"].orEmpty()

        if (ip.isEmpty() || rawId.isEmpty()) return null

        val power = headers["power"]
        val bright = headers["bright"]?.toIntOrNull()
        val ct = headers["ct"]?.toIntOrNull()
        val rgb = headers["rgb"]?.toIntOrNull()
        val state = if (power != null && bright != null && ct != null && rgb != null) {
            YeelightBulbState(
                powerOn = power.equals("on", ignoreCase = true),
                brightness = bright,
                colorTemp = ct,
                rgb = rgb,
            )
        } else {
            null
        }

        return YeelightDiscoveryRecord(
            ip = ip,
            port = port,
            id = normalizeHexId(rawId),
            model = headers["model"].orEmpty(),
            fwVer = headers["fw_ver"].orEmpty(),
            state = state,
        )
    }

    /**
     * Resolves updated IP addresses by matching SSDP records against configured bulbs using
     * normalized Yeelight [YeelightBulb.id], so DHCP lease changes do not break control.
     */
    fun resolveIpUpdates(
        seedBulbs: List<YeelightBulb>,
        discovered: List<YeelightDiscoveryRecord>,
    ): Map<String, String> {
        val byId = discovered.associateBy { normalizeHexId(it.id) }
        val updates = LinkedHashMap<String, String>()
        seedBulbs.forEach { bulb ->
            val normId = normalizeHexId(bulb.id)
            val match = byId[normId] ?: return@forEach
            if (match.ip.isNotBlank() && match.ip != bulb.ip) {
                updates[normId] = match.ip
            }
        }
        return updates
    }

    fun buildGetPropCommand(id: Int = 1): String =
        """{"id":$id,"method":"get_prop","params":["power","bright","ct","rgb"]}""" + "\r\n"

    fun buildSetPowerCommand(
        on: Boolean,
        durationMs: Int = 500,
        id: Int = 1,
    ): String {
        val state = if (on) "on" else "off"
        val effect = if (durationMs > 0) "smooth" else "sudden"
        val dur = if (durationMs > 0) durationMs.coerceAtLeast(MIN_DURATION_MS) else 0
        return """{"id":$id,"method":"set_power","params":["$state","$effect",$dur]}""" + "\r\n"
    }

    fun buildSetBrightnessCommand(
        brightness: Int,
        durationMs: Int = 500,
        id: Int = 1,
    ): String {
        val clamped = brightness.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
        val effect = if (durationMs > 0) "smooth" else "sudden"
        val dur = if (durationMs > 0) durationMs.coerceAtLeast(MIN_DURATION_MS) else 0
        return """{"id":$id,"method":"set_bright","params":[$clamped,"$effect",$dur]}""" + "\r\n"
    }

    fun buildSetColorTempCommand(
        colorTemp: Int,
        durationMs: Int = 500,
        id: Int = 1,
    ): String {
        val clamped = colorTemp.coerceIn(MIN_COLOR_TEMP, MAX_COLOR_TEMP)
        val effect = if (durationMs > 0) "smooth" else "sudden"
        val dur = if (durationMs > 0) durationMs.coerceAtLeast(MIN_DURATION_MS) else 0
        return """{"id":$id,"method":"set_ct_abx","params":[$clamped,"$effect",$dur]}""" + "\r\n"
    }

    fun buildSetRgbCommand(
        rgb: Int,
        durationMs: Int = 500,
        id: Int = 1,
    ): String {
        val clamped = rgb.coerceIn(0, 0xFFFFFF)
        val effect = if (durationMs > 0) "smooth" else "sudden"
        val dur = if (durationMs > 0) durationMs.coerceAtLeast(MIN_DURATION_MS) else 0
        return """{"id":$id,"method":"set_rgb","params":[$clamped,"$effect",$dur]}""" + "\r\n"
    }

    /**
     * Atomic Yeelight `set_scene` command for color temperature: powers the bulb on if off and
     * applies both [colorTemp] and [brightness] in a single TCP round-trip (~15–20 ms).
     */
    fun buildSetSceneCtCommand(
        colorTemp: Int,
        brightness: Int,
        id: Int = 1,
    ): String {
        val clampedCt = colorTemp.coerceIn(MIN_COLOR_TEMP, MAX_COLOR_TEMP)
        val clampedBright = brightness.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
        return """{"id":$id,"method":"set_scene","params":["ct",$clampedCt,$clampedBright]}""" + "\r\n"
    }

    /**
     * Atomic Yeelight `set_scene` command for RGB color: powers the bulb on if off and applies
     * both [rgb] and [brightness] in a single TCP round-trip (~15–20 ms).
     */
    fun buildSetSceneRgbCommand(
        rgb: Int,
        brightness: Int,
        id: Int = 1,
    ): String {
        val clampedRgb = rgb.coerceIn(0, 0xFFFFFF)
        val clampedBright = brightness.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
        return """{"id":$id,"method":"set_scene","params":["color",$clampedRgb,$clampedBright]}""" + "\r\n"
    }

    /**
     * Hardware-timed sunrise ramp using Yeelight `start_cf` (mode 2 = color temperature).
     * Runs entirely inside the bulb so the phone can return to sleep immediately.
     */
    fun buildDawnColorFlowCommand(
        endBrightness: Int = 100,
        endColorTemp: Int = DAWN_END_CT,
        durationMinutes: Int = 15,
        id: Int = 1,
    ): String {
        val clampedBright = endBrightness.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
        val clampedEndCt = endColorTemp.coerceIn(MIN_COLOR_TEMP, MAX_COLOR_TEMP)
        val totalMs = (durationMinutes.coerceAtLeast(1) * 60_000L).coerceAtLeast(1_000L)
        val step1Ms = (totalMs * 2L / 5L).coerceAtLeast(500L)
        val step2Ms = (totalMs - step1Ms).coerceAtLeast(500L)
        val midBright = ((MIN_BRIGHTNESS + clampedBright) * 0.45f).roundToInt()
            .coerceIn(MIN_BRIGHTNESS, clampedBright)
        val midCt = ((DAWN_START_CT + clampedEndCt) / 2).coerceIn(MIN_COLOR_TEMP, MAX_COLOR_TEMP)
        val expr = "$step1Ms,2,$midCt,$midBright,$step2Ms,2,$clampedEndCt,$clampedBright"
        // count=2 tuples, action=1 (stay at final state)
        return """{"id":$id,"method":"start_cf","params":[2,1,"$expr"]}""" + "\r\n"
    }

    /**
     * Hardware-timed dimming ramp using Yeelight `start_cf`.
     * When [turnOffAtEnd] is true, action=2 powers the bulb off cleanly when dimming finishes.
     */
    fun buildSunsetDimFlowCommand(
        endBrightness: Int = 10,
        endColorTemp: Int = DAWN_START_CT,
        durationMinutes: Int = 15,
        turnOffAtEnd: Boolean = false,
        id: Int = 1,
    ): String {
        val clampedBright = endBrightness.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
        val clampedCt = endColorTemp.coerceIn(MIN_COLOR_TEMP, MAX_COLOR_TEMP)
        val totalMs = (durationMinutes.coerceAtLeast(1) * 60_000L).coerceAtLeast(1_000L)
        val action = if (turnOffAtEnd) 2 else 1
        val expr = "$totalMs,2,$clampedCt,$clampedBright"
        // count=1 tuple
        return """{"id":$id,"method":"start_cf","params":[1,$action,"$expr"]}""" + "\r\n"
    }

    fun parseGetPropResponse(responseLine: String): YeelightBulbState? {
        val match = GET_PROP_RESULT_REGEX.find(responseLine) ?: return null
        val power = match.groupValues[1]
        val bright = match.groupValues[2].toIntOrNull() ?: return null
        val ct = match.groupValues[3].toIntOrNull() ?: return null
        val rgb = match.groupValues[4].toIntOrNull() ?: return null
        return YeelightBulbState(
            powerOn = power.equals("on", ignoreCase = true),
            brightness = bright,
            colorTemp = ct,
            rgb = rgb,
        )
    }

    fun isOkResponse(responseLine: String): Boolean =
        OK_RESULT_REGEX.containsMatchIn(responseLine)

    /**
     * Maps normalized dawn progress (0.0 -> 1.0) to a gentle sunrise ramp:
     * brightness 1% -> 100% (quadratic curve so early minutes stay soft) and
     * color temperature 2000K (warm candle amber) -> 4500K (crisp daylight).
     */
    fun computeDawnStep(progress: Float): YeelightDawnStep {
        val t = progress.coerceIn(0f, 1f)
        val easedBright = t * t
        val brightness = (MIN_BRIGHTNESS + easedBright * (MAX_BRIGHTNESS - MIN_BRIGHTNESS))
            .roundToInt()
            .coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
        val colorTemp = (DAWN_START_CT + t * (DAWN_END_CT - DAWN_START_CT))
            .roundToInt()
            .coerceIn(MIN_COLOR_TEMP, MAX_COLOR_TEMP)
        return YeelightDawnStep(brightness = brightness, colorTemp = colorTemp)
    }

    /**
     * Parses `assets/yeelight_bulbs.json` or persisted bulb list without regexes or Android `org.json`,
     * guaranteeing identical initialization on both JVM and Android ART ICU runtimes.
     */
    fun parseSeedJson(json: String): List<YeelightBulb> {
        val arrayBody = extractNamedArrayBody(json, "bulbs") ?: return emptyList()
        return extractTopLevelObjects(arrayBody).mapNotNull { obj ->
            val fields = parseFlatJsonObject(obj)
            val ad = fields["ad"] ?: return@mapNotNull null
            val ip = fields["ip"] ?: return@mapNotNull null
            val id = fields["id"] ?: return@mapNotNull null
            val mac = fields["mac"].orEmpty()
            val port = fields["port"]?.toIntOrNull() ?: DEFAULT_PORT

            YeelightBulb(
                ad = ad,
                xiaomiAd = fields["xiaomi_ad"] ?: ad,
                ip = ip,
                port = port,
                id = normalizeHexId(id),
                did = fields["did"].orEmpty(),
                mac = normalizeMac(mac),
                model = fields["model"].orEmpty(),
                ssdpModel = fields["ssdp_model"].orEmpty(),
                fwVer = fields["fw_ver"].orEmpty(),
                ssdpFwVer = fields["ssdp_fw_ver"].orEmpty(),
            )
        }
    }

    private fun extractNamedArrayBody(json: String, fieldName: String): String? {
        val keyToken = "\"$fieldName\""
        val keyIdx = json.indexOf(keyToken)
        if (keyIdx < 0) return null
        val startBracket = json.indexOf('[', keyIdx + keyToken.length)
        if (startBracket < 0) return null

        var depth = 0
        var inString = false
        var escaped = false
        for (i in startBracket until json.length) {
            val ch = json[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    '[' -> depth++
                    ']' -> {
                        depth--
                        if (depth == 0) {
                            return json.substring(startBracket + 1, i)
                        }
                    }
                }
            }
        }
        return null
    }

    private fun extractTopLevelObjects(arrayBody: String): List<String> {
        val result = ArrayList<String>()
        var objStart = -1
        var depth = 0
        var inString = false
        var escaped = false

        for (i in arrayBody.indices) {
            val ch = arrayBody[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    '{' -> {
                        if (depth == 0) objStart = i
                        depth++
                    }
                    '}' -> {
                        depth--
                        if (depth == 0 && objStart >= 0) {
                            result.add(arrayBody.substring(objStart, i + 1))
                            objStart = -1
                        }
                    }
                }
            }
        }
        return result
    }

    private fun parseFlatJsonObject(obj: String): Map<String, String> {
        val map = HashMap<String, String>()
        var i = 0
        val len = obj.length

        fun skipWs() {
            while (i < len && obj[i].isWhitespace()) i++
        }

        fun readJsonString(): String? {
            skipWs()
            if (i >= len || obj[i] != '"') return null
            i++
            val sb = StringBuilder()
            while (i < len) {
                val ch = obj[i++]
                if (ch == '\\' && i < len) {
                    val esc = obj[i++]
                    when (esc) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        else -> sb.append(esc)
                    }
                } else if (ch == '"') {
                    return sb.toString()
                } else {
                    sb.append(ch)
                }
            }
            return null
        }

        while (i < len) {
            skipWs()
            if (i >= len) break
            val ch = obj[i]
            if (ch == '{' || ch == ',' || ch == '}') {
                i++
                continue
            }
            val key = readJsonString() ?: break
            skipWs()
            if (i >= len || obj[i] != ':') break
            i++
            skipWs()
            if (i >= len) break
            val value = if (obj[i] == '"') {
                readJsonString() ?: break
            } else {
                val start = i
                while (i < len && obj[i] != ',' && obj[i] != '}') i++
                obj.substring(start, i).trim()
            }
            map[key] = value
        }
        return map
    }

    fun encodeBulbsJson(bulbs: List<YeelightBulb>): String = buildString {
        append("{\"schema_version\":1,\"bulbs\":[")
        bulbs.forEachIndexed { idx, b ->
            if (idx > 0) append(',')
            append('{')
            append("\"ad\":\"").append(escapeJson(b.ad)).append("\",")
            append("\"xiaomi_ad\":\"").append(escapeJson(b.xiaomiAd)).append("\",")
            append("\"ip\":\"").append(escapeJson(b.ip)).append("\",")
            append("\"port\":").append(b.port).append(',')
            append("\"id\":\"").append(escapeJson(normalizeHexId(b.id))).append("\",")
            append("\"did\":\"").append(escapeJson(b.did)).append("\",")
            append("\"mac\":\"").append(escapeJson(normalizeMac(b.mac))).append("\",")
            append("\"model\":\"").append(escapeJson(b.model)).append("\",")
            append("\"ssdp_model\":\"").append(escapeJson(b.ssdpModel)).append("\",")
            append("\"fw_ver\":\"").append(escapeJson(b.fwVer)).append("\",")
            append("\"ssdp_fw_ver\":\"").append(escapeJson(b.ssdpFwVer)).append('"')
            append('}')
        }
        append("]}")
    }

    private fun escapeJson(value: String): String =
        value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
}
