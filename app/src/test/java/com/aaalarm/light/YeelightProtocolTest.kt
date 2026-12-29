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
}
