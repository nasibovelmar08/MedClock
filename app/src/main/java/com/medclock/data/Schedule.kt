package com.medclock.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

object Schedule {
    val HHMM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun parseTime(s: String): LocalTime? = runCatching { LocalTime.parse(s.trim(), HHMM) }.getOrNull()

    fun parseTimes(s: String): List<LocalTime> =
        s.split(',').mapNotNull { parseTime(it) }.distinct().sorted()

    fun formatTimes(list: List<LocalTime>): String =
        list.distinct().sorted().joinToString(",") { it.format(HHMM) }

    fun intervalTimes(start: LocalTime, hours: Int): List<LocalTime> {
        val step = hours.coerceIn(1, 24) * 60
        val result = mutableListOf<LocalTime>()
        var minutes = 0
        while (minutes < 24 * 60) {
            result += start.plusMinutes(minutes.toLong())
            minutes += step
        }
        return result.distinct().sorted()
    }

    fun timesOf(m: Medicine): List<LocalTime> = when {
        m.asNeeded -> emptyList()
        m.scheduleType == Medicine.TYPE_INTERVAL ->
            intervalTimes(parseTime(m.intervalStart) ?: LocalTime.of(8, 0), m.intervalHours)
        m.scheduleType == Medicine.TYPE_ANCHOR -> Anchors.timesFor(m.anchors)
        else -> parseTimes(m.times)
    }

