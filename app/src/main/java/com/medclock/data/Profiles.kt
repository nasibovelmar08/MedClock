package com.medclock.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import com.medclock.R

/** Which person's medicines are on screen. Reminders work for every profile. */
object ProfileState {
    private const val FILE = "settings"
    private const val KEY = "profile"

    var current by mutableLongStateOf(1L)
        private set

    fun load(ctx: Context) {
        current = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getLong(KEY, 1L)
    }

    fun set(ctx: Context, id: Long) {
        current = id
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putLong(KEY, id).apply()
    }

    fun displayName(ctx: Context, p: Profile?): String =
        if (p == null || p.name.isBlank()) ctx.getString(R.string.profile_me) else p.name

    /** Avatar colours for profiles. */
    val COLORS = listOf(0xFF0E7C7B, 0xFF6750A4, 0xFFB5651D, 0xFF2E7D32, 0xFFC62828, 0xFF1565C0)

    fun color(p: Profile?): Long = COLORS[((p?.color ?: 0) % COLORS.size).let { if (it < 0) 0 else it }]
}
