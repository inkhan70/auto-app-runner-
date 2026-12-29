package com.example.smartappscheduler.scheduler

/** Pure timing rules for auto-close. No Android imports, so they run in plain JVM tests. */
object AutoCloseRules {
    const val OFF = 0
    const val MIN_MINUTES = 1
    const val MAX_MINUTES = 180
    val PRESET_MINUTES = listOf(1, 2, 5)

    /** Returns minutes for user text, or null if it is not a whole number from 1 to 180. */
    fun parseMinutes(text: String): Int? =
        text.trim().toIntOrNull()?.takeIf { it in MIN_MINUTES..MAX_MINUTES }

    fun closeAt(startMillis: Long, seconds: Int): Long? =
        if (seconds <= OFF) null
        else startMillis + seconds.coerceAtMost(MAX_MINUTES * 60) * 1000L

    fun remainingLabel(closeAtMillis: Long, nowMillis: Long): String {
        val seconds = ((closeAtMillis - nowMillis + 999) / 1000).coerceAtLeast(0)
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }

    fun label(seconds: Int): String =
        if (seconds <= OFF) "Stays open" else "Closes after ${seconds / 60} min"

    /** A timer that fires early (for example after "+1 min") must be ignored. */
    fun isDue(closeAtMillis: Long, nowMillis: Long): Boolean = nowMillis >= closeAtMillis - 500

    fun isStale(closeAtMillis: Long, nowMillis: Long): Boolean = nowMillis - closeAtMillis > 5 * 60_000L

    /** Press Home only if the user has not already moved to another app. */
    fun shouldPressHome(targetPackage: String, foregroundPackage: String?): Boolean =
        foregroundPackage == null || foregroundPackage == targetPackage
}
