package com.example.smartappscheduler.ui

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.smartappscheduler.apps.AppDiscovery
import com.example.smartappscheduler.apps.InstalledApp
import com.example.smartappscheduler.audio.RingtoneHelper
import com.example.smartappscheduler.audio.RingtoneOption
import com.example.smartappscheduler.data.ExecutionHistoryEntity
import com.example.smartappscheduler.data.ScheduleEntity
import com.example.smartappscheduler.data.ScheduleRepository
import com.example.smartappscheduler.scheduler.ActiveAlarmState
import com.example.smartappscheduler.scheduler.AlarmPlaybackService
import com.example.smartappscheduler.scheduler.AutoCloseAccessibilityService
import com.example.smartappscheduler.scheduler.AutoCloseController
import com.example.smartappscheduler.scheduler.AppLauncher
import com.example.smartappscheduler.scheduler.ScheduleCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

enum class ScheduleFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    COMPLETED("Completed")
}

data class PermissionStatus(
    val notificationsGranted: Boolean = true,
    val exactAlarmsAllowed: Boolean = true,
    val overlayAllowed: Boolean = false,
    val alarmVolumePercent: Int = 100,
    val autoCloseAllowed: Boolean = false
)

data class SchedulerUiState(
    val schedules: List<ScheduleEntity> = emptyList(),
    val history: List<ExecutionHistoryEntity> = emptyList(),
    val installedApps: List<InstalledApp> = emptyList(),
    val ringtones: List<RingtoneOption> = emptyList(),
    val appIcons: Map<String, Bitmap> = emptyMap(),
    val filter: ScheduleFilter = ScheduleFilter.ALL,
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val permissions: PermissionStatus = PermissionStatus(),
    val activeAlarm: ActiveAlarmState? = null,
    val previewingRingtoneKey: String? = null,
    val isLoadingApps: Boolean = false,
    val statusMessage: String? = null
) {
    val activeCount: Int get() = schedules.count { it.enabled && !it.isExpired() }
    val todayCount: Int get() = schedules.count { it.enabled && it.isActiveOn(LocalDate.now()) }
    val completedCount: Int get() = schedules.count { it.isExpired() || (!it.enabled && it.lastOutcome.contains("Completed", ignoreCase = true)) }

    val nextUpcomingSchedule: ScheduleEntity?
        get() {
            val now = System.currentTimeMillis()
            return schedules
                .filter { it.enabled }
                .mapNotNull { schedule ->
                    val next = ScheduleCalculator.nextTriggerMillis(schedule, now) ?: return@mapNotNull null
                    schedule to next
                }
                .minByOrNull { it.second }
                ?.first
        }

    val nextUpcomingTimeMillis: Long?
        get() {
            val now = System.currentTimeMillis()
            return schedules
                .filter { it.enabled }
                .mapNotNull { ScheduleCalculator.nextTriggerMillis(it, now) }
                .minOrNull()
        }

    val filteredSchedules: List<ScheduleEntity>
        get() = when (filter) {
            ScheduleFilter.ALL -> schedules
            ScheduleFilter.ACTIVE -> schedules.filter { it.enabled && !it.isExpired() }
            ScheduleFilter.COMPLETED -> schedules.filter {
                it.isExpired() || (!it.enabled && it.lastOutcome.contains("Completed", ignoreCase = true))
            }
        }

    fun schedulesForDate(date: LocalDate): List<ScheduleEntity> =
        schedules.filter { it.isActiveOn(date) }.sortedWith(compareBy({ it.hour }, { it.minute }))
}

private data class LocalUiState(
    val installedApps: List<InstalledApp> = emptyList(),
    val ringtones: List<RingtoneOption> = emptyList(),
    val appIcons: Map<String, Bitmap> = emptyMap(),
    val filter: ScheduleFilter = ScheduleFilter.ALL,
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val permissions: PermissionStatus = PermissionStatus(),
    val previewingRingtoneKey: String? = null,
    val isLoadingApps: Boolean = false,
    val statusMessage: String? = null
)

class SchedulerViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val repository = ScheduleRepository(context)
    private val appDiscovery = AppDiscovery(context)
    private val localState = MutableStateFlow(LocalUiState())

    val uiState: StateFlow<SchedulerUiState> = combine(
        repository.schedules,
        repository.history,
        AlarmPlaybackService.activeAlarm,
        localState
    ) { schedules, history, activeAlarm, local ->
        SchedulerUiState(
            schedules = schedules,
            history = history,
            installedApps = local.installedApps,
            ringtones = local.ringtones,
            appIcons = local.appIcons,
            filter = local.filter,
            selectedMonth = local.selectedMonth,
            selectedDate = local.selectedDate,
            permissions = local.permissions,
            activeAlarm = activeAlarm,
            previewingRingtoneKey = local.previewingRingtoneKey,
            isLoadingApps = local.isLoadingApps,
            statusMessage = local.statusMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SchedulerUiState()
    )

    init {
        AlarmPlaybackService.ensureChannel(context)
        refreshPermissions()
        loadAppsAndRingtones()
        viewModelScope.launch(Dispatchers.IO) {
            repository.syncAllAlarms()
        }
    }

    fun refreshPermissions() {
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED &&
                NotificationManagerCompat.from(context).areNotificationsEnabled()
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        val exactAlarmsAllowed = repository.canScheduleExactAlarms()
        val overlayAllowed = AppLauncher.canAutoLaunchFromBackground(context)
        val audioManager = context.getSystemService(AudioManager::class.java)
        val currentVol = audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 1
        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_ALARM)?.coerceAtLeast(1) ?: 1
        val percent = ((currentVol.toFloat() / maxVol.toFloat()) * 100f).toInt().coerceIn(0, 100)

        localState.update {
            it.copy(
                permissions = PermissionStatus(
                    notificationsGranted = notificationsGranted,
                    exactAlarmsAllowed = exactAlarmsAllowed,
                    overlayAllowed = overlayAllowed,
                    alarmVolumePercent = percent,
                    autoCloseAllowed = isAutoCloseEnabled()
                )
            )
        }
    }

    private fun isAutoCloseEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        val mine = ComponentName(context, AutoCloseAccessibilityService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == mine }
    }

    fun loadAppsAndRingtones() {
        viewModelScope.launch(Dispatchers.IO) {
            localState.update { it.copy(isLoadingApps = true) }
            val apps = appDiscovery.launcherApps()
            val icons = apps.mapNotNull { app -> app.icon?.let { app.packageName to it } }.toMap()
            val tones = RingtoneHelper.loadDeviceRingtones(context)
            localState.update {
                it.copy(
                    installedApps = apps,
                    appIcons = it.appIcons + icons,
                    ringtones = tones,
                    isLoadingApps = false
                )
            }
        }
    }

    fun setFilter(filter: ScheduleFilter) {
        localState.update { it.copy(filter = filter) }
    }

    fun selectDate(date: LocalDate) {
        localState.update {
            it.copy(
                selectedDate = date,
                selectedMonth = YearMonth.from(date)
            )
        }
    }

    fun shiftMonth(deltaMonths: Long) {
        localState.update {
            val newMonth = it.selectedMonth.plusMonths(deltaMonths)
            it.copy(selectedMonth = newMonth)
        }
    }

    fun jumpToToday() {
        val today = LocalDate.now()
        localState.update {
            it.copy(selectedDate = today, selectedMonth = YearMonth.from(today))
        }
    }

    fun saveSchedule(schedule: ScheduleEntity) {
        stopRingtonePreview()
        viewModelScope.launch(Dispatchers.IO) {
            val next = if (schedule.enabled) ScheduleCalculator.nextTriggerMillis(schedule) else null
            if (schedule.enabled && next == null) {
                emitMessage("Choose a future date or at least one day of the week.")
                return@launch
            }
            repository.saveSchedule(schedule)
            val icon = appDiscovery.loadAppIcon(schedule.packageName)
            if (icon != null) {
                localState.update { it.copy(appIcons = it.appIcons + (schedule.packageName to icon)) }
            }
            emitMessage(
                if (schedule.id == 0L) "Scheduled ${schedule.appName} (${ScheduleCalculator.formatCountdown(next)})"
                else "Updated ${schedule.appName}"
            )
        }
    }

    fun toggleSchedule(schedule: ScheduleEntity, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.toggleSchedule(schedule, enabled)
            if (enabled) {
                val next = ScheduleCalculator.nextTriggerMillis(schedule.copy(enabled = true))
                if (next == null) {
                    emitMessage("This schedule has ended. Edit the end date to re-enable.")
                } else {
                    emitMessage("${schedule.appName} set ${ScheduleCalculator.formatCountdown(next)}")
                }
            } else {
                emitMessage("Paused ${schedule.appName}")
            }
        }
    }

    fun deleteSchedule(schedule: ScheduleEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteSchedule(schedule)
            if (AutoCloseController.current(context)?.scheduleId == schedule.id) {
                withContext(Dispatchers.Main) { AutoCloseController.cancel(context) }
            }
            emitMessage("Deleted ${schedule.appName}")
        }
    }

    fun testAlarm(schedule: ScheduleEntity) {
        stopRingtonePreview()
        viewModelScope.launch(Dispatchers.IO) {
            repository.triggerTestAlarm(
                scheduleId = schedule.id,
                appName = schedule.appName,
                packageName = schedule.packageName,
                ringtoneUri = schedule.ringtoneUri,
                ringtoneTitle = schedule.ringtoneTitle,
                playRingtone = schedule.playRingtone,
                vibrate = schedule.vibrate,
                durationSeconds = 15
            )
            emitMessage("Playing test alert for ${schedule.appName}")
        }
    }

    fun testCustomAlert(
        appName: String,
        packageName: String,
        ringtoneUri: String?,
        ringtoneTitle: String,
        playRingtone: Boolean,
        vibrate: Boolean
    ) {
        stopRingtonePreview()
        viewModelScope.launch(Dispatchers.IO) {
            repository.triggerTestAlarm(
                scheduleId = -1L,
                appName = appName.ifBlank { "Scheduled App" },
                packageName = packageName,
                ringtoneUri = ringtoneUri,
                ringtoneTitle = ringtoneTitle,
                playRingtone = playRingtone,
                vibrate = vibrate,
                durationSeconds = 12
            )
        }
    }

    fun toggleRingtonePreview(uriString: String?) {
        RingtoneHelper.togglePreview(context, uriString) { playingKey ->
            localState.update { it.copy(previewingRingtoneKey = playingKey) }
        }
    }

    fun stopRingtonePreview() {
        RingtoneHelper.stopPreview()
        localState.update { it.copy(previewingRingtoneKey = null) }
    }

    fun stopActiveAlarm() {
        AlarmPlaybackService.stopActiveAlarm(context)
    }

    fun openAppNow(packageName: String) {
        val alarm = AlarmPlaybackService.activeAlarm.value
        AlarmPlaybackService.stopActiveAlarm(context)
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        if (launchIntent == null || runCatching { context.startActivity(launchIntent) }.isFailure) {
            emitMessage("Selected app is no longer installed.")
            return
        }
        // Use the ringing schedule if there is one, else the first schedule for this app.
        val schedules = uiState.value.schedules.filter { it.packageName == packageName }
        val schedule = schedules.firstOrNull { it.id == alarm?.scheduleId } ?: schedules.firstOrNull()
        if (schedule != null) openTimer(schedule)
    }

    /** Card button: opens exactly this schedule's app with this schedule's timer. */
    fun openSchedule(schedule: ScheduleEntity) {
        AlarmPlaybackService.stopActiveAlarm(context)
        val launchIntent = context.packageManager.getLaunchIntentForPackage(schedule.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        if (launchIntent == null || runCatching { context.startActivity(launchIntent) }.isFailure) {
            emitMessage("Selected app is no longer installed.")
            return
        }
        openTimer(schedule)
    }

    private fun openTimer(schedule: ScheduleEntity) {
        AutoCloseController.start(
            context, schedule.id, schedule.appName, schedule.packageName, schedule.autoCloseSeconds
        )
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearHistory()
            emitMessage("Activity history cleared")
        }
    }

    fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openSoundSettings() {
        val intent = Intent(Settings.ACTION_SOUND_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openOverlaySettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun consumeMessage() {
        localState.update { it.copy(statusMessage = null) }
    }

    private fun emitMessage(message: String) {
        localState.update { it.copy(statusMessage = message) }
    }

    override fun onCleared() {
        RingtoneHelper.stopPreview()
        super.onCleared()
    }
}
