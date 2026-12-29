package com.example.smartappscheduler

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.smartappscheduler.data.ScheduleEntity
import com.example.smartappscheduler.ui.SchedulerViewModel
import com.example.smartappscheduler.ui.components.ActiveAlarmBanner
import com.example.smartappscheduler.ui.components.AutoCloseAccessDialog
import com.example.smartappscheduler.ui.components.AutoCloseBanner
import com.example.smartappscheduler.ui.components.HowToUseDialog
import com.example.smartappscheduler.ui.components.CalendarScheduleScreen
import com.example.smartappscheduler.ui.components.DashboardScreen
import com.example.smartappscheduler.ui.components.HistoryScreen
import com.example.smartappscheduler.ui.components.ScheduleEditorSheet
import com.example.smartappscheduler.ui.theme.SchedulerTheme
import java.time.LocalDate

private const val REPO_URL = "https://github.com/inkhan70/auto-app-runner-"

enum class SchedulerTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    SCHEDULES("Schedules", Icons.Filled.Alarm, Icons.Outlined.Alarm),
    CALENDAR("Calendar", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    ACTIVITY("Activity", Icons.Filled.History, Icons.Outlined.History)
}

class MainActivity : ComponentActivity() {
    private val viewModel: SchedulerViewModel by viewModels()

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            SchedulerTheme {
                SchedulerAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SchedulerAppRoot(viewModel: SchedulerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by rememberSaveable { mutableStateOf(SchedulerTab.SCHEDULES) }
    var showEditor by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ui", android.content.Context.MODE_PRIVATE) }
    var showHelp by remember { mutableStateOf(!prefs.getBoolean("help_seen", false)) }
    var showAccess by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<ScheduleEntity?>(null) }
    var editorInitialDate by remember { mutableStateOf(LocalDate.now()) }

    BackHandler(enabled = currentTab != SchedulerTab.SCHEDULES && !showEditor) {
        currentTab = SchedulerTab.SCHEDULES
    }

    LaunchedEffect(state.statusMessage) {
        val message = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }

    fun openCreateEditor(date: LocalDate = LocalDate.now()) {
        editingSchedule = null
        editorInitialDate = date
        if (state.installedApps.isEmpty()) {
            viewModel.loadAppsAndRingtones()
        }
        showEditor = true
    }

    fun openEditEditor(schedule: ScheduleEntity) {
        editingSchedule = schedule
        editorInitialDate = schedule.startDateEpochDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now()
        if (state.installedApps.isEmpty()) {
            viewModel.loadAppsAndRingtones()
        }
        showEditor = true
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = when (currentTab) {
                                SchedulerTab.SCHEDULES -> "Smart App Scheduler"
                                SchedulerTab.CALENDAR -> "Task Calendar"
                                SchedulerTab.ACTIVITY -> "Activity & Sound"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = { showHelp = true },
                            modifier = Modifier.testTag("action_help")
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = "How to use")
                        }
                        IconButton(
                            onClick = { showAbout = true },
                            modifier = Modifier.testTag("action_about")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "About Smart App Scheduler"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            floatingActionButton = {
                if (currentTab != SchedulerTab.ACTIVITY) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            val date = if (currentTab == SchedulerTab.CALENDAR) state.selectedDate else LocalDate.now()
                            openCreateEditor(date)
                        },
                        icon = { Icon(Icons.Default.Add, contentDescription = null) },
                        text = { Text("Schedule") },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_add_schedule")
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        SchedulerTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        SchedulerTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    ActiveAlarmBanner(
                        activeAlarm = state.activeAlarm,
                        onStop = viewModel::stopActiveAlarm,
                        onOpenApp = viewModel::openAppNow,
                        modifier = Modifier.widthIn(max = 720.dp)
                    )

                    AutoCloseBanner(modifier = Modifier.widthIn(max = 720.dp))

                    Crossfade(
                        targetState = currentTab,
                        label = "tab_crossfade",
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = 720.dp)
                    ) { tab ->
                        when (tab) {
                            SchedulerTab.SCHEDULES -> DashboardScreen(
                                state = state,
                                onFilterSelected = viewModel::setFilter,
                                onToggleSchedule = viewModel::toggleSchedule,
                                onEditSchedule = ::openEditEditor,
                                onTestSchedule = viewModel::testAlarm,
                                onOpenApp = viewModel::openSchedule,
                                onDeleteSchedule = viewModel::deleteSchedule,
                                onFixExactAlarm = viewModel::openExactAlarmSettings,
                                onFixNotifications = viewModel::openNotificationSettings,
                                onFixOverlay = viewModel::openOverlaySettings,
                                onAddScheduleClick = { openCreateEditor() },
                                onFixAutoClose = { showAccess = true }
                            )

                            SchedulerTab.CALENDAR -> CalendarScheduleScreen(
                                state = state,
                                onSelectDate = viewModel::selectDate,
                                onShiftMonth = viewModel::shiftMonth,
                                onJumpToday = viewModel::jumpToToday,
                                onAddForDate = { openCreateEditor(it) },
                                onToggleSchedule = viewModel::toggleSchedule,
                                onEditSchedule = ::openEditEditor,
                                onTestSchedule = viewModel::testAlarm,
                                onOpenApp = viewModel::openSchedule,
                                onDeleteSchedule = viewModel::deleteSchedule
                            )

                            SchedulerTab.ACTIVITY -> HistoryScreen(
                                state = state,
                                onFixExactAlarm = viewModel::openExactAlarmSettings,
                                onFixNotifications = viewModel::openNotificationSettings,
                                onFixOverlay = viewModel::openOverlaySettings,
                                onOpenSoundSettings = viewModel::openSoundSettings,
                                onClearHistory = viewModel::clearHistory
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAbout) {
        AboutAppDialog(onDismiss = { showAbout = false })
    }

    if (showEditor) {
        ScheduleEditorSheet(
            initialSchedule = editingSchedule,
            initialDate = editorInitialDate,
            installedApps = state.installedApps,
            appIcons = state.appIcons,
            ringtones = state.ringtones,
            previewingRingtoneKey = state.previewingRingtoneKey,
            overlayAllowed = state.permissions.overlayAllowed,
            onFixOverlay = viewModel::openOverlaySettings,
            autoCloseAllowed = state.permissions.autoCloseAllowed,
            onFixAutoClose = { showAccess = true },
            onTogglePreview = viewModel::toggleRingtonePreview,
            onStopPreview = viewModel::stopRingtonePreview,
            onTestAlert = viewModel::testCustomAlert,
            onDismiss = {
                viewModel.stopRingtonePreview()
                showEditor = false
            },
            onSave = { updated ->
                viewModel.saveSchedule(updated)
                showEditor = false
            }
        )
    }

    if (showHelp) {
        HowToUseDialog(onDismiss = {
            prefs.edit().putBoolean("help_seen", true).apply()
            showHelp = false
        })
    }

    if (showAccess) {
        AutoCloseAccessDialog(
            onAgree = {
                showAccess = false
                viewModel.openAccessibilitySettings()
            },
            onDismiss = { showAccess = false }
        )
    }
}

@Composable
private fun AboutAppDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val versionLabel = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val name = info.versionName ?: "1.0.0"
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            "Version $name (Build $code)"
        }.getOrDefault("Version 1.0.0")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("about_app_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null
            )
        },
        title = {
            Text(
                text = "Smart App Scheduler",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Created by Cluster_Lab",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = versionLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = REPO_URL,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { runCatching { uriHandler.openUri(REPO_URL) } }) {
                Text("Open GitHub repository")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
