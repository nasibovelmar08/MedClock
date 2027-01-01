package com.medclock.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.medclock.App
import com.medclock.R
import com.medclock.alarm.AlarmScheduler
import com.medclock.alarm.DoseActions
import com.medclock.alarm.Notifier
import com.medclock.data.Anchors
import com.medclock.data.Profile
import com.medclock.data.ProfileState
import com.medclock.data.Schedule
import com.medclock.data.Stock
import com.medclock.data.Travel
import com.medclock.util.AppLock
import com.medclock.util.Backup
import com.medclock.util.Lang
import com.medclock.util.Prefs
import com.medclock.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Settings, laid out like MyWallet:
 *  - sections that open in place (Fold): a title with the current value, simple rows inside;
 *  - sections that are one row with "›" (NavRow): the settings open in a window;
 *  - every row shows "name + current value"; choices and lists open in windows.
 * Only one section is open at a time.
 */

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

@Composable
private fun clear() = ListItemDefaults.colors(containerColor = Color.Transparent)

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var open by rememberSaveable { mutableStateOf("") }
    fun isOpen(k: String) = open == k
    fun toggle(k: String) {
        open = if (open == k) "" else k
    }
    var busy by remember { mutableStateOf(false) }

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
        Column(Modifier.fillMaxSize().padding(p).verticalScroll(rememberScrollState())) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

            // 1. Language and theme: one row each, the choice in a window
            LanguageThemeFold(isOpen("lang")) { toggle("lang") }

            // 2. Profiles
            ProfilesFold(isOpen("profiles")) { toggle("profiles") }

            // 3. Daily routine: meals and sleep
            RoutineFold(isOpen("routine")) { toggle("routine") }

            // 4. Menu: bottom bar and top buttons
            MenuFold(isOpen("menu")) { toggle("menu") }

            // 5. Reminders: one row, settings in a window
            RemindersRow()

            // Travel mode: one row, settings in a window
            TravelRow()

            // 6. Phone check: one row, list in a window
            PhoneCheckRow()

            // 7. Security: one row, settings in a window
            SecurityRow()

            // 8. Backup
            BackupFold(isOpen("backup"), { toggle("backup") }, onBusy = { busy = it })

            // 9. About: version on the row, tips and what is new inside
            AboutFold(isOpen("about")) { toggle("about") }

            Spacer(Modifier.height(16.dp))
        }
    }
}

// ============================== Building blocks ==============================

/** A section that opens in place: icon, title, current value; simple rows inside. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Fold(
    title: String,
    summary: String,
    icon: ImageVector,
    open: Boolean,
    onToggle: () -> Unit,
    error: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).bringIntoViewRequester(bring),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        ListItem(
            colors = clear(),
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
            trailingContent = { Icon(Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.rotate(rotation)) },
        )
        AnimatedVisibility(visible = open) {
            Column {
                HorizontalDivider()
                content()
            }
        }
    }
}

/** A section that is one row: title, current value, "›"; the settings open in a window. */
@Composable
private fun NavRow(title: String, summary: String, icon: ImageVector, error: Boolean = false, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        ListItem(
            colors = clear(),
            modifier = Modifier.clickable(onClick = onClick),
            leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
            supportingContent = {
                Text(
                    summary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        )
    }
}

/** A row inside a section: name and current value. */
@Composable
private fun Item(title: String, subtitle: String?, enabled: Boolean = true, onClick: () -> Unit) {
    ListItem(
        colors = clear(),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        headlineContent = { Text(title) },
        supportingContent = { if (subtitle != null) Text(subtitle) },
    )
}

@Composable
private fun SwitchItem(title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    ListItem(
        colors = clear(),
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
    )
}

/** A row with one choice made by chips (lock delay, repeat interval). */
@Composable
private fun <T> ChipsItem(title: String, options: List<T>, value: T, label: @Composable (T) -> String, onChange: (T) -> Unit) {
    ListItem(
        colors = clear(),
        headlineContent = { Text(title) },
        supportingContent = {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { o -> FilterChip(selected = value == o, onClick = { onChange(o) }, label = { Text(label(o)) }) }
            }
        },
    )
}

