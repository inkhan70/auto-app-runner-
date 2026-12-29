package com.example.smartappscheduler.scheduler

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.smartappscheduler.data.AppDatabase
import com.example.smartappscheduler.data.ExecutionHistoryEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AutoCloseRun(
    val scheduleId: Long,
    val appName: String,
    val packageName: String,
    val closeAtMillis: Long
)

/** Owns the single running auto-close timer (only one app can be in front at a time). */
object AutoCloseController {
    private const val PREFS = "auto_close"
    private const val CHANNEL_ID = "auto_close_timer"
    private const val RUNNING_ID = 8001
    private const val DONE_ID = 8002

    private val handler = Handler(Looper.getMainLooper())
    private var backup: Runnable? = null
    private val _run = MutableStateFlow<AutoCloseRun?>(null)
    val run: StateFlow<AutoCloseRun?> = _run.asStateFlow()

    /** Call right after the target app was opened. [seconds] = 0 means leave it open. */
    fun start(context: Context, scheduleId: Long, appName: String, packageName: String, seconds: Int) {
        cancel(context)
        val closeAt = AutoCloseRules.closeAt(System.currentTimeMillis(), seconds) ?: return
        arm(context.applicationContext, AutoCloseRun(scheduleId, appName, packageName, closeAt))
    }

    fun extend(context: Context, extraSeconds: Int = 60) {
        val current = current(context) ?: return
        arm(context.applicationContext, current.copy(closeAtMillis = current.closeAtMillis + extraSeconds * 1000L))
    }

    /** "Keep open": forget the timer. */
    fun cancel(context: Context) {
        backup?.let { handler.removeCallbacks(it) }
        backup = null
        context.getSystemService(AlarmManager::class.java)?.cancel(firePending(context))
        NotificationManagerCompat.from(context).cancel(RUNNING_ID)
        prefs(context).edit().clear().apply()
        _run.value = null
    }

    /** Restores the timer after process death; also used by the UI on start. */
    fun current(context: Context): AutoCloseRun? {
        _run.value?.let { return it }
        val p = prefs(context)
        val pkg = p.getString("pkg", null) ?: return null
        return AutoCloseRun(
            p.getLong("id", -1L), p.getString("name", "").orEmpty(), pkg, p.getLong("at", 0L)
        ).also { _run.value = it }
    }

    fun onTimer(context: Context) {
        val current = current(context) ?: return
        val now = System.currentTimeMillis()
        when {
            // Left over from before a reboot or force stop: drop it, never press Home late.
            AutoCloseRules.isStale(current.closeAtMillis, now) -> cancel(context)
            AutoCloseRules.isDue(current.closeAtMillis, now) -> close(context, current)
        }
    }

    private fun close(context: Context, run: AutoCloseRun) {
        val app = context.applicationContext
        cancel(app)
        val service = AutoCloseAccessibilityService.instance
        val outcome = when {
            service == null -> {
                notifyManualClose(app, run)
                "Time is up, but Auto-close access is off. ${run.appName} was not closed"
            }
            !AutoCloseRules.shouldPressHome(run.packageName, service.foregroundPackage) ->
                "Timer ended. You had already left ${run.appName}"
            service.goHome() -> {
                // Android 14+ only lets an app end its own processes, so there this is Home only.
                if (Build.VERSION.SDK_INT < 34) {
                    handler.postDelayed({
                        app.getSystemService(ActivityManager::class.java)?.killBackgroundProcesses(run.packageName)
                    }, 800L)
                }
                "Closed ${run.appName} (returned to Home)"
            }
            else -> {
                notifyManualClose(app, run)
                "Android refused the Home action. ${run.appName} was not closed"
            }
        }
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                AppDatabase.get(app).scheduleDao().insertHistory(
                    ExecutionHistoryEntity(
                        scheduleId = run.scheduleId,
                        appName = run.appName,
                        packageName = run.packageName,
                        outcome = outcome,
                        ringtonePlayed = false,
                        ringtoneTitle = "",
                        eventType = "CLOSED"
                    )
                )
            }
        }
    }

    private fun arm(context: Context, run: AutoCloseRun) {
        prefs(context).edit()
            .putLong("id", run.scheduleId).putString("name", run.appName)
            .putString("pkg", run.packageName).putLong("at", run.closeAtMillis)
            .apply()
        _run.value = run

        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = firePending(context)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (exact) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, run.closeAtMillis, pending)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, run.closeAtMillis, pending)
        }
        // Backup for when exact alarms are not allowed and the process is still alive.
        backup?.let { handler.removeCallbacks(it) }
        backup = Runnable { onTimer(context) }.also {
            handler.postDelayed(it, (run.closeAtMillis - System.currentTimeMillis()).coerceAtLeast(0))
        }
        notifyRunning(context, run)
    }

    private fun notifyRunning(context: Context, run: AutoCloseRun) {
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Closing ${run.appName}")
            .setContentText("Tap a button to add time or keep it open.")
            .setWhen(run.closeAtMillis)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "+1 min", action(context, AutoCloseReceiver.ACTION_EXTEND, 1))
            .addAction(0, "Keep open", action(context, AutoCloseReceiver.ACTION_KEEP, 2))
            .build()
        post(context, RUNNING_ID, notification)
    }

    private fun notifyManualClose(context: Context, run: AutoCloseRun) {
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Time is up for ${run.appName}")
            .setContentText("Close it yourself. Turn on Auto-close access for next time.")
            .setAutoCancel(true)
            .build()
        post(context, DONE_ID, notification)
    }

    private fun post(context: Context, id: Int, notification: android.app.Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Notifications are off; the in-app banner still shows the timer.
        }
    }

    private fun ensureChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Auto-close timer", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun firePending(context: Context) = action(context, AutoCloseReceiver.ACTION_FIRE, 0)

    private fun action(context: Context, name: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, 80_000 + code,
            Intent(context, AutoCloseReceiver::class.java).setAction(name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
