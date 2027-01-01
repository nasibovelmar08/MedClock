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
        val logIds = intent.getLongArrayExtra(AlarmScheduler.EXTRA_LOG_IDS)?.toList().orEmpty()
        val time = intent.getLongExtra(AlarmScheduler.EXTRA_TIME, 0)
        runAsync {
            when (intent.action) {
                AlarmScheduler.ACTION_DUE -> DoseActions.onDue(
                    ctx,
                    intent.getLongExtra(AlarmScheduler.EXTRA_MED_ID, -1),
                    time,
                )
                AlarmScheduler.ACTION_RENOTIFY -> DoseActions.onRenotify(ctx, time)
                AlarmScheduler.ACTION_TAKE_ALL -> DoseActions.answerPending(ctx, logIds, DoseLog.TAKEN)
                AlarmScheduler.ACTION_SKIP_ALL -> DoseActions.answerPending(ctx, logIds, DoseLog.SKIPPED)
                AlarmScheduler.ACTION_SNOOZE_ALL -> DoseActions.snoozeMoment(ctx, time)
                AlarmScheduler.ACTION_TAKE -> DoseActions.setStatus(ctx, logId, DoseLog.TAKEN)
                AlarmScheduler.ACTION_TAKE_PLANNED -> DoseActions.markOccurrence(
                    ctx,
                    intent.getLongExtra(AlarmScheduler.EXTRA_MED_ID, -1),
                    time,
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
        runAsync { DoseActions.rescheduleAll(ctx, alarmsLost = true) }
    }
}
