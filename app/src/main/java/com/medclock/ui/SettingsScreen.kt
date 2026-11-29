package com.medclock.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItemDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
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
    // Only one section is open at a time, as in MyWallet
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    fun toggle(id: String) {
        open = if (open == id) null else id
    }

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
            Modifier.fillMaxSize().padding(p).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val lang = Lang.saved(ctx)
            SettingsGroup(
                icon = Icons.Filled.Language,
                title = stringResource(R.string.s_language),
                summary = if (lang.isEmpty()) stringResource(R.string.lang_system) else Lang.nativeName(lang),
                open = open == "lang",
                onToggle = { toggle("lang") },
            ) { LanguageSection() }

            SettingsGroup(
                icon = Icons.Filled.Palette,
                title = stringResource(R.string.s_theme),
                summary = stringResource(themeName(ThemeState.theme)),
                open = open == "theme",
                onToggle = { toggle("theme") },
            ) { ThemeSection() }

            val layout = MenuState.layout()
            SettingsGroup(
                icon = Icons.Filled.Menu,
                title = stringResource(R.string.s_menu),
                summary = stringResource(R.string.menu_summary, layout.tabs.size, layout.icons.size),
                open = open == "menu",
                onToggle = { toggle("menu") },
            ) { MenuSection() }

            SettingsGroup(
                icon = Icons.Filled.Notifications,
                title = stringResource(R.string.s_reminders),
                summary = stringResource(R.string.rem_summary, renotify, repeats),
                open = open == "reminders",
                onToggle = { toggle("reminders") },
            ) {
                Text(stringResource(R.string.s_if_not), style = MaterialTheme.typography.titleSmall)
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
            }

            val missing = checks.count { it.required && !it.ok }
            SettingsGroup(
                icon = Icons.Filled.PhoneAndroid,
                title = stringResource(R.string.s_phone_check),
                summary = if (missing == 0) stringResource(R.string.phone_ok) else stringResource(R.string.phone_fix, missing),
                error = missing > 0,
                open = open == "phone",
                onToggle = { toggle("phone") },
            ) {
                checks.forEach { c ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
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
                Button(
                    onClick = {
                        AlarmScheduler.scheduleTest(ctx.applicationContext)
                        Toast.makeText(ctx, ctx.getString(R.string.s_test_toast), Toast.LENGTH_LONG).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.s_test)) }
            }

            SettingsGroup(
                icon = Icons.Filled.Backup,
                title = stringResource(R.string.backup_title),
                summary = stringResource(R.string.backup_summary),
                open = open == "backup",
                onToggle = { toggle("backup") },
            ) { BackupSection(showTitle = false) }

            SettingsGroup(
                icon = Icons.Filled.Lightbulb,
                title = stringResource(R.string.tips_title),
                summary = "Xiaomi, Huawei, Honor, Samsung, Oppo",
                open = open == "tips",
                onToggle = { toggle("tips") },
            ) {
                Text(stringResource(R.string.s_tip_title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.s_tip_text), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private fun themeName(t: AppTheme): Int = when (t) {
    AppTheme.MEDICAL -> R.string.theme_medical
    AppTheme.DYNAMIC -> R.string.theme_dynamic
    AppTheme.CONTRAST -> R.string.theme_contrast
    AppTheme.WARM -> R.string.theme_warm
}

/** A section card: icon, title, one-line summary; tap opens the content below. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SettingsGroup(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    summary: String,
    open: Boolean,
    onToggle: () -> Unit,
    error: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val rotation by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    // An opened section scrolls so that its start is visible
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(open) {
        if (open) {
            delay(320)
            bring.bringIntoView()
        }
    }
    Card(
        modifier = Modifier.fillMaxWidth().bringIntoViewRequester(bring),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(onClick = onToggle),
            leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
            supportingContent = {
                Text(
                    summary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingContent = {
                Icon(Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.rotate(rotation))
            },
        )
        AnimatedVisibility(visible = open) {
            Column(Modifier.fillMaxWidth()) {
                HorizontalDivider()
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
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
