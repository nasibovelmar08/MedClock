package com.medclock.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.medclock.App
import com.medclock.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.heightIn
import com.medclock.alarm.DoseActions
import com.medclock.data.DoseItem
import com.medclock.data.DoseLog
import com.medclock.data.DoseState
import com.medclock.data.Doses
import com.medclock.data.Medicine
import com.medclock.data.Schedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale



@Composable
fun TodayScreen(onAdd: () -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val now by rememberNow()
    val today = Schedule.toDate(now)
    val loc = com.medclock.util.Lang.locale(ctx)
    val from = Schedule.dayStart(today)
    val to = Schedule.dayStart(today.plusDays(1))
    val medsState by remember { App.db.medicines().observeAll() }.collectAsState(initial = null)
    val logs by remember(from) { App.db.logs().observeRange(from, to) }.collectAsState(initial = emptyList())
    var problems by remember { mutableStateOf(false) }
    var resumedAt by remember { mutableStateOf(System.currentTimeMillis()) }

    LifecycleResumeEffect(Unit) {
        problems = Reliability.hasProblems(ctx)
        resumedAt = System.currentTimeMillis()
        onPauseOrDispose { }
    }

    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        problems = Reliability.hasProblems(ctx)
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val profileId = com.medclock.data.ProfileState.current
    val meds = medsState?.filter { it.profileId == profileId }
    val nowForState = maxOf(now, resumedAt)
    val items = remember(meds, logs, nowForState) {
        if (meds == null) emptyList() else Doses.forDay(today, meds, logs, nowForState)
    }
    val prnMeds = meds?.filter { it.archivedAt == null && it.asNeeded }.orEmpty()
    val spacingWarnings = remember(meds, today) {
        if (meds == null) emptyList() else com.medclock.data.Interactions.warnings(ctx, meds, today)
    }
    var refillFor by remember { mutableStateOf<Medicine?>(null) }
    var prnAsk by remember { mutableStateOf<Pair<Medicine, Long>?>(null) }

    fun mark(item: DoseItem, status: String) = scope.launch(Dispatchers.IO) {
        DoseActions.markOccurrence(ctx.applicationContext, item.medicine.id, item.time, status)
    }

    fun undo(item: DoseItem) = scope.launch(Dispatchers.IO) { DoseActions.undo(ctx.applicationContext, item.medicine.id, item.time) }

    /** "Taken now" for an as-needed medicine: warn when it is too early or over the daily limit. */
    fun takeNow(m: Medicine) {
        scope.launch {
            val next = kotlinx.coroutines.withContext(Dispatchers.IO) {
                DoseActions.prnNextAllowed(m, DoseActions.prnStatus(m.id))
            }
            if (next != null) prnAsk = m to next
            else kotlinx.coroutines.withContext(Dispatchers.IO) { DoseActions.takeNow(ctx.applicationContext, m.id) }
        }
    }

    Scaffold(contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)) { p ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(p),
            contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", loc)).replaceFirstChar { it.titlecase(loc) },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (problems) item { WarningCard(onSettings) }
            val low = meds?.filter { it.archivedAt == null && com.medclock.data.Stock.isLow(it) } ?: emptyList()
            if (low.isNotEmpty()) item { LowStockCard(low) { refillFor = it } }
            if (spacingWarnings.isNotEmpty()) item { SpacingCard(spacingWarnings) }
            val planned = items.filter { !it.medicine.asNeeded }
            when {
                meds == null -> Unit
                meds.none { it.archivedAt == null } && items.isEmpty() -> item { EmptyState(onAdd) }
                planned.isEmpty() && prnMeds.isEmpty() -> item {
                    Text(
                        stringResource(R.string.today_empty_day),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
                else -> {
                    if (planned.isNotEmpty()) item { ProgressCard(items) }
                    // A taken dose leaves the list right away; it stays in the history and in the progress above
                    val left = items.filter { it.state != DoseState.TAKEN }
                    items(left, key = { "${it.medicine.id}_${it.time}" }) { item ->
                        DoseCard(
                            item = item,
                            onTake = { mark(item, DoseLog.TAKEN) },
                            onSkip = { mark(item, DoseLog.SKIPPED) },
                            onUndo = { undo(item) },
                        )
                    }
                }
            }
            if (prnMeds.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.prn_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(prnMeds, key = { "prn_${it.id}" }) { m -> PrnCard(m) { takeNow(m) } }
            }
        }
    }

    refillFor?.let { m ->
        RefillDialog(m, onDismiss = { refillFor = null }) { amount ->
            refillFor = null
            scope.launch(Dispatchers.IO) { DoseActions.refill(ctx.applicationContext, m.id, amount) }
        }
    }

    prnAsk?.let { (m, next) ->
        val nextDate = Schedule.toDate(next)
        val whenText = if (nextDate == today) Schedule.timeText(next)
        else nextDate.format(DateTimeFormatter.ofPattern("dd.MM")) + " " + Schedule.timeText(next)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { prnAsk = null },
            title = { Text(m.name) },
            text = { Text(stringResource(R.string.prn_too_early, whenText)) },
            confirmButton = {
                TextButton(onClick = {
                    prnAsk = null
                    scope.launch(Dispatchers.IO) { DoseActions.takeNow(ctx.applicationContext, m.id) }
                }) { Text(stringResource(R.string.prn_anyway)) }
            },
            dismissButton = { TextButton(onClick = { prnAsk = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun PrnCard(m: Medicine, onTake: () -> Unit) {
    val ctx = LocalContext.current
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            MedPhoto(m.photoPath ?: m.pillPhotoPath, m.name, 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(m.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOf(Schedule.doseOn(m, Schedule.today()), Schedule.summary(ctx, m)).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(onClick = onTake) { Text(stringResource(R.string.prn_take_now)) }
        }
    }
}

@Composable
private fun SpacingCard(warnings: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.inter_title),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            warnings.forEach {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Text(
                stringResource(R.string.inter_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun WarningCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.warn_title),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    stringResource(R.string.warn_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@Composable
private fun RefillDialog(m: Medicine, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    val amount = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(m.name) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.refill_how_many, com.medclock.data.Stock.unit(ctx, m.form))) },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = amount != null, onClick = { amount?.let(onSave) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun LowStockCard(meds: List<Medicine>, onRefill: (Medicine) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.low_stock_title),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            meds.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${m.name}: " + (com.medclock.data.Stock.text(LocalContext.current, m) ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onRefill(m) }) { Text(stringResource(R.string.refill)) }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.empty_text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onAdd) { Text(stringResource(R.string.add_medicine)) }
    }
}

@Composable
private fun ProgressCard(items: List<DoseItem>) {
    val planned = items.filter { !it.medicine.asNeeded }
    val taken = planned.count { it.state == DoseState.TAKEN }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.progress, taken, planned.size), style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator(
                progress = { if (planned.isEmpty()) 0f else taken.toFloat() / planned.size },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun DoseCard(item: DoseItem, onTake: (() -> Unit)?, onSkip: (() -> Unit)?, onUndo: (() -> Unit)?) {
    val m: Medicine = item.medicine
    val stateColor = StatusColors.of(item.state)
    val accent = medAccent(m)
    val big = isBigUi()
    val bigButton = if (big) Modifier.heightIn(min = 56.dp) else Modifier
    Card(
        Modifier.fillMaxWidth(),
        colors = if (accent != null) CardDefaults.cardColors(containerColor = accent) else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Schedule.timeText(item.time),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(if (big) 88.dp else 72.dp),
                )
                MedPhoto(m.photoPath ?: m.pillPhotoPath, m.name, if (big) 60.dp else 48.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.name, style = MaterialTheme.typography.titleMedium)
                    val details = listOf(Schedule.doseOn(m, Schedule.toDate(item.time)), m.note).filter { it.isNotBlank() }.joinToString(" · ")
                    if (details.isNotBlank()) {
                        Text(details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val actionAt = item.log?.actionAt?.takeIf { item.state == DoseState.TAKEN }
                    Text(
                        if (actionAt != null) stringResource(R.string.state_taken_at, Schedule.timeText(actionAt))
                        else StatusColors.label(item.state),
                        style = MaterialTheme.typography.labelLarge,
                        color = stateColor,
                    )
                }
            }
            val open = item.state == DoseState.UPCOMING || item.state == DoseState.DUE || item.state == DoseState.MISSED
            if (open && onTake != null && onSkip != null) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    OutlinedButton(onClick = onSkip, modifier = bigButton) { Text(stringResource(R.string.skip)) }
                    Button(onClick = onTake, modifier = bigButton) { Text(stringResource(R.string.take)) }
                }
            } else if (!open && onUndo != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onUndo) { Text(stringResource(R.string.undo)) }
                }
            }
        }
    }
}
