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

private val dayTitle = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale("ru"))

@Composable
fun TodayScreen(onAdd: () -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val now by rememberNow()
    val today = Schedule.toDate(now)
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

    val meds = medsState
    val nowForState = maxOf(now, resumedAt)
    val items = remember(meds, logs, nowForState) {
        if (meds == null) emptyList() else Doses.forDay(today, meds, logs, nowForState)
    }

    fun mark(item: DoseItem, status: String) = scope.launch(Dispatchers.IO) {
        DoseActions.markOccurrence(ctx.applicationContext, item.medicine.id, item.time, status)
    }

    fun undo(item: DoseItem) = scope.launch(Dispatchers.IO) { DoseActions.undo(ctx.applicationContext, item.medicine.id, item.time) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Сегодня")
                        Text(
                            today.format(dayTitle).replaceFirstChar { it.titlecase(Locale("ru")) },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Настройки") }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = "Добавить лекарство") }
        },
    ) { p ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(p),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (problems) item { WarningCard(onSettings) }
            val low = meds?.filter { it.archivedAt == null && com.medclock.data.Stock.isLow(it) } ?: emptyList()
            if (low.isNotEmpty()) item { LowStockCard(low) }
            when {
                meds == null -> Unit
                meds.none { it.archivedAt == null } && items.isEmpty() -> item { EmptyState(onAdd) }
                items.isEmpty() -> item {
                    Text(
                        "Сегодня приёмов нет.",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
                else -> {
                    item { ProgressCard(items) }
                    items(items, key = { "${it.medicine.id}_${it.time}" }) { item ->
                        DoseCard(
                            item = item,
                            onTake = { mark(item, DoseLog.TAKEN) },
                            onSkip = { mark(item, DoseLog.SKIPPED) },
                            onUndo = { undo(item) },
                        )
                    }
                }
            }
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
                    "Напоминания могут не прийти",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    "Нажмите, чтобы проверить настройки телефона",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@Composable
private fun LowStockCard(meds: List<Medicine>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "Пора купить",
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            meds.forEach { m ->
                Text(
                    "${m.name}: " + (com.medclock.data.Stock.text(m) ?: "").replaceFirstChar { it.lowercase() },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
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
        Text("Пока нет лекарств", style = MaterialTheme.typography.titleLarge)
        Text(
            "Добавьте лекарство и расписание, и приложение напомнит о каждом приёме.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onAdd) { Text("Добавить лекарство") }
    }
}

@Composable
private fun ProgressCard(items: List<DoseItem>) {
    val taken = items.count { it.state == DoseState.TAKEN }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Принято $taken из ${items.size}", style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator(
                progress = { if (items.isEmpty()) 0f else taken.toFloat() / items.size },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun DoseCard(item: DoseItem, onTake: (() -> Unit)?, onSkip: (() -> Unit)?, onUndo: (() -> Unit)?) {
    val m: Medicine = item.medicine
    val stateColor = StatusColors.of(item.state)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Schedule.timeText(item.time),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(72.dp),
                )
                MedPhoto(m.photoPath, m.name, 48.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.name, style = MaterialTheme.typography.titleMedium)
                    val details = listOf(m.dose, m.note).filter { it.isNotBlank() }.joinToString(" · ")
                    if (details.isNotBlank()) {
                        Text(details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        StatusColors.label(item.state) + (item.log?.actionAt
                            ?.takeIf { item.state == DoseState.TAKEN }
                            ?.let { " в " + Schedule.timeText(it) } ?: ""),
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
                    OutlinedButton(onClick = onSkip) { Text("Пропустить") }
                    Button(onClick = onTake) { Text("Принял") }
                }
            } else if (!open && onUndo != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onUndo) { Text("Отменить") }
                }
            }
        }
    }
}
