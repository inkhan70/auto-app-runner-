package com.example.smartappscheduler.scheduler

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log

data class LaunchResult(
    val launched: Boolean,
    val reason: String
)

object AppLauncher {
    private const val TAG = "AppLauncher"

    fun canAutoLaunchFromBackground(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    /**
     * Attempts to wake the screen briefly and launch the user-selected app automatically.
     * On Android 10+, background launches succeed when "Display over other apps" (SYSTEM_ALERT_WINDOW)
     * is granted by the user.
     */
    fun launchSelectedApp(context: Context, packageName: String): LaunchResult {
        if (packageName.isBlank()) {
            return LaunchResult(false, "No package selected")
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return LaunchResult(false, "App is not installed or has no launcher activity")

        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        )

        val hasOverlay = canAutoLaunchFromBackground(context)
        wakeScreenBriefly(context)

        return try {
            context.startActivity(launchIntent)
            if (hasOverlay) {
                LaunchResult(true, "App launched automatically")
            } else {
                LaunchResult(
                    launched = false,
                    reason = "Android blocked background launch — grant 'Display over other apps'"
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Auto-launch failed for $packageName", e)
            LaunchResult(
                launched = false,
                reason = if (!hasOverlay) {
                    "Grant 'Display over other apps' for automatic app launching"
                } else {
                    "Unable to launch app: ${e.message ?: "system restriction"}"
                }
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreenBriefly(context: Context) {
        try {
            val pm = context.getSystemService(PowerManager::class.java) ?: return
            if (pm.isInteractive) return
            val wakeLock = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "smartappscheduler:auto_launch_wake"
            )
            wakeLock.acquire(3_000L)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to wake screen", e)
        }
    }
}
