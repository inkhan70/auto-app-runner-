package com.example.smartappscheduler

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.example.smartappscheduler.data.AppDatabase
import com.example.smartappscheduler.data.ExecutionHistoryEntity
import com.example.smartappscheduler.scheduler.AlarmPlaybackService
import com.example.smartappscheduler.scheduler.AutoCloseController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Invisible screen behind the notification's "Open App" button. Android 12+ blocks a
 * service from opening an app after a notification tap, so an activity has to do it.
 */
class OpenAppActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra(AlarmPlaybackService.EXTRA_ID, -1L)
        val pkg = intent.getStringExtra(AlarmPlaybackService.EXTRA_PACKAGE).orEmpty()
        val name = intent.getStringExtra(AlarmPlaybackService.EXTRA_APP_NAME).orEmpty()
        val isTest = intent.getBooleanExtra(AlarmPlaybackService.EXTRA_IS_TEST, false)

        CoroutineScope(Dispatchers.Main).launch {
            val dao = AppDatabase.get(applicationContext).scheduleDao()
            val row = if (id >= 0) withContext(Dispatchers.IO) { dao.getById(id) } else null
            // Stop the ringtone while this app is still in front.
            AlarmPlaybackService.stopActiveAlarm(applicationContext, record = false)
            val launch = packageManager.getLaunchIntentForPackage(pkg)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            if (launch != null && runCatching { startActivity(launch) }.isSuccess) {
                AutoCloseController.start(applicationContext, id, name, pkg, row?.autoCloseSeconds ?: 0)
                if (!isTest && id >= 0) {
                    withContext(Dispatchers.IO) {
                        dao.insertHistory(
                            ExecutionHistoryEntity(
                                scheduleId = id, appName = name, packageName = pkg,
                                outcome = "Opened $name from alarm",
                                ringtonePlayed = false, ringtoneTitle = "", eventType = "OPENED"
                            )
                        )
                    }
                }
            }
            finish()
        }
    }
}
