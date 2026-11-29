package com.medclock.alarm

import android.content.Context
import com.medclock.App
import com.medclock.data.DoseLog
import com.medclock.data.Medicine
import com.medclock.util.Prefs
import com.medclock.widget.WidgetUpdater

/** Everything that changes a dose's state goes through here, from notifications and from the UI. */
object DoseActions {
    private val meds get() = App.db.medicines()
    private val logs get() = App.db.logs()

    suspend fun ensureLog(medId: Long, time: Long): DoseLog {
        logs.insertIgnore(DoseLog(medicineId = medId, scheduledAt = time))
        return logs.find(medId, time)!!
    }

    private suspend fun finish(ctx: Context, log: DoseLog, status: String) {
        logs.update(log.copy(status = status, actionAt = System.currentTimeMillis()))
        Notifier.cancel(ctx, log.id)
        AlarmScheduler.cancelRenotify(ctx, log.id)
        val wasTaken = log.status == DoseLog.TAKEN
        val isTaken = status == DoseLog.TAKEN
        if (isTaken && !wasTaken) adjustStock(ctx, log.medicineId, -1)
        if (wasTaken && !isTaken) adjustStock(ctx, log.medicineId, +1)
        WidgetUpdater.refresh(ctx)
    }

    /** Takes one dose out of (sign = -1) or back into (sign = +1) the stock. */
    private suspend fun adjustStock(ctx: Context, medId: Long, sign: Int) {
        val m = meds.get(medId) ?: return
        val stock = m.stock ?: return
        val newStock = maxOf(0.0, stock + sign * m.stockPerDose)
        var warned = m.lowStockWarned
        if (newStock > m.lowStockThreshold) warned = false
        val updated = m.copy(stock = newStock, lowStockWarned = warned)
        if (newStock <= m.lowStockThreshold && !warned) {
            Notifier.showLowStock(ctx, updated)
            meds.update(updated.copy(lowStockWarned = true))
        } else {
            meds.update(updated)
        }
    }

    suspend fun setStatus(ctx: Context, logId: Long, status: String) {
        val log = logs.get(logId) ?: return
        finish(ctx, log, status)
    }

    /** From the "Today" / history screens, where a dose may not have a log yet. */
    suspend fun markOccurrence(ctx: Context, medId: Long, time: Long, status: String) {
        finish(ctx, ensureLog(medId, time), status)
    }

    suspend fun undo(ctx: Context, medId: Long, time: Long) {
        val log = logs.find(medId, time) ?: return
        logs.update(log.copy(status = DoseLog.PENDING, actionAt = null))
        if (log.status == DoseLog.TAKEN) adjustStock(ctx, medId, +1)
        WidgetUpdater.refresh(ctx)
    }

    suspend fun snooze(ctx: Context, logId: Long) {
        val log = logs.get(logId) ?: return
        if (log.status != DoseLog.PENDING) return
        Notifier.cancel(ctx, logId)
        AlarmScheduler.scheduleRenotify(ctx, logId, System.currentTimeMillis() + Prefs.SNOOZE_MINUTES * 60_000L)
    }

    /** The planned moment of a dose has come. */
    suspend fun onDue(ctx: Context, medId: Long, time: Long) {
        val med = meds.get(medId) ?: return
        if (med.archivedAt != null) return
        // Plan the next dose first, so a failure below never breaks the chain.
        AlarmScheduler.scheduleNext(ctx, med, maxOf(time, System.currentTimeMillis()))
        val log = ensureLog(medId, time)
        WidgetUpdater.refresh(ctx)
        if (log.status != DoseLog.PENDING) return // already marked from the app
        Notifier.showDose(ctx, log, med)
        AlarmScheduler.scheduleRenotify(ctx, log.id, System.currentTimeMillis() + Prefs.renotifyMinutes(ctx) * 60_000L)
    }

    /** Repeat the reminder until the person answers it. */
    suspend fun onRenotify(ctx: Context, logId: Long) {
        val log = logs.get(logId) ?: return
        if (log.status != DoseLog.PENDING) return
        val med = meds.get(log.medicineId) ?: return
        if (med.archivedAt != null) return
        val updated = log.copy(renotifyCount = log.renotifyCount + 1)
        logs.update(updated)
        Notifier.showDose(ctx, updated, med)
        if (updated.renotifyCount < Prefs.maxRepeats(ctx)) {
            AlarmScheduler.scheduleRenotify(ctx, logId, System.currentTimeMillis() + Prefs.renotifyMinutes(ctx) * 60_000L)
        }
    }

    /** After boot, app update, time change, app start or restore: re-create every alarm. */
    suspend fun rescheduleAll(ctx: Context) {
        val now = System.currentTimeMillis()
        for (m in meds.getActive()) AlarmScheduler.scheduleNext(ctx, m, now)
        val maxRepeats = Prefs.maxRepeats(ctx)
        for (log in logs.getPending()) {
            val fresh = now - log.scheduledAt < 2 * 60 * 60 * 1000L
            if (fresh && log.renotifyCount < maxRepeats) {
                AlarmScheduler.scheduleRenotify(ctx, log.id, now + 30_000)
            }
        }
        WidgetUpdater.refresh(ctx)
    }

    /** Stops every alarm and reminder, before the data is replaced by a backup. */
    suspend fun cancelAll(ctx: Context) {
        for (m in meds.getAll()) AlarmScheduler.cancelMedicine(ctx, m.id)
        for (log in logs.getPending()) {
            Notifier.cancel(ctx, log.id)
            AlarmScheduler.cancelRenotify(ctx, log.id)
        }
    }

    /** Saves a new or edited medicine and plans its next reminder. */
    suspend fun saveMedicine(ctx: Context, m: Medicine): Medicine {
        val saved = if (m.id == 0L) m.copy(id = meds.insert(m)) else m.also { meds.update(it) }
        AlarmScheduler.scheduleNext(ctx, saved)
        WidgetUpdater.refresh(ctx)
        return saved
    }

    suspend fun archiveMedicine(ctx: Context, medId: Long) {
        val med = meds.get(medId) ?: return
        meds.update(med.copy(archivedAt = System.currentTimeMillis()))
        AlarmScheduler.cancelMedicine(ctx, medId)
        for (log in logs.getPendingFor(medId)) {
            Notifier.cancel(ctx, log.id)
            AlarmScheduler.cancelRenotify(ctx, log.id)
        }
        WidgetUpdater.refresh(ctx)
    }
}
