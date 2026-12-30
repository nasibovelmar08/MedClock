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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.medclock.R
import androidx.compose.ui.res.stringResource
import com.medclock.alarm.DoseActions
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





@Composable
fun HistoryScreen(asTab: Boolean = true, onBack: () -> Unit = {}) {
    val now by rememberNow()
    val today = Schedule.toDate(now)
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf(today) }

    // Statistics cover this week and the seven before it
    val statStart = weekStart(today).minusWeeks(STAT_WEEKS - 1L)
    val rangeStart = if (month.atDay(1).isBefore(statStart)) month.atDay(1) else statStart
    val rangeEnd = (if (month.atEndOfMonth().isAfter(today)) month.atEndOfMonth() else today).plusDays(1)
    val medsState by remember { App.db.medicines().observeAll() }.collectAsState(initial = null)
    val logs by remember(rangeStart, rangeEnd) {
        App.db.logs().observeRange(Schedule.dayStart(rangeStart), Schedule.dayStart(rangeEnd))
    }.collectAsState(initial = emptyList())
    val profileId = com.medclock.data.ProfileState.current
    val meds = (medsState ?: emptyList()).filter { it.profileId == profileId }

    fun itemsFor(date: LocalDate): List<DoseItem> =
        if (date.isAfter(today)) emptyList() else Doses.forDay(date, meds, logs, now)

    val monthDays = remember(meds, logs, month, now) {
        (1..month.lengthOfMonth()).associate { d -> d to itemsFor(month.atDay(d)) }
    }
    val statDays = remember(meds, logs, now) {
        generateSequence(statStart) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.associateWith { itemsFor(it) }
    }
    val week = Doses.adherence((0L..6L).flatMap { statDays[today.minusDays(it)].orEmpty() })
    val thirty = Doses.adherence((0L..29L).flatMap { statDays[today.minusDays(it)].orEmpty() })
    val selectedItems = remember(meds, logs, selected, now) { itemsFor(selected) }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val undoScope = androidx.compose.runtime.rememberCoroutineScope()
    val loc = com.medclock.util.Lang.locale(ctx)
    Scaffold(
        contentWindowInsets = if (asTab) androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
        else androidx.compose.material3.ScaffoldDefaults.contentWindowInsets,
        topBar = {
            if (!asTab) TopAppBar(
                title = { Text(stringResource(R.string.tab_history)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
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
                    StatCard(stringResource(R.string.stat_7), week, Modifier.weight(1f))
                    StatCard(stringResource(R.string.stat_30), thirty, Modifier.weight(1f))
                }
            }
            item { AdherenceCard(statDays, today) }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { month = month.minusMonths(1) }) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.prev_month))
                            }
                            Text(
                                month.format(DateTimeFormatter.ofPattern("LLLL yyyy", loc)).replaceFirstChar { it.titlecase(loc) },
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { month = month.plusMonths(1) },
                                enabled = month < YearMonth.from(today),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.next_month))
                            }
                        }
                        Row(Modifier.fillMaxWidth()) {
                            (0..6).forEach { i ->
                                Text(
                                    Schedule.dayName(ctx, i),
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
                    selected.format(DateTimeFormatter.ofPattern("d MMMM, EEEE", loc)).replaceFirstChar { it.titlecase(loc) },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (selectedItems.isEmpty()) {
                item {
                    Text(
                        stringResource(if (selected.isAfter(today)) R.string.day_future else R.string.day_none),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(selectedItems, key = { "${it.medicine.id}_${it.time}" }) { item ->
                // A dose taken today can be taken back here: it returns to the Today screen
                val canUndo = selected == today && item.state == DoseState.TAKEN
                DoseCard(
                    item,
                    onTake = null,
                    onSkip = null,
                    onUndo = if (canUndo) {
                        { undoScope.launch(Dispatchers.IO) { DoseActions.undo(ctx.applicationContext, item.medicine.id, item.time) } }
                    } else null,
                )
            }
        }
    }
}

private const val STAT_WEEKS = 8

private fun weekStart(d: LocalDate): LocalDate = d.minusDays(d.dayOfWeek.value - 1L)

@Composable
private fun percentColor(percent: Int): Color = when {
    percent >= 90 -> StatusColors.taken
    percent >= 60 -> StatusColors.partial
    else -> StatusColors.missed
}

/** Share of doses taken by day or by week, and by medicine. */
@Composable
private fun AdherenceCard(days: Map<LocalDate, List<DoseItem>>, today: LocalDate) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var weekly by remember { mutableStateOf(false) }
    val bars: List<Pair<String, Int?>> = if (weekly) {
        (STAT_WEEKS - 1 downTo 0).map { w ->
            val monday = weekStart(today).minusWeeks(w.toLong())
            monday.format(DateTimeFormatter.ofPattern("d.MM")) to
                Doses.adherence((0L..6L).flatMap { days[monday.plusDays(it)].orEmpty() })
        }
    } else {
        (6L downTo 0L).map { d ->
            val date = today.minusDays(d)
            Schedule.dayName(ctx, date.dayOfWeek.value - 1) to Doses.adherence(days[date].orEmpty())
        }
    }
    val byMedicine = (0L..29L).flatMap { days[today.minusDays(it)].orEmpty() }
        .filter { !it.medicine.asNeeded }
        .groupBy { it.medicine.id }.values
        .mapNotNull { list -> Doses.adherence(list)?.let { p -> Triple(list.first().medicine.name, p, list.count { it.state == DoseState.MISSED }) } }
        .sortedBy { it.second }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !weekly, onClick = { weekly = false }, label = { Text(stringResource(R.string.stat_by_day)) })
                FilterChip(selected = weekly, onClick = { weekly = true }, label = { Text(stringResource(R.string.stat_by_week)) })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                bars.forEach { (label, pct) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            pct?.let { "$it%" } ?: "—",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Box(
                            Modifier.fillMaxWidth().height(84.dp).padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            if (pct != null) {
                                Box(Modifier.fillMaxWidth().fillMaxHeight(pct / 100f).background(percentColor(pct)))
                            }
                        }
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            if (byMedicine.isNotEmpty()) {
                Text(stringResource(R.string.stat_by_med), style = MaterialTheme.typography.titleSmall)
                byMedicine.forEach { (name, pct, missed) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(R.string.stat_med_line, pct, missed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = percentColor(pct),
                        )
                    }
                }
            }
        }
    }
}

