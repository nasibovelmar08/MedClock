package com.medclock.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.medclock.alarm.AlarmScheduler
import com.medclock.util.Prefs
import com.medclock.util.Backup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var renotify by remember { mutableStateOf(Prefs.renotifyMinutes(ctx)) }
    var repeats by remember { mutableStateOf(Prefs.maxRepeats(ctx)) }
    var checks by remember { mutableStateOf(Reliability.checks(ctx)) }

    LifecycleResumeEffect(Unit) {
        checks = Reliability.checks(ctx)
        onPauseOrDispose { }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Настройки") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад") }
                },
            )
        },
    ) { p ->
        Column(
            Modifier.fillMaxSize().padding(p).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Если не отметить приём", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text("Повторять напоминание каждые", style = MaterialTheme.typography.bodyLarge)
            Choice(listOf(5, 10, 15), renotify, { "$it мин" }) {
                renotify = it
                Prefs.setRenotifyMinutes(ctx, it)
            }
            Text("Сколько раз повторить", style = MaterialTheme.typography.bodyLarge)
            Choice(listOf(3, 6, 12), repeats, { "$it раз" }) {
                repeats = it
                Prefs.setMaxRepeats(ctx, it)
            }

            Text(
                "Проверка телефона",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            Card(Modifier.fillMaxWidth()) {
                Column {
                    checks.forEach { c ->
                        ListItem(
                            headlineContent = { Text(c.title) },
                            supportingContent = { Text(c.description) },
                            leadingContent = {
                                if (c.ok) Icon(Icons.Filled.CheckCircle, contentDescription = "Включено", tint = StatusColors.taken)
                                else Icon(
                                    Icons.Filled.Warning,
                                    contentDescription = "Выключено",
                                    tint = if (c.required) StatusColors.missed else StatusColors.partial,
                                )
                            },
                            trailingContent = {
                                if (!c.ok) TextButton(onClick = { c.fix(ctx) }) { Text("Включить") }
                            },
                        )
                    }
                }
            }

            Button(
                onClick = {
                    AlarmScheduler.scheduleTest(ctx.applicationContext)
                    Toast.makeText(ctx, "Напоминание придёт через 10 секунд. Можно заблокировать экран.", Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Проверить напоминание") }

            BackupSection()

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Совет для Xiaomi, Huawei, Honor, Samsung, Oppo", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Эти телефоны иногда закрывают приложения в фоне. В настройках приложения MedClock разрешите " +
                            "«Автозапуск» и выберите «Без ограничений» для батареи. Звук напоминания идёт как у будильника, " +
                            "поэтому его слышно и в беззвучном режиме: громкость задаётся ползунком «Будильник».",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun Choice(options: List<Int>, value: Int, label: (Int) -> String, onChange: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, o ->
            SegmentedButton(
                selected = value == o,
                onClick = { onChange(o) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
            ) { Text(label(o)) }
        }
    }
}

@Composable
private fun BackupSection() {
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }

    fun runTask(block: suspend () -> String) {
        busy = true
        scope.launch {
            val msg = try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: Exception) {
                "Ошибка: " + (e.message ?: e.javaClass.simpleName)
            }
            busy = false
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) runTask {
            val r = Backup.export(ctx.applicationContext, uri)
            "Сохранено: лекарств ${r.medicines}, записей о приёме ${r.logs}"
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) restoreUri = uri
    }

    Text(
        "Резервная копия",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
    Text(
        "Все лекарства, история и фото в одном файле. Его можно сохранить на Google Диск или перенести на новый телефон.",
        style = MaterialTheme.typography.bodyMedium,
    )
    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.material3.OutlinedButton(
            enabled = !busy,
            onClick = { exportLauncher.launch("MedClock-backup-${java.time.LocalDate.now()}.zip") },
        ) { Text("Сохранить в файл") }
        androidx.compose.material3.OutlinedButton(
            enabled = !busy,
            onClick = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
        ) { Text("Восстановить") }
    }

    restoreUri?.let { uri ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("Восстановить из файла?") },
            text = { Text("Текущие лекарства и история в приложении заменятся данными из резервной копии.") },
            confirmButton = {
                TextButton(onClick = {
                    restoreUri = null
                    runTask {
                        val r = Backup.import(ctx.applicationContext, uri)
                        "Восстановлено: лекарств ${r.medicines}, записей о приёме ${r.logs}"
                    }
                }) { Text("Восстановить") }
            },
            dismissButton = { TextButton(onClick = { restoreUri = null }) { Text("Отмена") } },
        )
    }
}
