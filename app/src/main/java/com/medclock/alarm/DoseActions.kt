package com.medclock.alarm

import android.content.Context
import com.medclock.App
import com.medclock.data.Appointment
import com.medclock.data.DoseLog
import com.medclock.data.Doses
import com.medclock.data.Medicine
import com.medclock.data.ProfileState
import com.medclock.data.Schedule
import com.medclock.data.Stock
import com.medclock.data.Travel
import com.medclock.util.Lang
import com.medclock.util.Prefs
import com.medclock.widget.WidgetUpdater
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One medicine in a reminder. [profile] is set only when there is more than one profile. */
data class DoseLine(val log: DoseLog, val med: Medicine, val profile: String?) {
    val title: String get() = (profile?.let { "$it: " } ?: "") + med.name
    val details: String
        get() = listOf(Schedule.doseOn(med, Schedule.toDate(log.scheduledAt)), med.note)
            .filter { it.isNotBlank() }.joinToString(" · ")
}

/** Everything that changes a dose's state goes through here, from notifications and from the UI. */
object DoseActions {
    private val meds get() = App.db.medicines()
    private val logs get() = App.db.logs()

    /** Alarms of one moment arrive together; they and the answers are handled one by one. Not reentrant. */
    private val lock = Mutex()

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

    /** Every dose planned for [time], with its medicine, in a stable order. */
    suspend fun linesAt(ctx: Context, time: Long): List<DoseLine> =
        logs.getRange(time, time + 1).mapNotNull { log ->
            val med = meds.get(log.medicineId) ?: return@mapNotNull null
            if (med.archivedAt != null || med.asNeeded) null
            else DoseLine(log, med, profileLabel(ctx, med.profileId))
        }.sortedWith(compareBy({ it.med.profileId }, { it.med.name.lowercase() }, { it.log.id }))

    private suspend fun pendingAt(ctx: Context, time: Long) =
        linesAt(ctx, time).filter { it.log.status == DoseLog.PENDING }

    /** After an answer: removes the shared reminder when nothing is left in it, or silently updates it. */
    private suspend fun syncReminder(ctx: Context, time: Long) {
        val lines = linesAt(ctx, time)
        if (lines.none { it.log.status == DoseLog.PENDING }) {
            Notifier.cancelDoses(ctx, time)
            AlarmScheduler.cancelRenotify(ctx, time)
        } else if (Notifier.isShown(ctx, time)) {
            // Doses answered from this reminder stay in it, marked, so the list does not jump under the finger
            val shown = lines.filter { it.log.status == DoseLog.PENDING || (it.log.actionAt ?: 0L) >= time }
            Notifier.showDoses(ctx, time, shown, alert = false)
        }
    }

    private suspend fun finish(ctx: Context, log: DoseLog, status: String) {
        applyStatus(ctx, log, status)
        syncReminder(ctx, log.scheduledAt)
        WidgetUpdater.refresh(ctx)
    }

