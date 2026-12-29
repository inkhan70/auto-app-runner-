package com.example.smartappscheduler.scheduler

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.smartappscheduler.MainActivity
import com.example.smartappscheduler.OpenAppActivity
import com.example.smartappscheduler.audio.RingtoneHelper
import com.example.smartappscheduler.data.AppDatabase
import com.example.smartappscheduler.data.ExecutionHistoryEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ActiveAlarmState(
    val scheduleId: Long,
    val appName: String,
    val packageName: String,
    val ringtoneTitle: String,
    val isTest: Boolean
)

class AlarmPlaybackService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var autoStopRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        when (action) {
            ACTION_STOP -> {
                val id = intent?.getLongExtra(EXTRA_ID, -1L) ?: -1L
                val appName = intent?.getStringExtra(EXTRA_APP_NAME).orEmpty()
                val pkg = intent?.getStringExtra(EXTRA_PACKAGE).orEmpty()
                val isTest = intent?.getBooleanExtra(EXTRA_IS_TEST, false) ?: false
                if (!isTest && id >= 0 && appName.isNotBlank()) {
                    recordEvent(id, appName, pkg, "Alarm ringtone stopped by user", false, "", "STOPPED")
                }
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }

            ACTION_SNOOZE -> {
                val id = intent?.getLongExtra(EXTRA_ID, -1L) ?: -1L
                val appName = intent?.getStringExtra(EXTRA_APP_NAME).orEmpty()
                val pkg = intent?.getStringExtra(EXTRA_PACKAGE).orEmpty()
                val ringtoneUri = intent?.getStringExtra(EXTRA_RINGTONE_URI)
                val ringtoneTitle = intent?.getStringExtra(EXTRA_RINGTONE_TITLE).orEmpty()
                val playRingtone = intent?.getBooleanExtra(EXTRA_PLAY_RINGTONE, true) ?: true
                val vibrate = intent?.getBooleanExtra(EXTRA_VIBRATE, true) ?: true
                val durationSec = intent?.getIntExtra(EXTRA_DURATION_SEC, 30) ?: 30
                val autoLaunch = intent?.getBooleanExtra(EXTRA_AUTO_LAUNCH, true) ?: true
                AlarmScheduler(this).scheduleSnooze(
                    id = if (id >= 0) id else 9999L,
                    packageName = pkg,
                    appName = appName,
                    ringtoneUri = ringtoneUri,
                    ringtoneTitle = ringtoneTitle,
                    playRingtone = playRingtone,
                    vibrate = vibrate,
                    durationSeconds = durationSec,
                    autoLaunch = autoLaunch,
                    snoozeMinutes = 5
                )
                recordEvent(id, appName, pkg, "Snoozed for 5 minutes", false, ringtoneTitle, "SNOOZED")
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }

