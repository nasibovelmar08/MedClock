package com.medclock.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.medclock.R
import com.medclock.alarm.AlarmScheduler
import com.medclock.alarm.Notifier
import com.medclock.util.Backup
import com.medclock.util.Lang
import com.medclock.util.Prefs
import com.medclock.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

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
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { p ->
        Column(
            Modifier.fillMaxSize().padding(p).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LanguageSection()
            ThemeSection()
            MenuSection()

            SectionTitle(stringResource(R.string.s_if_not))
            Text(stringResource(R.string.s_repeat_every), style = MaterialTheme.typography.bodyLarge)
            Choice(listOf(5, 10, 15), renotify, { stringResource(R.string.min_short, it) }) {
                renotify = it
                Prefs.setRenotifyMinutes(ctx, it)
            }
            Text(stringResource(R.string.s_repeat_times), style = MaterialTheme.typography.bodyLarge)
            Choice(listOf(3, 6, 12), repeats, { stringResource(R.string.times_short, it) }) {
                repeats = it
                Prefs.setMaxRepeats(ctx, it)
            }

            SectionTitle(stringResource(R.string.s_phone_check))
            Card(Modifier.fillMaxWidth()) {
                Column {
                    checks.forEach { c ->
                        ListItem(
                            headlineContent = { Text(c.title) },
                            supportingContent = { Text(c.description) },
                            leadingContent = {
                                if (c.ok) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = stringResource(R.string.on), tint = StatusColors.taken)
                                } else {
                                    Icon(
                                        Icons.Filled.Warning,
                                        contentDescription = stringResource(R.string.off),
                                        tint = if (c.required) StatusColors.missed else StatusColors.partial,
                                    )
                                }
                            },
                            trailingContent = {
                                if (!c.ok) TextButton(onClick = { c.fix(ctx) }) { Text(stringResource(R.string.enable)) }
                            },
                        )
                    }
                }
            }

            Button(
                onClick = {
                    AlarmScheduler.scheduleTest(ctx.applicationContext)
                    Toast.makeText(ctx, ctx.getString(R.string.s_test_toast), Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.s_test)) }

            BackupSection()

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.s_tip_title), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.s_tip_text), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun LanguageSection() {
    val ctx = LocalContext.current
    val current = Lang.saved(ctx)
    SectionTitle(stringResource(R.string.s_language))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf("") + Lang.SUPPORTED).forEach { lang ->
            FilterChip(
                selected = current == lang,
                onClick = {
                    if (current != lang) {
                        Lang.save(ctx, lang)
                        val app = ctx.applicationContext
                        Notifier.createChannels(app)
                        WidgetUpdater.refresh(app)
                        ctx.findActivity()?.recreate()
                    }
                },
                label = { Text(if (lang.isEmpty()) stringResource(R.string.lang_system) else Lang.nativeName(lang)) },
            )
        }
    }
}

@Composable
private fun ThemeSection() {
    val ctx = LocalContext.current
    val dark = isSystemInDarkTheme()
    SectionTitle(stringResource(R.string.s_theme))
    val themes = AppTheme.entries
    themes.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { t ->
                ThemePreview(
                    theme = t,
                    selected = ThemeState.theme == t,
                    dark = dark,
                    modifier = Modifier.weight(1f),
                ) { ThemeState.set(ctx, t) }
            }
        }
    }
}

