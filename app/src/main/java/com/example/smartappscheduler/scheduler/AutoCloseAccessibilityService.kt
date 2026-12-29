package com.example.smartappscheduler.scheduler

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Presses Home when an auto-close timer ends. It only notes which app is in front;
 * it cannot read screen content (canRetrieveWindowContent=false).
 */
class AutoCloseAccessibilityService : AccessibilityService() {

    var foregroundPackage: String? = null
        private set

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString() ?: return
        // Ignore keyboards, dialogs and the notification shade: count real screens only.
        if (runCatching { packageManager.getActivityInfo(ComponentName(pkg, cls), 0) }.isSuccess) {
            foregroundPackage = pkg
        }
    }

    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    companion object {
        @Volatile
        var instance: AutoCloseAccessibilityService? = null
            private set
    }
}
