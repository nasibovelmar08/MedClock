package com.medclock.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.medclock.App
import com.medclock.R
import com.medclock.data.DoseState
import com.medclock.data.Doses
import com.medclock.data.Schedule
import com.medclock.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Home screen widget: the next dose and today's progress. */
class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        val ctx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WidgetUpdater.update(ctx)
            } finally {
                pending.finish()
            }
        }
    }
}

object WidgetUpdater {
    private const val TAKE_AHEAD_MS = 60 * 60 * 1000L

    /** Fire-and-forget refresh, safe to call from anywhere. */
    fun refresh(ctx: Context) {
        App.instance.scope.launch { runCatching { update(ctx.applicationContext) } }
    }

    suspend fun update(base: Context) {
        val ctx = com.medclock.util.Lang.wrap(base)
        val manager = AppWidgetManager.getInstance(ctx)
        val ids = manager.getAppWidgetIds(ComponentName(ctx, TodayWidget::class.java))
        if (ids.isEmpty()) return

        val now = System.currentTimeMillis()
        val today = Schedule.toDate(now)
        val meds = App.db.medicines().getAll().filter { it.profileId == com.medclock.data.ProfileState.current }
        val logs = App.db.logs().getRange(Schedule.dayStart(today), Schedule.dayStart(today.plusDays(1)))
        val items = Doses.forDay(today, meds, logs, now)
        val taken = items.count { it.state == DoseState.TAKEN }

        val due = items.firstOrNull { it.state == DoseState.DUE }
        val upcoming = items.firstOrNull { it.state == DoseState.UPCOMING }
        val next = due ?: upcoming

        val label: String
        val time: String
        val name: String
        when {
            next != null -> {
                label = ctx.getString(if (next.state == DoseState.DUE) R.string.state_due else R.string.w_next)
                time = Schedule.timeText(next.time)
                name = listOf(next.medicine.name, Schedule.doseOn(next.medicine, today)).filter { it.isNotBlank() }.joinToString(" · ")
            }
            meds.none { it.archivedAt == null } -> {
                label = "MedClock"
                time = "—"
                name = ctx.getString(R.string.w_add)
            }
            else -> {
                val later = meds.filter { it.archivedAt == null }
                    .mapNotNull { m -> Schedule.nextAfter(m, now)?.let { m to it } }
                    .minByOrNull { it.second }
                label = ctx.getString(R.string.w_done)
                if (later != null) {
                    val date = Schedule.toDate(later.second)
                    time = Schedule.timeText(later.second)
                    name = if (date == today.plusDays(1)) ctx.getString(R.string.w_tomorrow, later.first.name)
                    else "${date.dayOfMonth}.${"%02d".format(date.monthValue)}: ${later.first.name}"
                } else {
                    time = "✓"
                    name = ctx.getString(R.string.w_no_more)
                }
            }
        }

        val views = RemoteViews(ctx.packageName, R.layout.widget_today).apply {
            setTextViewText(R.id.widget_label, label)
            setTextViewText(R.id.widget_time, time)
            setTextViewText(R.id.widget_name, name)
            setTextViewText(
                R.id.widget_progress,
                if (items.isEmpty()) ctx.getString(R.string.today_empty_day) else ctx.getString(R.string.progress, taken, items.size),
            )
            val open = PendingIntent.getActivity(
                ctx, 2, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            setOnClickPendingIntent(R.id.widget_root, open)
            // "Taken" for a dose that is due now or within the next hour
            if (next != null && next.time - now <= TAKE_AHEAD_MS) {
                setTextViewText(R.id.widget_take, ctx.getString(R.string.take))
                setViewVisibility(R.id.widget_take, android.view.View.VISIBLE)
                setOnClickPendingIntent(
                    R.id.widget_take,
                    com.medclock.alarm.AlarmScheduler.takePlannedPi(ctx, next.medicine.id, next.time),
                )
            } else {
                setViewVisibility(R.id.widget_take, android.view.View.GONE)
            }
        }
        manager.updateAppWidget(ids, views)
    }
}