@Composable
private fun ThemePreview(theme: AppTheme, selected: Boolean, dark: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val s = schemeFor(ctx, theme, dark)
    val big = theme == AppTheme.CONTRAST
    val name = stringResource(
        when (theme) {
            AppTheme.MEDICAL -> R.string.theme_medical
            AppTheme.DYNAMIC -> R.string.theme_dynamic
            AppTheme.CONTRAST -> R.string.theme_contrast
            AppTheme.WARM -> R.string.theme_warm
        },
    )
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick),
    ) {
        // Mini screen in the theme's own colours
        Column(
            Modifier.fillMaxWidth().background(s.background).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (theme == AppTheme.WARM) androidx.compose.ui.graphics.Color(0xFFFFD6A5).copy(alpha = if (dark) 0.28f else 0.55f) else s.surfaceContainerHighest)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(if (big) 22.dp else 16.dp).clip(CircleShape).background(s.primary))
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.theme_preview_text),
                    color = s.onSurface,
                    fontSize = if (big) 14.sp else 11.sp,
                    fontWeight = if (big) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.weight(1f).height(if (big) 22.dp else 16.dp).clip(RoundedCornerShape(8.dp)).background(s.primary))
                Box(Modifier.weight(1f).height(if (big) 22.dp else 16.dp).clip(RoundedCornerShape(8.dp)).background(s.secondaryContainer))
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(
                name,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (theme == AppTheme.DYNAMIC) {
                Text(
                    stringResource(R.string.theme_dynamic_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun Choice(options: List<Int>, value: Int, label: @Composable (Int) -> String, onChange: (Int) -> Unit) {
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
fun BackupSection(showTitle: Boolean = true) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }

    fun runTask(block: suspend () -> String) {
        busy = true
        scope.launch {
            val msg = try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: Exception) {
                ctx.getString(R.string.error_prefix, e.message ?: e.javaClass.simpleName)
            }
            busy = false
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) runTask {
            val r = Backup.export(ctx.applicationContext, uri)
            ctx.getString(R.string.backup_saved, r.medicines, r.logs)
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) restoreUri = uri
    }

    if (showTitle) SectionTitle(stringResource(R.string.backup_title))
    Text(stringResource(R.string.backup_text), style = MaterialTheme.typography.bodyMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            enabled = !busy,
            onClick = { exportLauncher.launch("MedClock-backup-${java.time.LocalDate.now()}.zip") },
        ) { Text(stringResource(R.string.backup_save)) }
        OutlinedButton(
            enabled = !busy,
            onClick = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
        ) { Text(stringResource(R.string.backup_restore)) }
    }

    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text(stringResource(R.string.restore_title)) },
            text = { Text(stringResource(R.string.restore_text)) },
            confirmButton = {
                TextButton(onClick = {
                    restoreUri = null
                    runTask {
                        val r = Backup.import(ctx.applicationContext, uri)
                        ctx.getString(R.string.backup_restored, r.medicines, r.logs)
                    }
                }) { Text(stringResource(R.string.backup_restore)) }
            },
            dismissButton = { TextButton(onClick = { restoreUri = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Settings → Menu: bottom tabs and top buttons, turn on/off and move up. */
@Composable
private fun MenuSection() {
    val ctx = LocalContext.current
    SectionTitle(stringResource(R.string.s_menu))

    Text(stringResource(R.string.bottom_bar), style = MaterialTheme.typography.titleSmall)
    Text(
        stringResource(R.string.bottom_bar_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val tabs = MenuState.tabs()
    val tabsOn = tabs.count { it.second }
    Card(Modifier.fillMaxWidth()) {
        Column {
            tabs.forEachIndexed { i, (id, on) ->
                val fixed = id == MenuState.TODAY
                MenuRow(
                    icon = MenuState.tabIcon(id),
                    label = stringResource(MenuState.tabLabel(id)),
                    on = on,
                    canToggle = !fixed && !(on && tabsOn <= MenuState.MIN_TABS),
                    canMoveUp = !fixed && i > 1,
                    onToggle = { v ->
                        MenuState.saveTabs(ctx, tabs.toMutableList().also { it[i] = id to v })
                    },
                    onMoveUp = {
                        MenuState.saveTabs(ctx, tabs.toMutableList().also { java.util.Collections.swap(it, i, i - 1) })
                    },
                )
            }
        }
    }

    Text(stringResource(R.string.top_buttons), style = MaterialTheme.typography.titleSmall)
    Text(
        stringResource(R.string.top_buttons_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val buttons = MenuState.buttons()
    Card(Modifier.fillMaxWidth()) {
        Column {
            buttons.forEachIndexed { i, (id, on) ->
                MenuRow(
                    icon = MenuState.buttonIcon(id),
                    label = stringResource(MenuState.buttonLabel(id)),
                    on = on,
                    canToggle = true,
                    canMoveUp = i > 0,
                    onToggle = { v ->
                        MenuState.saveButtons(ctx, buttons.toMutableList().also { it[i] = id to v })
                    },
                    onMoveUp = {
                        MenuState.saveButtons(ctx, buttons.toMutableList().also { java.util.Collections.swap(it, i, i - 1) })
                    },
                )
            }
        }
    }
}

@Composable
private fun MenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    on: Boolean,
    canToggle: Boolean,
    canMoveUp: Boolean,
    onToggle: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        IconButton(onClick = onMoveUp, enabled = canMoveUp) {
            Icon(androidx.compose.material.icons.Icons.Filled.ArrowUpward, contentDescription = stringResource(R.string.move_up))
        }
        androidx.compose.material3.Switch(checked = on, onCheckedChange = onToggle, enabled = canToggle)
    }
}
