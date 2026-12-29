package com.example.smartappscheduler.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AutoCloseReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_FIRE -> AutoCloseController.onTimer(context)
            ACTION_EXTEND -> AutoCloseController.extend(context)
            ACTION_KEEP -> AutoCloseController.cancel(context)
        }
    }

    companion object {
        const val ACTION_FIRE = "com.example.smartappscheduler.action.CLOSE_NOW"
        const val ACTION_EXTEND = "com.example.smartappscheduler.action.EXTEND"
        const val ACTION_KEEP = "com.example.smartappscheduler.action.KEEP_OPEN"
    }
}
