package com.medclock.data

import android.content.Context
import com.medclock.R

/** Labels and value texts for the health diary. */
object Health {
    fun label(ctx: Context, type: String): String = ctx.getString(
        when (type) {
            HealthEntry.BP -> R.string.h_bp
            HealthEntry.SUGAR -> R.string.h_sugar
            HealthEntry.TEMP -> R.string.h_temp
            HealthEntry.PULSE -> R.string.h_pulse
            HealthEntry.WEIGHT -> R.string.h_weight
            else -> R.string.h_side
        },
    )

    fun unit(ctx: Context, type: String): String = when (type) {
        HealthEntry.BP -> ctx.getString(R.string.h_unit_bp)
        HealthEntry.SUGAR -> ctx.getString(R.string.h_unit_sugar)
        HealthEntry.TEMP -> "°C"
        HealthEntry.PULSE -> ctx.getString(R.string.h_unit_pulse)
        HealthEntry.WEIGHT -> ctx.getString(R.string.h_unit_weight)
        else -> ""
    }

    private fun num(v: Double?): String = v?.let { Stock.format(it) } ?: "—"

    /** "120/80 mmHg · note", "5,6 mmol/L", or just the note for side effects. */
    fun value(ctx: Context, e: HealthEntry): String {
        val main = when (e.type) {
            HealthEntry.BP -> "${num(e.v1)}/${num(e.v2)} ${unit(ctx, e.type)}"
            HealthEntry.SIDE -> ""
            else -> "${num(e.v1)} ${unit(ctx, e.type)}"
        }.trim()
        return listOf(main, e.note).filter { it.isNotBlank() }.joinToString(" · ")
    }

    /** Second field only for blood pressure. */
    fun hasTwoValues(type: String) = type == HealthEntry.BP
    fun hasValue(type: String) = type != HealthEntry.SIDE
}
