package com.example.smartappscheduler.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.smartappscheduler.MainActivity
import com.example.smartappscheduler.data.ScheduleEntity

class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    /**
     * Schedules the next valid occurrence using [ScheduleCalculator].
     * Uses AlarmManager.setAlarmClock when exact alarms are allowed for maximum Doze reliability.
     */
    fun schedule(item: ScheduleEntity): Long? {
        if (!item.enabled) {
            cancel(item.id)
            return null
        }
        val triggerAt = ScheduleCalculator.nextTriggerMillis(item)
        if (triggerAt == null) {
            cancel(item.id)
            return null
        }
        val pending = pendingIntent(
            requestCode = item.id.toInt(),
            id = item.id,
            packageName = item.packageName,
            appName = item.appName,
            ringtoneUri = item.ringtoneUri,
            ringtoneTitle = item.ringtoneTitle,
            playRingtone = item.playRingtone,
            vibrate = item.vibrate,
            durationSeconds = item.ringDurationSeconds,
            autoLaunch = item.autoLaunch,
            isSnooze = false
        )
        setAlarm(item.id, triggerAt, pending)
        return triggerAt
    }

    fun scheduleSnooze(
        id: Long,
        packageName: String,
        appName: String,
        ringtoneUri: String?,
        ringtoneTitle: String,
        playRingtone: Boolean,
        vibrate: Boolean,
        durationSeconds: Int,
        autoLaunch: Boolean = true,
        snoozeMinutes: Int = 5
    ): Long {
        val triggerAt = System.currentTimeMillis() + (snoozeMinutes * 60_000L)
        val pending = pendingIntent(
            requestCode = SNOOZE_REQUEST_OFFSET + (id.toInt().coerceAtLeast(0) % 10_000),
            id = id,
            packageName = packageName,
            appName = appName,
            ringtoneUri = ringtoneUri,
            ringtoneTitle = ringtoneTitle,
            playRingtone = playRingtone,
            vibrate = vibrate,
            durationSeconds = durationSeconds,
            autoLaunch = autoLaunch,
            isSnooze = true
        )
        setAlarm(id, triggerAt, pending)
        return triggerAt
    }

    fun cancel(id: Long) {
        val regular = PendingIntent.getBroadcast(
            context,
            id.toInt(),
            Intent(context, ScheduleReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        regular?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
        val snooze = PendingIntent.getBroadcast(
            context,
            SNOOZE_REQUEST_OFFSET + (id.toInt().coerceAtLeast(0) % 10_000),
            Intent(context, ScheduleReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        snooze?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    private fun setAlarm(id: Long, triggerAt: Long, pending: PendingIntent) {
        try {
            if (canScheduleExactAlarms()) {
                val showIntent = PendingIntent.getActivity(
                    context,
                    SHOW_INTENT_OFFSET + (id.toInt().coerceAtLeast(0) % 10_000),
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAt, showIntent),
                    pending
                )
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    private fun pendingIntent(
        requestCode: Int,
        id: Long,
        packageName: String,
        appName: String,
        ringtoneUri: String?,
        ringtoneTitle: String,
        playRingtone: Boolean,
        vibrate: Boolean,
        durationSeconds: Int,
        autoLaunch: Boolean,
        isSnooze: Boolean
    ): PendingIntent {
        val intent = Intent(context, ScheduleReceiver::class.java).apply {
            putExtra(ScheduleReceiver.EXTRA_ID, id)
            putExtra(ScheduleReceiver.EXTRA_PACKAGE, packageName)
            putExtra(ScheduleReceiver.EXTRA_APP_NAME, appName)
            putExtra(ScheduleReceiver.EXTRA_RINGTONE_URI, ringtoneUri)
            putExtra(ScheduleReceiver.EXTRA_RINGTONE_TITLE, ringtoneTitle)
            putExtra(ScheduleReceiver.EXTRA_PLAY_RINGTONE, playRingtone)
            putExtra(ScheduleReceiver.EXTRA_VIBRATE, vibrate)
            putExtra(ScheduleReceiver.EXTRA_DURATION_SEC, durationSeconds)
            putExtra(ScheduleReceiver.EXTRA_AUTO_LAUNCH, autoLaunch)
            putExtra(ScheduleReceiver.EXTRA_IS_SNOOZE, isSnooze)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val SNOOZE_REQUEST_OFFSET = 50_000
        private const val SHOW_INTENT_OFFSET = 60_000
    }
}
