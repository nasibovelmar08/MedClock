package com.medclock.data

import android.content.Context
import com.medclock.R
import java.time.LocalTime

/**
 * Daily routine the person sets in Settings: wake up, meals, sleep.
 * Medicines of TYPE_ANCHOR are tied to these ("30 min before breakfast"),
 * so moving breakfast moves their reminders.
 */
object Anchors {
    const val WAKE = "WAKE"
    const val BREAKFAST = "BREAKFAST"
    const val LUNCH = "LUNCH"
    const val DINNER = "DINNER"
    const val BED = "BED"
    val ALL = listOf(WAKE, BREAKFAST, LUNCH, DINNER, BED)

    /** Offsets offered in the editor, in minutes. */
    val OFFSETS = listOf(-60, -30, -15, 0, 15, 30, 60, 120)

    private val DEFAULTS = mapOf(
        WAKE to LocalTime.of(7, 0),
        BREAKFAST to LocalTime.of(8, 0),
        LUNCH to LocalTime.of(13, 0),
        DINNER to LocalTime.of(19, 0),
        BED to LocalTime.of(23, 0),
    )

    private const val FILE = "settings"
    private val current = DEFAULTS.toMutableMap()

    fun load(ctx: Context) {
        val sp = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        for (a in ALL) {
            current[a] = Schedule.parseTime(sp.getString("anchor_$a", "") ?: "") ?: DEFAULTS.getValue(a)
        }
    }

    fun get(a: String): LocalTime = current[a] ?: DEFAULTS[a] ?: LocalTime.of(8, 0)

    fun set(ctx: Context, a: String, t: LocalTime) {
        current[a] = t
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("anchor_$a", t.format(Schedule.HHMM)).apply()
    }

    fun all(): Map<String, String> = ALL.associateWith { get(it).format(Schedule.HHMM) }

    fun parse(s: String): List<Pair<String, Int>> =
        s.split(',').mapNotNull { part ->
            val bits = part.split(':')
            if (bits.size != 2 || bits[0] !in ALL) return@mapNotNull null
            bits[0] to (bits[1].toIntOrNull() ?: 0)
        }

    fun format(list: List<Pair<String, Int>>): String = list.joinToString(",") { "${it.first}:${it.second}" }

    fun timeOf(anchor: String, offset: Int): LocalTime = get(anchor).plusMinutes(offset.toLong())

    fun timesFor(s: String): List<LocalTime> = parse(s).map { timeOf(it.first, it.second) }.distinct().sorted()

    fun label(ctx: Context, a: String): String = ctx.getString(
        when (a) {
            WAKE -> R.string.anchor_wake
            BREAKFAST -> R.string.anchor_breakfast
            LUNCH -> R.string.anchor_lunch
            DINNER -> R.string.anchor_dinner
            else -> R.string.anchor_bed
        },
    )

    /** "30 min before breakfast", "with dinner", "1 h after lunch". */
    fun describe(ctx: Context, a: String, offset: Int): String {
        val what = label(ctx, a).lowercase()
        return when {
            offset == 0 -> ctx.getString(R.string.anchor_at, what)
            offset < 0 -> ctx.getString(R.string.anchor_before, offsetText(ctx, -offset), what)
            else -> ctx.getString(R.string.anchor_after, offsetText(ctx, offset), what)
        }
    }

    fun offsetText(ctx: Context, minutes: Int): String =
        if (minutes % 60 == 0) ctx.getString(R.string.hours_short, minutes / 60) else ctx.getString(R.string.min_short, minutes)
}
