package com.example.smartappscheduler.scheduler

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.smartappscheduler.OpenAppActivity
import com.example.smartappscheduler.audio.RingtoneHelper
import com.example.smartappscheduler.data.AppDatabase
import com.example.smartappscheduler.data.ExecutionHistoryEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val packageName = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val appName = intent.getStringExtra(EXTRA_APP_NAME).orEmpty().ifBlank { "Scheduled App" }
        val isSnooze = intent.getBooleanExtra(EXTRA_IS_SNOOZE, false)
        if (id < 0 || packageName.isBlank()) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.get(context).scheduleDao()
                val row = dao.getById(id)

                val ringtoneUri = row?.ringtoneUri ?: intent.getStringExtra(EXTRA_RINGTONE_URI)
                val ringtoneTitle = row?.ringtoneTitle ?: intent.getStringExtra(EXTRA_RINGTONE_TITLE).orEmpty()
                    .ifBlank { "Default alarm tone" }
                val playRingtone = row?.playRingtone ?: intent.getBooleanExtra(EXTRA_PLAY_RINGTONE, true)
                val vibrate = row?.vibrate ?: intent.getBooleanExtra(EXTRA_VIBRATE, true)
                val durationSec = row?.ringDurationSeconds ?: intent.getIntExtra(EXTRA_DURATION_SEC, 30)
                val autoLaunch = row?.autoLaunch ?: intent.getBooleanExtra(EXTRA_AUTO_LAUNCH, true)

                val now = System.currentTimeMillis()
                // Validate date bounds & enabled state unless this is an explicit snooze run
                if (!isSnooze && row != null && (!row.enabled || !ScheduleCalculator.isAllowedOnDate(row, now))) {
                    val nextTrigger = if (row.enabled) AlarmScheduler(context).schedule(row) else null
                    val expired = row.enabled && nextTrigger == null
                    dao.updateAfterTrigger(
                        id = id,
                        time = row.lastTriggeredAt ?: now,
                        outcome = if (expired) "Schedule completed (end date reached)" else row.lastOutcome,
                        nextTriggerAt = nextTrigger,
                        enabled = if (expired) false else row.enabled
                    )
                    if (expired) {
                        dao.insertHistory(
                            ExecutionHistoryEntity(
                                scheduleId = id,
                                appName = appName,
                                packageName = packageName,
                                triggeredAt = now,
                                outcome = "End date reached · schedule completed",
                                ringtonePlayed = false,
                                ringtoneTitle = ringtoneTitle,
                                eventType = "EXPIRED"
                            )
                        )
                    }
                    return@launch
                }

                // Start audible foreground ringtone service with Open App / Snooze / Stop actions
                val startedService = startPlaybackService(
                    context = context,
                    id = id,
                    appName = appName,
                    packageName = packageName,
                    ringtoneUri = ringtoneUri,
                    ringtoneTitle = ringtoneTitle,
                    playRingtone = playRingtone,
                    vibrate = vibrate,
                    durationSec = durationSec,
                    autoLaunch = false
                )
                if (!startedService) {
                    postFallbackSoundNotification(
                        context = context,
                        id = id,
                        appName = appName,
                        packageName = packageName,
                        ringtoneUri = ringtoneUri,
                        playRingtone = playRingtone
                    )
                }

                var launched = false
                val launchStatus = if (autoLaunch) {
                    val result = AppLauncher.launchSelectedApp(context, packageName)
                    launched = result.launched
                    if (launched) {
                        withContext(Dispatchers.Main) {
                            AutoCloseController.start(context, id, appName, packageName, row?.autoCloseSeconds ?: 0)
                        }
                    }
                    if (result.launched) "Auto-launched $appName" else result.reason
                } else {
                    "Notification alert only"
                }

                val outcomeText = buildString {
                    append(launchStatus)
                    if (playRingtone) {
                        append(" · Ringtone: $ringtoneTitle")
                    }
                }

                dao.insertHistory(
                    ExecutionHistoryEntity(
                        scheduleId = id,
                        appName = appName,
                        packageName = packageName,
                        triggeredAt = now,
                        outcome = if (isSnooze) "Snooze · $outcomeText" else outcomeText,
                        ringtonePlayed = playRingtone,
                        ringtoneTitle = ringtoneTitle,
                        eventType = when {
                            isSnooze -> "SNOOZED"
                            launched -> "LAUNCHED"
                            else -> "TRIGGERED"
                        }
                    )
                )

                // Re-schedule next valid occurrence (or mark Completed for one-time / end-date reached)
                if (row != null && !isSnooze) {
                    val nextTrigger = if (row.isOneTime) {
                        AlarmScheduler(context).cancel(id)
                        null
                    } else {
                        AlarmScheduler(context).schedule(row)
                    }
                    val keepEnabled = nextTrigger != null
                    val finalOutcome = if (!keepEnabled && row.endDateEpochDay != null) {
                        "Final run · $launchStatus · Completed"
                    } else if (!keepEnabled && row.isOneTime) {
                        "One-time run · $launchStatus · Completed"
                    } else {
                        outcomeText
                    }
                    dao.updateAfterTrigger(
                        id = id,
                        time = now,
                        outcome = finalOutcome,
                        nextTriggerAt = nextTrigger,
                        enabled = keepEnabled
                    )
                } else if (row != null) {
                    dao.updateAfterTrigger(
                        id = id,
                        time = now,
                        outcome = "Snooze · $outcomeText",
                        nextTriggerAt = row.nextTriggerAt,
                        enabled = row.enabled
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun startPlaybackService(
        context: Context,
        id: Long,
        appName: String,
        packageName: String,
        ringtoneUri: String?,
        ringtoneTitle: String,
        playRingtone: Boolean,
        vibrate: Boolean,
        durationSec: Int,
        autoLaunch: Boolean
    ): Boolean {
        val serviceIntent = Intent(context, AlarmPlaybackService::class.java).apply {
            action = AlarmPlaybackService.ACTION_START
            putExtra(AlarmPlaybackService.EXTRA_ID, id)
            putExtra(AlarmPlaybackService.EXTRA_APP_NAME, appName)
            putExtra(AlarmPlaybackService.EXTRA_PACKAGE, packageName)
            putExtra(AlarmPlaybackService.EXTRA_RINGTONE_URI, ringtoneUri)
            putExtra(AlarmPlaybackService.EXTRA_RINGTONE_TITLE, ringtoneTitle)
            putExtra(AlarmPlaybackService.EXTRA_PLAY_RINGTONE, playRingtone)
            putExtra(AlarmPlaybackService.EXTRA_VIBRATE, vibrate)
            putExtra(AlarmPlaybackService.EXTRA_DURATION_SEC, durationSec)
            putExtra(AlarmPlaybackService.EXTRA_AUTO_LAUNCH, autoLaunch)
            putExtra(AlarmPlaybackService.EXTRA_IS_TEST, false)
        }
        return try {
            ContextCompat.startForegroundService(context, serviceIntent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Foreground service start blocked; using fallback alarm notification", e)
            false
        }
    }

    private fun postFallbackSoundNotification(
        context: Context,
        id: Long,
        appName: String,
        packageName: String,
        ringtoneUri: String?,
        playRingtone: Boolean
    ) {
        val soundUri = if (playRingtone) {
            ringtoneUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: RingtoneHelper.resolveDefaultAlarmUri(context)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        } else null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                FALLBACK_CHANNEL_ID,
                "Scheduled app alerts (sound fallback)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                if (soundUri != null) {
                    setSound(soundUri, RingtoneHelper.createAlarmAttributes())
                }
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val openIntent = Intent(context, OpenAppActivity::class.java)
            .putExtra(AlarmPlaybackService.EXTRA_ID, id)
            .putExtra(AlarmPlaybackService.EXTRA_PACKAGE, packageName)
            .putExtra(AlarmPlaybackService.EXTRA_APP_NAME, appName)
        val pending = PendingIntent.getActivity(
            context, id.toInt(), openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, FALLBACK_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("It's time for $appName")
            .setContentText("Tap to open $appName.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setSound(soundUri)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(id.toInt(), notification)
        } catch (_: SecurityException) {
            // Notifications disabled; history still records the trigger.
        }
    }

    companion object {
        private const val TAG = "ScheduleReceiver"
        const val FALLBACK_CHANNEL_ID = "scheduled_app_fallback_v2"
        const val EXTRA_ID = "schedule_id"
        const val EXTRA_PACKAGE = "package_name"
        const val EXTRA_APP_NAME = "app_name"
        const val EXTRA_RINGTONE_URI = "ringtone_uri"
        const val EXTRA_RINGTONE_TITLE = "ringtone_title"
        const val EXTRA_PLAY_RINGTONE = "play_ringtone"
        const val EXTRA_VIBRATE = "vibrate"
        const val EXTRA_DURATION_SEC = "duration_sec"
        const val EXTRA_AUTO_LAUNCH = "auto_launch"
        const val EXTRA_IS_SNOOZE = "is_snooze"
    }
}
