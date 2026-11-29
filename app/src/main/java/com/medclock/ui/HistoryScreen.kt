package com.medclock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.medclock.App
import com.medclock.data.DoseItem
import com.medclock.data.DoseState
import com.medclock.data.Doses
import com.medclock.data.Schedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val RU = Locale("ru")
private val monthTitle = DateTimeFormatter.ofPattern("LLLL yyyy", RU)
private val dayFull = DateTimeFormatter.ofPattern("d MMMM, EEEE", RU)

@Composable
fun HistoryScreen() {
    val now by rememberNow()
    val today = Schedule.toDate(now)
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf(today) }

    val rangeStart = if (month.atDay(1).isBefore(today.minusDays(29))) month.atDay(1) else today.minusDays(29)
    val rangeEnd = (if (month.atEndOfMonth().isAfter(today)) month.atEndOfMonth() else today).plusDays(1)
    val medsState by remember { App.db.medicines().observeAll() }.collectAsState(initial = null)
    val logs by remember(rangeStart, rangeEnd) {
        App.db.logs().observeRange(Schedule.dayStart(rangeStart), Schedule.dayStart(rangeEnd))
    }.collectAsState(initial = emptyList())
    val meds = medsState ?: emptyList()

    fun itemsFor(date: LocalDate): List<DoseItem> =
        if (date.isAfter(today)) emptyList() else Doses.forDay(date, meds, logs, now)

    val monthDays = remember(meds, logs, month, now) {
        (1..month.lengthOfMonth()).associate { d -> d to itemsFor(month.atDay(d)) }
    }
    val week = remember(meds, logs, now) { Doses.adherence((0L..6L).flatMap { itemsFor(today.minusDays(it)) }) }
    val thirty = remember(meds, logs, now) { Doses.adherence((0L..29L).flatMap { itemsFor(today.minusDays(it)) }) }
    val selectedItems = remember(meds, logs, selected, now) { itemsFor(selected) }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var reportDialog by remember { mutableStateOf(false) }
    var making by remember { mutableStateOf(false) }

    if (reportDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { reportDialog = false },
            title = { Text("PDF-отчёт для врача") },
            text = {
                Column {
                    Text("За какой период?")
                    listOf(7, 30, 90).forEach { d ->
                        androidx.compose.material3.TextButton(onClick = {
                            reportDialog = false
                            making = true
                            scope.launch {
                                val file = runCatching {
                                    withContext(Dispatchers.IO) { com.medclock.util.ReportPdf.create(ctx.applicationContext, d) }
                                }.getOrNull()
                                making = false
                                if (file != null) com.medclock.util.ReportPdf.share(ctx, file)
                                else android.widget.Toast.makeText(ctx, "Не удалось создать отчёт", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }) { Text("$d дней") }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { androidx.compose.material3.TextButton(onClick = { reportDialog = false }) { Text("Отмена") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("История") },
                actions = {
                    androidx.compose.material3.TextButton(onClick = { reportDialog = true }, enabled = !making) {
                        Text(if (making) "Создаю…" else "PDF для врача")
                    }
                },
            )
        },
    ) { p ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(p),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard("За 7 дней", week, Modifier.weight(1f))
                    StatCard("За 30 дней", thirty, Modifier.weight(1f))
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { month = month.minusMonths(1) }) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Предыдущий месяц")
                            }
                            Text(
                                month.format(monthTitle).replaceFirstChar { it.titlecase(RU) },
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { month = month.plusMonths(1) },
                                enabled = month < YearMonth.from(today),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Следующий месяц")
                            }
                        }
                        Row(Modifier.fillMaxWidth()) {
                            (0..6).forEach { i ->
                                Text(
                                    Schedule.dayName(i),
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        val offset = month.atDay(1).dayOfWeek.value - 1
                        val cells = offset + month.lengthOfMonth()
                        val rows = (cells + 6) / 7
                        for (r in 0 until rows) {
                            Row(Modifier.fillMaxWidth()) {
                                for (c in 0..6) {
                                    val day = r * 7 + c - offset + 1
                                    Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                                        if (day in 1..month.lengthOfMonth()) {
                                            val date = month.atDay(day)
                                            DayCell(
                                                day = day,
                                                items = monthDays[day] ?: emptyList(),
                                                isToday = date == today,
                                                isSelected = date == selected,
                                                isFuture = date.isAfter(today),
                                                onClick = { selected = date },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Legend()
                    }
                }
            }
            item {
                Text(
                    selected.format(dayFull).replaceFirstChar { it.titlecase(RU) },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (selectedItems.isEmpty()) {
                item {
                    Text(
                        if (selected.isAfter(today)) "Этот день ещё не наступил." else "В этот день приёмов не было.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(selectedItems, key = { "${it.medicine.id}_${it.time}" }) { item ->
                DoseCard(item, onTake = null, onSkip = null, onUndo = null)
            }
        }
    }
}

private fun dayColor(items: List<DoseItem>): Color? {
    val pct = Doses.adherence(items) ?: return null
    return when {
        pct >= 100 -> StatusColors.taken
        pct >= 50 -> StatusColors.partial
        else -> StatusColors.missed
    }
}

@Composable
private fun DayCell(
    day: Int,
    items: List<DoseItem>,
    isToday: Boolean,
    isSelected: Boolean,
    isFuture: Boolean,
    onClick: () -> Unit,
) {
    val color = if (isFuture) null else dayColor(items)
    val bg = color?.copy(alpha = 0.85f) ?: Color.Transparent
    var mod = Modifier.fillMaxSize().clip(CircleShape).background(bg)
    if (isSelected) mod = mod.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
    else if (isToday) mod = mod.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
    Box(mod.clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(
            day.toString(),
            color = when {
                color != null -> Color.White
                isFuture -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.onSurface
            },
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun Legend() {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
    ) {
        LegendDot(StatusColors.taken, "все")
        LegendDot(StatusColors.partial, "частично")
        LegendDot(StatusColors.missed, "пропуски")
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun StatCard(title: String, percent: Int?, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                percent?.let { "$it%" } ?: "—",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = when {
                    percent == null -> MaterialTheme.colorScheme.onSurface
                    percent >= 90 -> StatusColors.taken
                    percent >= 60 -> StatusColors.partial
                    else -> StatusColors.missed
                },
            )
            Text("приёмов принято", style = MaterialTheme.typography.bodySmall)
        }
    }
}
