package com.example.smartappscheduler.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.smartappscheduler.data.ScheduleEntity
import com.example.smartappscheduler.scheduler.ScheduleCalculator
import com.example.smartappscheduler.ui.ScheduleFilter
import com.example.smartappscheduler.ui.SchedulerUiState
import com.example.smartappscheduler.ui.theme.HeroAccentGlow
import com.example.smartappscheduler.ui.theme.HeroGradientEnd
import com.example.smartappscheduler.ui.theme.HeroGradientMid
import com.example.smartappscheduler.ui.theme.HeroGradientStart

@Composable
fun DashboardScreen(
    state: SchedulerUiState,
    onFilterSelected: (ScheduleFilter) -> Unit,
    onToggleSchedule: (ScheduleEntity, Boolean) -> Unit,
    onEditSchedule: (ScheduleEntity) -> Unit,
    onTestSchedule: (ScheduleEntity) -> Unit,
    onOpenApp: (ScheduleEntity) -> Unit,
    onDeleteSchedule: (ScheduleEntity) -> Unit,
    onFixExactAlarm: () -> Unit,
    onFixNotifications: () -> Unit,
    onFixOverlay: () -> Unit,
    onAddScheduleClick: () -> Unit,
    onFixAutoClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val filtered = state.filteredSchedules
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item {
            HeroScheduleCard(
                nextSchedule = state.nextUpcomingSchedule,
                nextTriggerMillis = state.nextUpcomingTimeMillis,
                activeCount = state.activeCount,
                todayCount = state.todayCount,
                completedCount = state.completedCount
            )
        }

        if (!state.permissions.notificationsGranted) {
            item {
                PermissionWarningCard(
                    icon = Icons.Default.NotificationsOff,
                    title = "Notifications turned off",
                    message = "Enable notifications so you see Stop & Open App controls when your ringtone fires.",
                    actionLabel = "Enable",
                    onAction = onFixNotifications,
                    modifier = Modifier.testTag("banner_fix_notifications")
                )
            }
        }

        if (!state.permissions.overlayAllowed) {
            item {
                PermissionWarningCard(
                    icon = Icons.Default.Warning,
                    title = "Enable auto-launch permission",
                    message = "Grant 'Display over other apps' so scheduled apps open automatically instead of only alerting.",
                    actionLabel = "Grant",
                    onAction = onFixOverlay,
                    modifier = Modifier.testTag("banner_fix_overlay")
                )
            }
        }

        if (!state.permissions.autoCloseAllowed && state.schedules.any { it.enabled && it.autoCloseSeconds > 0 }) {
            item {
                PermissionWarningCard(
                    icon = Icons.Default.Warning,
                    title = "Auto-close is off",
                    message = "Turn on access so timed apps can be closed.",
                    actionLabel = "Turn on",
                    onAction = onFixAutoClose,
                    modifier = Modifier.testTag("banner_fix_auto_close")
                )
            }
        }

        if (!state.permissions.exactAlarmsAllowed) {
            item {
                PermissionWarningCard(
                    icon = Icons.Default.Warning,
                    title = "Exact alarms restricted",
                    message = "Allow Alarms & reminders so tasks ring on the exact minute.",
                    actionLabel = "Allow",
                    onAction = onFixExactAlarm,
                    modifier = Modifier.testTag("banner_fix_exact_alarm")
                )
            }
        }

        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Your tasks",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScheduleFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = state.filter == filter,
                            onClick = { onFilterSelected(filter) },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptySchedulesCard(
                    isFilteredEmpty = state.schedules.isNotEmpty(),
                    onAddClick = onAddScheduleClick
                )
            }
        } else {
            items(filtered, key = { it.id }) { schedule ->
                ScheduleCard(
                    item = schedule,
                    appIcon = state.appIcons[schedule.packageName],
                    onToggle = { enabled -> onToggleSchedule(schedule, enabled) },
                    onEdit = { onEditSchedule(schedule) },
                    onTest = { onTestSchedule(schedule) },
                    onOpenApp = { onOpenApp(schedule) },
                    onDelete = { onDeleteSchedule(schedule) }
                )
            }
        }
    }
}

@Composable
private fun HeroScheduleCard(
    nextSchedule: ScheduleEntity?,
    nextTriggerMillis: Long?,
    activeCount: Int,
    todayCount: Int,
    completedCount: Int
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(HeroGradientStart, HeroGradientMid, HeroGradientEnd)
                )
            )
    ) {
        // Decorative chrono dial arcs
        Canvas(modifier = Modifier.matchParentSize()) {
            val radius = size.minDimension * 0.72f
            val center = Offset(size.width * 0.92f, size.height * 0.18f)
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = radius,
                center = center
            )
            drawArc(
                color = HeroAccentGlow.copy(alpha = 0.45f),
                startAngle = 110f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(center.x - radius * 0.72f, center.y - radius * 0.72f),
                size = Size(radius * 1.44f, radius * 1.44f),
                style = Stroke(width = 6f, cap = StrokeCap.Round)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Alarm,
                    contentDescription = null,
                    tint = HeroAccentGlow,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (nextSchedule != null) "NEXT UP · ${ScheduleCalculator.formatCountdown(nextTriggerMillis).uppercase()}"
                    else "SMART APP SCHEDULER",
                    style = MaterialTheme.typography.labelMedium,
                    color = HeroAccentGlow,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(10.dp))

            if (nextSchedule != null) {
                Text(
                    text = nextSchedule.formattedTime(false),
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White
                )
                Text(
                    text = "${nextSchedule.appName} · ${nextSchedule.recurrenceLabel()}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = nextSchedule.dateRangeLabel(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
            } else {
                Text(
                    text = "Ready to automate",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = "Pick an app, choose calendar days, set an end date, and attach a ringtone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f)
                )
            }

            Spacer(Modifier.height(18.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                HeroStatBox("Active", activeCount.toString(), Modifier.weight(1f))
                HeroStatBox("Today", todayCount.toString(), Modifier.weight(1f))
                HeroStatBox("Completed", completedCount.toString(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroStatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.14f),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.82f)
            )
        }
    }
}

@Composable
private fun PermissionWarningCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                )
            }
            TextButton(
                onClick = onAction,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            ) {
                Text(actionLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun EmptySchedulesCard(
    isFilteredEmpty: Boolean,
    onAddClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Alarm,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (isFilteredEmpty) "No matching schedules" else "No schedules yet",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isFilteredEmpty) "Try another filter or add a new task."
                else "Tap below to choose an app, pick calendar days, set an end date, and enable a ringtone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onAddClick,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("empty_add_schedule_button")
            ) {
                Text("Create first schedule")
            }
        }
    }
}
