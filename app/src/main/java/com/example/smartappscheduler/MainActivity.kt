package com.example.smartappscheduler

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.smartappscheduler.apps.AppDiscovery
import com.example.smartappscheduler.apps.InstalledApp
import com.example.smartappscheduler.data.AppDatabase
import com.example.smartappscheduler.data.ScheduleEntity
import com.example.smartappscheduler.scheduler.AlarmScheduler
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent { SchedulerApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SchedulerApp() {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).scheduleDao() }
    val alarmScheduler = remember { AlarmScheduler(context) }
    var schedules by remember { mutableStateOf(emptyList<ScheduleEntity>()) }
    var showPicker by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf(emptyList<InstalledApp>()) }

    LaunchedEffect(Unit) { dao.observeAll().collectLatest { schedules = it } }

    MaterialTheme(colorScheme = lightColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFF3457D5),
        secondary = androidx.compose.ui.graphics.Color(0xFF52627A)
    )) {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = { Text("Smart App Scheduler", fontWeight = FontWeight.Bold) }
                )
            },
            floatingActionButton = {
                FloatingActionButton(onClick = {
                    apps = AppDiscovery(context).launcherApps()
                    showPicker = true
                }) { Icon(Icons.Default.Add, contentDescription = "Add schedule") }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text("Your schedules", style = MaterialTheme.typography.titleMedium)
                        Text("${schedules.count { it.enabled }} active",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold)
                        Text("Schedules are stored on this device.")
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("Scheduled apps", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                if (schedules.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.NotificationsActive, null, modifier = Modifier.size(42.dp))
                            Text("No schedules yet")
                            Text("Tap + to choose an app and time.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(schedules, key = { it.id }) { item ->
                            ScheduleCard(
                                item = item,
                                onToggle = { enabled ->
                                    lifecycleScopeLaunch(context) {
                                        val updated = item.copy(enabled = enabled)
                                        dao.update(updated)
                                        if (enabled) alarmScheduler.schedule(updated)
                                        else alarmScheduler.cancel(item.id, item.packageName, item.appName)
                                    }
                                },
                                onDelete = {
                                    lifecycleScopeLaunch(context) {
                                        alarmScheduler.cancel(item.id, item.packageName, item.appName)
                                        dao.deleteById(item.id)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showPicker) {
            AlertDialog(
                onDismissRequest = { showPicker = false },
                title = { Text("Choose an installed app") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = search, onValueChange = { search = it },
                            label = { Text("Search apps") }, singleLine = true
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyColumn(Modifier.heightIn(max = 360.dp)) {
                            items(apps.filter { it.label.contains(search, true) }) { app ->
                                TextButton(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        showPicker = false
                                        val now = java.util.Calendar.getInstance()
                                        TimePickerDialog(
                                            context,
                                            { _, hour, minute ->
                                                lifecycleScopeLaunch(context) {
                                                    val newId = dao.insert(
                                                        ScheduleEntity(
                                                            appName = app.label,
                                                            packageName = app.packageName,
                                                            hour = hour,
                                                            minute = minute
                                                        )
                                                    )
                                                    dao.getEnabled().firstOrNull { it.id == newId }?.let {
                                                        alarmScheduler.schedule(it)
                                                    }
                                                }
                                            },
                                            now.get(java.util.Calendar.HOUR_OF_DAY),
                                            now.get(java.util.Calendar.MINUTE),
                                            false
                                        ).show()
                                    }
                                ) {
                                    Column(Modifier.fillMaxWidth()) {
                                        Text(app.label, fontWeight = FontWeight.SemiBold)
                                        Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showPicker = false }) { Text("Close") }
                }
            )
        }
    }
}

@Composable
private fun ScheduleCard(
    item: ScheduleEntity,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Card {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(item.appName, fontWeight = FontWeight.Bold)
                Text(
                    String.format(Locale.getDefault(), "%02d:%02d", item.hour, item.minute),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(item.lastOutcome, style = MaterialTheme.typography.bodySmall)
                Text("Daily · device local time", style = MaterialTheme.typography.labelSmall)
            }
            Switch(checked = item.enabled, onCheckedChange = onToggle)
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete schedule")
            }
        }
    }
}

private fun lifecycleScopeLaunch(context: android.content.Context, block: suspend () -> Unit) {
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { block() }
}
