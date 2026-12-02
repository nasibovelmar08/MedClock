package com.medclock.ui

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.medclock.R

/**
 * Menu layout, as in MyWallet: bottom tabs (swipeable), up to 3 icon buttons at the top,
 * everything else in the "⋮" menu. Stored as "id,-id,…" where "-" means turned off.
 */
object MenuState {
    const val TODAY = "today"
    const val MEDS = "meds"
    const val HISTORY = "history"
    const val DIARY = "diary"
    const val VISITS = "visits"

    const val B_PDF = "pdf"
    const val B_SETTINGS = "settings"
    const val B_TEST = "test"
    const val B_BACKUP = "backup"
    const val B_OCR = "ocr"
    const val B_PROFILE = "profile"

    private const val TABS_DEFAULT = "today,meds,diary,visits,history"
    private const val BUTTONS_DEFAULT = "profile,pdf,settings,-test,-backup,-ocr"
    const val MIN_TABS = 2
    const val MAX_ICONS = 3

    private const val FILE = "settings"
    private const val KEY_TABS = "menu_tabs"
    private const val KEY_BUTTONS = "menu_buttons"

    var tabsRaw by mutableStateOf(TABS_DEFAULT)
        private set
    var buttonsRaw by mutableStateOf(BUTTONS_DEFAULT)
        private set

    fun load(ctx: Context) {
        val sp = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        tabsRaw = sp.getString(KEY_TABS, TABS_DEFAULT) ?: TABS_DEFAULT
        buttonsRaw = sp.getString(KEY_BUTTONS, BUTTONS_DEFAULT) ?: BUTTONS_DEFAULT
    }

    private fun encode(list: List<Pair<String, Boolean>>) =
        list.joinToString(",") { (id, on) -> if (on) id else "-$id" }

    fun saveTabs(ctx: Context, list: List<Pair<String, Boolean>>) {
        tabsRaw = encode(list)
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_TABS, tabsRaw).apply()
    }

    fun saveButtons(ctx: Context, list: List<Pair<String, Boolean>>) {
        buttonsRaw = encode(list)
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_BUTTONS, buttonsRaw).apply()
    }

    /** Known ids in the saved order; unknown ids dropped, missing ones added from the default. */
    private fun parse(s: String, def: String): List<Pair<String, Boolean>> {
        val known = def.split(",").map { it.removePrefix("-") }
        val defaults = def.split(",").associate { it.removePrefix("-") to !it.startsWith("-") }
        val result = mutableListOf<Pair<String, Boolean>>()
        for (raw in s.split(",")) {
            val id = raw.trim().removePrefix("-")
            if (id in known && result.none { it.first == id }) result += id to !raw.trim().startsWith("-")
        }
        for (id in known) if (result.none { it.first == id }) result += id to (defaults[id] ?: false)
        return result
    }

    /** Tabs with the rules applied: "Today" first and on, at least two on. */
    fun tabs(): List<Pair<String, Boolean>> {
        val list = parse(tabsRaw, TABS_DEFAULT).filter { it.first != TODAY }.toMutableList()
        list.add(0, TODAY to true)
        var on = list.count { it.second }
        for (i in list.indices) if (on < MIN_TABS && !list[i].second) {
            list[i] = list[i].first to true
            on++
        }
        return list
    }

    fun buttons(): List<Pair<String, Boolean>> = parse(buttonsRaw, BUTTONS_DEFAULT)

    fun reset(ctx: Context) {
        saveTabs(ctx, parse(TABS_DEFAULT, TABS_DEFAULT))
        saveButtons(ctx, parse(BUTTONS_DEFAULT, BUTTONS_DEFAULT))
    }

    data class Layout(
        val tabs: List<String>,
        val icons: List<String>,
        /** Turned off tabs, first in the "⋮" menu */
        val menuTabs: List<String>,
        /** Buttons that did not fit at the top, and Settings when it is turned off */
        val menuButtons: List<String>,
    ) {
        val hasMenu get() = menuTabs.isNotEmpty() || menuButtons.isNotEmpty()
    }

    fun layout(): Layout {
        val t = tabs()
        val b = buttons()
        val on = b.filter { it.second }.map { it.first }
        val icons = on.take(MAX_ICONS)
        val extra = on.drop(MAX_ICONS).toMutableList()
        if (B_SETTINGS !in on) extra += B_SETTINGS
        return Layout(
            tabs = t.filter { it.second }.map { it.first },
            icons = icons,
            menuTabs = t.filter { !it.second }.map { it.first },
            menuButtons = extra,
        )
    }

    fun tabIcon(id: String): ImageVector = when (id) {
        TODAY -> Icons.Filled.Today
        MEDS -> Icons.Filled.Medication
        DIARY -> Icons.Filled.MonitorHeart
        VISITS -> Icons.Filled.EventAvailable
        else -> Icons.AutoMirrored.Filled.EventNote
    }

    fun tabLabel(id: String): Int = when (id) {
        TODAY -> R.string.tab_today
        MEDS -> R.string.tab_meds
        DIARY -> R.string.tab_diary
        VISITS -> R.string.tab_visits
        else -> R.string.tab_history
    }

    fun buttonIcon(id: String): ImageVector = when (id) {
        B_PDF -> Icons.Filled.PictureAsPdf
        B_TEST -> Icons.Filled.NotificationsActive
        B_BACKUP -> Icons.Filled.Backup
        B_OCR -> Icons.Filled.DocumentScanner
        B_PROFILE -> Icons.Filled.AccountCircle
        else -> Icons.Filled.Settings
    }

    fun buttonLabel(id: String): Int = when (id) {
        B_PDF -> R.string.pdf_button
        B_TEST -> R.string.s_test
        B_BACKUP -> R.string.backup_title
        B_OCR -> R.string.b_ocr
        B_PROFILE -> R.string.profiles
        else -> R.string.settings
    }
}