    /** Own times per weekday (0 = Monday ... 6 = Sunday); a day that is not listed has no doses. */
    fun parseDayTimes(s: String): Map<Int, List<LocalTime>> =
        s.split(';').mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) return@mapNotNull null
            val day = part.substring(0, i).trim().toIntOrNull()?.takeIf { it in 0..6 } ?: return@mapNotNull null
            day to parseTimes(part.substring(i + 1))
        }.toMap()

    fun formatDayTimes(map: Map<Int, List<LocalTime>>): String =
        map.filter { it.key in 0..6 && it.value.isNotEmpty() }.toSortedMap()
            .entries.joinToString(";") { "${it.key}=${formatTimes(it.value)}" }

    /** True when the medicine has its own times for each day of the week. */
    fun hasDayTimes(m: Medicine): Boolean =
        !m.asNeeded && m.scheduleType == Medicine.TYPE_TIMES && m.dayTimes.isNotBlank()

    /** Times of day on one weekday (0 = Monday ... 6 = Sunday). */
    fun timesOnDay(m: Medicine, day: Int): List<LocalTime> =
        if (hasDayTimes(m)) parseDayTimes(m.dayTimes)[day] ?: emptyList() else timesOf(m)

    /** Dose on a date: the last dose step that has started, or the base dose. */
    fun doseOn(m: Medicine, date: LocalDate): String {
        val d = date.toEpochDay()
        return parseSteps(m.doseSteps).filter { it.first <= d }.maxByOrNull { it.first }?.second ?: m.dose
    }

    fun parseSteps(s: String): List<Pair<Long, String>> =
        s.split(';').mapNotNull { part ->
            val i = part.indexOf('|')
            if (i <= 0) return@mapNotNull null
            val day = part.substring(0, i).toLongOrNull() ?: return@mapNotNull null
            day to part.substring(i + 1)
        }.sortedBy { it.first }

    fun formatSteps(list: List<Pair<Long, String>>): String =
        list.filter { it.second.isNotBlank() }.sortedBy { it.first }
            .joinToString(";") { "${it.first}|${it.second.replace(";", ",").replace("|", "/")}" }

    fun isActiveOn(m: Medicine, date: LocalDate): Boolean {
        val d = date.toEpochDay()
        if (d < m.startDate) return false
        if (m.endDate != null && d > m.endDate) return false
        return m.daysMask and (1 shl (date.dayOfWeek.value - 1)) != 0
    }

    /** "Day 3 of 7" for a course with an end date, or null when there is none or it is not running. */
    fun courseDay(m: Medicine, today: LocalDate): Pair<Int, Int>? {
        val end = m.endDate ?: return null
        val d = today.toEpochDay()
        if (d < m.startDate || d > end) return null
        return (d - m.startDate + 1).toInt() to (end - m.startDate + 1).toInt()
    }

    /** All planned dose moments on a date according to the schedule (no creation filter). */
    fun rawOccurrencesOn(m: Medicine, date: LocalDate): List<Long> =
        if (!isActiveOn(m, date)) emptyList()
        else timesOnDay(m, date.dayOfWeek.value - 1).map { moment(m, date.atTime(it)) }.distinct().sorted()

    /** "Every N hours" keeps its own zone, so a flight never changes the gap; the rest follow travel mode. */
    private fun moment(m: Medicine, t: LocalDateTime): Long =
        if (m.scheduleType == Medicine.TYPE_INTERVAL) t.atZone(Travel.zoneOf(m)).toInstant().toEpochMilli()
        else Travel.timeline.resolve(t)

    /** Without travel every dose falls on the date it was planned for. */
    private fun stayedHome(m: Medicine): Boolean = Travel.timeline.segments.size == 1 &&
        (m.scheduleType != Medicine.TYPE_INTERVAL || Travel.zoneOf(m) == Travel.timeline.current)

    private fun occurrencesWithin(m: Medicine, date: LocalDate): List<Long> {
        if (stayedHome(m)) return rawOccurrencesOn(m, date)
        val range = dayStart(date) until dayStart(date.plusDays(1))
        return (-1L..1L).flatMap { rawOccurrencesOn(m, date.plusDays(it)) }.filter { it in range }.distinct().sorted()
    }

    /** Occurrences that existed while the medicine was in the list (for history / today). */
    fun occurrencesOn(m: Medicine, date: LocalDate): List<Long> =
        occurrencesWithin(m, date).filter { t ->
            t >= m.createdAt - 60_000 && (m.archivedAt == null || t < m.archivedAt)
        }

    fun nextAfter(m: Medicine, after: Long): Long? {
        if (m.archivedAt != null) return null
        // A day earlier: after a flight a dose of "yesterday" can still be ahead
        var date = toDate(after).minusDays(1)
        repeat(400) {
            rawOccurrencesOn(m, date).firstOrNull { it > after }?.let { return it }
            if (m.endDate != null && date.toEpochDay() > m.endDate) return null
            date = date.plusDays(1)
        }
        return null
    }

    fun dayStart(date: LocalDate): Long = Travel.timeline.resolve(date.atStartOfDay(), gapDelay = 0)

    fun toDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(Travel.timeline.zoneAt(millis)).toLocalDate()

    fun today(): LocalDate = toDate(System.currentTimeMillis())

    fun timeText(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(Travel.displayZone(millis)).toLocalTime().format(HHMM)

    fun dayName(ctx: android.content.Context, index: Int) = com.medclock.util.Texts.day(ctx, index)

    fun summary(ctx: android.content.Context, m: Medicine): String {
        val parts = mutableListOf<String>()
        if (m.asNeeded) {
            parts += ctx.getString(com.medclock.R.string.prn_label)
            if (m.minIntervalHours > 0) parts += ctx.getString(com.medclock.R.string.prn_min_interval_short, m.minIntervalHours)
            if (m.maxPerDay > 0) parts += ctx.getString(com.medclock.R.string.prn_max_short, m.maxPerDay)
            return parts.joinToString(" · ")
        }
        if (hasDayTimes(m)) {
            // Days with the same times go together: "Mon, Tue 08:00 · Sat, Sun 10:00"
            (0..6).filter { m.daysMask and (1 shl it) != 0 }
                .groupBy { timesOnDay(m, it) }
                .filterKeys { it.isNotEmpty() }
                .forEach { (list, days) ->
                    parts += days.joinToString(", ") { dayName(ctx, it) } + " " + list.joinToString(", ") { it.format(HHMM) }
                }
            if (m.endDate != null) {
                parts += ctx.getString(
                    com.medclock.R.string.sched_until,
                    LocalDate.ofEpochDay(m.endDate).format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
                )
            }
            return parts.joinToString(" · ")
        }
        parts += when (m.scheduleType) {
            Medicine.TYPE_INTERVAL -> ctx.getString(com.medclock.R.string.sched_every, m.intervalHours, m.intervalStart)
            Medicine.TYPE_ANCHOR -> Anchors.parse(m.anchors).joinToString(", ") { (a, o) ->
                Anchors.describe(ctx, a, o) + " (" + Anchors.timeOf(a, o).format(HHMM) + ")"
            }
            else -> timesOf(m).joinToString(", ") { it.format(HHMM) }
        }
        parts += if (m.daysMask == Medicine.ALL_DAYS) ctx.getString(com.medclock.R.string.sched_daily)
        else (0..6).filter { m.daysMask and (1 shl it) != 0 }.joinToString(", ") { dayName(ctx, it) }
        if (m.endDate != null) {
            parts += ctx.getString(
                com.medclock.R.string.sched_until,
                LocalDate.ofEpochDay(m.endDate).format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
            )
        }
        return parts.joinToString(" · ")
    }
}

enum class DoseState { UPCOMING, DUE, TAKEN, SKIPPED, MISSED }

data class DoseItem(
    val medicine: Medicine,
    val time: Long,
    val log: DoseLog?,
    val state: DoseState,
)

object Doses {
    /** Medicines that have a dose planned exactly for [time]: they share one reminder. */
    fun dueAt(medicines: List<Medicine>, time: Long): List<Medicine> = medicines.filter {
        it.archivedAt == null && !it.asNeeded && it.createdAt - 60_000 <= time && Schedule.nextAfter(it, time - 1) == time
    }

    /** How long after the planned time an unanswered dose is shown as "waiting" before "missed". */
    const val MISSED_AFTER_MS = 2 * 60 * 60 * 1000L

