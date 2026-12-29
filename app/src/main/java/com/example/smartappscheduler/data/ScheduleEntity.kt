package com.example.smartappscheduler.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Entity(tableName = "app_schedules")
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val appName: String,
    val packageName: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val lastTriggeredAt: Long? = null,
    val lastOutcome: String = "Never triggered",
    /** Bitmask: bit 0=Mon .. bit 6=Sun. 127 = every day. 0 = one-time on startDateEpochDay. */
    val daysOfWeekMask: Int = ALL_DAYS_MASK,
    /** Inclusive start date as LocalDate.toEpochDay(). Null = starts immediately. */
    val startDateEpochDay: Long? = null,
    /** Inclusive end date ("run until") as LocalDate.toEpochDay(). Null = no end date. */
    val endDateEpochDay: Long? = null,
    /** Selected ringtone content URI string. Null = system default alarm tone. */
    val ringtoneUri: String? = null,
    val ringtoneTitle: String = DEFAULT_RINGTONE_TITLE,
    val playRingtone: Boolean = true,
    val vibrate: Boolean = true,
    val ringDurationSeconds: Int = 30,
    val nextTriggerAt: Long? = null,
    val note: String = "",
    /** Automatically launch the selected app at the scheduled time (requires Display over other apps on Android 10+). */
    val autoLaunch: Boolean = true,
    /** Seconds the app stays open before returning to Home. 0 = stays open. */
    val autoCloseSeconds: Int = 0
) {
    val isOneTime: Boolean get() = daysOfWeekMask == ONE_TIME_MASK

    fun isDaySelected(day: DayOfWeek): Boolean =
        (daysOfWeekMask and bitForDay(day)) != 0

    fun isActiveOn(date: LocalDate): Boolean {
        val epochDay = date.toEpochDay()
        val start = startDateEpochDay
        val end = endDateEpochDay
        if (isOneTime) {
            return if (start != null) epochDay == start else false
        }
        if (start != null && epochDay < start) return false
        if (end != null && epochDay > end) return false
        return isDaySelected(date.dayOfWeek)
    }

    fun isExpired(today: LocalDate = LocalDate.now()): Boolean {
        val end = endDateEpochDay
        if (isOneTime) {
            val start = startDateEpochDay ?: return false
            return today.toEpochDay() > start
        }
        return end != null && today.toEpochDay() > end
    }

    fun recurrenceLabel(): String = when (daysOfWeekMask) {
        ONE_TIME_MASK -> startDateEpochDay?.let {
            "Once · ${formatEpochDay(it)}"
        } ?: "One-time"
        ALL_DAYS_MASK -> "Every day"
        WEEKDAYS_MASK -> "Weekdays"
        WEEKENDS_MASK -> "Weekends"
        else -> DayOfWeek.entries
            .filter { isDaySelected(it) }
            .joinToString(", ") { shortDayLabel(it) }
            .ifEmpty { "No days selected" }
    }

    fun dateRangeLabel(): String {
        val start = startDateEpochDay?.let { formatEpochDay(it) }
        val end = endDateEpochDay?.let { formatEpochDay(it) }
        return when {
            isOneTime -> start?.let { "On $it" } ?: "Single run"
            start != null && end != null -> "$start – $end"
            end != null -> "Until $end"
            start != null -> "From $start · ongoing"
            else -> "No end date"
        }
    }

    fun formattedTime(use24Hour: Boolean = false): String {
        return if (use24Hour) {
            String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
        } else {
            val displayHour = when {
                hour == 0 -> 12
                hour > 12 -> hour - 12
                else -> hour
            }
            val period = if (hour < 12) "AM" else "PM"
            String.format(Locale.getDefault(), "%d:%02d %s", displayHour, minute, period)
        }
    }

    companion object {
        const val ONE_TIME_MASK = 0
        const val WEEKDAYS_MASK = 31 // bits 0..4 (Mon..Fri)
        const val WEEKENDS_MASK = 96 // bits 5..6 (Sat..Sun)
        const val ALL_DAYS_MASK = 127 // bits 0..6 (Mon..Sun)
        const val DEFAULT_RINGTONE_TITLE = "Default alarm tone"

        private val shortDateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

        fun bitForDay(day: DayOfWeek): Int = 1 shl (day.value - 1)

        fun toggleDay(mask: Int, day: DayOfWeek): Int = mask xor bitForDay(day)

        fun shortDayLabel(day: DayOfWeek): String = when (day) {
            DayOfWeek.MONDAY -> "Mon"
            DayOfWeek.TUESDAY -> "Tue"
            DayOfWeek.WEDNESDAY -> "Wed"
            DayOfWeek.THURSDAY -> "Thu"
            DayOfWeek.FRIDAY -> "Fri"
            DayOfWeek.SATURDAY -> "Sat"
            DayOfWeek.SUNDAY -> "Sun"
        }

        fun initialDayLabel(day: DayOfWeek): String = when (day) {
            DayOfWeek.MONDAY -> "M"
            DayOfWeek.TUESDAY -> "T"
            DayOfWeek.WEDNESDAY -> "W"
            DayOfWeek.THURSDAY -> "T"
            DayOfWeek.FRIDAY -> "F"
            DayOfWeek.SATURDAY -> "S"
            DayOfWeek.SUNDAY -> "S"
        }

        fun formatEpochDay(epochDay: Long): String =
            LocalDate.ofEpochDay(epochDay).format(shortDateFormatter)
    }
}
