package com.medclock.data

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Which time zone the schedule followed and since when. Keeping the past zones means a flight
 * does not rewrite the history: doses before the flight stay at their old moments.
 */
class ZoneTimeline(val segments: List<Segment>) {
    data class Segment(val from: Long, val zone: ZoneId)

    init {
        require(segments.isNotEmpty())
    }

    val first: ZoneId get() = segments.first().zone
    val current: ZoneId get() = segments.last().zone

    fun zoneAt(millis: Long): ZoneId = (segments.lastOrNull { it.from <= millis } ?: segments.first()).zone

    /**
     * The one moment when the local date and time [t] counts.
     *  - Flying west the clock goes back, and 08:00 comes twice: only the first one counts,
     *    so a dose that was already planned is not planned again.
     *  - Flying east some hours never come: doses in that gap move to [gapDelay] ms after the change,
     *    and several doses of one medicine in the gap become one.
     */
    fun resolve(t: LocalDateTime, gapDelay: Long = GAP_DELAY_MS): Long {
        for (i in segments.indices) {
            val s = segments[i]
            val at = t.atZone(s.zone).toInstant().toEpochMilli()
            if (at < s.from) return s.from + gapDelay
            val end = segments.getOrNull(i + 1)?.from ?: Long.MAX_VALUE
            if (at < end) return at
        }
        return t.atZone(current).toInstant().toEpochMilli()
    }

    /** The schedule follows [zone] from [now] on. */
    fun switchTo(zone: ZoneId, now: Long): ZoneTimeline {
        if (zone == current) return this
        val kept = segments.filterIndexed { i, s -> i == 0 || s.from < now }
        return if (kept.last().zone == zone) ZoneTimeline(kept) else ZoneTimeline(kept + Segment(now, zone))
    }

    fun format(): String = segments.joinToString(";") { "${it.from}|${it.zone.id}" }

    companion object {
        const val GAP_DELAY_MS = 60_000L

        fun of(zone: ZoneId) = ZoneTimeline(listOf(Segment(Long.MIN_VALUE, zone)))

        fun parse(s: String?): ZoneTimeline? {
            if (s.isNullOrBlank()) return null
            val list = s.split(';').mapNotNull { part ->
                val from = part.substringBefore('|').toLongOrNull() ?: return@mapNotNull null
                val zone = parseZone(part.substringAfter('|', "")) ?: return@mapNotNull null
                Segment(from, zone)
            }.sortedBy { it.from }
            return if (list.isEmpty()) null else ZoneTimeline(list)
        }

        fun parseZone(id: String?): ZoneId? =
            if (id.isNullOrBlank()) null else runCatching { ZoneId.of(id) }.getOrNull()

        fun sameClock(a: ZoneId, b: ZoneId, now: Long): Boolean {
            val at = Instant.ofEpochMilli(now)
            return a.rules.getOffset(at) == b.rules.getOffset(at)
        }
    }
}
