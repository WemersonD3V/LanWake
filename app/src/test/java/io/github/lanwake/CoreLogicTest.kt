package io.github.lanwake

import io.github.lanwake.data.Recurrence
import io.github.lanwake.data.Schedule
import io.github.lanwake.net.Mac
import io.github.lanwake.net.NetInfo
import io.github.lanwake.net.Wol
import io.github.lanwake.work.Scheduling
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.Inet4Address
import java.net.InetAddress
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class CoreLogicTest {
    private val zone = ZoneId.of("America/Sao_Paulo")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone)
    private fun sched(r: Recurrence, f: Schedule.() -> Schedule = { this }) =
        Schedule(deviceIds = listOf("x"), recurrence = r, zoneId = zone.id).f()

    @Test fun macParsing() {
        val expected = byteArrayOf(0x00, 0x11, 0x22, 0x33, 0x44, 0x55)
        listOf("00:11:22:33:44:55", "00-11-22-33-44-55", "0011.2233.4455", "001122334455").forEach {
            assertArrayEquals(it, expected, Mac.parse(it))
        }
        assertNull(Mac.parse("00:11:22:33:44"))
        assertNull(Mac.parse("zz:11:22:33:44:55"))
        assertEquals("AA:BB:CC:DD:EE:FF", Mac.format("aabbccddeeff"))
    }

    @Test fun magicPacketLayout() {
        val mac = Mac.parse("01:02:03:04:05:06")!!
        val p = Wol.magicPacket(mac)
        assertEquals(102, p.size)
        for (i in 0 until 6) assertEquals(0xFF.toByte(), p[i])
        for (rep in 0 until 16) assertArrayEquals(mac, p.copyOfRange(6 + rep * 6, 12 + rep * 6))
        val withSecure = Wol.magicPacket(mac, Mac.parse("AA:BB:CC:DD:EE:FF"))
        assertEquals(108, withSecure.size)
        assertEquals(0xFF.toByte(), withSecure.last())
    }

    @Test fun dailyRollsToNextDay() {
        val s = sched(Recurrence.DAILY) { copy(hour = 8, minute = 0) }
        assertEquals(at(2026, 1, 10, 8, 0), Scheduling.nextRun(s, at(2026, 1, 10, 7, 59)))
        assertEquals(at(2026, 1, 11, 8, 0), Scheduling.nextRun(s, at(2026, 1, 10, 8, 0)))
    }

    @Test fun weeklyPicksNextSelectedDay() {
        // 2026-01-09 é sexta-feira; dias seg(1) e qua(3)
        val s = sched(Recurrence.WEEKLY) { copy(hour = 6, minute = 30, weekdays = setOf(1, 3)) }
        assertEquals(at(2026, 1, 12, 6, 30), Scheduling.nextRun(s, at(2026, 1, 9, 12, 0)))
        assertNull(Scheduling.nextRun(s.copy(weekdays = emptySet()), at(2026, 1, 9, 12, 0)))
    }

    @Test fun monthlyClampsShortMonths() {
        val s = sched(Recurrence.MONTHLY) { copy(dayOfMonth = 31, hour = 9, minute = 0) }
        assertEquals(at(2026, 2, 28, 9, 0), Scheduling.nextRun(s, at(2026, 2, 1, 0, 0)))
    }

    @Test fun hourlyAndEveryMinutes() {
        val h = sched(Recurrence.HOURLY) { copy(minute = 15) }
        assertEquals(at(2026, 1, 1, 10, 15), Scheduling.nextRun(h, at(2026, 1, 1, 10, 0)))
        assertEquals(at(2026, 1, 1, 11, 15), Scheduling.nextRun(h, at(2026, 1, 1, 10, 15)))
        val e = sched(Recurrence.EVERY_MINUTES) { copy(everyMinutes = 30) }
        assertEquals(at(2026, 1, 1, 10, 30), Scheduling.nextRun(e, at(2026, 1, 1, 10, 0)))
    }

    @Test fun onceInPastIsNull() {
        val s = sched(Recurrence.ONCE) { copy(dateEpochDay = LocalDate.of(2026, 1, 1).toEpochDay(), hour = 8, minute = 0) }
        assertEquals(at(2026, 1, 1, 8, 0), Scheduling.nextRun(s, at(2025, 12, 31, 23, 0)))
        assertNull(Scheduling.nextRun(s, at(2026, 1, 1, 9, 0)))
    }

    @Test fun subnetBroadcastAndHosts() {
        val sn = NetInfo.Subnet(InetAddress.getByName("192.168.1.37") as Inet4Address, 24)
        assertEquals("192.168.1.255", sn.broadcast)
        val hosts = sn.hosts()
        assertEquals(253, hosts.size) // .1-.254 sem o próprio IP
        assertEquals("192.168.1.1", hosts.first())
        assertEquals("10.0.3.255", NetInfo.Subnet(InetAddress.getByName("10.0.1.5") as Inet4Address, 22).broadcast)
    }
}
