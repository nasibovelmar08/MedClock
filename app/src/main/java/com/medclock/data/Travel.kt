package com.medclock.data

import android.content.Context
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/** Travel mode: what the schedule does when the phone moves to another time zone. */
object Travel {
    /** 08:00 is 08:00 wherever the phone is. */
    const val LOCAL = "LOCAL"

    /** 08:00 is 08:00 at home, whatever the clock shows here. */
    const val HOME = "HOME"

    private const val FILE = "settings"
    private const val KEY_MODE = "travel_mode"
    private const val KEY_HOME = "travel_home"
    private const val KEY_ZONES = "travel_zones"
    private const val KEY_DEVICE = "travel_device"

    @Volatile
    var mode: String = LOCAL
        private set

    @Volatile
    var home: ZoneId = ZoneId.systemDefault()
        private set

    @Volatile
    var timeline: ZoneTimeline = ZoneTimeline.of(ZoneId.systemDefault())
        private set

    private fun sp(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun persist(ctx: Context) {
        sp(ctx).edit()
            .putString(KEY_MODE, mode)
            .putString(KEY_HOME, home.id)
            .putString(KEY_ZONES, timeline.format())
            .apply()
    }

    fun load(ctx: Context) {
        val device = ZoneId.systemDefault()
        mode = if (sp(ctx).getString(KEY_MODE, LOCAL) == HOME) HOME else LOCAL
        home = ZoneTimeline.parseZone(sp(ctx).getString(KEY_HOME, null)) ?: device
        timeline = ZoneTimeline.parse(sp(ctx).getString(KEY_ZONES, null)) ?: ZoneTimeline.of(device)
        persist(ctx)
    }

    private fun follow(ctx: Context) {
        val target = if (mode == HOME) home else ZoneId.systemDefault()
        timeline = timeline.switchTo(target, System.currentTimeMillis())
        persist(ctx)
    }

    /** Follows the phone's time zone. Returns true when the phone clock has moved since the last check. */
    @Synchronized
    fun sync(ctx: Context): Boolean {
        val device = ZoneId.systemDefault()
        val before = ZoneTimeline.parseZone(sp(ctx).getString(KEY_DEVICE, null))
        follow(ctx)
        if (before == device) return false
        sp(ctx).edit().putString(KEY_DEVICE, device.id).apply()
        return before != null && !ZoneTimeline.sameClock(before, device, System.currentTimeMillis())
    }

    @Synchronized
    fun setMode(ctx: Context, value: String) {
        mode = if (value == HOME) HOME else LOCAL
        follow(ctx)
    }

    /** The zone the phone is in now becomes home, for example after moving. */
    @Synchronized
    fun setHomeHere(ctx: Context) {
        home = ZoneId.systemDefault()
        follow(ctx)
    }

    /** Zone of an "every N hours" medicine: it never changes, so the gaps between doses never do either. */
    fun zoneOf(m: Medicine): ZoneId = ZoneTimeline.parseZone(m.zoneId) ?: timeline.first

    /** Zone for showing a moment: what the clock on the wall shows (or showed then). */
    fun displayZone(millis: Long): ZoneId =
        if (mode == HOME && millis > System.currentTimeMillis() - 24 * 3_600_000L) ZoneId.systemDefault()
        else timeline.zoneAt(millis)

    /** "Asia/Baku (UTC+04:00)" */
    fun label(zone: ZoneId): String {
        val offset = zone.rules.getOffset(Instant.now()).id.let { if (it == "Z") "" else it }
        return "${zone.id} (UTC$offset)"
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("mode", mode)
        put("home", home.id)
        put("zones", timeline.format())
    }

    @Synchronized
    fun restore(ctx: Context, o: JSONObject?) {
        if (o == null) return
        mode = if (o.optString("mode") == HOME) HOME else LOCAL
        home = ZoneTimeline.parseZone(o.optString("home")) ?: home
        timeline = ZoneTimeline.parse(o.optString("zones")) ?: timeline
        follow(ctx)
    }
}
