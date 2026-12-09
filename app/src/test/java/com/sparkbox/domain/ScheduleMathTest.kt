package com.sparkbox.domain

import java.util.Calendar
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ScheduleMathTest {

    private lateinit var original: TimeZone

    @Before
    fun setUp() {
        original = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(original)
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int = 0): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day, hour, minute, second)
        }.timeInMillis

    @Test
    fun nextHourBeforeTargetIsSameDay() {
        val now = at(2026, 12, 10, 8, 30)
        assertEquals(30 * 60 * 1000L, ScheduleMath.nextHourMillis(9, now))
    }

    @Test
    fun nextHourAfterTargetIsTomorrow() {
        val now = at(2026, 12, 10, 10, 0)
        assertEquals(23 * 60 * 60 * 1000L, ScheduleMath.nextHourMillis(9, now))
    }

    @Test
    fun exactlyAtTargetReturns24Hours() {
        val now = at(2026, 12, 10, 9, 0)
        assertEquals(24 * 60 * 60 * 1000L, ScheduleMath.nextHourMillis(9, now))
    }

    @Test
    fun nextHourUsesMinutesSeconds() {
        val now = at(2026, 12, 10, 8, 59, 30)
        assertEquals(30 * 1000L, ScheduleMath.nextHourMillis(9, now))
    }

    @Test
    fun windowIncludesBothEndpoints() {
        assertTrue(ScheduleMath.isWithinWindow(at(2026, 12, 10, 9, 0), 9, 22))
        assertTrue(ScheduleMath.isWithinWindow(at(2026, 12, 10, 22, 0), 9, 22))
        assertTrue(ScheduleMath.isWithinWindow(at(2026, 12, 10, 15, 30), 9, 22))
    }

    @Test
    fun windowExcludesOutsideHours() {
        assertFalse(ScheduleMath.isWithinWindow(at(2026, 12, 10, 8, 59), 9, 22))
        assertFalse(ScheduleMath.isWithinWindow(at(2026, 12, 10, 22, 1), 9, 22))
    }

    @Test
    fun invalidWindowReturnsFalse() {
        assertFalse(ScheduleMath.isWithinWindow(at(2026, 12, 10, 12, 0), 22, 9))
    }
}
