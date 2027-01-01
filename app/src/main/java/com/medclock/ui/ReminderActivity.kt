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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.medclock.alarm.DoseLine
import com.medclock.data.DoseLog
import com.medclock.data.Schedule
import com.medclock.util.Prefs
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Full screen reminder for all the doses of one moment, shown over the lock screen. */
class ReminderActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.medclock.util.Lang.wrap(newBase))
    }

    private var time by mutableLongStateOf(0L)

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
        readTime(intent)
        setContent { MedTheme { if (time > 0) ReminderContent(time, onDone = { finish() }) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readTime(intent)
    }

    private fun readTime(intent: Intent) {
        val planned = intent.getLongExtra(AlarmScheduler.EXTRA_TIME, 0L)
        if (planned > 0) {
            time = planned
            return
        }
        // A notification left from 1.1.0 or older knows only its dose
        lifecycleScope.launch {
            val logId = intent.getLongExtra(AlarmScheduler.EXTRA_LOG_ID, -1L)
            val log = withContext(Dispatchers.IO) { App.db.logs().get(logId) }
            if (log == null) finish() else time = log.scheduledAt
        }
    }
}

@Composable
private fun ReminderContent(time: Long, onDone: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    /** Doses that were unanswered while this screen is open: an answered one stays in its place, marked. */
    var lines by remember(time) { mutableStateOf<List<DoseLine>>(emptyList()) }

    LaunchedEffect(time) {
        App.db.logs().observeRange(time, time + 1)
            .map { DoseActions.linesAt(ctx, time) }
            .flowOn(Dispatchers.IO)
            .collect { all ->
                val seen = lines.map { it.log.id }.toSet()
                lines = all.filter { it.log.status == DoseLog.PENDING || it.log.id in seen }
                if (all.none { it.log.status == DoseLog.PENDING }) onDone()
            }
    }

    fun answer(line: DoseLine, status: String) {
        scope.launch(Dispatchers.IO) { DoseActions.setStatus(ctx, line.log.id, status) }
    }

    fun answerAll(status: String) {
        val ids = lines.filter { it.log.status == DoseLog.PENDING }.map { it.log.id }
        scope.launch(Dispatchers.IO) { DoseActions.answerPending(ctx, ids, status) }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        if (lines.isEmpty()) return@Surface
        val many = lines.size > 1
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (many) {
                Text(stringResource(R.string.time_to_take_medicine), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text(Schedule.timeText(time), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                Column(
                    Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    lines.forEach { line -> DoseRow(line, onAnswer = { answer(line, it) }) }
                }
            } else {
                OneDose(lines[0])
            }
            Spacer(Modifier.height(if (many) 24.dp else 32.dp))
            Button(
                onClick = { answerAll(DoseLog.TAKEN) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text(stringResource(if (many) R.string.take_all else R.string.take), style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { DoseActions.snoozeMoment(ctx, time) }
                        onDone()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(stringResource(R.string.snooze_min, Prefs.SNOOZE_MINUTES)) }
            TextButton(onClick = { answerAll(DoseLog.SKIPPED) }) {
                Text(stringResource(if (many) R.string.skip_all else R.string.skip))
            }
        }
    }
}

/** One of several medicines: photo, name, dose and its own buttons. */
@Composable
private fun DoseRow(line: DoseLine, onAnswer: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MedPhoto(line.med.pillPhotoPath ?: line.med.photoPath, line.med.name, 56.dp)
        Column(Modifier.weight(1f)) {
            Text(line.title, style = MaterialTheme.typography.titleMedium)
            if (line.details.isNotBlank()) {
                Text(line.details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // The same height in both states, so the other rows do not move under the finger
            Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                when (line.log.status) {
                    DoseLog.PENDING -> {
                        OutlinedButton(onClick = { onAnswer(DoseLog.TAKEN) }) { Text(stringResource(R.string.take)) }
                        TextButton(onClick = { onAnswer(DoseLog.SKIPPED) }) { Text(stringResource(R.string.skip)) }
                    }
                    else -> Text(
                        stringResource(if (line.log.status == DoseLog.TAKEN) R.string.state_taken else R.string.state_skipped),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun OneDose(line: DoseLine) {
    val (log, med) = line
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
}
