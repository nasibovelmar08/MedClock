package com.medclock.util

import android.content.Context

object Prefs {
    private const val FILE = "settings"
    private const val KEY_RENOTIFY = "renotify_minutes"
    private const val KEY_MAX_REPEATS = "max_repeats"
    const val SNOOZE_MINUTES = 10

    private fun sp(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun renotifyMinutes(ctx: Context): Int = sp(ctx).getInt(KEY_RENOTIFY, 10)
    fun setRenotifyMinutes(ctx: Context, v: Int) = sp(ctx).edit().putInt(KEY_RENOTIFY, v).apply()

    fun maxRepeats(ctx: Context): Int = sp(ctx).getInt(KEY_MAX_REPEATS, 6)
    fun setMaxRepeats(ctx: Context, v: Int) = sp(ctx).edit().putInt(KEY_MAX_REPEATS, v).apply()
}