@Composable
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
        LegendDot(StatusColors.taken, stringResource(R.string.legend_all))
        LegendDot(StatusColors.partial, stringResource(R.string.legend_part))
        LegendDot(StatusColors.missed, stringResource(R.string.legend_missed))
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
                    else -> percentColor(percent)
                },
            )
            Text(stringResource(R.string.stat_caption), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** "PDF for the doctor": choose a period, then the report is created and shared. */
@Composable
fun PdfReportDialog(onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pdf_title)) },
        text = {
            Column {
                Text(stringResource(R.string.pdf_period))
                listOf(7, 30, 90).forEach { d ->
                    androidx.compose.material3.TextButton(onClick = {
                        onDismiss()
                        android.widget.Toast.makeText(ctx, ctx.getString(R.string.pdf_making), android.widget.Toast.LENGTH_SHORT).show()
                        App.instance.scope.launch {
                            val file = runCatching { com.medclock.util.ReportPdf.create(ctx.applicationContext, d) }.getOrNull()
                            withContext(Dispatchers.Main) {
                                if (file != null) com.medclock.util.ReportPdf.share(ctx, file)
                                else android.widget.Toast.makeText(ctx, ctx.getString(R.string.pdf_failed), android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) { Text(stringResource(R.string.pdf_days, d)) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