/** Choosing one option in a window (language, theme). */
@Composable
private fun ChoiceDialog(title: String, options: List<Pair<String, String>>, selected: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (key, label) ->
                    ListItem(
                        colors = clear(),
                        modifier = Modifier.selectable(selected = key == selected, role = Role.RadioButton) { onPick(key) },
                        leadingContent = { RadioButton(selected = key == selected, onClick = null) },
                        headlineContent = { Text(label) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ============================== 1. Language and theme ==============================

private fun themeModeName(m: ThemeMode): Int = when (m) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

@Composable
private fun LanguageThemeFold(open: Boolean, onToggle: () -> Unit) {
    val ctx = LocalContext.current
    var langDialog by remember { mutableStateOf(false) }
    var themeDialog by remember { mutableStateOf(false) }
    val saved = Lang.saved(ctx)
    val systemLang = android.content.res.Resources.getSystem().configuration.locales[0].language
    val systemTitle = stringResource(R.string.lang_system) +
        (if (systemLang in Lang.SUPPORTED) " · " + Lang.nativeName(systemLang) else "")
    val langTitle = if (saved.isEmpty()) systemTitle else Lang.nativeName(saved)
    val themeTitle = stringResource(themeModeName(ThemeState.mode))

    Fold(stringResource(R.string.s_lang_theme), "$langTitle · $themeTitle", Icons.Filled.Language, open, onToggle) {
        Item(stringResource(R.string.s_language), langTitle) { langDialog = true }
        Item(stringResource(R.string.s_theme), stringResource(R.string.theme_dynamic) + " · " + themeTitle) { themeDialog = true }
    }

    if (langDialog) {
        ChoiceDialog(
            title = stringResource(R.string.s_language),
            options = listOf("" to systemTitle) + Lang.SUPPORTED.map { it to Lang.nativeName(it) },
            selected = saved,
            onDismiss = { langDialog = false },
        ) { code ->
            langDialog = false
            if (code != saved) {
                Lang.save(ctx, code)
                val app = ctx.applicationContext
                Notifier.createChannels(app)
                WidgetUpdater.refresh(app)
                ctx.findActivity()?.recreate()
            }
        }
    }
    if (themeDialog) {
        ChoiceDialog(
            title = stringResource(R.string.s_theme),
            options = ThemeMode.entries.map { it.key to ctx.getString(themeModeName(it)) },
            selected = ThemeState.mode.key,
            onDismiss = { themeDialog = false },
        ) { key ->
            themeDialog = false
            ThemeState.set(ctx, ThemeMode.from(key))
        }
    }
}

// ============================== 2. Profiles ==============================

@Composable
private fun ProfilesFold(open: Boolean, onToggle: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val profiles by remember { App.db.profiles().observeAll() }.collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<Profile?>(null) }
    var cannotDelete by remember { mutableStateOf(false) }

    Fold(
        stringResource(R.string.profiles),
        profiles.joinToString(", ") { ProfileState.displayName(ctx, it) },
        Icons.Filled.Group, open, onToggle,
    ) {
        profiles.forEach { p ->
            ListItem(
                colors = clear(),
                modifier = Modifier.clickable { editing = p },
                leadingContent = { ProfileAvatar(p, 32.dp) },
                headlineContent = {
                    Text(
                        ProfileState.displayName(ctx, p),
                        fontWeight = if (p.id == ProfileState.current) FontWeight.Bold else FontWeight.Normal,
                    )
                },
                supportingContent = (if (p.id == ProfileState.current) stringResource(R.string.profile_current) else null)
                    ?.let { s -> { Text(s) } },
            )
        }
        Item(stringResource(R.string.profile_add), stringResource(R.string.profiles_hint)) {
            editing = Profile(id = 0, name = "", color = profiles.size)
        }
    }

    editing?.let { p ->
        var name by remember(p) { mutableStateOf(p.name) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(stringResource(if (p.id == 0L) R.string.profile_add else R.string.profile_edit)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.f_name)) },
                        placeholder = { Text(stringResource(R.string.profile_me)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (p.id != 0L && p.id != ProfileState.current) {
                        TextButton(onClick = {
                            editing = null
                            ProfileState.set(ctx, p.id)
                            WidgetUpdater.refresh(ctx.applicationContext)
                        }) { Text(stringResource(R.string.profile_switch)) }
                    }
                    if (p.id != 0L && p.id != 1L) {
                        TextButton(onClick = {
                            val target = p
                            editing = null
                            scope.launch {
                                val count = withContext(Dispatchers.IO) { App.db.medicines().countActiveFor(target.id) }
                                if (count > 0) {
                                    cannotDelete = true
                                } else {
                                    withContext(Dispatchers.IO) {
                                        App.db.health().deleteFor(target.id)
                                        App.db.appointments().deleteFor(target.id)
                                        App.db.profiles().delete(target.id)
                                    }
                                    if (ProfileState.current == target.id) ProfileState.set(ctx, 1L)
                                }
                            }
                        }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = p.id == 1L || name.isNotBlank(),
                    onClick = {
                        val saved = p.copy(name = name.trim())
                        editing = null
                        scope.launch(Dispatchers.IO) { App.db.profiles().upsert(saved) }
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (cannotDelete) {
        AlertDialog(
            onDismissRequest = { cannotDelete = false },
            text = { Text(stringResource(R.string.profile_cannot_delete)) },
            confirmButton = { TextButton(onClick = { cannotDelete = false }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

@Composable
fun ProfileAvatar(p: Profile?, size: Dp) {
    val ctx = LocalContext.current
    Box(
        Modifier.size(size).clip(CircleShape).background(Color(ProfileState.color(p))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            ProfileState.displayName(ctx, p).take(1).uppercase(),
            color = Color.White,
            fontSize = (size.value * 0.45f).sp,
        )
    }
}

// ============================== 3. Daily routine ==============================

@Composable
private fun RoutineFold(open: Boolean, onToggle: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<String?>(null) }
    var version by remember { mutableIntStateOf(0) }
    val times = remember(version) { Anchors.all() }
    val summary = listOf(Anchors.BREAKFAST, Anchors.LUNCH, Anchors.DINNER, Anchors.BED)
        .joinToString(" · ") { times[it] ?: "" }

    Fold(stringResource(R.string.routine_title), summary, Icons.Filled.Restaurant, open, onToggle) {
        Text(
            stringResource(R.string.routine_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
        )
        Anchors.ALL.forEach { a ->
            Item(Anchors.label(ctx, a), times[a]) { editing = a }
        }
    }

    editing?.let { a ->
        TimePickDialog(Anchors.get(a), onDismiss = { editing = null }) { t ->
            Anchors.set(ctx, a, t)
            editing = null
            version++
            // Reminders tied to meals and sleep move with them
            scope.launch(Dispatchers.IO) { DoseActions.rescheduleAll(ctx.applicationContext) }
        }
    }
}

// ============================== 4. Menu ==============================

@Composable
private fun MenuFold(open: Boolean, onToggle: () -> Unit) {
    val ctx = LocalContext.current
    var editTabs by remember { mutableStateOf(false) }
    var editButtons by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val layout = remember(MenuState.tabsRaw, MenuState.buttonsRaw) { MenuState.layout() }

    Fold(
        stringResource(R.string.s_menu),
        stringResource(R.string.menu_summary, layout.tabs.size, layout.icons.size),
        Icons.Filled.Dashboard, open, onToggle,
    ) {
        Item(stringResource(R.string.bottom_bar), layout.tabs.joinToString(" · ") { ctx.getString(MenuState.tabLabel(it)) }) {
            editTabs = true
        }
        Item(
            stringResource(R.string.top_buttons),
            layout.icons.joinToString(" · ") { ctx.getString(MenuState.buttonLabel(it)) } + if (layout.hasMenu) " · ⋮" else "",
        ) { editButtons = true }
        Item(stringResource(R.string.menu_reset), stringResource(R.string.menu_reset_hint)) { confirmReset = true }
    }

    if (editTabs) {
        ToggleListDialog(
            title = stringResource(R.string.bottom_bar),
            hint = stringResource(R.string.bottom_bar_hint),
            initial = MenuState.tabs(),
            icon = { MenuState.tabIcon(it) },
            label = { ctx.getString(MenuState.tabLabel(it)) },
            fixed = { it == MenuState.TODAY },
            canTurnOff = { list -> list.count { it.second } > MenuState.MIN_TABS },
            onDismiss = { editTabs = false },
            onSave = { list -> editTabs = false; MenuState.saveTabs(ctx, list) },
        )
    }
    if (editButtons) {
        ToggleListDialog(
            title = stringResource(R.string.top_buttons),
            hint = stringResource(R.string.top_buttons_hint),
            initial = MenuState.buttons(),
            icon = { MenuState.buttonIcon(it) },
            label = { ctx.getString(MenuState.buttonLabel(it)) },
            onDismiss = { editButtons = false },
            onSave = { list -> editButtons = false; MenuState.saveButtons(ctx, list) },
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.menu_reset)) },
            text = { Text(stringResource(R.string.menu_reset_q)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    MenuState.reset(ctx)
                }) { Text(stringResource(R.string.menu_reset_do)) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** A list in a window: switch each item on or off and move it up. Saved with "Save". */
@Composable
private fun ToggleListDialog(
    title: String,
    hint: String,
    initial: List<Pair<String, Boolean>>,
    icon: (String) -> ImageVector,
    label: (String) -> String,
    fixed: (String) -> Boolean = { false },
    canTurnOff: (List<Pair<String, Boolean>>) -> Boolean = { true },
    onDismiss: () -> Unit,
    onSave: (List<Pair<String, Boolean>>) -> Unit,
) {
    var list by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                list.forEachIndexed { i, (id, on) ->
                    val isFixed = fixed(id)
                    val firstMovable = list.indexOfFirst { !fixed(it.first) }
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon(id), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(label(id), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        IconButton(
                            enabled = !isFixed && i > firstMovable,
                            onClick = { list = list.toMutableList().also { java.util.Collections.swap(it, i, i - 1) } },
                        ) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = stringResource(R.string.move_up))
                        }
                        Switch(
                            checked = on,
                            enabled = !isFixed && (!on || canTurnOff(list)),
                            onCheckedChange = { v -> list = list.toMutableList().also { it[i] = id to v } },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(list) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ============================== 5. Reminders ==============================

@Composable
private fun RemindersRow() {
    val ctx = LocalContext.current
    var dialog by remember { mutableStateOf(false) }
    var renotify by remember { mutableIntStateOf(Prefs.renotifyMinutes(ctx)) }
    var repeats by remember { mutableIntStateOf(Prefs.maxRepeats(ctx)) }
    var stockDays by remember { mutableIntStateOf(Stock.warnDays) }

    NavRow(stringResource(R.string.s_reminders), stringResource(R.string.rem_summary, renotify, repeats), Icons.Filled.Notifications) {
        dialog = true
    }
    if (dialog) {
        AlertDialog(
            onDismissRequest = { dialog = false },
            title = { Text(stringResource(R.string.s_reminders)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        stringResource(R.string.s_if_not),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    ChipsItem(stringResource(R.string.s_repeat_every), listOf(5, 10, 15), renotify, { stringResource(R.string.min_short, it) }) {
                        renotify = it
                        Prefs.setRenotifyMinutes(ctx, it)
                    }
                    ChipsItem(stringResource(R.string.s_repeat_times), listOf(3, 6, 12), repeats, { stringResource(R.string.times_short, it) }) {
                        repeats = it
                        Prefs.setMaxRepeats(ctx, it)
                    }
                    ChipsItem(stringResource(R.string.s_stock_days), listOf(0, 3, 5, 7, 14), stockDays, {
                        if (it == 0) stringResource(R.string.off) else stringResource(R.string.days_short, it)
                    }) {
                        stockDays = it
                        Stock.setWarnDays(ctx, it)
                    }
                    Item(stringResource(R.string.s_test), stringResource(R.string.s_test_toast)) {
                        AlarmScheduler.scheduleTest(ctx.applicationContext)
                        Toast.makeText(ctx, ctx.getString(R.string.s_test_toast), Toast.LENGTH_LONG).show()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = false }) { Text(stringResource(R.string.done)) } },
        )
    }
}

// ============================== Travel mode ==============================

@Composable
private fun TravelRow() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(Travel.mode) }
    var home by remember { mutableStateOf(Travel.home) }
    val here = java.time.ZoneId.systemDefault()
    val modes = listOf(
        Triple(Travel.LOCAL, stringResource(R.string.travel_local), stringResource(R.string.travel_local_hint)),
        Triple(Travel.HOME, stringResource(R.string.travel_home), stringResource(R.string.travel_home_hint)),
    )

    fun reschedule() {
        scope.launch(Dispatchers.IO) { DoseActions.rescheduleAll(ctx.applicationContext) }
    }

    NavRow(stringResource(R.string.travel_title), modes.first { it.first == mode }.second, Icons.Filled.Flight) { dialog = true }

    if (dialog) {
        AlertDialog(
            onDismissRequest = { dialog = false },
            title = { Text(stringResource(R.string.travel_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    modes.forEach { (key, title, hint) ->
                        ListItem(
                            colors = clear(),
                            modifier = Modifier.selectable(selected = key == mode, role = Role.RadioButton) {
                                mode = key
                                Travel.setMode(ctx, key)
                                reschedule()
                            },
                            leadingContent = { RadioButton(selected = key == mode, onClick = null) },
                            headlineContent = { Text(title) },
                            supportingContent = { Text(hint) },
                        )
                    }
                    Item(stringResource(R.string.travel_home_zone), Travel.label(home), enabled = false) {}
                    if (here != home) {
                        Item(stringResource(R.string.travel_set_home), Travel.label(here)) {
                            Travel.setHomeHere(ctx)
                            home = Travel.home
                            reschedule()
                        }
                    }
                    Text(
                        stringResource(R.string.travel_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { dialog = false }) { Text(stringResource(R.string.done)) } },
        )
    }
}

// ============================== 6. Phone check ==============================

@Composable
private fun PhoneCheckRow() {
    val ctx = LocalContext.current
    var dialog by remember { mutableStateOf(false) }
    var checks by remember { mutableStateOf(Reliability.checks(ctx)) }
    LifecycleResumeEffect(Unit) {
        checks = Reliability.checks(ctx)
        onPauseOrDispose { }
    }
    val missing = checks.count { it.required && !it.ok }

    NavRow(
        stringResource(R.string.s_phone_check),
        if (missing == 0) stringResource(R.string.phone_ok) else stringResource(R.string.phone_fix, missing),
        Icons.Filled.PhoneAndroid,
        error = missing > 0,
    ) { dialog = true }

    if (dialog) {
        AlertDialog(
            onDismissRequest = { dialog = false },
            title = { Text(stringResource(R.string.s_phone_check)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    checks.forEach { c ->
                        ListItem(
                            colors = clear(),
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
                    Text(
                        stringResource(R.string.s_tip_text),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { dialog = false }) { Text(stringResource(R.string.done)) } },
        )
    }
}

// ============================== 7. Security ==============================

private enum class PinMode { ENABLE, CHANGE, DISABLE }

@Composable
private fun SecurityRow() {
    val ctx = LocalContext.current
    var dialog by remember { mutableStateOf(false) }
    var pinMode by remember { mutableStateOf<PinMode?>(null) }
    var version by remember { mutableIntStateOf(0) }
    val bioAvailable = remember { AppLock.biometricAvailable(ctx) }

    val enabled = remember(version) { AppLock.enabled(ctx) }
    val bio = remember(version) { AppLock.biometricOn(ctx) }
    val timeout = remember(version) { AppLock.timeout(ctx) }
    val delayText = if (timeout == 0) stringResource(R.string.lock_now) else stringResource(R.string.lock_after_min, timeout / 60)
    val summary = when {
        !enabled -> stringResource(R.string.off)
        bio && bioAvailable -> stringResource(R.string.sec_pin_finger) + " · " + delayText
        else -> stringResource(R.string.sec_pin) + " · " + delayText
    }

    NavRow(stringResource(R.string.lock_title), summary, Icons.Filled.Lock) { dialog = true }

    if (dialog) {
        AlertDialog(
            onDismissRequest = { dialog = false },
            title = { Text(stringResource(R.string.lock_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (!enabled) {
                        Item(stringResource(R.string.lock_enable), stringResource(R.string.lock_hint)) {
                            dialog = false
                            pinMode = PinMode.ENABLE
                        }
                    } else {
                        SwitchItem(
                            stringResource(R.string.lock_biometric),
                            if (bioAvailable) null else stringResource(R.string.lock_no_biometric),
                            bio && bioAvailable,
                            enabled = bioAvailable,
                        ) {
                            AppLock.setBiometric(ctx, it)
                            version++
                        }
                        ChipsItem(stringResource(R.string.lock_after), AppLock.TIMEOUTS, timeout, { s ->
                            if (s == 0) stringResource(R.string.lock_now) else stringResource(R.string.min_short, s / 60)
                        }) {
                            AppLock.setTimeout(ctx, it)
                            version++
                        }
                        Item(stringResource(R.string.lock_change_pin), null) { dialog = false; pinMode = PinMode.CHANGE }
                        Item(stringResource(R.string.lock_disable), null) { dialog = false; pinMode = PinMode.DISABLE }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = false }) { Text(stringResource(R.string.done)) } },
        )
    }

    pinMode?.let { mode ->
        PinDialog(
            mode = mode,
            onDismiss = { pinMode = null },
            onSubmit = { current, new ->
                val ok = current == null || AppLock.check(ctx, current)
                if (!ok) {
                    Toast.makeText(ctx, ctx.getString(R.string.lock_wrong), Toast.LENGTH_SHORT).show()
                } else {
                    when (mode) {
                        PinMode.ENABLE, PinMode.CHANGE -> AppLock.setPin(ctx, new)
                        PinMode.DISABLE -> AppLock.disable(ctx)
                    }
                    pinMode = null
                    version++
                }
            },
        )
    }
}

@Composable
private fun PinDialog(mode: PinMode, onDismiss: () -> Unit, onSubmit: (current: String?, new: String) -> Unit) {
    var current by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val needCurrent = mode != PinMode.ENABLE
    val needNew = mode != PinMode.DISABLE
    val newOk = first.length in 4..8 && first == second
    val valid = (!needCurrent || current.length in 4..8) && (!needNew || newOk)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    when (mode) {
                        PinMode.ENABLE -> R.string.lock_set_pin
                        PinMode.CHANGE -> R.string.lock_change_pin
                        PinMode.DISABLE -> R.string.lock_disable
                    },
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (needCurrent) PinField(current, { current = it }, stringResource(R.string.lock_pin_current))
                if (needNew) {
                    PinField(first, { first = it }, stringResource(R.string.lock_pin_new))
                    PinField(second, { second = it }, stringResource(R.string.lock_pin_repeat), isError = second.isNotEmpty() && second != first)
                    Text(stringResource(R.string.lock_pin_rules), style = MaterialTheme.typography.bodySmall)
                }
                if (mode == PinMode.ENABLE) {
                    Text(
                        stringResource(R.string.lock_forgot),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onSubmit(current.takeIf { needCurrent }, first) }) {
                Text(stringResource(if (mode == PinMode.DISABLE) R.string.lock_turn_off else R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PinField(value: String, onChange: (String) -> Unit, label: String, isError: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> if (v.length <= 8 && v.all { it in '0'..'9' }) onChange(v) },
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}

// ============================== 8. Backup ==============================

@Composable
private fun BackupFold(open: Boolean, onToggle: () -> Unit, onBusy: (Boolean) -> Unit) {
    Fold(stringResource(R.string.backup_title), stringResource(R.string.backup_summary), Icons.Filled.Backup, open, onToggle) {
        BackupItems(onBusy)
    }
}

/** "Save to file" and "Restore" rows. Also used by the top-bar "Backup" button. */
@Composable
fun BackupSection(showTitle: Boolean = true) {
    if (showTitle) {
        Text(
            stringResource(R.string.backup_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    BackupItems(onBusy = {})
}

@Composable
private fun BackupItems(onBusy: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }

    fun runTask(block: suspend () -> String) {
        busy = true
        onBusy(true)
        scope.launch {
            val msg = try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: Exception) {
                ctx.getString(R.string.error_prefix, e.message ?: e.javaClass.simpleName)
            }
            busy = false
            onBusy(false)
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

    Item(stringResource(R.string.backup_save), stringResource(R.string.backup_text), enabled = !busy) {
        exportLauncher.launch("MedClock-backup-${java.time.LocalDate.now()}.zip")
    }
    Item(stringResource(R.string.backup_drive), stringResource(R.string.backup_drive_hint), enabled = !busy) {
        busy = true
        onBusy(true)
        scope.launch {
            try {
                val file = withContext(Dispatchers.IO) { Backup.exportToCache(ctx.applicationContext) }
                Backup.sendToDrive(ctx, file)
            } catch (e: Exception) {
                Toast.makeText(ctx, ctx.getString(R.string.error_prefix, e.message ?: e.javaClass.simpleName), Toast.LENGTH_LONG).show()
            } finally {
                busy = false
                onBusy(false)
            }
        }
    }
    Item(stringResource(R.string.backup_restore), stringResource(R.string.backup_restore_hint), enabled = !busy) {
        importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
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

// ============================== 9. About ==============================

@Composable
private fun AboutFold(open: Boolean, onToggle: () -> Unit) {
    val ctx = LocalContext.current
    val version = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
    }
    var tips by remember { mutableStateOf(false) }

    Fold(stringResource(R.string.about), "MedClock $version", Icons.Filled.Info, open, onToggle) {
        Item(stringResource(R.string.tips_title), stringResource(R.string.s_tip_title)) { tips = true }
        HorizontalDivider()
        Text(
            stringResource(R.string.whats_new),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 4.dp),
        )
        Changelog.entries(ctx).forEach { (v, text) ->
            ListItem(
                colors = clear(),
                headlineContent = { Text(v, fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text(text) },
            )
        }
    }

    if (tips) {
        AlertDialog(
            onDismissRequest = { tips = false },
            title = { Text(stringResource(R.string.s_tip_title)) },
            text = { Text(stringResource(R.string.s_tip_text)) },
            confirmButton = { TextButton(onClick = { tips = false }) { Text(stringResource(R.string.done)) } },
        )
    }
}

/** "What is new" by version, newest first. */
private object Changelog {
    fun entries(ctx: Context): List<Pair<String, String>> = listOf(
        "1.1.2" to ctx.getString(R.string.cl_112),
        "1.1.1" to ctx.getString(R.string.cl_111),
        "1.1.0" to ctx.getString(R.string.cl_110),
        "1.0.9" to ctx.getString(R.string.cl_109),
        "1.0.8" to ctx.getString(R.string.cl_108),
        "1.0.7" to ctx.getString(R.string.cl_107),
        "1.0.6" to ctx.getString(R.string.cl_106),
        "1.0.5" to ctx.getString(R.string.cl_105),
        "1.0.4" to ctx.getString(R.string.cl_104),
        "1.0.3" to ctx.getString(R.string.cl_103),
        "1.0.2" to ctx.getString(R.string.cl_102),
    )
}
