package com.example.smartappscheduler.ui.components

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.smartappscheduler.apps.InstalledApp
import com.example.smartappscheduler.audio.RingtoneHelper
import com.example.smartappscheduler.audio.RingtoneOption
import com.example.smartappscheduler.data.ScheduleEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

private const val MILLIS_PER_DAY = 86_400_000L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleEditorSheet(
    initialSchedule: ScheduleEntity?,
    initialDate: LocalDate,
    installedApps: List<InstalledApp>,
    appIcons: Map<String, Bitmap>,
    ringtones: List<RingtoneOption>,
    previewingRingtoneKey: String?,
    overlayAllowed: Boolean,
    onFixOverlay: () -> Unit,
    autoCloseAllowed: Boolean,
    onFixAutoClose: () -> Unit,
    onTogglePreview: (String?) -> Unit,
    onStopPreview: () -> Unit,
    onTestAlert: (String, String, String?, String, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: (ScheduleEntity) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    DisposableEffect(Unit) {
        onDispose { onStopPreview() }
    }

    val nowTime = remember { LocalTime.now().plusMinutes(5) }
    var selectedAppName by remember { mutableStateOf(initialSchedule?.appName.orEmpty()) }
    var selectedPackageName by remember { mutableStateOf(initialSchedule?.packageName.orEmpty()) }
    var hour by remember { mutableIntStateOf(initialSchedule?.hour ?: nowTime.hour) }
    var minute by remember { mutableIntStateOf(initialSchedule?.minute ?: nowTime.minute) }
    var daysMask by remember { mutableIntStateOf(initialSchedule?.daysOfWeekMask ?: ScheduleEntity.ALL_DAYS_MASK) }
    var startEpochDay by remember { mutableStateOf(initialSchedule?.startDateEpochDay ?: initialDate.toEpochDay()) }
    var hasEndDate by remember { mutableStateOf(initialSchedule?.endDateEpochDay != null) }
    var endEpochDay by remember {
        mutableStateOf(
            initialSchedule?.endDateEpochDay ?: initialDate.plusDays(30).toEpochDay()
        )
    }
    var playRingtone by remember { mutableStateOf(initialSchedule?.playRingtone ?: true) }
    var ringtoneUri by remember { mutableStateOf(initialSchedule?.ringtoneUri) }
    var ringtoneTitle by remember {
        mutableStateOf(initialSchedule?.ringtoneTitle ?: ScheduleEntity.DEFAULT_RINGTONE_TITLE)
    }
    var ringDurationSec by remember { mutableIntStateOf(initialSchedule?.ringDurationSeconds ?: 30) }
    var vibrate by remember { mutableStateOf(initialSchedule?.vibrate ?: true) }
    var autoLaunch by remember { mutableStateOf(initialSchedule?.autoLaunch ?: true) }
    var autoCloseSec by remember { mutableIntStateOf(initialSchedule?.autoCloseSeconds ?: 0) }
    var note by remember { mutableStateOf(initialSchedule?.note.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    var showAppPicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showRingtoneSheet by remember { mutableStateOf(false) }

    val systemRingtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (pickedUri != null) {
                ringtoneUri = pickedUri.toString()
                ringtoneTitle = RingtoneHelper.resolveTitle(context, pickedUri)
                playRingtone = true
            } else {
                playRingtone = false
                ringtoneUri = null
                ringtoneTitle = "Silent alert"
            }
        }
    }

    val isOneTime = daysMask == ScheduleEntity.ONE_TIME_MASK
    val previewKey = ringtoneUri ?: "__default__"
    val isPreviewing = previewingRingtoneKey == previewKey

    ModalBottomSheet(
        onDismissRequest = {
            onStopPreview()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = if (initialSchedule == null) "New schedule" else "Edit schedule",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Pick an app and time, then tap Save",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = {
                    onStopPreview()
                    onDismiss()
                }) {
                    Icon(Icons.Default.Close, contentDescription = "Close editor")
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Scrollable form body
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp)
            ) {
                // 1. App picker
                SectionLabel("Target app")
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAppPicker = true }
                        .testTag("editor_app_picker_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        if (selectedPackageName.isNotBlank()) {
                            AppIconBadge(
                                appName = selectedAppName,
                                icon = appIcons[selectedPackageName],
                                sizeDp = 42
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(selectedAppName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    selectedPackageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Choose an installed app",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    "Tap to browse launchable apps",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 2. Time picker
                SectionLabel("Trigger time")
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showTimePicker = true }
                        .testTag("editor_time_picker_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        Column {
                            Text(
                                text = formatHourMinute(hour, minute),
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Tap to change alarm time",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Icon(
                            Icons.Default.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                // 3. Repeat schedule & Days of week
                SectionLabel("Repeat days")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = daysMask == ScheduleEntity.ALL_DAYS_MASK,
                        onClick = { daysMask = ScheduleEntity.ALL_DAYS_MASK },
                        label = { Text("Daily") },
                        modifier = Modifier.testTag("preset_daily")
                    )
                    FilterChip(
                        selected = daysMask == ScheduleEntity.WEEKDAYS_MASK,
                        onClick = { daysMask = ScheduleEntity.WEEKDAYS_MASK },
                        label = { Text("Weekdays") },
                        modifier = Modifier.testTag("preset_weekdays")
                    )
                    FilterChip(
                        selected = daysMask == ScheduleEntity.WEEKENDS_MASK,
                        onClick = { daysMask = ScheduleEntity.WEEKENDS_MASK },
                        label = { Text("Weekends") },
                        modifier = Modifier.testTag("preset_weekends")
                    )
                    FilterChip(
                        selected = isOneTime,
                        onClick = {
                            daysMask = ScheduleEntity.ONE_TIME_MASK
                            hasEndDate = false
                        },
                        label = { Text("One-time") },
                        modifier = Modifier.testTag("preset_onetime")
                    )
                }

                if (!isOneTime) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        DayOfWeek.entries.forEach { day ->
                            val selected = (daysMask and ScheduleEntity.bitForDay(day)) != 0
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceContainerLow
                                    )
                                    .border(
                                        width = if (selected) 0.dp else 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        val toggled = ScheduleEntity.toggleDay(daysMask, day)
                                        if (toggled != 0) daysMask = toggled
                                    }
                                    .testTag("day_chip_${day.name.lowercase()}")
                            ) {
                                Text(
                                    text = ScheduleEntity.initialDayLabel(day),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // 4. Calendar Date Range (Start date & "Run until" End date)
                SectionLabel(if (isOneTime) "Run date" else "Calendar date range")
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        // Start date (or One-time date)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showStartDatePicker = true }
                                .padding(vertical = 8.dp, horizontal = 4.dp)
                                .testTag("editor_start_date_button")
                        ) {
                            Icon(
                                Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = if (isOneTime) "Scheduled date" else "Start date",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = ScheduleEntity.formatEpochDay(startEpochDay),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Text(
                                text = "Change",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (!isOneTime) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "Run until a specific date",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = if (hasEndDate) {
                                            "Stops automatically after ${ScheduleEntity.formatEpochDay(endEpochDay)}"
                                        } else {
                                            "No end date · repeats indefinitely"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = hasEndDate,
                                    onCheckedChange = { checked ->
                                        hasEndDate = checked
                                        if (checked && endEpochDay < startEpochDay) {
                                            endEpochDay = startEpochDay + 7
                                        }
                                    },
                                    modifier = Modifier.testTag("editor_end_date_switch")
                                )
                            }

                            if (hasEndDate) {
                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { showEndDatePicker = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("editor_end_date_button")
                                ) {
                                    Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Until ${ScheduleEntity.formatEpochDay(endEpochDay)}")
                                }
                                Spacer(Modifier.height(8.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    QuickDurationChip("+7 days") {
                                        endEpochDay = startEpochDay + 7
                                    }
                                    QuickDurationChip("+30 days") {
                                        endEpochDay = startEpochDay + 30
                                    }
                                    QuickDurationChip("+3 months") {
                                        endEpochDay = LocalDate.ofEpochDay(startEpochDay).plusMonths(3).toEpochDay()
                                    }
                                    QuickDurationChip("+1 year") {
                                        endEpochDay = LocalDate.ofEpochDay(startEpochDay).plusYears(1).toEpochDay()
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Ringtone & Alert settings
                SectionLabel("Alarm ringtone & alert")
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text("Play ringtone", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Rings on alarm stream until stopped",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = playRingtone,
                                onCheckedChange = {
                                    playRingtone = it
                                    if (!it) onStopPreview()
                                },
                                modifier = Modifier.testTag("editor_ringtone_switch")
                            )
                        }

                        if (playRingtone) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f))
                                    .clickable { showRingtoneSheet = true }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("editor_ringtone_picker_button")
                            ) {
                                Icon(
                                    Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = ringtoneTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Tap to choose another alarm tone",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                                IconButton(
                                    onClick = { onTogglePreview(ringtoneUri) },
                                    modifier = Modifier.testTag("editor_ringtone_preview_button")
                                ) {
                                    Icon(
                                        imageVector = if (isPreviewing) Icons.Default.Stop else Icons.Default.PlayArrow,
                                        contentDescription = if (isPreviewing) "Stop preview" else "Preview ringtone",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }

                            Text(
                                text = "Ring duration",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                listOf(15, 30, 60, 120).forEach { seconds ->
                                    FilterChip(
                                        selected = ringDurationSec == seconds,
                                        onClick = { ringDurationSec = seconds },
                                        label = {
                                            Text(if (seconds >= 60) "${seconds / 60}m" else "${seconds}s")
                                        }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Vibration,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Vibrate with alert", style = MaterialTheme.typography.titleSmall)
                            }
                            Switch(
                                checked = vibrate,
                                onCheckedChange = { vibrate = it },
                                modifier = Modifier.testTag("editor_vibrate_switch")
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-open app at scheduled time", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (overlayAllowed) "Ready · opens automatically"
                                    else "Requires 'Display over other apps' permission",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (overlayAllowed) MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.secondary
                                )
                            }
                            Switch(
                                checked = autoLaunch,
                                onCheckedChange = { autoLaunch = it },
                                modifier = Modifier.testTag("editor_autolaunch_switch")
                            )
                        }
                        if (autoLaunch && !overlayAllowed) {
                            TextButton(
                                onClick = onFixOverlay,
                                modifier = Modifier.testTag("editor_grant_overlay_button")
                            ) {
                                Text("Grant 'Display over other apps'")
                            }
                        }
                    }
                }

                AutoClosePicker(
                    seconds = autoCloseSec,
                    onChange = { autoCloseSec = it },
                    accessAllowed = autoCloseAllowed,
                    onFixAccess = onFixAutoClose
                )

                // 6. Optional label / note
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Task note (optional)") },
                    placeholder = { Text("e.g., Check morning emails") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            // Bottom action bar
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        onTestAlert(
                            selectedAppName.ifBlank { "Scheduled App" },
                            selectedPackageName,
                            ringtoneUri,
                            ringtoneTitle,
                            playRingtone,
                            vibrate
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("editor_test_alert_button")
                ) {
                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Test")
                }
                Button(
                    onClick = {
                        if (selectedPackageName.isBlank()) {
                            validationError = "Please select an app to schedule."
                            return@Button
                        }
                        if (!isOneTime && hasEndDate && endEpochDay < startEpochDay) {
                            validationError = "End date must be on or after the start date."
                            return@Button
                        }
                        if (autoCloseSec < 0) {
                            validationError = "Enter close time from 1 to 180 minutes."
                            return@Button
                        }
                        validationError = null
                        val updated = (initialSchedule ?: ScheduleEntity(
                            appName = selectedAppName,
                            packageName = selectedPackageName,
                            hour = hour,
                            minute = minute
                        )).copy(
                            appName = selectedAppName,
                            packageName = selectedPackageName,
                            hour = hour,
                            minute = minute,
                            enabled = true,
                            daysOfWeekMask = daysMask,
                            startDateEpochDay = startEpochDay,
                            endDateEpochDay = if (!isOneTime && hasEndDate) endEpochDay else null,
                            ringtoneUri = ringtoneUri,
                            ringtoneTitle = if (playRingtone) ringtoneTitle else "Silent alert",
                            playRingtone = playRingtone,
                            vibrate = vibrate,
                            ringDurationSeconds = ringDurationSec,
                            note = note.trim(),
                            autoLaunch = autoLaunch,
                            autoCloseSeconds = autoCloseSec
                        )
                        onSave(updated)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("editor_save_button")
                ) {
                    Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (initialSchedule == null) "Save schedule" else "Update schedule",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    // Time picker dialog
    if (showTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = hour,
            initialMinute = minute,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select alarm time") },
            text = {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                    TimePicker(state = timeState)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    hour = timeState.hour
                    minute = timeState.minute
                    showTimePicker = false
                }) { Text("Set time") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            }
        )
    }

    // Start / One-time DatePicker dialog
    if (showStartDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = startEpochDay * MILLIS_PER_DAY
        )
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val picked = millis / MILLIS_PER_DAY
                        startEpochDay = picked
                        if (hasEndDate && endEpochDay < picked) {
                            endEpochDay = picked
                        }
                    }
                    showStartDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // End Date ("Run until") DatePicker dialog
    if (showEndDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = maxOf(endEpochDay, startEpochDay) * MILLIS_PER_DAY
        )
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val picked = millis / MILLIS_PER_DAY
                        endEpochDay = maxOf(picked, startEpochDay)
                    }
                    showEndDatePicker = false
                }) { Text("Set end date") }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // App picker modal
    if (showAppPicker) {
        var search by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            title = { Text("Choose an installed app") },
            text = {
                Column {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search apps...") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    val filtered = remember(installedApps, search) {
                        installedApps.filter {
                            it.label.contains(search, ignoreCase = true) ||
                                it.packageName.contains(search, ignoreCase = true)
                        }
                    }
                    if (filtered.isEmpty()) {
                        Text(
                            "No matching launchable apps found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.heightIn(max = 360.dp)
                        ) {
                            items(filtered, key = { it.packageName }) { app ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedAppName = app.label
                                            selectedPackageName = app.packageName
                                            validationError = null
                                            showAppPicker = false
                                        }
                                        .padding(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    AppIconBadge(appName = app.label, icon = app.icon, sizeDp = 38)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            app.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            app.packageName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (app.packageName == selectedPackageName) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppPicker = false }) { Text("Close") }
            }
        )
    }

    // Ringtone picker modal (in-app list with live preview + system picker launch)
    if (showRingtoneSheet) {
        AlertDialog(
            onDismissRequest = {
                onStopPreview()
                showRingtoneSheet = false
            },
            title = { Text("Select alarm ringtone") },
            text = {
                Column {
                    OutlinedButton(
                        onClick = {
                            onStopPreview()
                            val pickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose task alarm ringtone")
                                ringtoneUri?.let {
                                    putExtra(
                                        RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                        Uri.parse(it)
                                    )
                                }
                            }
                            runCatching { systemRingtoneLauncher.launch(pickerIntent) }
                            showRingtoneSheet = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.MusicNote, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open system ringtone picker")
                    }
                    Spacer(Modifier.height(10.dp))
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.heightIn(max = 320.dp)
                    ) {
                        items(ringtones, key = { it.uriString ?: "__default__" }) { option ->
                            val optKey = option.uriString ?: "__default__"
                            val selected = optKey == (ringtoneUri ?: "__default__")
                            val playing = previewingRingtoneKey == optKey
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                        else MaterialTheme.colorScheme.surface
                                    )
                                    .clickable {
                                        ringtoneUri = option.uriString
                                        ringtoneTitle = option.title
                                        playRingtone = true
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                IconButton(onClick = { onTogglePreview(option.uriString) }) {
                                    Icon(
                                        imageVector = if (playing) Icons.Default.Stop else Icons.Default.PlayArrow,
                                        contentDescription = if (playing) "Stop preview" else "Preview ${option.title}",
                                        tint = if (playing) MaterialTheme.colorScheme.secondary
                                        else MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = option.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onStopPreview()
                    showRingtoneSheet = false
                }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(Locale.getDefault()),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun QuickDurationChip(label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

private fun formatHourMinute(hour: Int, minute: Int): String {
    val displayHour = when {
        hour == 0 -> 12
        hour > 12 -> hour - 12
        else -> hour
    }
    val period = if (hour < 12) "AM" else "PM"
    return String.format(Locale.getDefault(), "%d:%02d %s", displayHour, minute, period)
}
