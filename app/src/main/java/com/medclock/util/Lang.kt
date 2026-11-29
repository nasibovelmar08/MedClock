package com.medclock.util

import android.content.Context
import android.content.res.Configuration
import com.medclock.R
import java.util.Locale

/**
 * App language: follows the phone ("") or is fixed to ru / az / en.
 * Every place that builds text outside an Activity (notifications, widget, PDF) uses [wrap].
 */
object Lang {
    val SUPPORTED = listOf("ru", "az", "en")
    private const val FILE = "settings"
    private const val KEY = "language"

    fun saved(ctx: Context): String =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, "") ?: ""

    fun save(ctx: Context, lang: String) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, lang).commit()
    }

    fun wrap(ctx: Context): Context {
        val lang = saved(ctx)
        if (lang.isBlank()) {
            Locale.setDefault(android.content.res.Resources.getSystem().configuration.locales[0])
            return ctx
        }
        val locale = Locale(lang)
        Locale.setDefault(locale)
        val cfg = Configuration(ctx.resources.configuration)
        cfg.setLocale(locale)
        return ctx.createConfigurationContext(cfg)
    }

    /** Locale used for dates and numbers in the chosen language. */
    fun locale(ctx: Context): Locale = wrap(ctx).resources.configuration.locales[0]

    /** Name of a language in that language, for the picker. */
    fun nativeName(lang: String): String = when (lang) {
        "ru" -> "Русский"
        "az" -> "Azərbaycanca"
        "en" -> "English"
        else -> lang
    }
}

/** Translations for values that are stored in the database as fixed (Russian) keys. */
object Texts {
    /** Stored form key -> label. Keys stay Russian so data from older versions keeps working. */
    val FORM_KEYS = listOf("Таблетка", "Капсула", "Капли", "Сироп", "Укол", "Мазь", "Ингалятор", "Другое")

    fun form(ctx: Context, key: String): String = when (key) {
        "Таблетка" -> ctx.getString(R.string.form_tablet)
        "Капсула" -> ctx.getString(R.string.form_capsule)
        "Капли" -> ctx.getString(R.string.form_drops)
        "Сироп" -> ctx.getString(R.string.form_syrup)
        "Укол" -> ctx.getString(R.string.form_injection)
        "Мазь" -> ctx.getString(R.string.form_ointment)
        "Ингалятор" -> ctx.getString(R.string.form_inhaler)
        "Другое" -> ctx.getString(R.string.form_other)
        else -> key
    }

    val NOTE_RES = listOf(
        R.string.note_before, R.string.note_after, R.string.note_during,
        R.string.note_empty, R.string.note_bed, R.string.note_water,
    )

    /** OCR note keys -> text in the current language. */
    fun ocrNote(ctx: Context, key: String): String = when (key) {
        "before" -> ctx.getString(R.string.note_before)
        "after" -> ctx.getString(R.string.note_after)
        "during" -> ctx.getString(R.string.note_during)
        "empty" -> ctx.getString(R.string.note_empty)
        "bed" -> ctx.getString(R.string.note_bed)
        else -> key
    }

    private val DAYS = listOf(
        R.string.day_1, R.string.day_2, R.string.day_3, R.string.day_4,
        R.string.day_5, R.string.day_6, R.string.day_7,
    )

    fun day(ctx: Context, index: Int): String = ctx.getString(DAYS[index])
}
