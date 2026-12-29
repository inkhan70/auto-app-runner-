package com.example.smartappscheduler.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.smartappscheduler.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.get(context).scheduleDao()
                val scheduler = AlarmScheduler(context)
                dao.getEnabled().forEach { row ->
                    val nextTrigger = scheduler.schedule(row)
                    if (nextTrigger == null) {
                        dao.updateAfterTrigger(
                            id = row.id,
                            time = row.lastTriggeredAt ?: System.currentTimeMillis(),
                            outcome = "Schedule completed (end date reached)",
                            nextTriggerAt = null,
                            enabled = false
                        )
                    } else if (nextTrigger != row.nextTriggerAt) {
                        dao.updateNextTrigger(row.id, nextTrigger)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
