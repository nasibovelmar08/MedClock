package com.medclock.alarm

import android.content.Context
import com.medclock.App
import com.medclock.data.Appointment
import com.medclock.data.DoseLog
import com.medclock.data.Medicine
import com.medclock.data.ProfileState
import com.medclock.data.Schedule
import com.medclock.data.Stock
import com.medclock.data.Travel
import com.medclock.util.Lang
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

    /** Profile name for notifications, only when there is more than one profile. */
    suspend fun profileLabel(ctx: Context, profileId: Long): String? {
        val all = App.db.profiles().getAll()
        if (all.size <= 1) return null
        return ProfileState.displayName(Lang.wrap(ctx), all.firstOrNull { it.id == profileId })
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
        val updated = m.copy(stock = maxOf(0.0, stock + sign * m.stockPerDose))
        val low = Stock.isLow(updated)
        if (low && !m.lowStockWarned) Notifier.showLowStock(ctx, updated)
        meds.update(updated.copy(lowStockWarned = low))
    }

    /** "Bought": adds to the stock and re-arms the warning. */
    suspend fun refill(ctx: Context, medId: Long, amount: Double) {
        val m = meds.get(medId) ?: return
        val updated = m.copy(stock = (m.stock ?: 0.0) + amount)
        meds.update(updated.copy(lowStockWarned = Stock.isLow(updated)))
        Notifier.cancelLowStock(ctx, medId)
        WidgetUpdater.refresh(ctx)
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

    // --- As-needed medicines ---

    data class PrnStatus(val lastTaken: Long?, val takenToday: Int)

    suspend fun prnStatus(medId: Long): PrnStatus {
        val today = Schedule.today()
        val todayLogs = logs.getRange(Schedule.dayStart(today), Schedule.dayStart(today.plusDays(1)))
            .filter { it.medicineId == medId && it.status == DoseLog.TAKEN }
        return PrnStatus(logs.lastTaken(medId)?.scheduledAt, todayLogs.size)
    }

    /** Earliest moment the next as-needed dose fits the limits, or null when it is allowed now. */
    fun prnNextAllowed(m: Medicine, s: PrnStatus, now: Long = System.currentTimeMillis()): Long? {
        var next: Long? = null
        if (m.minIntervalHours > 0 && s.lastTaken != null) {
            val t = s.lastTaken + m.minIntervalHours * 3_600_000L
            if (t > now) next = t
        }
        if (m.maxPerDay > 0 && s.takenToday >= m.maxPerDay) {
            val tomorrow = Schedule.dayStart(Schedule.today().plusDays(1))
            next = maxOf(next ?: 0L, tomorrow)
        }
        return next
    }

    /** "Taken now" for an as-needed medicine. */
    suspend fun takeNow(ctx: Context, medId: Long) {
        val now = System.currentTimeMillis() / 60_000L * 60_000L
        finish(ctx, ensureLog(medId, now), DoseLog.TAKEN)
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
        if (med.archivedAt != null || med.asNeeded) return
        // Plan the next dose first, so a failure below never breaks the chain.
        AlarmScheduler.scheduleNext(ctx, med, maxOf(time, System.currentTimeMillis()))
        val log = ensureLog(medId, time)
        WidgetUpdater.refresh(ctx)
        if (log.status != DoseLog.PENDING) return // already marked from the app
        Notifier.showDose(ctx, log, med, profileLabel(ctx, med.profileId))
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
        Notifier.showDose(ctx, updated, med, profileLabel(ctx, med.profileId))
        if (updated.renotifyCount < Prefs.maxRepeats(ctx)) {
            AlarmScheduler.scheduleRenotify(ctx, logId, System.currentTimeMillis() + Prefs.renotifyMinutes(ctx) * 60_000L)
        }
    }

    suspend fun onVisit(ctx: Context, id: Long) {
        val a = App.db.appointments().get(id) ?: return
        if (a.done) return
        Notifier.showVisit(ctx, a, profileLabel(ctx, a.profileId))
    }

    /** Daily check: medicines that are running out and courses that end today, tomorrow or the day after. */
    suspend fun onDaily(ctx: Context) {
        AlarmScheduler.scheduleDaily(ctx)
        val today = Schedule.today().toEpochDay()
        for (m in meds.getActive()) {
            if (!m.lowStockWarned && Stock.isLow(m)) {
                Notifier.showLowStock(ctx, m)
                meds.update(m.copy(lowStockWarned = true))
            }
            val end = m.endDate ?: continue
            if (!m.asNeeded && end in today..today + 2) Notifier.showCourseEnding(ctx, m, profileLabel(ctx, m.profileId))
            if (!m.asNeeded && end == today - 1) Notifier.showCourseFinished(ctx, m, profileLabel(ctx, m.profileId))
        }
    }

    /** After boot, app update, time change, app start or restore: re-create every alarm. */
    suspend fun rescheduleAll(ctx: Context) {
        val moved = Travel.sync(ctx)
        val now = System.currentTimeMillis()
        for (m in meds.getActive()) {
            if (m.asNeeded) AlarmScheduler.cancelMedicine(ctx, m.id) else AlarmScheduler.scheduleNext(ctx, m, now)
        }
        if (moved && meds.getActive().any { !it.asNeeded }) Notifier.showZoneChanged(ctx)
        val maxRepeats = Prefs.maxRepeats(ctx)
        for (log in logs.getPending()) {
            val fresh = now - log.scheduledAt < 2 * 60 * 60 * 1000L
            if (fresh && log.renotifyCount < maxRepeats) {
                AlarmScheduler.scheduleRenotify(ctx, log.id, now + 30_000)
            }
        }
        for (a in App.db.appointments().getUpcoming(now)) AlarmScheduler.scheduleVisit(ctx, a)
        AlarmScheduler.scheduleDaily(ctx)
        WidgetUpdater.refresh(ctx)
    }

    /** Stops every alarm and reminder, before the data is replaced by a backup. */
    suspend fun cancelAll(ctx: Context) {
        for (m in meds.getAll()) AlarmScheduler.cancelMedicine(ctx, m.id)
        for (log in logs.getPending()) {
            Notifier.cancel(ctx, log.id)
            AlarmScheduler.cancelRenotify(ctx, log.id)
        }
        for (a in App.db.appointments().getAll()) AlarmScheduler.cancelVisit(ctx, a.id)
    }

    /** Saves a new or edited medicine and plans its next reminder. */
    suspend fun saveMedicine(ctx: Context, m: Medicine): Medicine {
        val saved = if (m.id == 0L) m.copy(id = meds.insert(m)) else m.also { meds.update(it) }
        if (saved.asNeeded) AlarmScheduler.cancelMedicine(ctx, saved.id) else AlarmScheduler.scheduleNext(ctx, saved)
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

    // --- Visits ---

    suspend fun saveVisit(ctx: Context, a: Appointment) {
        val id = App.db.appointments().upsert(a)
        val saved = if (a.id == 0L) a.copy(id = id) else a
        AlarmScheduler.scheduleVisit(ctx, saved)
    }

    suspend fun deleteVisit(ctx: Context, a: Appointment) {
        AlarmScheduler.cancelVisit(ctx, a.id)
        App.db.appointments().delete(a)
    }
}
