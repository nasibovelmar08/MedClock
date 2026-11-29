package com.medclock.ui

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.medclock.alarm.AlarmScheduler
import com.medclock.alarm.Notifier
import com.medclock.R

/** Checks of the phone settings that decide whether reminders arrive on time. */
data class Check(
    val title: String,
    val description: String,
    val ok: Boolean,
    val required: Boolean,
    val fix: (Context) -> Unit,
)

object Reliability {
    private fun open(ctx: Context, intent: Intent) {
        try {
            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            ctx.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    @SuppressLint("BatteryLife")
    fun checks(ctx: Context): List<Check> {
        val list = mutableListOf<Check>()
        val nm = ctx.getSystemService(NotificationManager::class.java)
        list += Check(
            ctx.getString(R.string.chk_notif),
            ctx.getString(R.string.chk_notif_desc),
            Notifier.canPost(ctx),
            required = true,
        ) {
            open(it, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, it.packageName))
        }
        if (Build.VERSION.SDK_INT >= 31) {
            list += Check(
                ctx.getString(R.string.chk_exact),
                ctx.getString(R.string.chk_exact_desc),
                AlarmScheduler.canExact(ctx),
                required = true,
            ) {
                open(it, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + it.packageName)))
            }
        }
        val pm = ctx.getSystemService(PowerManager::class.java)
        list += Check(
            ctx.getString(R.string.chk_battery),
            ctx.getString(R.string.chk_battery_desc),
            pm.isIgnoringBatteryOptimizations(ctx.packageName),
            required = true,
        ) {
            open(it, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + it.packageName)))
        }
        if (Build.VERSION.SDK_INT >= 34) {
            list += Check(
                ctx.getString(R.string.chk_fullscreen),
                ctx.getString(R.string.chk_fullscreen_desc),
                nm.canUseFullScreenIntent(),
                required = false,
            ) {
                open(it, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + it.packageName)))
            }
        }
        list += Check(
            ctx.getString(R.string.chk_dnd),
            ctx.getString(R.string.chk_dnd_desc),
            nm.isNotificationPolicyAccessGranted,
            required = false,
        ) {
            open(it, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
        return list
    }

    fun hasProblems(ctx: Context) = checks(ctx).any { it.required && !it.ok }
}
