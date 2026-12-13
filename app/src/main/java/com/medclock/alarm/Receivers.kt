package com.medclock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.medclock.data.DoseLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private fun BroadcastReceiver.runAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        val logId = intent.getLongExtra(AlarmScheduler.EXTRA_LOG_ID, -1)
        runAsync {
            when (intent.action) {
                AlarmScheduler.ACTION_DUE -> DoseActions.onDue(
                    ctx,
                    intent.getLongExtra(AlarmScheduler.EXTRA_MED_ID, -1),
                    intent.getLongExtra(AlarmScheduler.EXTRA_TIME, 0),
                )
                AlarmScheduler.ACTION_RENOTIFY -> DoseActions.onRenotify(ctx, logId)
                AlarmScheduler.ACTION_TAKE -> DoseActions.setStatus(ctx, logId, DoseLog.TAKEN)
                AlarmScheduler.ACTION_TAKE_PLANNED -> DoseActions.markOccurrence(
                    ctx,
                    intent.getLongExtra(AlarmScheduler.EXTRA_MED_ID, -1),
                    intent.getLongExtra(AlarmScheduler.EXTRA_TIME, 0),
                    DoseLog.TAKEN,
                )
                AlarmScheduler.ACTION_SKIP -> DoseActions.setStatus(ctx, logId, DoseLog.SKIPPED)
                AlarmScheduler.ACTION_SNOOZE -> DoseActions.snooze(ctx, logId)
                AlarmScheduler.ACTION_TEST -> Notifier.showTest(ctx)
                AlarmScheduler.ACTION_VISIT -> DoseActions.onVisit(ctx, intent.getLongExtra(AlarmScheduler.EXTRA_VISIT_ID, -1))
                AlarmScheduler.ACTION_DAILY -> DoseActions.onDaily(ctx)
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        runAsync { DoseActions.rescheduleAll(ctx) }
    }
}
