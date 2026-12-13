package com.medclock.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.medclock.App
import com.medclock.R
import androidx.compose.ui.res.stringResource
import com.medclock.alarm.AlarmScheduler
import com.medclock.alarm.DoseActions
import com.medclock.data.DoseLog
import com.medclock.data.Medicine
import com.medclock.data.Schedule
import com.medclock.util.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Full screen reminder, shown over the lock screen. */
class ReminderActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.medclock.util.Lang.wrap(newBase))
    }

    private var logId by mutableLongStateOf(-1L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        logId = intent.getLongExtra(AlarmScheduler.EXTRA_LOG_ID, -1L)
        setContent { MedTheme { ReminderContent(logId, onDone = { finish() }) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        logId = intent.getLongExtra(AlarmScheduler.EXTRA_LOG_ID, -1L)
    }
}

@Composable
private fun ReminderContent(logId: Long, onDone: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var data by remember(logId) { mutableStateOf<Pair<DoseLog, Medicine>?>(null) }

    LaunchedEffect(logId) {
        val loaded = withContext(Dispatchers.IO) {
            val log = App.db.logs().get(logId)
            val med = log?.let { App.db.medicines().get(it.medicineId) }
            if (log != null && med != null) log to med else null
        }
        if (loaded == null || loaded.first.status != DoseLog.PENDING) onDone() else data = loaded
    }

    fun act(block: suspend () -> Unit) {
        scope.launch {
            withContext(Dispatchers.IO) { block() }
            onDone()
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        val d = data ?: return@Surface
        val (log, med) = d
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(stringResource(R.string.time_to_take_medicine), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(Schedule.timeText(log.scheduledAt), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            // Both photos side by side, so that the pill is not mixed up
            if (med.photoPath != null && med.pillPhotoPath != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MedPhoto(med.photoPath, med.name, 140.dp)
                    MedPhoto(med.pillPhotoPath, med.name, 140.dp)
                }
            } else {
                MedPhoto(med.photoPath ?: med.pillPhotoPath, med.name, 160.dp)
            }
            Spacer(Modifier.height(16.dp))
            Text(med.name, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            val doseText = Schedule.doseOn(med, Schedule.toDate(log.scheduledAt))
            if (doseText.isNotBlank()) Text(doseText, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            if (med.note.isNotBlank()) {
                Text(med.note, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(32.dp))
            Button(
                onClick = { act { DoseActions.setStatus(ctx, log.id, DoseLog.TAKEN) } },
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text(stringResource(R.string.take), style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { act { DoseActions.snooze(ctx, log.id) } },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(stringResource(R.string.snooze_min, Prefs.SNOOZE_MINUTES)) }
            TextButton(onClick = { act { DoseActions.setStatus(ctx, log.id, DoseLog.SKIPPED) } }) { Text(stringResource(R.string.skip)) }
        }
    }
}
