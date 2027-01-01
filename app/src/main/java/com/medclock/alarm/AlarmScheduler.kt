package com.medclock.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.medclock.data.Medicine
import com.medclock.data.Schedule
import com.medclock.ui.MainActivity

/**
 * All reminders go through AlarmManager.setAlarmClock(): it is exact, is not deferred by Doze
 * and is not batched. Alarms are lost on reboot, so BootReceiver re-creates them.
 */
object AlarmScheduler {
    const val ACTION_DUE = "com.medclock.DUE"
    /** Repeats everything still unanswered at one moment. Up to 1.1.0 each dose had its own "RENOTIFY" alarm. */
    const val ACTION_RENOTIFY = "com.medclock.RENOTIFY_TIME"
    const val ACTION_TAKE = "com.medclock.TAKE"
    const val ACTION_SNOOZE = "com.medclock.SNOOZE"
    const val ACTION_SKIP = "com.medclock.SKIP"
    const val ACTION_TAKE_ALL = "com.medclock.TAKE_ALL"
    const val ACTION_SNOOZE_ALL = "com.medclock.SNOOZE_ALL"
    const val ACTION_SKIP_ALL = "com.medclock.SKIP_ALL"
    const val ACTION_TAKE_PLANNED = "com.medclock.TAKE_PLANNED"
    const val ACTION_TEST = "com.medclock.TEST"

    const val EXTRA_MED_ID = "med_id"
    const val EXTRA_TIME = "time"
    const val EXTRA_LOG_ID = "log_id"
    const val EXTRA_LOG_IDS = "log_ids"

    /** One number for one moment (doses are planned to the minute): all its doses share a notification and a repeat. */
    fun momentCode(time: Long): Int = (time / 60_000L).toInt()

    private fun am(ctx: Context) = ctx.getSystemService(AlarmManager::class.java)

    fun canExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am(ctx).canScheduleExactAlarms()

    private fun setAlarm(ctx: Context, at: Long, pi: PendingIntent) {
        val am = am(ctx)
        if (canExact(ctx)) {
            val show = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun duePi(ctx: Context, medId: Long, time: Long, flags: Int): PendingIntent? {
        val intent = Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_DUE)
            .putExtra(EXTRA_MED_ID, medId).putExtra(EXTRA_TIME, time)
        return PendingIntent.getBroadcast(ctx, medId.toInt(), intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Schedules the next dose of [m] after [after]. Returns the planned time or null. */
    fun scheduleNext(ctx: Context, m: Medicine, after: Long = System.currentTimeMillis()): Long? {
        cancelMedicine(ctx, m.id)
        val next = Schedule.nextAfter(m, after) ?: return null
        val pi = duePi(ctx, m.id, next, PendingIntent.FLAG_UPDATE_CURRENT) ?: return null
        setAlarm(ctx, next, pi)
        return next
    }

    fun cancelMedicine(ctx: Context, medId: Long) {
        duePi(ctx, medId, 0, PendingIntent.FLAG_NO_CREATE)?.let { am(ctx).cancel(it); it.cancel() }
    }

    private fun renotifyPi(ctx: Context, time: Long, flags: Int): PendingIntent? {
        val intent = Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_RENOTIFY)
            .putExtra(EXTRA_TIME, time)
        return PendingIntent.getBroadcast(ctx, momentCode(time), intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    fun scheduleRenotify(ctx: Context, time: Long, at: Long) {
        val pi = renotifyPi(ctx, time, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        setAlarm(ctx, at, pi)
    }

    /** True when a repeat (or a snooze) of the doses planned for [time] is already set. */
    fun hasRenotify(ctx: Context, time: Long): Boolean = renotifyPi(ctx, time, PendingIntent.FLAG_NO_CREATE) != null

    fun cancelRenotify(ctx: Context, time: Long) {
        renotifyPi(ctx, time, PendingIntent.FLAG_NO_CREATE)?.let { am(ctx).cancel(it); it.cancel() }
    }

    fun scheduleTest(ctx: Context, delayMs: Long = 10_000) {
        val intent = Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_TEST)
        val pi = PendingIntent.getBroadcast(
            ctx, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        setAlarm(ctx, System.currentTimeMillis() + delayMs, pi)
    }

    /** PendingIntent for "Taken" on the home screen widget, where the dose may not have a log yet. */
    fun takePlannedPi(ctx: Context, medId: Long, time: Long): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_TAKE_PLANNED)
            .putExtra(EXTRA_MED_ID, medId).putExtra(EXTRA_TIME, time)
        return PendingIntent.getBroadcast(ctx, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** PendingIntent for a button that answers exactly the doses [logIds] shown in the notification of [time]. */
    fun groupPi(ctx: Context, action: String, time: Long, logIds: List<Long>): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java).setAction(action)
            .putExtra(EXTRA_TIME, time).putExtra(EXTRA_LOG_IDS, logIds.toLongArray())
        return PendingIntent.getBroadcast(
            ctx, momentCode(time), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** PendingIntent for the button of one dose. */
    fun actionPi(ctx: Context, action: String, logId: Long): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java).setAction(action).putExtra(EXTRA_LOG_ID, logId)
        return PendingIntent.getBroadcast(
            ctx, logId.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    // --- Doctor visits and tests ---

    const val ACTION_VISIT = "com.medclock.VISIT"
    const val ACTION_DAILY = "com.medclock.DAILY"
    const val EXTRA_VISIT_ID = "visit_id"

    private fun visitPi(ctx: Context, id: Long, flags: Int): PendingIntent? {
        val intent = Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_VISIT).putExtra(EXTRA_VISIT_ID, id)
        return PendingIntent.getBroadcast(ctx, id.toInt(), intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    fun scheduleVisit(ctx: Context, a: com.medclock.data.Appointment) {
        cancelVisit(ctx, a.id)
        if (a.done || a.remindMinutes <= 0) return
        val at = a.time - a.remindMinutes * 60_000L
        if (at <= System.currentTimeMillis()) return
        val pi = visitPi(ctx, a.id, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        setAlarm(ctx, at, pi)
    }

    fun cancelVisit(ctx: Context, id: Long) {
        visitPi(ctx, id, PendingIntent.FLAG_NO_CREATE)?.let { am(ctx).cancel(it); it.cancel() }
    }

    /** Once a day at 10:00: courses that are about to end. Does not need to be exact. */
    fun scheduleDaily(ctx: Context) {
        val zone = java.time.ZoneId.systemDefault()
        var next = java.time.LocalDate.now().atTime(10, 0).atZone(zone)
        if (!next.isAfter(java.time.ZonedDateTime.now(zone))) next = next.plusDays(1)
        val pi = PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_DAILY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am(ctx).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pi)
    }
}
