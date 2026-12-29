package com.example.smartappscheduler

import com.example.smartappscheduler.scheduler.AutoCloseRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoCloseRulesTest {
    @Test
    fun `accepts whole minutes from 1 to 180 only`() {
        assertEquals(1, AutoCloseRules.parseMinutes("1"))
        assertEquals(180, AutoCloseRules.parseMinutes(" 180 "))
        listOf("0", "181", "-2", "1.5", "", "abc").forEach { assertNull(AutoCloseRules.parseMinutes(it)) }
    }

    @Test
    fun `close time follows the chosen duration`() {
        assertEquals(61_000L, AutoCloseRules.closeAt(1_000L, 60))
        assertEquals(121_000L, AutoCloseRules.closeAt(1_000L, 120))
        assertNull(AutoCloseRules.closeAt(1_000L, 0))
        assertNull(AutoCloseRules.closeAt(1_000L, -1))
    }

    @Test
    fun `countdown label rounds up and never goes negative`() {
        assertEquals("2:00", AutoCloseRules.remainingLabel(120_000L, 0L))
        assertEquals("0:01", AutoCloseRules.remainingLabel(1_000L, 500L))
        assertEquals("0:00", AutoCloseRules.remainingLabel(1_000L, 9_000L))
    }

    @Test
    fun `early timer is ignored after time was added`() {
        assertFalse(AutoCloseRules.isDue(closeAtMillis = 120_000L, nowMillis = 60_000L))
        assertTrue(AutoCloseRules.isDue(closeAtMillis = 120_000L, nowMillis = 120_000L))
    }

    @Test
    fun `home is not pressed when user already moved on`() {
        assertTrue(AutoCloseRules.shouldPressHome("a.app", "a.app"))
        assertTrue(AutoCloseRules.shouldPressHome("a.app", null))
        assertFalse(AutoCloseRules.shouldPressHome("a.app", "other.app"))
    }

    @Test
    fun `timer left over from long ago is dropped`() {
        assertFalse(AutoCloseRules.isStale(0L, 60_000L))
        assertTrue(AutoCloseRules.isStale(0L, 600_000L))
    }
}
