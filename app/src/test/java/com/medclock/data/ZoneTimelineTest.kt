package com.medclock.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ZoneTimelineTest {
    private val baku = ZoneId.of("Asia/Baku") // UTC+4
    private val london = ZoneId.of("Europe/London") // UTC+0 in winter

    private fun at(zone: ZoneId, day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2027, 1, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun local(day: Int, hour: Int) = LocalDateTime.of(2027, 1, day, hour, 0)

    @Test
    fun oneZone() {
        assertEquals(at(baku, 10, 8), ZoneTimeline.of(baku).resolve(local(10, 8)))
    }

    @Test
    fun flyingWestDoesNotRepeatATakenDose() {
        // Baku 08:30 is London 04:30: 08:00 would come a second time
        val t = ZoneTimeline.of(baku).switchTo(london, at(baku, 10, 8, 30))
        assertEquals(at(baku, 10, 8), t.resolve(local(10, 8)))
        assertEquals(at(london, 10, 14), t.resolve(local(10, 14)))
        assertEquals(at(london, 11, 8), t.resolve(local(11, 8)))
    }

    @Test
    fun flyingEastMergesDosesOfTheLostHours() {
        // London 07:00 is Baku 11:00: 08:00 and 10:00 never come
        val change = at(london, 10, 7)
        val t = ZoneTimeline.of(london).switchTo(baku, change)
        assertEquals(change + ZoneTimeline.GAP_DELAY_MS, t.resolve(local(10, 8)))
        assertEquals(change + ZoneTimeline.GAP_DELAY_MS, t.resolve(local(10, 10)))
        assertEquals(at(baku, 10, 14), t.resolve(local(10, 14)))
        assertEquals(at(london, 9, 8), t.resolve(local(9, 8)))
    }

    @Test
    fun historyKeepsItsZoneAfterTheReturn() {
        val t = ZoneTimeline.of(baku)
            .switchTo(london, at(baku, 10, 12))
            .switchTo(baku, at(baku, 20, 12))
        assertEquals(at(baku, 5, 8), t.resolve(local(5, 8)))
        assertEquals(at(london, 15, 8), t.resolve(local(15, 8)))
        assertEquals(at(baku, 25, 8), t.resolve(local(25, 8)))
        assertEquals(london, t.zoneAt(at(london, 15, 8)))
    }

    @Test
    fun sameZoneChangesNothing() {
        val t = ZoneTimeline.of(baku)
        assertSame(t, t.switchTo(baku, at(baku, 10, 8)))
    }

    @Test
    fun savedAndRead() {
        val t = ZoneTimeline.of(baku).switchTo(london, at(baku, 10, 8))
        assertEquals(t.segments, ZoneTimeline.parse(t.format())!!.segments)
    }
}
