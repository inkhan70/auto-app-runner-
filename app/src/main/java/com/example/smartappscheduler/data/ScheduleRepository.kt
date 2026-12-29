package com.example.smartappscheduler.data

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.smartappscheduler.scheduler.AlarmPlaybackService
import com.example.smartappscheduler.scheduler.AlarmScheduler
import com.example.smartappscheduler.scheduler.ScheduleCalculator
import kotlinx.coroutines.flow.Flow

class ScheduleRepository(
    private val context: Context,
    private val dao: ScheduleDao = AppDatabase.get(context).scheduleDao(),
    private val scheduler: AlarmScheduler = AlarmScheduler(context)
) {
    val schedules: Flow<List<ScheduleEntity>> = dao.observeAll()
    val history: Flow<List<ExecutionHistoryEntity>> = dao.observeHistory()

    suspend fun saveSchedule(schedule: ScheduleEntity): Long {
        val nextTrigger = if (schedule.enabled) ScheduleCalculator.nextTriggerMillis(schedule) else null
        val toPersist = schedule.copy(nextTriggerAt = nextTrigger)
        val id = if (toPersist.id == 0L) {
            dao.insert(toPersist)
        } else {
            dao.update(toPersist)
            toPersist.id
        }
        val persisted = toPersist.copy(id = id)
        if (persisted.enabled && nextTrigger != null) {
            scheduler.schedule(persisted)
        } else {
            scheduler.cancel(id)
        }
        return id
    }

    suspend fun toggleSchedule(schedule: ScheduleEntity, enabled: Boolean) {
        val nextTrigger = if (enabled) ScheduleCalculator.nextTriggerMillis(schedule.copy(enabled = true)) else null
        val updated = schedule.copy(
            enabled = enabled && nextTrigger != null,
            nextTriggerAt = nextTrigger,
            lastOutcome = when {
                !enabled -> "Paused"
                nextTrigger == null -> "Pick a future date or day to enable"
                else -> schedule.lastOutcome
            }
        )
        dao.update(updated)
        if (updated.enabled) {
            scheduler.schedule(updated)
        } else {
            scheduler.cancel(updated.id)
        }
    }

    suspend fun deleteSchedule(schedule: ScheduleEntity) {
        scheduler.cancel(schedule.id)
        dao.deleteById(schedule.id)
    }

    suspend fun syncAllAlarms() {
        dao.getEnabled().forEach { row ->
            val nextTrigger = scheduler.schedule(row)
            if (nextTrigger != row.nextTriggerAt) {
                dao.updateNextTrigger(row.id, nextTrigger)
            }
        }
    }

    suspend fun clearHistory() {
        dao.clearHistory()
    }

    suspend fun triggerTestAlarm(
        scheduleId: Long,
        appName: String,
        packageName: String,
        ringtoneUri: String?,
        ringtoneTitle: String,
        playRingtone: Boolean,
        vibrate: Boolean,
        durationSeconds: Int
    ) {
        val intent = Intent(context, AlarmPlaybackService::class.java).apply {
            action = AlarmPlaybackService.ACTION_START
            putExtra(AlarmPlaybackService.EXTRA_ID, scheduleId)
            putExtra(AlarmPlaybackService.EXTRA_APP_NAME, appName)
            putExtra(AlarmPlaybackService.EXTRA_PACKAGE, packageName)
            putExtra(AlarmPlaybackService.EXTRA_RINGTONE_URI, ringtoneUri)
            putExtra(AlarmPlaybackService.EXTRA_RINGTONE_TITLE, ringtoneTitle)
            putExtra(AlarmPlaybackService.EXTRA_PLAY_RINGTONE, playRingtone)
            putExtra(AlarmPlaybackService.EXTRA_VIBRATE, vibrate)
            putExtra(AlarmPlaybackService.EXTRA_DURATION_SEC, durationSeconds.coerceAtMost(20))
            putExtra(AlarmPlaybackService.EXTRA_IS_TEST, true)
        }
        ContextCompat.startForegroundService(context, intent)
        dao.insertHistory(
            ExecutionHistoryEntity(
                scheduleId = scheduleId,
                appName = appName,
                packageName = packageName,
                outcome = if (playRingtone) "Test ringtone played ($ringtoneTitle)" else "Test silent alert shown",
                ringtonePlayed = playRingtone,
                ringtoneTitle = ringtoneTitle,
                eventType = "TEST"
            )
        )
    }

    fun canScheduleExactAlarms(): Boolean = scheduler.canScheduleExactAlarms()
}
