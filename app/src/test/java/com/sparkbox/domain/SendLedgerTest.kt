package com.sparkbox.domain

import com.sparkbox.data.SendLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SendLedgerTest {

    private fun log(
        day: String = "2026-12-10",
        direction: String = "A2B",
        status: String = "SUCCESS",
        createdAt: Long = 1_000L
    ) = SendLog(
        day = day,
        accountId = 1,
        direction = direction,
        targetName = "对方",
        message = "早安",
        status = status,
        evidence = "",
        durationMs = 100,
        createdAt = createdAt
    )

    @Test
    fun noLogsReturnsNull() {
        assertNull(SendLedger.latestStatus(emptyList(), "2026-12-10", Direction.A2B))
    }

    @Test
    fun singleLogReturnsStatus() {
        val logs = listOf(log(status = "PENDING"))
        assertEquals(SendStatus.PENDING, SendLedger.latestStatus(logs, "2026-12-10", Direction.A2B))
    }

    @Test
    fun latestByCreatedAtWins() {
        val logs = listOf(
            log(status = "FAILED", createdAt = 1_000L),
            log(status = "SUCCESS", createdAt = 2_000L),
            log(status = "LIMIT", createdAt = 3_000L)
        )
        assertEquals(SendStatus.LIMIT, SendLedger.latestStatus(logs, "2026-12-10", Direction.A2B))
    }

    @Test
    fun filtersByDayAndDirection() {
        val logs = listOf(
            log(day = "2026-12-09", status = "SUCCESS", createdAt = 5_000L),
            log(direction = "B2A", status = "FAILED", createdAt = 6_000L)
        )
        assertNull(SendLedger.latestStatus(logs, "2026-12-10", Direction.A2B))
    }

    @Test
    fun successAndPendingBlock() {
        assertTrue(SendLedger.isBlocked(SendStatus.SUCCESS))
        assertTrue(SendLedger.isBlocked(SendStatus.PENDING))
        assertFalse(SendLedger.isBlocked(SendStatus.FAILED))
        assertFalse(SendLedger.isBlocked(SendStatus.NEED_LOGIN))
        assertFalse(SendLedger.isBlocked(SendStatus.LIMIT))
        assertFalse(SendLedger.isBlocked(null))
    }

    @Test
    fun shouldSendWhenNoLog() {
        assertTrue(SendLedger.shouldSend(null, now = 10_000L, minIntervalMs = 60_000L, day = "2026-12-10"))
    }

    @Test
    fun sameDaySuccessBlocks() {
        val last = log(status = "SUCCESS", createdAt = 1_000L)
        assertFalse(SendLedger.shouldSend(last, now = 100_000L, minIntervalMs = 0L, day = "2026-12-10"))
    }

    @Test
    fun failedWithinIntervalDoesNotSend() {
        val last = log(status = "FAILED", createdAt = 1_000L)
        assertFalse(SendLedger.shouldSend(last, now = 30_000L, minIntervalMs = 60_000L, day = "2026-12-10"))
    }

    @Test
    fun failedAfterIntervalCanSend() {
        val last = log(status = "FAILED", createdAt = 1_000L)
        assertTrue(SendLedger.shouldSend(last, now = 62_000L, minIntervalMs = 60_000L, day = "2026-12-10"))
    }

    @Test
    fun previousDayFailureDoesNotBlockToday() {
        val last = log(day = "2026-12-09", status = "FAILED", createdAt = 1_000L)
        assertTrue(SendLedger.shouldSend(last, now = 200_000L, minIntervalMs = 60_000L, day = "2026-12-10"))
    }
}
