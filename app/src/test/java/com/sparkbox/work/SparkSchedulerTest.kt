package com.sparkbox.work

import com.sparkbox.domain.ScheduleMath
import org.junit.Assert.assertEquals
import org.junit.Test

class SparkSchedulerTest {

    private val now = 1_766_000_000_000L

    @Test
    fun uniqueWorkNames() {
        assertEquals("daily_spark", SparkScheduler.UNIQUE_DAILY)
        assertEquals("daily_spark_retry", SparkScheduler.UNIQUE_RETRY)
        assertEquals("daily_spark_reminder", SparkScheduler.UNIQUE_REMINDER)
    }

    @Test
    fun dailyDelayMatchesScheduleMath() {
        assertEquals(
            ScheduleMath.nextHourMillis(9, now),
            SparkScheduler.dailyInitialDelayMs(9, now)
        )
    }

    @Test
    fun reminderUses20OClock() {
        assertEquals(20, SparkScheduler.REMINDER_HOUR)
        assertEquals(
            ScheduleMath.nextHourMillis(20, now),
            SparkScheduler.reminderInitialDelayMs(now)
        )
    }

    @Test
    fun retryDelayIsClampedAtZero() {
        assertEquals(0L, SparkScheduler.retryDelayMs(-5L))
        assertEquals(5_000L, SparkScheduler.retryDelayMs(5_000L))
    }
}