    fun stateOf(time: Long, log: DoseLog?, now: Long): DoseState = when (log?.status) {
        DoseLog.TAKEN -> DoseState.TAKEN
        DoseLog.SKIPPED -> DoseState.SKIPPED
        DoseLog.MISSED -> DoseState.MISSED
        else -> when {
            time > now -> DoseState.UPCOMING
            now - time < MISSED_AFTER_MS -> DoseState.DUE
            else -> DoseState.MISSED
        }
    }

    fun forDay(date: LocalDate, medicines: List<Medicine>, logs: List<DoseLog>, now: Long): List<DoseItem> {
        val from = Schedule.dayStart(date)
        val to = Schedule.dayStart(date.plusDays(1))
        val dayLogs = logs.filter { it.scheduledAt in from until to }
        val byKey = dayLogs.associateBy { it.medicineId to it.scheduledAt }
        val medsById = medicines.associateBy { it.id }
        val items = mutableListOf<DoseItem>()
        val used = HashSet<Pair<Long, Long>>()
        for (m in medicines) {
            for (t in Schedule.occurrencesOn(m, date)) {
                val key = m.id to t
                val log = byKey[key]
                used += key
                items += DoseItem(m, t, log, stateOf(t, log, now))
            }
        }
        for (log in dayLogs) {
            val key = log.medicineId to log.scheduledAt
            if (key in used) continue
            val m = medsById[log.medicineId] ?: continue
            items += DoseItem(m, log.scheduledAt, log, stateOf(log.scheduledAt, log, now))
        }
        return items.sortedWith(compareBy({ it.time }, { it.medicine.name }))
    }

    /** Adherence in percent over doses whose outcome is known; null when there were none. */
    fun adherence(items: List<DoseItem>): Int? {
        // As-needed medicines have no plan, so they do not count towards adherence
        val counted = items.filter {
            !it.medicine.asNeeded &&
                (it.state == DoseState.TAKEN || it.state == DoseState.SKIPPED || it.state == DoseState.MISSED)
        }
        if (counted.isEmpty()) return null
        return Math.round(counted.count { it.state == DoseState.TAKEN } * 100f / counted.size)
    }
}

object Stock {
    fun unit(ctx: android.content.Context, form: String): String = ctx.getString(
        when (form) {
            "Таблетка", "Капсула", "Укол", "Ингалятор" -> com.medclock.R.string.unit_pcs
            "Капли" -> com.medclock.R.string.unit_drops
            "Сироп" -> com.medclock.R.string.unit_ml
            else -> com.medclock.R.string.unit_doses
        },
    )

    fun format(v: Double): String =
        if (v == Math.floor(v)) v.toLong().toString() else String.format(java.util.Locale.getDefault(), "%.1f", v)

    private const val KEY_WARN_DAYS = "stock_warn_days"

    /** Warn when the stock lasts this many days or less; 0 = only by the amount set on the medicine. */
    @Volatile
    var warnDays: Int = 5
        private set

    private fun sp(ctx: android.content.Context) =
        ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)

    fun load(ctx: android.content.Context) {
        warnDays = sp(ctx).getInt(KEY_WARN_DAYS, 5)
    }

    fun setWarnDays(ctx: android.content.Context, v: Int) {
        warnDays = v
        sp(ctx).edit().putInt(KEY_WARN_DAYS, v).apply()
    }

    /** Time to buy more: by the amount left or by the days it lasts. */
    fun isLow(m: Medicine): Boolean {
        val s = m.stock ?: return false
        if (coversCourse(m, s)) return false
        if (s <= m.lowStockThreshold) return true
        val days = daysLeft(m) ?: return false
        return warnDays > 0 && days <= warnDays
    }

    /** The course ends before the stock does, so there is nothing to buy. */
    private fun coversCourse(m: Medicine, stock: Double): Boolean {
        val end = m.endDate ?: return false
        if (m.asNeeded) return false
        val now = System.currentTimeMillis()
        val today = Schedule.toDate(now)
        val last = LocalDate.ofEpochDay(end)
        if (last.isBefore(today)) return true
        if (last.isAfter(today.plusDays(60))) return false
        var doses = 0
        var date = today
        while (!date.isAfter(last)) {
            doses += Schedule.rawOccurrencesOn(m, date).count { it > now }
            date = date.plusDays(1)
        }
        // One dose of slack: the next one may have been taken a little early
        return stock >= (doses - 1) * m.stockPerDose
    }

    /** Rough number of days the stock lasts, or null when unknown. */
    fun daysLeft(m: Medicine): Int? {
        val s = m.stock ?: return null
        val perWeek = (0..6).filter { m.daysMask and (1 shl it) != 0 }.sumOf { Schedule.timesOnDay(m, it).size }
        val perDay = perWeek / 7.0 * m.stockPerDose
        if (perDay <= 0) return null
        return (s / perDay).toInt()
    }

    fun text(ctx: android.content.Context, m: Medicine): String? {
        val s = m.stock ?: return null
        val days = daysLeft(m)
        return ctx.getString(com.medclock.R.string.stock_left, format(s), unit(ctx, m.form)) +
            (days?.let { " · " + ctx.getString(com.medclock.R.string.stock_days, it) } ?: "")
    }
}
