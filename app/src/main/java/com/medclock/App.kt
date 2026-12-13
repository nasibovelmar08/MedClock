package com.medclock

import android.app.Application
import com.medclock.alarm.DoseActions
import com.medclock.alarm.Notifier
import com.medclock.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {
    val db: AppDatabase by lazy { AppDatabase.create(this) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        instance = this
        com.medclock.ui.ThemeState.load(this)
        com.medclock.ui.MenuState.load(this)
        com.medclock.data.Travel.load(this)
        com.medclock.data.Anchors.load(this)
        com.medclock.data.Stock.load(this)
        com.medclock.data.ProfileState.load(this)
        Notifier.createChannels(this)
        scope.launch { DoseActions.rescheduleAll(this@App) }
    }

    companion object {
        lateinit var instance: App
            private set
        val db get() = instance.db
    }
}
