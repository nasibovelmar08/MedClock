package com.medclock.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.medclock.App
import com.medclock.R
import com.medclock.data.Health
import com.medclock.data.HealthEntry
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

/** Health diary: blood pressure, sugar, temperature, pulse, weight, side effects. */
@Composable
fun DiaryScreen(asTab: Boolean = true, onBack: () -> Unit = {}, addRequest: Int = 0, onAddHandled: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val profileId = ProfileState.current
    val entries by remember(profileId) { App.db.health().observeFor(profileId) }.collectAsState(initial = emptyList())
    var adding by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<HealthEntry?>(null) }
    val loc = Lang.locale(ctx)
    val dayFmt = remember(loc) { DateTimeFormatter.ofPattern("d MMMM, EEEE", loc) }
    val zone = ZoneId.systemDefault()

    // The shared "+" in the tab bar asks for a new entry
    androidx.compose.runtime.LaunchedEffect(addRequest) {
        if (addRequest > 0) {
            adding = true
            onAddHandled()
        }
    }

    Scaffold(
        contentWindowInsets = if (asTab) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
        topBar = {
            if (!asTab) TopAppBar(
                title = { Text(stringResource(R.string.tab_diary)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
                },
            )
        },
        floatingActionButton = {
            if (!asTab) FloatingActionButton(onClick = { adding = true }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.diary_add))
            }
        },
    ) { p ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(p),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (entries.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.diary_empty_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.padding(4.dp))
                        Text(
                            stringResource(R.string.diary_empty_text),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.padding(8.dp))
                        OutlinedButton(onClick = { adding = true }) { Text(stringResource(R.string.diary_add)) }
                    }
                }
            }
            val byDay = entries.groupBy { Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() }
            byDay.forEach { (date, list) ->
                item(key = "d_$date") {
                    Text(
                        date.format(dayFmt).replaceFirstChar { it.titlecase(loc) },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(list, key = { it.id }) { e ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                Schedule.timeText(e.time),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(60.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(Health.label(ctx, e.type), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Text(Health.value(ctx, e), style = MaterialTheme.typography.bodyLarge)
                            }
                            IconButton(onClick = { toDelete = e }) {
                                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
                            }
                        }
                    }
                }
            }
        }
    }

    if (adding) {
        HealthEntryDialog(
            onDismiss = { adding = false },
            onSave = { e ->
                adding = false
                scope.launch(Dispatchers.IO) { App.db.health().upsert(e.copy(profileId = profileId)) }
            },
        )
    }

    toDelete?.let { e ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.diary_delete)) },
            text = { Text(Health.label(ctx, e.type) + ": " + Health.value(ctx, e)) },
            confirmButton = {
                TextButton(onClick = {
                    toDelete = null
                    scope.launch(Dispatchers.IO) { App.db.health().delete(e) }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun HealthEntryDialog(onDismiss: () -> Unit, onSave: (HealthEntry) -> Unit) {
    val ctx = LocalContext.current
    var type by remember { mutableStateOf(HealthEntry.BP) }
    var v1 by remember { mutableStateOf("") }
    var v2 by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var time by remember { mutableStateOf(LocalTime.now().withSecond(0).withNano(0)) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }

    fun num(s: String) = s.trim().replace(',', '.').toDoubleOrNull()
    val valid = when {
        type == HealthEntry.SIDE -> note.isNotBlank()
        Health.hasTwoValues(type) -> num(v1) != null && num(v2) != null
        else -> num(v1) != null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.diary_add)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HealthEntry.TYPES.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(Health.label(ctx, t)) })
                    }
                }
                if (Health.hasValue(type)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = v1, onValueChange = { v1 = it },
                            label = { Text(if (Health.hasTwoValues(type)) stringResource(R.string.h_systolic) else Health.unit(ctx, type)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        if (Health.hasTwoValues(type)) {
                            OutlinedTextField(
                                value = v2, onValueChange = { v2 = it },
                                label = { Text(stringResource(R.string.h_diastolic)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text(stringResource(if (type == HealthEntry.SIDE) R.string.h_side_what else R.string.f_note)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickDate = true }) { Text(date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))) }
                    OutlinedButton(onClick = { pickTime = true }) { Text(time.format(Schedule.HHMM)) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                val at = date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                onSave(
                    HealthEntry(
                        profileId = 0,
                        time = at,
                        type = type,
                        v1 = if (Health.hasValue(type)) num(v1) else null,
                        v2 = if (Health.hasTwoValues(type)) num(v2) else null,
                        note = note.trim(),
                    ),
                )
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )

    if (pickDate) DatePickDialog(date, onDismiss = { pickDate = false }) { date = it; pickDate = false }
    if (pickTime) TimePickDialog(time, onDismiss = { pickTime = false }) { time = it; pickTime = false }
}
