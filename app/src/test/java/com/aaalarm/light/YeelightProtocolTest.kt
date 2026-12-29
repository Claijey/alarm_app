package com.aaalarm.light

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class YeelightProtocolTest {

    @Test
    fun `parses project yeelight_bulbs seed asset accurately`() {
        val assetFile = File("src/main/assets/yeelight_bulbs.json")
            .takeIf { it.exists() }
            ?: File("app/src/main/assets/yeelight_bulbs.json")
        assertTrue("yeelight_bulbs.json should exist", assetFile.exists())

        val bulbs = YeelightProtocol.parseSeedJson(assetFile.readText(Charsets.UTF_8))
        assertEquals(3, bulbs.size)
        assertEquals(listOf("Ampul Orta", "Ampul Masa", "Ampul Dolap"), bulbs.map { it.ad })

        val orta = bulbs[0]
        assertEquals("192.168.0.210", orta.ip)
        assertEquals(55443, orta.port)
        assertEquals("0x000000001b18b401", orta.id)
        assertEquals("B4:60:ED:4C:DC:15", orta.mac)
        assertEquals("yeelink.light.colorc", orta.model)
    }

    @Test
    fun `normalizes short and full hex ids identically`() {
        assertEquals(
            "0x000000001b18b401",
            YeelightProtocol.normalizeHexId("0x1B18B401"),
        )
        assertEquals(
            YeelightProtocol.normalizeHexId("0x000000001b18c1ba"),
            YeelightProtocol.normalizeHexId("1b18c1ba"),
        )
    }

    @Test
    fun `parses SSDP wifi_bulb response and extracts live state`() {
        val raw = """
            HTTP/1.1 200 OK
            Cache-Control: max-age=3600
            Location: yeelight://192.168.0.162:55443
            id: 0x000000001b18c1ba
            model: colorc
            fw_ver: 16
            power: on
            bright: 100
            ct: 3578
            rgb: 52735
        """.trimIndent()

        val record = YeelightProtocol.parseSsdpResponse(raw)
        assertNotNull(record)
        assertEquals("192.168.0.162", record!!.ip)
        assertEquals(55443, record.port)
        assertEquals("0x000000001b18c1ba", record.id)
        assertEquals("colorc", record.model)
        assertEquals("16", record.fwVer)
        assertNotNull(record.state)
        assertTrue(record.state!!.powerOn)
        assertEquals(100, record.state!!.brightness)
        assertEquals(3578, record.state!!.colorTemp)
        assertEquals(52735, record.state!!.rgb)
    }

    @Test
    fun `resolveIpUpdates detects DHCP IP changes by bulb id`() {
        val seed = listOf(
            YeelightBulb(ad = "Ampul Orta", ip = "192.168.0.210", id = "0x000000001b18b401", mac = "B4:60:ED:4C:DC:15"),
            YeelightBulb(ad = "Ampul Masa", ip = "192.168.0.162", id = "0x000000001b18c1ba", mac = "B4:60:ED:4C:E9:CE"),
        )
        val discovered = listOf(
            YeelightDiscoveryRecord(ip = "192.168.0.210", port = 55443, id = "0x000000001b18b401", model = "colorc", fwVer = "16", state = null),
            YeelightDiscoveryRecord(ip = "192.168.0.199", port = 55443, id = "0x1b18c1ba", model = "colorc", fwVer = "16", state = null),
        )

        val updates = YeelightProtocol.resolveIpUpdates(seed, discovered)
        assertEquals(mapOf("0x000000001b18c1ba" to "192.168.0.199"), updates)
    }

    @Test
    fun `builds valid CRLF-terminated Yeelight JSON-RPC commands`() {
        assertEquals(
            """{"id":1,"method":"get_prop","params":["power","bright","ct","rgb"]}""" + "\r\n",
            YeelightProtocol.buildGetPropCommand(),
        )
        assertEquals(
            """{"id":2,"method":"set_power","params":["on","smooth",500]}""" + "\r\n",
            YeelightProtocol.buildSetPowerCommand(on = true, durationMs = 500, id = 2),
        )
        assertEquals(
            """{"id":3,"method":"set_bright","params":[100,"sudden",0]}""" + "\r\n",
            YeelightProtocol.buildSetBrightnessCommand(brightness = 150, durationMs = 0, id = 3),
        )
        assertEquals(
            """{"id":4,"method":"set_ct_abx","params":[1700,"smooth",30]}""" + "\r\n",
            YeelightProtocol.buildSetColorTempCommand(colorTemp = 1200, durationMs = 10, id = 4),
        )
    }

    @Test
    fun `parses get_prop and ok responses and rejects error payloads`() {
        val state = YeelightProtocol.parseGetPropResponse("""{"id":1,"result":["on","100","4000","16711680"]}""")
        assertNotNull(state)
        assertTrue(state!!.powerOn)
        assertEquals(100, state.brightness)
        assertEquals(4000, state.colorTemp)
        assertEquals(16711680, state.rgb)

        assertTrue(YeelightProtocol.isOkResponse("""{"id":1,"result":["ok"]}"""))
        assertFalse(YeelightProtocol.isOkResponse("""{"id":1,"error":{"code":-1,"message":"unsupported"}}"""))
        assertNull(YeelightProtocol.parseGetPropResponse("""{"id":1,"error":{"code":-1,"message":"fail"}}"""))
    }

    @Test
    fun `computes smooth sunrise dawn ramp from warm dim to crisp daylight`() {
        val start = YeelightProtocol.computeDawnStep(0f)
        val mid = YeelightProtocol.computeDawnStep(0.5f)
        val end = YeelightProtocol.computeDawnStep(1f)

        assertEquals(1, start.brightness)
        assertEquals(2000, start.colorTemp)
        assertTrue(mid.brightness in 20..30)
        assertEquals(3250, mid.colorTemp)
        assertEquals(100, end.brightness)
        assertEquals(4500, end.colorTemp)
    }

    @Test
    fun `encodes and parses paired bulbs JSON round-trip including empty MAC`() {
        val input = listOf(
            YeelightBulb(
                ad = "Masa \"Lamba\"",
                ip = "192.168.0.162",
                id = "0x1b18c1ba",
                mac = "",
                model = "yeelink.light.colorc",
            ),
            YeelightBulb(
                ad = "Ampul Orta",
                ip = "192.168.0.210",
                id = "0x000000001b18b401",
                mac = "b4:60:ed:4c:dc:15",
                model = "yeelink.light.colorc",
            ),
        )
        val encoded = YeelightProtocol.encodeBulbsJson(input)
        val decoded = YeelightProtocol.parseSeedJson(encoded)

        assertEquals(2, decoded.size)
        assertEquals("Masa \"Lamba\"", decoded[0].ad)
        assertEquals("0x000000001b18c1ba", decoded[0].id)
        assertEquals("", decoded[0].mac)
        assertEquals("B4:60:ED:4C:DC:15", decoded[1].mac)
    }

    @Test
    fun `builds hardware start_cf dawn and sunset flow commands`() {
        val dawn = YeelightProtocol.buildDawnColorFlowCommand(
            endBrightness = 100,
            endColorTemp = 4500,
            durationMinutes = 10,
            id = 5,
        )
        assertTrue(dawn.startsWith("""{"id":5,"method":"start_cf","params":[2,1,"""))
        assertTrue(dawn.contains(",2,3250,45,"))
        assertTrue(dawn.contains(",2,4500,100\"]}"))
        assertTrue(dawn.endsWith("\r\n"))

        val sunsetOff = YeelightProtocol.buildSunsetDimFlowCommand(
            endBrightness = 1,
            endColorTemp = 2000,
            durationMinutes = 15,
            turnOffAtEnd = true,
            id = 6,
        )
        assertEquals(
            """{"id":6,"method":"start_cf","params":[1,2,"900000,2,2000,1"]}""" + "\r\n",
            sunsetOff,
        )
    }

    @Test
    fun `resolves LightSchedule target bulbs and CSV encoding cleanly`() {
        val bulbs = listOf(
            YeelightBulb(ad = "Ampul Orta", ip = "192.168.0.210", id = "0x000000001b18b401", mac = "B4:60:ED:4C:DC:15"),
            YeelightBulb(ad = "Ampul Masa", ip = "192.168.0.162", id = "0x000000001b18c1ba", mac = "B4:60:ED:4C:E9:CE"),
        )
        val csv = LightSchedule.encodeBulbIdsCsv(setOf("0x1b18c1ba"))
        assertEquals("0x000000001b18c1ba", csv)

        val single = LightSchedule(targetBulbIds = LightSchedule.parseBulbIdsCsv(csv))
        assertEquals(listOf("Ampul Masa"), single.resolveTargets(bulbs).map { it.ad })
        assertEquals("Ampul Masa", single.formatTargetSummary(bulbs))

        val all = LightSchedule(targetBulbIds = emptySet())
        assertEquals(2, all.resolveTargets(bulbs).size)
        assertEquals("Tüm ampuller", all.formatTargetSummary(bulbs))
    }

    @Test
    fun `parses bulb names containing braces and brackets safely`() {
        val tricky = listOf(
            YeelightBulb(
                ad = "Oda {1} [Gu10]",
                ip = "192.168.0.34",
                id = "0x000000001b183b3c",
                mac = "B4:60:ED:4C:63:50",
            ),
        )
        val encoded = YeelightProtocol.encodeBulbsJson(tricky)
        val decoded = YeelightProtocol.parseSeedJson(encoded)
        assertEquals(1, decoded.size)
        assertEquals("Oda {1} [Gu10]", decoded[0].ad)
    }

    @Test
    fun `YeelightProtocol regex sources escape literal closing brackets for Android ICU`() {
        val sourceFile = File("src/main/java/com/aaalarm/light/YeelightProtocol.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/java/com/aaalarm/light/YeelightProtocol.kt")
        val regexLines = sourceFile.readLines().filter { it.contains("Regex(") }
        assertTrue(regexLines.isNotEmpty())
        regexLines.forEach { line ->
            // Must not contain raw unescaped `}` or trailing unescaped `]` outside character classes
            assertFalse("Unexpected unescaped brace in: $line", Regex("""(?<!\\)[{}]""").containsMatchIn(line))
        }
    }

    @Test
    fun `builds atomic set_scene commands for ct and rgb`() {
        assertEquals(
            """{"id":7,"method":"set_scene","params":["ct",4500,100]}""" + "\r\n",
            YeelightProtocol.buildSetSceneCtCommand(colorTemp = 4500, brightness = 100, id = 7),
        )
        assertEquals(
            """{"id":8,"method":"set_scene","params":["color",16747563,60]}""" + "\r\n",
            YeelightProtocol.buildSetSceneRgbCommand(rgb = 0xFF8C2B, brightness = 60, id = 8),
        )
    }

    @Test
    fun `extracts JSON-RPC response id and ignores unsolicited props notifications`() {
        assertEquals(102, YeelightProtocol.extractResponseId("""{"id":102,"result":["ok"]}"""))
        assertEquals(4, YeelightProtocol.extractResponseId("""{"id": 4, "result":["on","10","4000","16769280"]}"""))
        assertNull(YeelightProtocol.extractResponseId("""{"method":"props","params":{"power":"on"}}"""))
    }

    @Test
    fun `builds MiIO wake packet and parses device id from reply`() {
        val hello = YeelightProtocol.buildMiioWakePacket()
        assertEquals(32, hello.size)
        assertEquals(0x21, hello[0].toInt() and 0xFF)
        assertEquals(0x31, hello[1].toInt() and 0xFF)

        val reply = ByteArray(32) { 0xFF.toByte() }
        reply[0] = 0x21
        reply[1] = 0x31
        reply[8] = 0x1B
        reply[9] = 0x18
        reply[10] = 0xB4.toByte()
        reply[11] = 0x01
        assertEquals("0x000000001b18b401", YeelightProtocol.parseMiioWakeResponseId(reply))
        assertNull(YeelightProtocol.parseMiioWakeResponseId(ByteArray(8)))
    }
}
