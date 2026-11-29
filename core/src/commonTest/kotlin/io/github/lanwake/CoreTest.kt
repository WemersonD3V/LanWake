package io.github.lanwake

import io.github.lanwake.data.Device
import io.github.lanwake.data.DeviceList
import io.github.lanwake.net.Mac
import io.github.lanwake.net.WolPacket
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CoreTest {
    @Test fun macFormats() {
        assertEquals("00:11:22:AA:BB:CC", Mac.format("001122aabbcc"))
        assertEquals("00:11:22:AA:BB:CC", Mac.format("00-11-22-aa-bb-cc"))
        assertNull(Mac.parse("00:11:22"))
    }

    @Test fun packet() {
        val mac = Mac.parse("01:02:03:04:05:06")!!
        val p = WolPacket.magicPacket(mac)
        assertEquals(102, p.size)
        assertContentEquals(mac, p.copyOfRange(96, 102))
        assertEquals(108, WolPacket.magicPacket(mac, mac).size)
    }

    @Test fun target() {
        val d = Device(name = "pc", mac = "00:00:00:00:00:01", broadcast = "", wolPort = 7)
        assertEquals("255.255.255.255" to 7, d.target())
        assertEquals("x.ddns.net" to 9, d.copy(list = DeviceList.WAN, routerHost = "x.ddns.net").target())
    }
}
