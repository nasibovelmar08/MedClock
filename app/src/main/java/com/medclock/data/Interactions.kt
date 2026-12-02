package com.medclock.data

import android.content.Context
import com.medclock.R
import java.time.LocalDate
import kotlin.math.abs

/**
 * Spacing between medicines. There is no drug database offline, so this is:
 *  - rules the person sets on a medicine ("not within N h of X"),
 *  - a small built-in list of well known spacing cases, matched by name.
 * It is a hint, not medical advice, and the app says so.
 */
object Interactions {
    private val GROUPS: Map<String, List<String>> = mapOf(
        "antacid" to listOf(
            "алмагель", "almagel", "маалокс", "maalox", "ренни", "rennie", "гастал", "gastal",
            "фосфалюгель", "phosphalugel", "гевискон", "gaviscon", "антацид", "antacid",
        ),
        "quinolone" to listOf(
            "ципрофлоксацин", "ciprofloxacin", "ципролет", "ципробай", "левофлоксацин", "levofloxacin",
            "офлоксацин", "ofloxacin", "моксифлоксацин", "moxifloxacin", "тетрациклин", "tetracycline",
            "доксициклин", "doxycycline", "юнидокс", "unidox",
        ),
        "iron" to listOf(
            "железо", "dəmir", "сорбифер", "sorbifer", "мальтофер", "maltofer", "тардиферон", "tardyferon",
            "феррум", "ferrum", "актиферрин", "actiferrin", "тотема", "totema", "fenuls", "фенюльс",
        ),
        "calcium" to listOf("кальций", "kalsium", "calcium", "кальцемин", "calcemin", "кальций-д3"),
        "thyroid" to listOf(
            "эутирокс", "euthyrox", "l-тироксин", "тироксин", "thyroxine", "levothyroxine", "левотироксин",
            "баготирокс", "bagothyrox",
        ),
    )

    /** Pairs of groups and the hours to keep between them. */
    private val RULES: List<Triple<String, String, Int>> = listOf(
        Triple("antacid", "quinolone", 4),
        Triple("antacid", "iron", 2),
        Triple("iron", "calcium", 2),
        Triple("thyroid", "calcium", 4),
        Triple("thyroid", "iron", 4),
        Triple("thyroid", "antacid", 4),
        Triple("quinolone", "calcium", 4),
        Triple("quinolone", "iron", 4),
    )

    private fun groupsOf(m: Medicine): Set<String> {
        val n = m.name.lowercase()
        return GROUPS.filterValues { words -> words.any { it in n } }.keys
    }

    fun parseUser(s: String): List<Pair<Long, Int>> =
        s.split(',').mapNotNull { part ->
            val bits = part.split(':')
            if (bits.size != 2) return@mapNotNull null
            val id = bits[0].toLongOrNull() ?: return@mapNotNull null
            val h = bits[1].toIntOrNull() ?: return@mapNotNull null
            if (h <= 0) null else id to h
        }

    fun formatUser(list: List<Pair<Long, Int>>): String =
        list.filter { it.second > 0 }.joinToString(",") { "${it.first}:${it.second}" }

    /** Hours to keep between two medicines, from the person's rules or the built-in list; 0 = none. */
    fun hoursBetween(a: Medicine, b: Medicine): Int {
        val user = maxOf(
            parseUser(a.spacing).firstOrNull { it.first == b.id }?.second ?: 0,
            parseUser(b.spacing).firstOrNull { it.first == a.id }?.second ?: 0,
        )
        val ga = groupsOf(a)
        val gb = groupsOf(b)
        val builtIn = RULES.filter { (x, y, _) -> (x in ga && y in gb) || (y in ga && x in gb) }
            .maxOfOrNull { it.third } ?: 0
        return maxOf(user, builtIn)
    }

    /** Warnings for medicines planned too close on [date]. */
    fun warnings(ctx: Context, meds: List<Medicine>, date: LocalDate): List<String> {
        val active = meds.filter { it.archivedAt == null && !it.asNeeded }
        val out = mutableListOf<String>()
        for (i in active.indices) for (j in i + 1 until active.size) {
            val a = active[i]
            val b = active[j]
            val h = hoursBetween(a, b)
            if (h <= 0) continue
            val ta = Schedule.rawOccurrencesOn(a, date)
            val tb = Schedule.rawOccurrencesOn(b, date)
            val tooClose = ta.any { x -> tb.any { y -> abs(x - y) < h * 3_600_000L } }
            if (tooClose) out += ctx.getString(R.string.inter_warning, a.name, b.name, h)
        }
        return out
    }
}
