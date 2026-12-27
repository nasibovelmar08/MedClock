package com.medclock.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.runtime.collectAsState
import com.medclock.data.Anchors
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.medclock.App
import com.medclock.R
import androidx.compose.ui.res.stringResource
import com.medclock.alarm.AlarmScheduler
import com.medclock.alarm.DoseActions
import com.medclock.data.Medicine
import com.medclock.data.Schedule
import com.medclock.util.PhotoStore
import com.medclock.data.Stock
import com.medclock.util.Ocr
import com.medclock.util.OcrParser
import com.medclock.util.OcrSuggestion
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val FORMS = com.medclock.util.Texts.FORM_KEYS
private val NOTES = com.medclock.util.Texts.NOTE_RES
private val INTERVALS = listOf(2, 3, 4, 6, 8, 12)
private val COURSE_DAYS = listOf(5, 7, 10, 14, 30)
private val DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy")

@Composable
fun EditMedicineScreen(id: Long, onDone: () -> Unit, startOcr: Boolean = false) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val isNew = id == 0L

    var loaded by rememberSaveable { mutableStateOf(isNew) }
    var name by rememberSaveable { mutableStateOf("") }
    var dose by rememberSaveable { mutableStateOf("") }
    var form by rememberSaveable { mutableStateOf(FORMS[0]) }
    var note by rememberSaveable { mutableStateOf("") }
    var photoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var pillPhotoPath by rememberSaveable { mutableStateOf<String?>(null) }
    // Which photo the camera or the gallery was opened for
    var photoForPill by rememberSaveable { mutableStateOf(false) }
    var type by rememberSaveable { mutableStateOf(Medicine.TYPE_TIMES) }
    var times by rememberSaveable { mutableStateOf("08:00") }
    // Own times for each day of the week (mode "at set times")
    var perDay by rememberSaveable { mutableStateOf(false) }
    var dayTimes by rememberSaveable { mutableStateOf("") }
    var selDay by rememberSaveable { mutableStateOf(0) }
    // A time just picked for a day: which other days should get it too
    var applyTime by remember { mutableStateOf<LocalTime?>(null) }
    var intervalHours by rememberSaveable { mutableStateOf(8) }
    var intervalStart by rememberSaveable { mutableStateOf("08:00") }
    var daysMask by rememberSaveable { mutableStateOf(Medicine.ALL_DAYS) }
    var startDate by rememberSaveable { mutableStateOf(Schedule.today().toEpochDay()) }
    var hasEnd by rememberSaveable { mutableStateOf(false) }
    var endDate by rememberSaveable { mutableStateOf(Schedule.today().plusDays(6).toEpochDay()) }
    var trackStock by rememberSaveable { mutableStateOf(false) }
    var stockText by rememberSaveable { mutableStateOf("") }
    var perDoseText by rememberSaveable { mutableStateOf("1") }
    var thresholdText by rememberSaveable { mutableStateOf("5") }
    var asNeeded by rememberSaveable { mutableStateOf(false) }
    var minInterval by rememberSaveable { mutableStateOf(0) }
    var maxPerDay by rememberSaveable { mutableStateOf(0) }
    var anchorsStr by rememberSaveable { mutableStateOf("BREAKFAST:0") }
    var stepsStr by rememberSaveable { mutableStateOf("") }
    var spacingStr by rememberSaveable { mutableStateOf("") }
    var stepDateFor by remember { mutableStateOf<Int?>(null) }
    val profileId = com.medclock.data.ProfileState.current
    val allActive by remember { App.db.medicines().observeActive() }.collectAsState(initial = emptyList())
    val otherMeds = allActive.filter { it.id != id && it.profileId == profileId && !it.asNeeded }

    var ocrChooser by remember { mutableStateOf(false) }
    var ocrBusy by remember { mutableStateOf(false) }
    var ocrResult by remember { mutableStateOf<OcrSuggestion?>(null) }
    var ocrAsked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(startOcr) {
        if (startOcr && !ocrAsked) {
            ocrAsked = true
            ocrChooser = true
        }
    }

    var timeDialog by remember { mutableStateOf<String?>(null) } // "add" or "interval"
    var dateDialog by remember { mutableStateOf<String?>(null) } // "start" or "end"
    var confirmDelete by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(id) {
        if (!loaded) {
            val m = withContext(Dispatchers.IO) { App.db.medicines().get(id) }
            if (m != null) {
                name = m.name; dose = m.dose; form = m.form; note = m.note; photoPath = m.photoPath
                pillPhotoPath = m.pillPhotoPath
                type = m.scheduleType; times = m.times; intervalHours = m.intervalHours
                dayTimes = m.dayTimes; perDay = m.dayTimes.isNotBlank()
                selDay = (0..6).firstOrNull { m.daysMask and (1 shl it) != 0 } ?: 0
                intervalStart = m.intervalStart; daysMask = m.daysMask; startDate = m.startDate
                hasEnd = m.endDate != null; endDate = m.endDate ?: (m.startDate + 6)
                trackStock = m.stock != null
                stockText = m.stock?.let { Stock.format(it) } ?: ""
                perDoseText = Stock.format(m.stockPerDose)
                thresholdText = Stock.format(m.lowStockThreshold)
                asNeeded = m.asNeeded; minInterval = m.minIntervalHours; maxPerDay = m.maxPerDay
                if (m.anchors.isNotBlank()) anchorsStr = m.anchors
                stepsStr = m.doseSteps; spacingStr = m.spacing
            }
            loaded = true
        }
    }

    fun setPhoto(p: String) {
        if (photoForPill) pillPhotoPath = p else photoPath = p
    }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val p = withContext(Dispatchers.IO) { PhotoStore.importImage(ctx, uri) }
            if (p != null) setPhoto(p)
        }
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) scope.launch {
            val p = withContext(Dispatchers.IO) { PhotoStore.importImage(ctx, PhotoStore.newCameraUri(ctx)) }
            if (p != null) setPhoto(p)
        }
    }

    fun runOcr(uri: android.net.Uri) {
        ocrBusy = true
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { OcrParser.parse(Ocr.recognize(ctx.applicationContext, uri)) }
            }
            ocrBusy = false
            result.onSuccess { s ->
                if (s.lines.isEmpty()) Toast.makeText(ctx, ctx.getString(R.string.ocr_nothing), Toast.LENGTH_LONG).show()
                else ocrResult = s
            }.onFailure { e ->
                Toast.makeText(ctx, e.message ?: ctx.getString(R.string.ocr_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    val ocrPick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) runOcr(uri)
    }
    val ocrTake = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) runOcr(PhotoStore.newCameraUri(ctx, "ocr.jpg"))
    }

    fun applyOcr(s: OcrSuggestion, use: Set<String>) {
        if ("name" in use && s.name != null) name = s.name
        if ("dose" in use && s.dose != null) dose = s.dose
        if ("note" in use && s.note != null) note = com.medclock.util.Texts.ocrNote(ctx, s.note)
        if ("times" in use && s.times != null) {
            type = Medicine.TYPE_TIMES
            times = Schedule.formatTimes(s.times)
            perDay = false
        }
        if ("interval" in use && s.intervalHours != null) {
            type = Medicine.TYPE_INTERVAL
            intervalHours = s.intervalHours
        }
        if ("course" in use && s.courseDays != null) {
            hasEnd = true
            endDate = startDate + s.courseDays - 1
        }
    }

    fun parseNum(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

    fun save() {
        val timeList = Schedule.parseTimes(times)
        val usePerDay = perDay && type == Medicine.TYPE_TIMES
        val dayMap = Schedule.parseDayTimes(dayTimes)
        val activeDays = (0..6).filter { daysMask and (1 shl it) != 0 }
        val stockValue = parseNum(stockText)
        val perDose = parseNum(perDoseText)
        val threshold = parseNum(thresholdText)
        val error = when {
            name.isBlank() -> ctx.getString(R.string.err_name)
            trackStock && (stockValue == null || stockValue < 0) -> ctx.getString(R.string.err_stock)
            trackStock && (perDose == null || perDose <= 0) -> ctx.getString(R.string.err_per_dose)
            trackStock && (threshold == null || threshold < 0) -> ctx.getString(R.string.err_threshold)
            !asNeeded && type == Medicine.TYPE_TIMES && !usePerDay && timeList.isEmpty() -> ctx.getString(R.string.err_times)
            !asNeeded && usePerDay && activeDays.all { dayMap[it].isNullOrEmpty() } -> ctx.getString(R.string.err_times)
            !asNeeded && type == Medicine.TYPE_ANCHOR && Anchors.parse(anchorsStr).isEmpty() -> ctx.getString(R.string.err_times)
            !asNeeded && daysMask == 0 -> ctx.getString(R.string.err_days)
            hasEnd && endDate < startDate -> ctx.getString(R.string.err_dates)
            else -> null
        }
        if (error != null) {
            Toast.makeText(ctx, error, Toast.LENGTH_SHORT).show()
            return
        }
        saving = true
        scope.launch {
            withContext(Dispatchers.IO) {
                val dao = App.db.medicines()
                val existing = if (isNew) null else dao.get(id)
                val base = existing ?: Medicine(name = name.trim(), profileId = profileId)
                val m = base.copy(
                    name = name.trim(),
                    dose = dose.trim(),
                    form = form,
                    note = note.trim(),
                    photoPath = photoPath,
                    pillPhotoPath = pillPhotoPath,
                    scheduleType = type,
                    times = Schedule.formatTimes(timeList),
                    intervalHours = intervalHours,
                    intervalStart = intervalStart,
                    daysMask = daysMask,
                    startDate = startDate,
                    endDate = if (hasEnd) endDate else null,
                    stock = if (trackStock) stockValue else null,
                    stockPerDose = if (trackStock) perDose ?: 1.0 else base.stockPerDose,
                    lowStockThreshold = if (trackStock) threshold ?: 5.0 else base.lowStockThreshold,
                    asNeeded = asNeeded,
                    minIntervalHours = minInterval,
                    maxPerDay = maxPerDay,
                    anchors = anchorsStr,
                    doseSteps = stepsStr,
                    spacing = spacingStr,
                    dayTimes = if (usePerDay) Schedule.formatDayTimes(dayMap) else "",
                    // A newly set first dose time means the time here; otherwise the rhythm stays as it was
                    zoneId = if (existing != null && existing.scheduleType == type && existing.intervalStart == intervalStart) {
                        existing.zoneId
                    } else {
                        com.medclock.data.Travel.timeline.current.id
                    },
                )
                // A refill above the warning level re-arms the warning
                DoseActions.saveMedicine(ctx.applicationContext, m.copy(lowStockWarned = base.lowStockWarned && Stock.isLow(m)))
                if (existing?.photoPath != null && existing.photoPath != photoPath) PhotoStore.delete(existing.photoPath)
                if (existing?.pillPhotoPath != null && existing.pillPhotoPath != pillPhotoPath) PhotoStore.delete(existing.pillPhotoPath)
            }
            onDone()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (isNew) R.string.edit_new else R.string.edit_edit)) },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
                },
                actions = {
                    if (!isNew) IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
                    }
                },
            )
        },
    ) { p ->
        Column(
            Modifier.fillMaxSize().padding(p).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = { ocrChooser = true }, enabled = !ocrBusy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ocr_button))
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text(stringResource(R.string.f_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = dose, onValueChange = { dose = it },
                label = { Text(stringResource(R.string.f_dose)) },
                placeholder = { Text(stringResource(R.string.f_dose_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Section(stringResource(R.string.sec_form))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FORMS.forEach { f -> FilterChip(selected = form == f, onClick = { form = f }, label = { Text(com.medclock.util.Texts.form(ctx, f)) }) }
            }

            OutlinedTextField(
                value = note, onValueChange = { note = it },
                label = { Text(stringResource(R.string.f_note)) },
                placeholder = { Text(stringResource(R.string.f_note_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NOTES.forEach { n ->
                    val t = stringResource(n)
                    SuggestionChip(onClick = { note = t }, label = { Text(t) })
                }
            }

            listOf(false, true).forEach { pill ->
                val path = if (pill) pillPhotoPath else photoPath
                Section(stringResource(if (pill) R.string.sec_pill_photo else R.string.sec_photo))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MedPhoto(path, name, 96.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = {
                            photoForPill = pill
                            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text(stringResource(R.string.from_gallery)) }
                        OutlinedButton(onClick = {
                            photoForPill = pill
                            takePhoto.launch(PhotoStore.newCameraUri(ctx))
                        }) { Text(stringResource(R.string.take_photo)) }
                        if (path != null) {
                            TextButton(onClick = { if (pill) pillPhotoPath = null else photoPath = null }) {
                                Text(stringResource(R.string.remove_photo))
                            }
                        }
                    }
                }
            }

            HorizontalDivider()
            Section(stringResource(R.string.sec_when))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.prn_label), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.prn_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = asNeeded, onCheckedChange = { asNeeded = it })
            }

            if (asNeeded) {
                Text(stringResource(R.string.prn_min_interval), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 2, 4, 6, 8, 12, 24).forEach { h ->
                        FilterChip(
                            selected = minInterval == h,
                            onClick = { minInterval = h },
                            label = { Text(if (h == 0) stringResource(R.string.prn_no_limit) else stringResource(R.string.hours_short, h)) },
                        )
                    }
                }
                Text(stringResource(R.string.prn_max_day), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 1, 2, 3, 4, 6, 8).forEach { n ->
                        FilterChip(
                            selected = maxPerDay == n,
                            onClick = { maxPerDay = n },
                            label = { Text(if (n == 0) stringResource(R.string.prn_no_limit) else n.toString()) },
                        )
                    }
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = type == Medicine.TYPE_TIMES, onClick = { type = Medicine.TYPE_TIMES }, label = { Text(stringResource(R.string.mode_times)) })
                    FilterChip(selected = type == Medicine.TYPE_INTERVAL, onClick = { type = Medicine.TYPE_INTERVAL }, label = { Text(stringResource(R.string.mode_interval)) })
                    FilterChip(selected = type == Medicine.TYPE_ANCHOR, onClick = { type = Medicine.TYPE_ANCHOR }, label = { Text(stringResource(R.string.mode_anchor)) })
                }

                when (type) {
                    Medicine.TYPE_TIMES -> {
                        val activeDays = (0..6).filter { daysMask and (1 shl it) != 0 }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.same_time_all_days), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Switch(
                                checked = !perDay,
                                onCheckedChange = { same ->
                                    if (same) {
                                        perDay = false
                                    } else {
                                        // Start from the times set so far, the same on every day
                                        if (Schedule.parseDayTimes(dayTimes).isEmpty()) {
                                            val common = Schedule.parseTimes(times)
                                            dayTimes = Schedule.formatDayTimes((0..6).associateWith { common })
                                        }
                                        if (selDay !in activeDays) selDay = activeDays.firstOrNull() ?: 0
                                        perDay = true
                                    }
                                },
                            )
                        }
                        if (!perDay) {
                            val list = Schedule.parseTimes(times)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                list.forEach { t ->
                                    InputChip(
                                        selected = false,
                                        onClick = { times = Schedule.formatTimes(list - t) },
                                        label = { Text(t.format(Schedule.HHMM)) },
                                        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.remove), modifier = Modifier.size(18.dp)) },
                                    )
                                }
                                AssistChip(
                                    onClick = { timeDialog = "add" },
                                    label = { Text(stringResource(R.string.add_time)) },
                                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                )
                            }
                        } else {
                            Text(
                                stringResource(R.string.per_day_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val map = Schedule.parseDayTimes(dayTimes)
                            val day = if (selDay in activeDays) selDay else activeDays.firstOrNull()
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                activeDays.forEach { i ->
                                    FilterChip(
                                        selected = day == i,
                                        onClick = { selDay = i },
                                        label = { Text(Schedule.dayName(ctx, i)) },
                                    )
                                }
                            }
                            if (day != null) {
                                val list = map[day] ?: emptyList()
                                if (list.isEmpty()) {
                                    Text(
                                        stringResource(R.string.day_no_times),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    list.forEach { t ->
                                        InputChip(
                                            selected = false,
                                            onClick = { dayTimes = Schedule.formatDayTimes(map + (day to (list - t))) },
                                            label = { Text(t.format(Schedule.HHMM)) },
                                            trailingIcon = { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.remove), modifier = Modifier.size(18.dp)) },
                                        )
                                    }
                                    AssistChip(
                                        onClick = { selDay = day; timeDialog = "day" },
                                        label = { Text(stringResource(R.string.add_time)) },
                                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    )
                                }
                            }
                        }
                    }
                    Medicine.TYPE_INTERVAL -> {
                        Text(stringResource(R.string.interval), style = MaterialTheme.typography.bodyMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            INTERVALS.forEach { h ->
                                FilterChip(selected = intervalHours == h, onClick = { intervalHours = h }, label = { Text(stringResource(R.string.hours_short, h)) })
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.first_dose_at) + " ", style = MaterialTheme.typography.bodyLarge)
                            OutlinedButton(onClick = { timeDialog = "interval" }) { Text(intervalStart) }
                        }
                        val start = Schedule.parseTime(intervalStart) ?: LocalTime.of(8, 0)
                        Text(
                            stringResource(R.string.doses_list, Schedule.intervalTimes(start, intervalHours).joinToString(", ") { it.format(Schedule.HHMM) }),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> {
                        Text(
                            stringResource(R.string.anchor_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val entries = Anchors.parse(anchorsStr)
                        entries.forEachIndexed { i, (a, o) ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            Anchors.describe(ctx, a, o) + " · " + Anchors.timeOf(a, o).format(Schedule.HHMM),
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(onClick = { anchorsStr = Anchors.format(entries.filterIndexed { j, _ -> j != i }) }) {
                                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.remove))
                                        }
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Anchors.ALL.forEach { key ->
                                            FilterChip(
                                                selected = a == key,
                                                onClick = { anchorsStr = Anchors.format(entries.mapIndexed { j, e -> if (j == i) key to e.second else e }) },
                                                label = { Text(Anchors.label(ctx, key)) },
                                            )
                                        }
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Anchors.OFFSETS.forEach { off ->
                                            FilterChip(
                                                selected = o == off,
                                                onClick = { anchorsStr = Anchors.format(entries.mapIndexed { j, e -> if (j == i) e.first to off else e }) },
                                                label = {
                                                    Text(
                                                        when {
                                                            off == 0 -> stringResource(R.string.anchor_offset_at)
                                                            off < 0 -> "−" + Anchors.offsetText(ctx, -off)
                                                            else -> "+" + Anchors.offsetText(ctx, off)
                                                        },
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        AssistChip(
                            onClick = { anchorsStr = Anchors.format(entries + (Anchors.BREAKFAST to 0)) },
                            label = { Text(stringResource(R.string.anchor_add)) },
                            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.every_day), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = daysMask == Medicine.ALL_DAYS,
                        onCheckedChange = { daysMask = if (it) Medicine.ALL_DAYS else 0b0011111 },
                    )
                }
                if (daysMask != Medicine.ALL_DAYS) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (0..6).forEach { i ->
                            val bit = 1 shl i
                            FilterChip(
                                selected = daysMask and bit != 0,
                                onClick = { daysMask = daysMask xor bit },
                                label = { Text(Schedule.dayName(ctx, i)) },
                            )
                        }
                    }
                }
            }

            HorizontalDivider()
            Section(stringResource(R.string.sec_course))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.course_start), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                OutlinedButton(onClick = { dateDialog = "start" }) { Text(LocalDate.ofEpochDay(startDate).format(DATE)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.has_end), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = hasEnd, onCheckedChange = { hasEnd = it })
            }
            if (hasEnd) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.last_day), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    OutlinedButton(onClick = { dateDialog = "end" }) { Text(LocalDate.ofEpochDay(endDate).format(DATE)) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    COURSE_DAYS.forEach { d ->
                        FilterChip(
                            selected = endDate - startDate + 1 == d.toLong(),
                            onClick = { endDate = startDate + d - 1 },
                            label = { Text(stringResource(R.string.days_short, d)) },
                        )
                    }
                }
            }

            HorizontalDivider()
            Section(stringResource(R.string.sec_steps))
            Text(
                stringResource(R.string.steps_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val steps = Schedule.parseSteps(stepsStr)
            steps.forEachIndexed { i, (day, text) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { stepDateFor = i }) {
                        Text(stringResource(R.string.steps_from, LocalDate.ofEpochDay(day).format(DATE)))
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { v -> stepsStr = Schedule.formatSteps(steps.mapIndexed { j, s -> if (j == i) s.first to v else s }) },
                        label = { Text(stringResource(R.string.f_dose)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { stepsStr = Schedule.formatSteps(steps.filterIndexed { j, _ -> j != i }) }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.remove))
                    }
                }
            }
            AssistChip(
                onClick = {
                    val lastDay = steps.lastOrNull()?.first ?: startDate
                    // A new step starts a week later and copies the dose, ready to be edited
                    stepsStr = Schedule.formatSteps(steps + ((lastDay + 7) to (steps.lastOrNull()?.second ?: dose).ifBlank { "?" }))
                },
                label = { Text(stringResource(R.string.steps_add)) },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )

            if (otherMeds.isNotEmpty()) {
                HorizontalDivider()
                Section(stringResource(R.string.sec_spacing))
                Text(
                    stringResource(R.string.spacing_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val rules = com.medclock.data.Interactions.parseUser(spacingStr)
                otherMeds.forEach { other ->
                    val current = rules.firstOrNull { it.first == other.id }?.second ?: 0
                    Text(other.name, style = MaterialTheme.typography.bodyLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(0, 1, 2, 4, 6).forEach { h ->
                            FilterChip(
                                selected = current == h,
                                onClick = {
                                    spacingStr = com.medclock.data.Interactions.formatUser(
                                        rules.filter { it.first != other.id } + (other.id to h),
                                    )
                                },
                                label = { Text(if (h == 0) stringResource(R.string.spacing_none) else stringResource(R.string.spacing_hours, h)) },
                            )
                        }
                    }
                }
            }

            HorizontalDivider()
            Section(stringResource(R.string.sec_stock))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.track_stock), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.track_stock_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = trackStock, onCheckedChange = { trackStock = it })
            }
            if (trackStock) {
                val unit = Stock.unit(ctx, form)
                OutlinedTextField(
                    value = stockText, onValueChange = { stockText = it },
                    label = { Text(stringResource(R.string.stock_now, unit)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = perDoseText, onValueChange = { perDoseText = it },
                        label = { Text(stringResource(R.string.per_dose)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = thresholdText, onValueChange = { thresholdText = it },
                        label = { Text(stringResource(R.string.warn_at)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(Modifier.size(8.dp))
            Button(onClick = { save() }, enabled = loaded && !saving, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.save))
            }
        }
    }

    if (ocrChooser) {
        AlertDialog(
            onDismissRequest = { ocrChooser = false },
            title = { Text(stringResource(R.string.ocr_title)) },
            text = {
                Text(stringResource(R.string.ocr_text))
            },
            confirmButton = {
                TextButton(onClick = {
                    ocrChooser = false
                    ocrTake.launch(PhotoStore.newCameraUri(ctx, "ocr.jpg"))
                }) { Text(stringResource(R.string.take_photo)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    ocrChooser = false
                    ocrPick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text(stringResource(R.string.from_gallery)) }
            },
        )
    }

    if (ocrBusy) {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text(stringResource(R.string.ocr_busy)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(stringResource(R.string.ocr_busy_text))
                }
            },
        )
    }

    ocrResult?.let { s ->
        OcrResultDialog(
            s = s,
            onDismiss = { ocrResult = null },
            onApply = { use -> applyOcr(s, use); ocrResult = null },
            onLine = { field, line ->
                when (field) {
                    "name" -> name = line
                    "dose" -> dose = line
                    "note" -> note = line
                }
            },
        )
    }

    timeDialog?.let { mode ->
        val initial = if (mode == "interval") Schedule.parseTime(intervalStart) ?: LocalTime.of(8, 0) else LocalTime.of(8, 0)
        TimePickDialog(initial, onDismiss = { timeDialog = null }) { t ->
            when (mode) {
                "interval" -> intervalStart = t.format(Schedule.HHMM)
                "day" -> applyTime = t
                else -> times = Schedule.formatTimes(Schedule.parseTimes(times) + t)
            }
            timeDialog = null
        }
    }

    applyTime?.let { t ->
        val activeDays = (0..6).filter { daysMask and (1 shl it) != 0 }
        ApplyDaysDialog(
            time = t,
            day = selDay,
            days = activeDays.filter { it != selDay },
            onDismiss = { applyTime = null },
        ) { chosen ->
            val map = Schedule.parseDayTimes(dayTimes)
            dayTimes = Schedule.formatDayTimes(
                (0..6).associateWith { d -> if (d in chosen || d == selDay) (map[d] ?: emptyList()) + t else map[d] ?: emptyList() },
            )
            applyTime = null
        }
    }

    stepDateFor?.let { i ->
        val steps = Schedule.parseSteps(stepsStr)
        val initial = LocalDate.ofEpochDay(steps.getOrNull(i)?.first ?: startDate)
        DatePickDialog(initial, onDismiss = { stepDateFor = null }) { d ->
            stepsStr = Schedule.formatSteps(steps.mapIndexed { j, s -> if (j == i) d.toEpochDay() to s.second else s })
            stepDateFor = null
        }
    }

    dateDialog?.let { mode ->
        val initial = LocalDate.ofEpochDay(if (mode == "start") startDate else endDate)
        DatePickDialog(initial, onDismiss = { dateDialog = null }) { d ->
            if (mode == "start") {
                val length = endDate - startDate
                startDate = d.toEpochDay()
                if (hasEnd) endDate = startDate + maxOf(0, length)
            } else endDate = d.toEpochDay()
            dateDialog = null
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_title, name)) },
            text = { Text(stringResource(R.string.delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        withContext(Dispatchers.IO) { DoseActions.archiveMedicine(ctx.applicationContext, id) }
                        onDone()
                    }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

/** After a time is picked for one day: which other days get it too. Nothing ticked = only that day. */
@Composable
private fun ApplyDaysDialog(time: LocalTime, day: Int, days: List<Int>, onDismiss: () -> Unit, onApply: (Set<Int>) -> Unit) {
    val ctx = LocalContext.current
    var chosen by remember { mutableStateOf(emptySet<Int>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.apply_days_title, time.format(Schedule.HHMM))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.apply_days_text, Schedule.dayName(ctx, day)))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.forEach { i ->
                        FilterChip(
                            selected = i in chosen,
                            onClick = { chosen = if (i in chosen) chosen - i else chosen + i },
                            label = { Text(Schedule.dayName(ctx, i)) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(chosen) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun TimePickDialog(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        text = { TimePicker(state = state) },
    )
}

@Composable
fun DatePickDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val ms = state.selectedDateMillis
                if (ms != null) onPick(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()) else onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DatePicker(state = state)
    }
}

@Composable
private fun OcrResultDialog(
    s: OcrSuggestion,
    onDismiss: () -> Unit,
    onApply: (Set<String>) -> Unit,
    onLine: (field: String, line: String) -> Unit,
) {
    val ctx = LocalContext.current
    val found = buildList {
        s.name?.let { add("name" to ctx.getString(R.string.ocr_r_name, it)) }
        s.dose?.let { add("dose" to ctx.getString(R.string.ocr_r_dose, it)) }
        s.times?.let { t -> add("times" to ctx.getString(R.string.ocr_r_times, t.joinToString(", ") { it.format(Schedule.HHMM) })) }
        s.intervalHours?.let { add("interval" to ctx.getString(R.string.ocr_r_interval, it)) }
        s.note?.let { add("note" to ctx.getString(R.string.ocr_r_note, com.medclock.util.Texts.ocrNote(ctx, it))) }
        s.courseDays?.let { add("course" to ctx.getString(R.string.ocr_r_course, it)) }
    }
    var checked by remember(s) { mutableStateOf(found.map { it.first }.toSet()) }
    var picked by remember(s) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ocr_result_title)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                if (found.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.ocr_none),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                items(found, key = { it.first }) { (key, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = key in checked,
                            onCheckedChange = { on -> checked = if (on) checked + key else checked - key },
                        )
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                item {
                    Text(
                        stringResource(R.string.ocr_lines),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                }
                items(s.lines.withIndex().toList(), key = { "line_${it.index}" }) { (i, line) ->
                    Column {
                        TextButton(onClick = { picked = if (picked == "$i") null else "$i" }) {
                            Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
                        }
                        if (picked == "$i") {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(
                                    "name" to stringResource(R.string.f_name),
                                    "dose" to stringResource(R.string.f_dose),
                                    "note" to stringResource(R.string.f_note),
                                ).forEach { (f, l) ->
                                    SuggestionChip(onClick = { onLine(f, line); picked = null }, label = { Text(l) })
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(checked) }) { Text(stringResource(R.string.apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