            else -> {
                val id = intent?.getLongExtra(EXTRA_ID, -1L) ?: -1L
                val appName = intent?.getStringExtra(EXTRA_APP_NAME).orEmpty().ifBlank { "Scheduled App" }
                val pkg = intent?.getStringExtra(EXTRA_PACKAGE).orEmpty()
                val ringtoneUri = intent?.getStringExtra(EXTRA_RINGTONE_URI)
                val ringtoneTitle = intent?.getStringExtra(EXTRA_RINGTONE_TITLE).orEmpty()
                    .ifBlank { "Default alarm tone" }
                val playRingtone = intent?.getBooleanExtra(EXTRA_PLAY_RINGTONE, true) ?: true
                val vibrate = intent?.getBooleanExtra(EXTRA_VIBRATE, true) ?: true
                val autoLaunch = intent?.getBooleanExtra(EXTRA_AUTO_LAUNCH, true) ?: true
                val durationSec = (intent?.getIntExtra(EXTRA_DURATION_SEC, 30) ?: 30).coerceIn(5, 180)
                val isTest = intent?.getBooleanExtra(EXTRA_IS_TEST, false) ?: false

                ensureChannel(this)
                val notification = buildAlarmNotification(
                    context = this,
                    id = id,
                    appName = appName,
                    packageName = pkg,
                    ringtoneUri = ringtoneUri,
                    ringtoneTitle = ringtoneTitle,
                    playRingtone = playRingtone,
                    vibrate = vibrate,
                    durationSec = durationSec,
                    isTest = isTest
                )

                val notifId = if (isTest) TEST_NOTIFICATION_ID else NOTIFICATION_BASE_ID + (id.toInt().coerceAtLeast(0) % 1000)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            notifId,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                        )
                    } else {
                        startForeground(notifId, notification)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "startForeground failed", e)
                    stopSelf()
                    return START_NOT_STICKY
                }

                _activeAlarm.value = ActiveAlarmState(
                    scheduleId = id,
                    appName = appName,
                    packageName = pkg,
                    ringtoneTitle = if (playRingtone) ringtoneTitle else "Silent alert",
                    isTest = isTest
                )

                stopPlaybackOnly()
                if (playRingtone) {
                    startRingtone(ringtoneUri)
                }
                if (vibrate) {
                    startVibration()
                }
                if (autoLaunch && !isTest && pkg.isNotBlank()) {
                    handler.postDelayed({
                        AppLauncher.launchSelectedApp(applicationContext, pkg)
                    }, 350L)
                }
                scheduleAutoStop(durationSec)
                return START_NOT_STICKY
            }
        }
    }

    private fun startRingtone(uriString: String?) {
        val candidates = buildList<Uri> {
            uriString?.let { runCatching { Uri.parse(it) }.getOrNull() }?.let { add(it) }
            RingtoneHelper.resolveDefaultAlarmUri(this@AlarmPlaybackService)?.let { add(it) }
        }
        for (uri in candidates) {
            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(RingtoneHelper.createAlarmAttributes())
                    setDataSource(applicationContext, uri)
                    isLooping = true
                    setOnErrorListener { _, what, extra ->
                        Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                        false
                    }
                    prepare()
                    start()
                }
                mediaPlayer = player
                return
            } catch (e: Exception) {
                Log.w(TAG, "Failed playing ringtone URI $uri", e)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun startVibration() {
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vib.hasVibrator()) return
            vibrator = vib
            val pattern = longArrayOf(0, 500, 350, 500, 600)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                vib.vibrate(pattern, 0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration unavailable", e)
        }
    }

    private fun scheduleAutoStop(durationSec: Int) {
        autoStopRunnable?.let { handler.removeCallbacks(it) }
        val runnable = Runnable { stopAlarmAndSelf() }
        autoStopRunnable = runnable
        handler.postDelayed(runnable, durationSec * 1000L)
    }

    private fun stopPlaybackOnly() {
        autoStopRunnable?.let { handler.removeCallbacks(it) }
        autoStopRunnable = null
        runCatching {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.reset()
                it.release()
            }
        }
        mediaPlayer = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun stopAlarmAndSelf() {
        stopPlaybackOnly()
        _activeAlarm.value = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun recordEvent(
        scheduleId: Long,
        appName: String,
        packageName: String,
        outcome: String,
        ringtonePlayed: Boolean,
        ringtoneTitle: String,
        eventType: String
    ) {
        if (scheduleId < 0) return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                AppDatabase.get(applicationContext).scheduleDao().insertHistory(
                    ExecutionHistoryEntity(
                        scheduleId = scheduleId,
                        appName = appName,
                        packageName = packageName,
                        outcome = outcome,
                        ringtonePlayed = ringtonePlayed,
                        ringtoneTitle = ringtoneTitle,
                        eventType = eventType
                    )
                )
            }
        }
    }

    override fun onDestroy() {
        stopPlaybackOnly()
        _activeAlarm.value = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AlarmPlaybackService"
        const val CHANNEL_ID = "scheduled_app_alarms_v2"
        const val TEST_NOTIFICATION_ID = 7999
        const val NOTIFICATION_BASE_ID = 7000

        const val ACTION_START = "com.example.smartappscheduler.action.START_ALARM"
        const val ACTION_STOP = "com.example.smartappscheduler.action.STOP_ALARM"
        const val ACTION_SNOOZE = "com.example.smartappscheduler.action.SNOOZE_ALARM"

        const val EXTRA_ID = "schedule_id"
        const val EXTRA_PACKAGE = "package_name"
        const val EXTRA_APP_NAME = "app_name"
        const val EXTRA_RINGTONE_URI = "ringtone_uri"
        const val EXTRA_RINGTONE_TITLE = "ringtone_title"
        const val EXTRA_PLAY_RINGTONE = "play_ringtone"
        const val EXTRA_VIBRATE = "vibrate"
        const val EXTRA_DURATION_SEC = "duration_sec"
        const val EXTRA_AUTO_LAUNCH = "auto_launch"
        const val EXTRA_IS_TEST = "is_test"

        private val _activeAlarm = MutableStateFlow<ActiveAlarmState?>(null)
        val activeAlarm: StateFlow<ActiveAlarmState?> = _activeAlarm.asStateFlow()

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Scheduled app alarms",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "High-priority alerts with alarm ringtone for scheduled apps"
                    enableVibration(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    // Sound is played directly via AlarmPlaybackService on USAGE_ALARM
                    // to avoid double-audio echo while guaranteeing audible ringtones.
                    setSound(null, null)
                }
                manager.createNotificationChannel(channel)
            }
        }

        fun buildAlarmNotification(
            context: Context,
            id: Long,
            appName: String,
            packageName: String,
            ringtoneUri: String?,
            ringtoneTitle: String,
            playRingtone: Boolean,
            vibrate: Boolean,
            durationSec: Int,
            isTest: Boolean
        ): Notification {
            val openAppIntent = Intent(context, OpenAppActivity::class.java).apply {
                putExtra(EXTRA_ID, id)
                putExtra(EXTRA_PACKAGE, packageName)
                putExtra(EXTRA_APP_NAME, appName)
                putExtra(EXTRA_IS_TEST, isTest)
            }
            val openPending = PendingIntent.getActivity(
                context,
                (id.toInt() * 10) + 1,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val stopIntent = Intent(context, AlarmPlaybackService::class.java).apply {
                action = ACTION_STOP
                putExtra(EXTRA_ID, id)
                putExtra(EXTRA_PACKAGE, packageName)
                putExtra(EXTRA_APP_NAME, appName)
                putExtra(EXTRA_IS_TEST, isTest)
            }
            val stopPending = PendingIntent.getService(
                context,
                (id.toInt() * 10) + 2,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val snoozeIntent = Intent(context, AlarmPlaybackService::class.java).apply {
                action = ACTION_SNOOZE
                putExtra(EXTRA_ID, id)
                putExtra(EXTRA_PACKAGE, packageName)
                putExtra(EXTRA_APP_NAME, appName)
                putExtra(EXTRA_RINGTONE_URI, ringtoneUri)
                putExtra(EXTRA_RINGTONE_TITLE, ringtoneTitle)
                putExtra(EXTRA_PLAY_RINGTONE, playRingtone)
                putExtra(EXTRA_VIBRATE, vibrate)
                putExtra(EXTRA_DURATION_SEC, durationSec)
            }
            val snoozePending = PendingIntent.getService(
                context,
                (id.toInt() * 10) + 3,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val contentIntent = PendingIntent.getActivity(
                context,
                (id.toInt() * 10) + 4,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val title = if (isTest) "Test alarm · $appName" else "It's time for $appName"
            val subtitle = if (playRingtone) {
                "Ringing: $ringtoneTitle · Tap Open App"
            } else {
                "Scheduled alert · Tap Open App"
            }

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(if (packageName.isNotBlank()) openPending else contentIntent)
                .apply {
                    if (packageName.isNotBlank()) {
                        addAction(android.R.drawable.ic_media_play, "Open App", openPending)
                    }
                    if (!isTest) {
                        addAction(android.R.drawable.ic_popup_reminder, "Snooze 5m", snoozePending)
                    }
                    addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending)
                }
                .build()
        }

        fun stopActiveAlarm(context: Context, record: Boolean = true) {
            val current = _activeAlarm.value
            val intent = Intent(context, AlarmPlaybackService::class.java).apply {
                action = ACTION_STOP
                putExtra(EXTRA_ID, current?.scheduleId ?: -1L)
                putExtra(EXTRA_APP_NAME, current?.appName.orEmpty())
                putExtra(EXTRA_PACKAGE, current?.packageName.orEmpty())
                putExtra(EXTRA_IS_TEST, !record || current?.isTest == true)
            }
            runCatching { context.startService(intent) }
        }
    }
}
