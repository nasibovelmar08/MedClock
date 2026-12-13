package com.medclock.ui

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.medclock.App
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.medclock.R
import androidx.compose.ui.res.stringResource
import com.medclock.data.Medicine
import com.medclock.data.Schedule
import java.time.LocalDate

@Composable
fun MedicinesScreen(onAdd: () -> Unit, onEdit: (Long) -> Unit, asTab: Boolean = true, onBack: () -> Unit = {}) {
    val medsState by remember { App.db.medicines().observeActive() }.collectAsState(initial = null)
    val meds = medsState?.filter { it.profileId == com.medclock.data.ProfileState.current }
    Scaffold(
        contentWindowInsets = if (asTab) androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
        else androidx.compose.material3.ScaffoldDefaults.contentWindowInsets,
        topBar = {
            if (!asTab) TopAppBar(
                title = { Text(stringResource(R.string.tab_meds)) },
                navigationIcon = {
                    androidx.compose.material3.IconButton(onClick = onBack) {
                        Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
        floatingActionButton = {
            if (!asTab) FloatingActionButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_medicine)) }
        },
    ) { p ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(p),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (meds != null && meds.isEmpty()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(stringResource(R.string.list_empty), style = MaterialTheme.typography.titleLarge)
                        Button(onClick = onAdd) { Text(stringResource(R.string.add_medicine)) }
                    }
                }
            }
            items(meds ?: emptyList(), key = { it.id }) { m -> MedicineCard(m) { onEdit(m.id) } }
        }
    }
}

@Composable
private fun MedicineCard(m: Medicine, onClick: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val accent = medAccent(m)
    val finished = m.endDate != null && m.endDate < LocalDate.now().toEpochDay()
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = if (accent != null) androidx.compose.material3.CardDefaults.cardColors(containerColor = accent) else androidx.compose.material3.CardDefaults.cardColors(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            MedPhoto(m.photoPath ?: m.pillPhotoPath, m.name, 56.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(m.name, style = MaterialTheme.typography.titleMedium)
                val details = listOf(m.dose, com.medclock.util.Texts.form(ctx, m.form), m.note).filter { it.isNotBlank() }.joinToString(" · ")
                if (details.isNotBlank()) {
                    Text(details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    if (finished) stringResource(R.string.course_finished) else Schedule.summary(ctx, m),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (finished) StatusColors.skipped else MaterialTheme.colorScheme.primary,
                )
                Schedule.courseDay(m, LocalDate.now())?.let { (day, total) ->
                    Text(
                        stringResource(R.string.course_day, day, total),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                com.medclock.data.Stock.text(ctx, m)?.let { t ->
                    Text(
                        t,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (com.medclock.data.Stock.isLow(m)) StatusColors.missed else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
