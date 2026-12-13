package com.medclock.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.medclock.R
import com.medclock.data.DoseLog
import com.medclock.data.Medicine
import com.medclock.data.Schedule
import com.medclock.data.Travel
import com.medclock.ui.ReminderActivity
import com.medclock.util.PhotoStore
import com.medclock.util.Lang

object Notifier {
    /** Uses the ALARM audio stream, so it is heard in silent/vibrate mode and passes "Do not disturb" alarms. */
    const val CHANNEL_DOSES = "doses_alarm_v1"
    private const val TEST_ID = 999_999

    fun createChannels(base: Context) {
        val ctx = Lang.wrap(base)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val channel = NotificationChannel(CHANNEL_DOSES, ctx.getString(R.string.ch_doses), NotificationManager.IMPORTANCE_HIGH).apply {
            description = ctx.getString(R.string.ch_doses_desc)
            setSound(
                sound,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 400, 600, 400, 600)
            enableLights(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }
        nm.createNotificationChannel(channel)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STOCK, ctx.getString(R.string.ch_stock), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = ctx.getString(R.string.ch_stock_desc)
            },
        )
    }

    const val CHANNEL_STOCK = "stock_v1"
    const val CHANNEL_VISITS = "visits_v1"

    private fun createVisitChannel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_VISITS, ctx.getString(R.string.ch_visits), NotificationManager.IMPORTANCE_HIGH).apply {
                description = ctx.getString(R.string.ch_visits_desc)
            },
        )
    }

    private fun openAppPi(ctx: Context, code: Int): PendingIntent = PendingIntent.getActivity(
        ctx, code, Intent(ctx, com.medclock.ui.MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun showVisit(base: Context, a: com.medclock.data.Appointment, profileName: String?) {
        val ctx = Lang.wrap(base)
        if (!canPost(ctx)) return
        createVisitChannel(ctx)
        val whenText = java.time.Instant.ofEpochMilli(a.time).atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm"))
        val kind = ctx.getString(if (a.kind == com.medclock.data.Appointment.TEST) R.string.visit_test else R.string.visit_doctor)
        val n = NotificationCompat.Builder(ctx, CHANNEL_VISITS)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle((profileName?.let { "$it: " } ?: "") + "$kind · ${a.title}")
            .setContentText(listOf(whenText, a.note).filter { it.isNotBlank() }.joinToString(" · "))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openAppPi(ctx, 3))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify("visit", a.id.toInt(), n)
        } catch (_: SecurityException) {
        }
    }

    fun showCourseEnding(base: Context, med: Medicine, profileName: String?) {
        val ctx = Lang.wrap(base)
        if (!canPost(ctx)) return
        val end = med.endDate ?: return
        val date = java.time.LocalDate.ofEpochDay(end).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy"))
        createVisitChannel(ctx)
        val n = NotificationCompat.Builder(ctx, CHANNEL_VISITS)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle((profileName?.let { "$it: " } ?: "") + ctx.getString(R.string.course_end_title, med.name))
            .setContentText(ctx.getString(R.string.course_end_text, date))
            .setStyle(NotificationCompat.BigTextStyle().bigText(ctx.getString(R.string.course_end_text, date)))
            .setContentIntent(openAppPi(ctx, 4))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify("course", med.id.toInt(), n)
        } catch (_: SecurityException) {
        }
    }

    /** The day after the last day of a course: reminders have stopped by themselves. */
    fun showCourseFinished(base: Context, med: Medicine, profileName: String?) {
        val ctx = Lang.wrap(base)
        if (!canPost(ctx)) return
        createVisitChannel(ctx)
        val text = ctx.getString(R.string.course_done_text)
        val n = NotificationCompat.Builder(ctx, CHANNEL_VISITS)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle((profileName?.let { "$it: " } ?: "") + ctx.getString(R.string.course_done_title, med.name))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppPi(ctx, 4))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify("course", med.id.toInt(), n)
        } catch (_: SecurityException) {
        }
    }

    fun showLowStock(base: Context, med: Medicine) {
        val ctx = Lang.wrap(base)
        if (!canPost(ctx)) return
        val open = PendingIntent.getActivity(
            ctx, 1, Intent(ctx, com.medclock.ui.MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL_STOCK)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(ctx.getString(R.string.n_low_title, med.name))
            .setContentText(ctx.getString(R.string.n_low_text, com.medclock.data.Stock.text(ctx, med) ?: ""))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify("stock", med.id.toInt(), n)
        } catch (_: SecurityException) {
        }
    }

    /** The phone moved to another time zone: says what the reminders follow now. */
    fun showZoneChanged(base: Context) {
        val ctx = Lang.wrap(base)
        if (!canPost(ctx)) return
        createVisitChannel(ctx)
        val text = if (Travel.mode == Travel.HOME) ctx.getString(R.string.n_zone_home, Travel.label(Travel.home))
        else ctx.getString(R.string.n_zone_local)
        val n = NotificationCompat.Builder(ctx, CHANNEL_VISITS)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(ctx.getString(R.string.n_zone_title, Travel.label(java.time.ZoneId.systemDefault())))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppPi(ctx, 6))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify("zone", 1, n)
        } catch (_: SecurityException) {
        }
    }

    fun cancelLowStock(ctx: Context, medId: Long) {
        NotificationManagerCompat.from(ctx).cancel("stock", medId.toInt())
    }

    fun canPost(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    private fun reminderPi(ctx: Context, logId: Long): PendingIntent {
        val intent = Intent(ctx, ReminderActivity::class.java)
            .putExtra(AlarmScheduler.EXTRA_LOG_ID, logId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        return PendingIntent.getActivity(
            ctx, logId.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun showDose(base: Context, log: DoseLog, med: Medicine, profileName: String? = null) {
        val ctx = Lang.wrap(base)
        if (!canPost(ctx)) return
        val doseText = Schedule.doseOn(med, Schedule.toDate(log.scheduledAt))
        val details = listOf(doseText, med.note).filter { it.isNotBlank() }.joinToString(" · ")
        val time = Schedule.timeText(log.scheduledAt)
        val open = reminderPi(ctx, log.id)
        val builder = NotificationCompat.Builder(ctx, CHANNEL_DOSES)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle((profileName?.let { "$it: " } ?: "") + ctx.getString(R.string.n_title, med.name))
            .setContentText(if (details.isBlank()) ctx.getString(R.string.n_at, time) else "$details · $time")
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                buildString {
                    append(ctx.getString(R.string.n_at, time))
                    if (doseText.isNotBlank()) append("\n").append(doseText)
                    if (med.note.isNotBlank()) append("\n").append(med.note)
                    if (log.renotifyCount > 0) append("\n").append(ctx.getString(R.string.n_repeat))
                },
            ))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(log.scheduledAt)
            .setShowWhen(true)
            .setAutoCancel(false)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .addAction(0, ctx.getString(R.string.take), AlarmScheduler.actionPi(ctx, AlarmScheduler.ACTION_TAKE, log.id))
            .addAction(0, ctx.getString(R.string.snooze_min, com.medclock.util.Prefs.SNOOZE_MINUTES), AlarmScheduler.actionPi(ctx, AlarmScheduler.ACTION_SNOOZE, log.id))
            .addAction(0, ctx.getString(R.string.skip), AlarmScheduler.actionPi(ctx, AlarmScheduler.ACTION_SKIP, log.id))
        (PhotoStore.thumbnail(med.pillPhotoPath, 192) ?: PhotoStore.thumbnail(med.photoPath, 192))?.let { builder.setLargeIcon(it) }
        try {
            NotificationManagerCompat.from(ctx).notify(log.id.toInt(), builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun cancel(ctx: Context, logId: Long) {
        NotificationManagerCompat.from(ctx).cancel(logId.toInt())
    }

    fun showTest(base: Context) {
        val ctx = Lang.wrap(base)
        if (!canPost(ctx)) return
        val n = NotificationCompat.Builder(ctx, CHANNEL_DOSES)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(ctx.getString(R.string.n_test_title))
            .setContentText(ctx.getString(R.string.n_test_text))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(TEST_ID, n)
        } catch (_: SecurityException) {
        }
    }
}
