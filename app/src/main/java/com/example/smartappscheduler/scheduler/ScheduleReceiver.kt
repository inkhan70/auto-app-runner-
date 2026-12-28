package com.example.smartappscheduler.scheduler

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.smartappscheduler.MainActivity
import com.example.smartappscheduler.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val packageName = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val appName = intent.getStringExtra(EXTRA_APP_NAME).orEmpty()
        if (id < 0 || packageName.isBlank()) return

        createChannel(context)
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        val contentIntent = launchIntent ?: Intent(context, MainActivity::class.java)

        val pending = PendingIntent.getActivity(
            context, id.toInt(), contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("It's time for $appName")
            .setContentText(if (launchIntent != null) "Tap to open the app." else "The selected app is unavailable.")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(id.toInt(), notification)
        } catch (_: SecurityException) {
            // Notifications are disabled; history still records the trigger.
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AppDatabase.get(context).scheduleDao()
                    .recordOutcome(id, System.currentTimeMillis(), "Trigger received; notification attempted")
                // Daily recurrence: calculate and register the next local-time occurrence.
                val row = AppDatabase.get(context).scheduleDao().getEnabled().firstOrNull { it.id == id }
                if (row != null) AlarmScheduler(context).schedule(row)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Scheduled app reminders", NotificationManager.IMPORTANCE_HIGH
            )
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "scheduled_app_reminders"
        const val EXTRA_ID = "schedule_id"
        const val EXTRA_PACKAGE = "package_name"
        const val EXTRA_APP_NAME = "app_name"
    }
}
