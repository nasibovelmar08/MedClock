package com.medclock.ui

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil.compose.AsyncImage
import com.medclock.R
import com.medclock.alarm.AlarmScheduler
import com.medclock.util.Lang
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Lang.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MedTheme { MainApp() } }
    }
}

private const val TABS_ROUTE = "tabs"

@Composable
fun MainApp() {
    val ctx = LocalContext.current
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val layout = remember(MenuState.tabsRaw, MenuState.buttonsRaw) { MenuState.layout() }
    val pager = rememberPagerState { layout.tabs.size }
    val scope = rememberCoroutineScope()
    val onTabs = route == null || route == TABS_ROUTE
    val tab = layout.tabs.getOrNull(pager.currentPage) ?: MenuState.TODAY

    var menuOpen by remember { mutableStateOf(false) }
    var pdfDialog by remember { mutableStateOf(false) }
    var backupDialog by remember { mutableStateOf(false) }

    /** A tab becomes a pager page; a turned off tab or other screen opens on top. */
    fun go(target: String) {
        val i = layout.tabs.indexOf(target)
        if (i >= 0) {
            if (!onTabs) nav.popBackStack(TABS_ROUTE, inclusive = false)
            scope.launch { pager.scrollToPage(i) }
        } else {
            nav.navigate(target) { launchSingleTop = true }
        }
    }

    fun runButton(id: String) {
        when (id) {
            MenuState.B_PDF -> pdfDialog = true
            MenuState.B_TEST -> {
                AlarmScheduler.scheduleTest(ctx.applicationContext)
                Toast.makeText(ctx, ctx.getString(R.string.s_test_toast), Toast.LENGTH_LONG).show()
            }
            MenuState.B_BACKUP -> backupDialog = true
            MenuState.B_OCR -> nav.navigate("edit/0?ocr=true")
            else -> nav.navigate("settings") { launchSingleTop = true }
        }
    }

    // A new tab list (from Settings) keeps the pager on a valid page
    LaunchedEffect(layout.tabs.size) {
        if (pager.currentPage >= layout.tabs.size) pager.scrollToPage(0)
    }

    Scaffold(
        // Insets come from the bars here; screens on top take them from their own Scaffold
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (onTabs) {
                TopAppBar(
                    title = { Text(stringResource(MenuState.tabLabel(tab))) },
                    actions = {
                        layout.icons.forEach { id ->
                            IconButton(onClick = { runButton(id) }) {
                                Icon(MenuState.buttonIcon(id), contentDescription = stringResource(MenuState.buttonLabel(id)))
                            }
                        }
                        if (layout.hasMenu) {
                            Box {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more))
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    layout.menuTabs.forEach { t ->
                                        DropdownMenuItem(
                                            text = { Text(stringResource(MenuState.tabLabel(t))) },
                                            leadingIcon = { Icon(MenuState.tabIcon(t), contentDescription = null) },
                                            onClick = { menuOpen = false; go(t) },
                                        )
                                    }
                                    if (layout.menuTabs.isNotEmpty() && layout.menuButtons.isNotEmpty()) HorizontalDivider()
                                    layout.menuButtons.forEach { b ->
                                        DropdownMenuItem(
                                            text = { Text(stringResource(MenuState.buttonLabel(b))) },
                                            leadingIcon = { Icon(MenuState.buttonIcon(b), contentDescription = null) },
                                            onClick = { menuOpen = false; runButton(b) },
                                        )
                                    }
                                }
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (onTabs) {
                NavigationBar {
                    layout.tabs.forEachIndexed { i, t ->
                        NavigationBarItem(
                            selected = pager.currentPage == i,
                            onClick = { scope.launch { pager.animateScrollToPage(i) } },
                            icon = { Icon(MenuState.tabIcon(t), contentDescription = null) },
                            label = { Text(stringResource(MenuState.tabLabel(t)), maxLines = 1) },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (onTabs && tab != MenuState.HISTORY) {
                FloatingActionButton(onClick = { nav.navigate("edit/0") }) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_medicine))
                }
            }
        },
    ) { padding ->
        val fade = tween<Float>(500)
        NavHost(
            navController = nav,
            startDestination = TABS_ROUTE,
            modifier = Modifier.fillMaxSize().padding(if (onTabs) padding else PaddingValues())
                .consumeWindowInsets(if (onTabs) padding else PaddingValues()),
            enterTransition = { fadeIn(fade) },
            exitTransition = { fadeOut(fade) },
            popEnterTransition = { fadeIn(fade) },
            popExitTransition = { fadeOut(fade) },
        ) {
            composable(TABS_ROUTE) {
                // "Back" on any tab but the first goes to the first one, not out of the app
                BackHandler(enabled = pager.currentPage != 0) {
                    scope.launch { pager.animateScrollToPage(0) }
                }
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                    // Turns the page from a fifth of the screen or a quick swipe
                    flingBehavior = PagerDefaults.flingBehavior(state = pager, snapPositionalThreshold = 0.2f),
                    key = { layout.tabs.getOrNull(it) ?: it },
                ) { page ->
                    when (layout.tabs.getOrNull(page)) {
                        MenuState.TODAY -> TodayScreen(onAdd = { nav.navigate("edit/0") }, onSettings = { nav.navigate("settings") })
                        MenuState.MEDS -> MedicinesScreen(onAdd = { nav.navigate("edit/0") }, onEdit = { nav.navigate("edit/$it") })
                        MenuState.HISTORY -> HistoryScreen()
                        else -> Unit
                    }
                }
            }
            composable("meds") {
                MedicinesScreen(
                    onAdd = { nav.navigate("edit/0") },
                    onEdit = { nav.navigate("edit/$it") },
                    asTab = false,
                    onBack = { nav.popBackStack() },
                )
            }
            composable("history") { HistoryScreen(asTab = false, onBack = { nav.popBackStack() }) }
            composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
            composable(
                "edit/{id}?ocr={ocr}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("ocr") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { e ->
                EditMedicineScreen(
                    id = e.arguments?.getLong("id") ?: 0L,
                    onDone = { nav.popBackStack() },
                    startOcr = e.arguments?.getBoolean("ocr") ?: false,
                )
            }
        }
    }

    if (pdfDialog) PdfReportDialog(onDismiss = { pdfDialog = false })

    if (backupDialog) {
        AlertDialog(
            onDismissRequest = { backupDialog = false },
            title = { Text(stringResource(R.string.backup_title)) },
            text = { Column { BackupSection(showTitle = false) } },
            confirmButton = { TextButton(onClick = { backupDialog = false }) { Text(stringResource(R.string.close)) } },
        )
    }
}

/** Current time that refreshes every 30 seconds, so statuses move from "upcoming" to "due". */
@Composable
fun rememberNow(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) {
        delay(30_000)
        value = System.currentTimeMillis()
    }
}

@Composable
fun MedPhoto(path: String?, name: String, size: Dp, modifier: Modifier = Modifier, accent: androidx.compose.ui.graphics.Color? = null) {
    val shape = RoundedCornerShape(size / 4)
    if (path != null && File(path).exists()) {
        AsyncImage(
            model = File(path),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(shape),
        )
    } else {
        Box(
            modifier.size(size).clip(shape).background(accent ?: MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                name.trim().take(1).uppercase().ifEmpty { "?" },
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontSize = (size.value * 0.42f).sp,
            )
        }
    }
}
