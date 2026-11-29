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

private val FORMS = listOf("Таблетка", "Капсула", "Капли", "Сироп", "Укол", "Мазь", "Ингалятор", "Другое")
private val NOTES = listOf("До еды", "После еды", "Во время еды", "Натощак", "Перед сном", "Запить водой")
private val INTERVALS = listOf(2, 3, 4, 6, 8, 12)
private val COURSE_DAYS = listOf(5, 7, 10, 14, 30)
private val DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy")

@Composable
fun EditMedicineScreen(id: Long, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val isNew = id == 0L

    var loaded by rememberSaveable { mutableStateOf(isNew) }
    var name by rememberSaveable { mutableStateOf("") }
    var dose by rememberSaveable { mutableStateOf("") }
    var form by rememberSaveable { mutableStateOf(FORMS[0]) }
    var note by rememberSaveable { mutableStateOf("") }
    var photoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var type by rememberSaveable { mutableStateOf(Medicine.TYPE_TIMES) }
    var times by rememberSaveable { mutableStateOf("08:00") }
    var intervalHours by rememberSaveable { mutableStateOf(8) }
    var intervalStart by rememberSaveable { mutableStateOf("08:00") }
    var daysMask by rememberSaveable { mutableStateOf(Medicine.ALL_DAYS) }
    var startDate by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    var hasEnd by rememberSaveable { mutableStateOf(false) }
    var endDate by rememberSaveable { mutableStateOf(LocalDate.now().plusDays(6).toEpochDay()) }
    var trackStock by rememberSaveable { mutableStateOf(false) }
    var stockText by rememberSaveable { mutableStateOf("") }
    var perDoseText by rememberSaveable { mutableStateOf("1") }
    var thresholdText by rememberSaveable { mutableStateOf("5") }

    var ocrChooser by remember { mutableStateOf(false) }
    var ocrBusy by remember { mutableStateOf(false) }
    var ocrResult by remember { mutableStateOf<OcrSuggestion?>(null) }

    var timeDialog by remember { mutableStateOf<String?>(null) } // "add" or "interval"
    var dateDialog by remember { mutableStateOf<String?>(null) } // "start" or "end"
    var confirmDelete by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(id) {
        if (!loaded) {
            val m = withContext(Dispatchers.IO) { App.db.medicines().get(id) }
            if (m != null) {
                name = m.name; dose = m.dose; form = m.form; note = m.note; photoPath = m.photoPath
                type = m.scheduleType; times = m.times; intervalHours = m.intervalHours
                intervalStart = m.intervalStart; daysMask = m.daysMask; startDate = m.startDate
                hasEnd = m.endDate != null; endDate = m.endDate ?: (m.startDate + 6)
                trackStock = m.stock != null
                stockText = m.stock?.let { Stock.format(it) } ?: ""
                perDoseText = Stock.format(m.stockPerDose)
                thresholdText = Stock.format(m.lowStockThreshold)
            }
            loaded = true
        }
    }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val p = withContext(Dispatchers.IO) { PhotoStore.importImage(ctx, uri) }
            if (p != null) photoPath = p
        }
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) scope.launch {
            val p = withContext(Dispatchers.IO) { PhotoStore.importImage(ctx, PhotoStore.newCameraUri(ctx)) }
            if (p != null) photoPath = p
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
                if (s.lines.isEmpty()) Toast.makeText(ctx, "Текст не найден. Попробуйте снять ближе и при хорошем свете.", Toast.LENGTH_LONG).show()
                else ocrResult = s
            }.onFailure { e ->
                Toast.makeText(ctx, e.message ?: "Не удалось распознать текст", Toast.LENGTH_LONG).show()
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
        if ("note" in use && s.note != null) note = s.note
        if ("times" in use && s.times != null) {
            type = Medicine.TYPE_TIMES
            times = Schedule.formatTimes(s.times)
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
        val stockValue = parseNum(stockText)
        val perDose = parseNum(perDoseText)
        val threshold = parseNum(thresholdText)
        val error = when {
            name.isBlank() -> "Введите название"
            trackStock && (stockValue == null || stockValue < 0) -> "Укажите, сколько лекарства осталось"
            trackStock && (perDose == null || perDose <= 0) -> "Укажите, сколько списывать за приём"
            trackStock && (threshold == null || threshold < 0) -> "Укажите, когда предупредить"
            type == Medicine.TYPE_TIMES && timeList.isEmpty() -> "Добавьте хотя бы одно время приёма"
            daysMask == 0 -> "Выберите хотя бы один день недели"
            hasEnd && endDate < startDate -> "Дата окончания раньше даты начала"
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
                val base = existing ?: Medicine(name = name.trim())
                val m = base.copy(
                    name = name.trim(),
                    dose = dose.trim(),
                    form = form,
                    note = note.trim(),
                    photoPath = photoPath,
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
                    // A refill above the warning level re-arms the warning
                    lowStockWarned = trackStock && stockValue != null && threshold != null &&
                        stockValue <= threshold && base.lowStockWarned,
                )
                DoseActions.saveMedicine(ctx.applicationContext, m)
                if (existing?.photoPath != null && existing.photoPath != photoPath) PhotoStore.delete(existing.photoPath)
            }
            onDone()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "Новое лекарство" else "Изменить") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад") }
                },
                actions = {
                    if (!isNew) IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Удалить")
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
                Text("Заполнить по фото рецепта или упаковки")
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Название") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = dose, onValueChange = { dose = it },
                label = { Text("Доза") },
                placeholder = { Text("например, 1 таблетка или 500 мг") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Section("Форма")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FORMS.forEach { f -> FilterChip(selected = form == f, onClick = { form = f }, label = { Text(f) }) }
            }

            OutlinedTextField(
                value = note, onValueChange = { note = it },
                label = { Text("Примечание") },
                placeholder = { Text("например, после еды") },
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NOTES.forEach { n -> SuggestionChip(onClick = { note = n }, label = { Text(n) }) }
            }

            Section("Фото упаковки")
            Row(verticalAlignment = Alignment.CenterVertically) {
                MedPhoto(photoPath, name, 96.dp)
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = {
                        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text("Из галереи") }
                    OutlinedButton(onClick = { takePhoto.launch(PhotoStore.newCameraUri(ctx)) }) { Text("Сфотографировать") }
                    if (photoPath != null) TextButton(onClick = { photoPath = null }) { Text("Убрать фото") }
                }
            }

            HorizontalDivider()
            Section("Когда принимать")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = type == Medicine.TYPE_TIMES,
                    onClick = { type = Medicine.TYPE_TIMES },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text("В нужное время") }
                SegmentedButton(
                    selected = type == Medicine.TYPE_INTERVAL,
                    onClick = { type = Medicine.TYPE_INTERVAL },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text("Каждые N часов") }
            }

            if (type == Medicine.TYPE_TIMES) {
                val list = Schedule.parseTimes(times)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.forEach { t ->
                        InputChip(
                            selected = false,
                            onClick = { times = Schedule.formatTimes(list - t) },
                            label = { Text(t.format(Schedule.HHMM)) },
                            trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Убрать", modifier = Modifier.size(18.dp)) },
                        )
                    }
                    AssistChip(
                        onClick = { timeDialog = "add" },
                        label = { Text("Добавить время") },
                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                }
            } else {
                Text("Интервал", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    INTERVALS.forEach { h ->
                        FilterChip(selected = intervalHours == h, onClick = { intervalHours = h }, label = { Text("$h ч") })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Первый приём в ", style = MaterialTheme.typography.bodyLarge)
                    OutlinedButton(onClick = { timeDialog = "interval" }) { Text(intervalStart) }
                }
                val start = Schedule.parseTime(intervalStart) ?: LocalTime.of(8, 0)
                Text(
                    "Приёмы: " + Schedule.intervalTimes(start, intervalHours).joinToString(", ") { it.format(Schedule.HHMM) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Каждый день", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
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
                            label = { Text(Schedule.dayName(i)) },
                        )
                    }
                }
            }

            HorizontalDivider()
            Section("Курс")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Начало", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                OutlinedButton(onClick = { dateDialog = "start" }) { Text(LocalDate.ofEpochDay(startDate).format(DATE)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Есть дата окончания", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = hasEnd, onCheckedChange = { hasEnd = it })
            }
            if (hasEnd) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Последний день", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    OutlinedButton(onClick = { dateDialog = "end" }) { Text(LocalDate.ofEpochDay(endDate).format(DATE)) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    COURSE_DAYS.forEach { d ->
                        FilterChip(
                            selected = endDate - startDate + 1 == d.toLong(),
                            onClick = { endDate = startDate + d - 1 },
                            label = { Text("$d дн.") },
                        )
                    }
                }
            }

            HorizontalDivider()
            Section("Запас")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Считать, сколько осталось", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "При отметке «Принял» запас уменьшается, а когда остаётся мало, приходит напоминание купить ещё.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = trackStock, onCheckedChange = { trackStock = it })
            }
            if (trackStock) {
                val unit = Stock.unit(form)
                OutlinedTextField(
                    value = stockText, onValueChange = { stockText = it },
                    label = { Text("Сейчас в наличии, $unit") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = perDoseText, onValueChange = { perDoseText = it },
                        label = { Text("За один приём") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = thresholdText, onValueChange = { thresholdText = it },
                        label = { Text("Предупредить при") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(Modifier.size(8.dp))
            Button(onClick = { save() }, enabled = loaded && !saving, modifier = Modifier.fillMaxWidth()) {
                Text("Сохранить")
            }
        }
    }

    if (ocrChooser) {
        AlertDialog(
            onDismissRequest = { ocrChooser = false },
            title = { Text("Распознать рецепт или упаковку") },
            text = {
                Text(
                    "Сфотографируйте печатный текст ровно и при хорошем свете. Приложение найдёт название, дозу, " +
                        "сколько раз в день принимать и примечания. Всё работает на телефоне, без интернета.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    ocrChooser = false
                    ocrTake.launch(PhotoStore.newCameraUri(ctx, "ocr.jpg"))
                }) { Text("Сфотографировать") }
            },
            dismissButton = {
                TextButton(onClick = {
                    ocrChooser = false
                    ocrPick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Из галереи") }
            },
        )
    }

    if (ocrBusy) {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text("Распознаю текст…") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Spacer(Modifier.width(16.dp))
                    Text("Это может занять до минуты.")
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
            if (mode == "interval") intervalStart = t.format(Schedule.HHMM)
            else times = Schedule.formatTimes(Schedule.parseTimes(times) + t)
            timeDialog = null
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
            title = { Text("Удалить «$name»?") },
            text = { Text("Напоминания прекратятся. История приёмов сохранится.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        withContext(Dispatchers.IO) { DoseActions.archiveMedicine(ctx.applicationContext, id) }
                        onDone()
                    }
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
fun TimePickDialog(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text("ОК") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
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
            }) { Text("ОК") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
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
    val found = buildList {
        s.name?.let { add("name" to "Название: $it") }
        s.dose?.let { add("dose" to "Доза: $it") }
        s.times?.let { t -> add("times" to "Время: " + t.joinToString(", ") { it.format(Schedule.HHMM) }) }
        s.intervalHours?.let { add("interval" to "Каждые $it ч") }
        s.note?.let { add("note" to "Примечание: $it") }
        s.courseDays?.let { add("course" to "Курс: $it дн.") }
    }
    var checked by remember(s) { mutableStateOf(found.map { it.first }.toSet()) }
    var picked by remember(s) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Что удалось прочитать") },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                if (found.isEmpty()) {
                    item {
                        Text(
                            "Автоматически ничего не нашлось. Нажмите на строку ниже, чтобы подставить её в поле.",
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
                        "Распознанный текст (нажмите на строку):",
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
                                listOf("name" to "Название", "dose" to "Доза", "note" to "Примечание").forEach { (f, l) ->
                                    SuggestionChip(onClick = { onLine(f, line); picked = null }, label = { Text(l) })
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(checked) }) { Text("Применить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}
