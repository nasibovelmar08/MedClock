package com.medclock.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.medclock.App
import com.medclock.R
import com.medclock.alarm.DoseActions
import com.medclock.data.Appointment
import com.medclock.data.ProfileState
import com.medclock.data.Schedule
import com.medclock.util.Lang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val REMIND_OPTIONS = listOf(0, 60, 180, 1440, 2880)

/** Doctor visits and medical tests, with reminders. */
@Composable
fun VisitsScreen(asTab: Boolean = true, onBack: () -> Unit = {}, addRequest: Int = 0, onAddHandled: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val profileId = ProfileState.current
    val all by remember(profileId) { App.db.appointments().observeFor(profileId) }.collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<Appointment?>(null) }
    val now = System.currentTimeMillis()
    val upcoming = all.filter { !it.done && it.time >= now - 3_600_000L }
    val past = all.filter { it.done || it.time < now - 3_600_000L }.sortedByDescending { it.time }
    val loc = Lang.locale(ctx)
    val fmt = remember(loc) { DateTimeFormatter.ofPattern("d MMMM, EEEE · HH:mm", loc) }

    fun newVisit() = Appointment(
        profileId = profileId,
        time = LocalDate.now().plusDays(1).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        title = "",
    )

    LaunchedEffect(addRequest) {
        if (addRequest > 0) {
            editing = newVisit()
            onAddHandled()
        }
    }

    Scaffold(
        contentWindowInsets = if (asTab) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
        topBar = {
            if (!asTab) TopAppBar(
                title = { Text(stringResource(R.string.tab_visits)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
                },
            )
        },
        floatingActionButton = {
            if (!asTab) FloatingActionButton(onClick = { editing = newVisit() }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.visit_add))
            }
        },
    ) { p ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(p),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (all.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.visits_empty_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.padding(4.dp))
                        Text(
                            stringResource(R.string.visits_empty_text),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.padding(8.dp))
                        OutlinedButton(onClick = { editing = newVisit() }) { Text(stringResource(R.string.visit_add)) }
                    }
                }
            }
            if (upcoming.isNotEmpty()) {
                item { SectionLabel(stringResource(R.string.visits_upcoming)) }
                items(upcoming, key = { it.id }) { a ->
                    VisitCard(a, fmt, onClick = { editing = a }, onDone = { done ->
                        scope.launch(Dispatchers.IO) { DoseActions.saveVisit(ctx.applicationContext, a.copy(done = done)) }
                    })
                }
            }
            if (past.isNotEmpty()) {
                item { SectionLabel(stringResource(R.string.visits_past)) }
                items(past, key = { it.id }) { a ->
                    VisitCard(a, fmt, onClick = { editing = a }, onDone = { done ->
                        scope.launch(Dispatchers.IO) { DoseActions.saveVisit(ctx.applicationContext, a.copy(done = done)) }
                    })
                }
            }
        }
    }

    editing?.let { a ->
        val delete: () -> Unit = {
            editing = null
            scope.launch(Dispatchers.IO) { DoseActions.deleteVisit(ctx.applicationContext, a) }
        }
        VisitDialog(
            initial = a,
            onDismiss = { editing = null },
            onSave = { v ->
                editing = null
                scope.launch(Dispatchers.IO) { DoseActions.saveVisit(ctx.applicationContext, v) }
            },
            onDelete = if (a.id != 0L) delete else null,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun VisitCard(a: Appointment, fmt: DateTimeFormatter, onClick: () -> Unit, onDone: (Boolean) -> Unit) {
    val kind = stringResource(if (a.kind == Appointment.TEST) R.string.visit_test else R.string.visit_doctor)
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = a.done, onCheckedChange = onDone)
            Column(Modifier.weight(1f)) {
                Text("$kind · ${a.title}", style = MaterialTheme.typography.titleMedium)
                val whenText = Instant.ofEpochMilli(a.time).atZone(ZoneId.systemDefault()).format(fmt)
                Text(whenText.replaceFirstChar { it.titlecase() }, style = MaterialTheme.typography.bodyMedium)
                if (a.note.isNotBlank()) {
                    Text(a.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun VisitDialog(initial: Appointment, onDismiss: () -> Unit, onSave: (Appointment) -> Unit, onDelete: (() -> Unit)?) {
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(initial.time).atZone(zone)
    var kind by remember { mutableStateOf(initial.kind) }
    var title by remember { mutableStateOf(initial.title) }
    var note by remember { mutableStateOf(initial.note) }
    var date by remember { mutableStateOf(start.toLocalDate()) }
    var time by remember { mutableStateOf(start.toLocalTime().withSecond(0).withNano(0)) }
    var remind by remember { mutableStateOf(initial.remindMinutes) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.id == 0L) R.string.visit_add else R.string.visit_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == Appointment.VISIT, onClick = { kind = Appointment.VISIT }, label = { Text(stringResource(R.string.visit_doctor)) })
                    FilterChip(selected = kind == Appointment.TEST, onClick = { kind = Appointment.TEST }, label = { Text(stringResource(R.string.visit_test)) })
                }
                OutlinedTextField(
                    value = title, onValueChange = { title = it },
                    label = { Text(stringResource(if (kind == Appointment.TEST) R.string.visit_title_test else R.string.visit_title_doctor)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickDate = true }) { Text(date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))) }
                    OutlinedButton(onClick = { pickTime = true }) { Text(time.format(Schedule.HHMM)) }
                }
                OutlinedTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text(stringResource(R.string.visit_note)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.visit_remind), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    REMIND_OPTIONS.forEach { m ->
                        FilterChip(
                            selected = remind == m,
                            onClick = { remind = m },
                            label = {
                                Text(
                                    when {
                                        m == 0 -> stringResource(R.string.visit_no_remind)
                                        m % 1440 == 0 -> stringResource(R.string.visit_days_before, m / 1440)
                                        else -> stringResource(R.string.visit_hours_before, m / 60)
                                    },
                                )
                            },
                        )
                    }
                }
                if (onDelete != null) TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                onSave(
                    initial.copy(
                        kind = kind,
                        title = title.trim(),
                        note = note.trim(),
                        time = date.atTime(time).atZone(zone).toInstant().toEpochMilli(),
                        remindMinutes = remind,
                    ),
                )
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )

    if (pickDate) DatePickDialog(date, onDismiss = { pickDate = false }) { date = it; pickDate = false }
    if (pickTime) TimePickDialog(time, onDismiss = { pickTime = false }) { time = it; pickTime = false }
}
