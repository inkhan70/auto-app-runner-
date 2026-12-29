package com.example.smartappscheduler.scheduler

import com.example.smartappscheduler.data.ScheduleEntity
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object ScheduleCalculator {

    /**
     * Computes the next valid trigger timestamp (epoch millis) strictly after [nowMillis],
     * honoring daysOfWeekMask, startDateEpochDay, and inclusive endDateEpochDay.
     * Returns null if the schedule is disabled, expired, or has no matching future date.
     */
    fun nextTriggerMillis(
        schedule: ScheduleEntity,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (!schedule.enabled) return null

        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val today = now.toLocalDate()
        val targetTime = LocalTime.of(schedule.hour.coerceIn(0, 23), schedule.minute.coerceIn(0, 59))

        // One-time schedule
        if (schedule.isOneTime) {
            val targetDate = schedule.startDateEpochDay?.let { LocalDate.ofEpochDay(it) } ?: run {
                val candidateToday = ZonedDateTime.of(today, targetTime, zoneId)
                if (candidateToday.toInstant().toEpochMilli() > nowMillis) today else today.plusDays(1)
            }
            val trigger = ZonedDateTime.of(targetDate, targetTime, zoneId)
            val triggerMillis = trigger.toInstant().toEpochMilli()
            return if (triggerMillis > nowMillis) triggerMillis else null
        }

        // Recurring schedule must have at least one day selected
        if (schedule.daysOfWeekMask == 0) return null

        val startDate = schedule.startDateEpochDay?.let { LocalDate.ofEpochDay(it) }
        val endDate = schedule.endDateEpochDay?.let { LocalDate.ofEpochDay(it) }

        val firstSearchDate = if (startDate != null && startDate.isAfter(today)) startDate else today
        if (endDate != null && firstSearchDate.isAfter(endDate)) return null

        // Search up to 8 days ahead from firstSearchDate (covers every possible day-of-week mask)
        for (offset in 0L..7L) {
            val candidateDate = firstSearchDate.plusDays(offset)
            if (endDate != null && candidateDate.isAfter(endDate)) return null
            if (!schedule.isDaySelected(candidateDate.dayOfWeek)) continue

            val candidate = ZonedDateTime.of(candidateDate, targetTime, zoneId)
            val candidateMillis = candidate.toInstant().toEpochMilli()
            if (candidateMillis > nowMillis) {
                return candidateMillis
            }
        }
        return null
    }

    /**
     * Checks whether a schedule is allowed to trigger right now on [nowMillis].
     */
    fun isAllowedOnDate(
        schedule: ScheduleEntity,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (!schedule.enabled) return false
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val epochDay = today.toEpochDay()
        val start = schedule.startDateEpochDay
        val end = schedule.endDateEpochDay
        if (schedule.isOneTime) {
            return start == null || epochDay == start
        }
        if (start != null && epochDay < start) return false
        if (end != null && epochDay > end) return false
        return schedule.isDaySelected(today.dayOfWeek)
    }

    /**
     * Human-friendly relative countdown label (e.g., "in 2h 15m", "in 45s", "in 3d").
     */
    fun formatCountdown(triggerAtMillis: Long?, nowMillis: Long = System.currentTimeMillis()): String {
        if (triggerAtMillis == null) return "No upcoming run"
        val diff = triggerAtMillis - nowMillis
        if (diff <= 0) return "Starting now"

        val totalMinutes = TimeUnit.MILLISECONDS.toMinutes(diff)
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val minutes = totalMinutes % 60

        return when {
            days > 0 && hours > 0 -> "in ${days}d ${hours}h"
            days > 0 -> "in ${days}d"
            hours > 0 && minutes > 0 -> "in ${hours}h ${minutes}m"
            hours > 0 -> "in ${hours}h"
            minutes > 0 -> "in ${minutes}m"
            else -> "in <1m"
        }
    }
}
