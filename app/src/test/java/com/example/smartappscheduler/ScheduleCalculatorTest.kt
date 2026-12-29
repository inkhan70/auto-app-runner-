package com.example.smartappscheduler

import com.example.smartappscheduler.data.ScheduleEntity
import com.example.smartappscheduler.scheduler.ScheduleCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleCalculatorTest {
    private val zone = ZoneId.of("UTC")

    @Test
    fun `weekdays schedule skips weekend`() {
        // Friday 2026-12-25 10:00 UTC -> next run should be Monday 2026-12-28 08:30 UTC
        val now = ZonedDateTime.of(2026, 12, 25, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        val schedule = ScheduleEntity(
            appName = "Calendar",
            packageName = "com.android.calendar",
            hour = 8,
            minute = 30,
            daysOfWeekMask = ScheduleEntity.WEEKDAYS_MASK
        )
        val next = ScheduleCalculator.nextTriggerMillis(schedule, now, zone)
        assertNotNull(next)
        val expected = ZonedDateTime.of(2026, 12, 28, 8, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, next)
    }

    @Test
    fun `end date stops schedule from firing after limit`() {
        val now = ZonedDateTime.of(2026, 12, 30, 12, 0, 0, 0, zone).toInstant().toEpochMilli()
        val endDay = LocalDate.of(2026, 12, 30).toEpochDay()
        val schedule = ScheduleEntity(
            appName = "Mail",
            packageName = "com.android.mail",
            hour = 9,
            minute = 0,
            daysOfWeekMask = ScheduleEntity.ALL_DAYS_MASK,
            endDateEpochDay = endDay
        )
        val next = ScheduleCalculator.nextTriggerMillis(schedule, now, zone)
        assertNull(next)
        assertTrue(schedule.isExpired(LocalDate.of(2026, 12, 31)))
        assertFalse(schedule.isExpired(LocalDate.of(2026, 12, 30)))
    }

    @Test
    fun `start date delays first run until chosen date`() {
        val now = ZonedDateTime.of(2026, 12, 28, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        val start = LocalDate.of(2026, 12, 31).toEpochDay()
        val schedule = ScheduleEntity(
            appName = "Notes",
            packageName = "com.android.notes",
            hour = 8,
            minute = 0,
            daysOfWeekMask = ScheduleEntity.ALL_DAYS_MASK,
            startDateEpochDay = start
        )
        val next = ScheduleCalculator.nextTriggerMillis(schedule, now, zone)
        val expected = ZonedDateTime.of(2026, 12, 31, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, next)
    }

    @Test
    fun `one time schedule runs once and expires after`() {
        val targetDate = LocalDate.of(2026, 12, 29)
        val nowBefore = ZonedDateTime.of(2026, 12, 28, 12, 0, 0, 0, zone).toInstant().toEpochMilli()
        val nowAfter = ZonedDateTime.of(2026, 12, 29, 15, 0, 0, 0, zone).toInstant().toEpochMilli()
        val schedule = ScheduleEntity(
            appName = "Maps",
            packageName = "com.google.android.apps.maps",
            hour = 14,
            minute = 0,
            daysOfWeekMask = ScheduleEntity.ONE_TIME_MASK,
            startDateEpochDay = targetDate.toEpochDay()
        )
        assertTrue(schedule.isActiveOn(targetDate))
        assertFalse(schedule.isActiveOn(targetDate.plusDays(1)))
        assertNotNull(ScheduleCalculator.nextTriggerMillis(schedule, nowBefore, zone))
        assertNull(ScheduleCalculator.nextTriggerMillis(schedule, nowAfter, zone))
    }

    @Test
    fun `day bitmask toggling works accurately`() {
        val mask = ScheduleEntity.toggleDay(0, DayOfWeek.WEDNESDAY)
        val schedule = ScheduleEntity(
            appName = "Test",
            packageName = "com.test",
            hour = 7,
            minute = 0,
            daysOfWeekMask = mask
        )
        assertTrue(schedule.isDaySelected(DayOfWeek.WEDNESDAY))
        assertFalse(schedule.isDaySelected(DayOfWeek.THURSDAY))
        assertEquals("Wed", schedule.recurrenceLabel())
    }
}