    private suspend fun applyStatus(ctx: Context, log: DoseLog, status: String) {
        logs.update(log.copy(status = status, actionAt = System.currentTimeMillis()))
        Notifier.cancelOld(ctx, log.id)
        val wasTaken = log.status == DoseLog.TAKEN
        val isTaken = status == DoseLog.TAKEN
        if (isTaken && !wasTaken) adjustStock(ctx, log.medicineId, -1)
        if (wasTaken && !isTaken) adjustStock(ctx, log.medicineId, +1)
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

    suspend fun setStatus(ctx: Context, logId: Long, status: String) = lock.withLock {
        val log = logs.get(logId) ?: return@withLock
        finish(ctx, log, status)
    }

    /** "All taken" / "Skip all": answers only the listed doses that are still unanswered. */
    suspend fun answerPending(ctx: Context, logIds: List<Long>, status: String) = lock.withLock {
        val pending = logIds.mapNotNull { logs.get(it) }.filter { it.status == DoseLog.PENDING }
        pending.forEach { applyStatus(ctx, it, status) }
        pending.map { it.scheduledAt }.distinct().forEach { syncReminder(ctx, it) }
        WidgetUpdater.refresh(ctx)
    }

    /** From the "Today" / history screens, where a dose may not have a log yet. */
    suspend fun markOccurrence(ctx: Context, medId: Long, time: Long, status: String) = lock.withLock {
        finish(ctx, ensureLog(medId, time), status)
    }

    suspend fun undo(ctx: Context, medId: Long, time: Long) = lock.withLock {
        val log = logs.find(medId, time) ?: return@withLock
        logs.update(log.copy(status = DoseLog.PENDING, actionAt = null))
        if (log.status == DoseLog.TAKEN) adjustStock(ctx, medId, +1)
        syncReminder(ctx, time)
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
    suspend fun takeNow(ctx: Context, medId: Long) = lock.withLock {
        val now = System.currentTimeMillis() / 60_000L * 60_000L
        finish(ctx, ensureLog(medId, now), DoseLog.TAKEN)
    }

    /** Buttons of reminders shown by 1.1.0 and older, which know only their own dose. */
    suspend fun snooze(ctx: Context, logId: Long) {
        val log = logs.get(logId) ?: return
        Notifier.cancelOld(ctx, logId)
        snoozeMoment(ctx, log.scheduledAt)
    }

    /** Puts off everything still unanswered at [time]. */
    suspend fun snoozeMoment(ctx: Context, time: Long) = lock.withLock {
        if (pendingAt(ctx, time).isEmpty()) return@withLock
        Notifier.cancelDoses(ctx, time)
        AlarmScheduler.scheduleRenotify(ctx, time, System.currentTimeMillis() + Prefs.SNOOZE_MINUTES * 60_000L)
    }

    /**
     * The planned moment of a dose has come. The first alarm of a moment shows one reminder for every
     * medicine planned for it; the alarms of the other medicines then have nothing left to do.
     */
    suspend fun onDue(ctx: Context, medId: Long, time: Long) = lock.withLock {
        val med = meds.get(medId) ?: return@withLock
        if (med.archivedAt != null || med.asNeeded) return@withLock
        // Plan the next dose first, so a failure below never breaks the chain.
        AlarmScheduler.scheduleNext(ctx, med, maxOf(time, System.currentTimeMillis()))
        val alreadyShown = logs.find(medId, time) != null && AlarmScheduler.hasRenotify(ctx, time)
        if (alreadyShown) return@withLock
        ensureLog(medId, time)
        for (other in Doses.dueAt(meds.getActive(), time)) {
            if (other.id == medId) continue
            // From `time`, not from now: a dose a minute later must not be lost if this alarm is late
            AlarmScheduler.scheduleNext(ctx, other, time)
            ensureLog(other.id, time)
        }
        WidgetUpdater.refresh(ctx)
        val pending = pendingAt(ctx, time)
        if (pending.isEmpty()) return@withLock // already marked from the app
        Notifier.showDoses(ctx, time, pending, alert = true)
        AlarmScheduler.scheduleRenotify(ctx, time, System.currentTimeMillis() + Prefs.renotifyMinutes(ctx) * 60_000L)
    }

    /** Repeat the reminder until the person answers every dose in it. */
    suspend fun onRenotify(ctx: Context, time: Long) = lock.withLock {
        val pending = pendingAt(ctx, time).map { it.copy(log = it.log.copy(renotifyCount = it.log.renotifyCount + 1)) }
        if (pending.isEmpty()) return@withLock
        pending.forEach { logs.update(it.log) }
        Notifier.showDoses(ctx, time, pending, alert = true)
        if (pending.any { it.log.renotifyCount < Prefs.maxRepeats(ctx) }) {
            AlarmScheduler.scheduleRenotify(ctx, time, System.currentTimeMillis() + Prefs.renotifyMinutes(ctx) * 60_000L)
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

    /**
     * After boot, app update, time change, app start or restore: re-create every alarm.
     * [alarmsLost]: the repeats may be gone too. Otherwise a repeat or a snooze that is already set is left
     * alone: the app also starts when a reminder comes, and that reminder must not ring twice.
     */
    suspend fun rescheduleAll(ctx: Context, alarmsLost: Boolean = false) = lock.withLock {
        val moved = Travel.sync(ctx)
        val now = System.currentTimeMillis()
        for (m in meds.getActive()) {
            if (m.asNeeded) AlarmScheduler.cancelMedicine(ctx, m.id) else AlarmScheduler.scheduleNext(ctx, m, now)
        }
        if (moved && meds.getActive().any { !it.asNeeded }) Notifier.showZoneChanged(ctx)
        val maxRepeats = Prefs.maxRepeats(ctx)
        logs.getPending()
            .filter { now - it.scheduledAt in 0 until 2 * 60 * 60 * 1000L && it.renotifyCount < maxRepeats }
            .map { it.scheduledAt }.distinct()
            .filter { alarmsLost || !AlarmScheduler.hasRenotify(ctx, it) }
            .forEach { AlarmScheduler.scheduleRenotify(ctx, it, now + 30_000) }
        for (a in App.db.appointments().getUpcoming(now)) AlarmScheduler.scheduleVisit(ctx, a)
        AlarmScheduler.scheduleDaily(ctx)
        WidgetUpdater.refresh(ctx)
    }

    /** Stops every alarm and reminder, before the data is replaced by a backup. */
    suspend fun cancelAll(ctx: Context) = lock.withLock {
        for (m in meds.getAll()) AlarmScheduler.cancelMedicine(ctx, m.id)
        for (log in logs.getPending()) {
            Notifier.cancelOld(ctx, log.id)
            Notifier.cancelDoses(ctx, log.scheduledAt)
            AlarmScheduler.cancelRenotify(ctx, log.scheduledAt)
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

    suspend fun archiveMedicine(ctx: Context, medId: Long) = lock.withLock {
        val med = meds.get(medId) ?: return@withLock
        meds.update(med.copy(archivedAt = System.currentTimeMillis()))
        AlarmScheduler.cancelMedicine(ctx, medId)
        for (log in logs.getPendingFor(medId)) {
            Notifier.cancelOld(ctx, log.id)
            syncReminder(ctx, log.scheduledAt)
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
