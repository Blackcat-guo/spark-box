package com.sparkbox.ui

import com.sparkbox.data.SendLog
import com.sparkbox.ui.screens.RecordModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordViewModelTest {

    private fun log(
        day: String = "2026-12-10",
        status: String = "SUCCESS",
        createdAt: Long = 1_000L,
        direction: String = "A2B",
        message: String = "早安"
    ): SendLog = SendLog(
        day = day,
        accountId = 1,
        direction = direction,
        targetName = "对方",
        message = message,
        status = status,
        evidence = "",
        durationMs = 100,
        createdAt = createdAt
    )

    @Test
    fun groupsByDayNewestFirst() {
        val logs = listOf(
            log(day = "2026-12-09", createdAt = 100L),
            log(day = "2026-12-10", createdAt = 200L),
            log(day = "2026-12-10", createdAt = 300L)
        )
        val groups = RecordModel.groups(logs)
        assertEquals(2, groups.size)
        assertEquals("2026-12-10", groups[0].day)
        assertEquals(2, groups[0].logs.size)
        assertEquals(300L, groups[0].logs[0].createdAt)
        assertEquals("2026-12-09", groups[1].day)
    }

    @Test
    fun filtersByStatus() {
        val logs = listOf(log(status = "SUCCESS"), log(status = "FAILED"), log(status = "SUCCESS"))
        assertEquals(2, RecordModel.filter(logs, "SUCCESS").size)
        assertEquals(1, RecordModel.filter(logs, "FAILED").size)
        assertEquals(3, RecordModel.filter(logs, null).size)
    }

    @Test
    fun exportTextContainsRecordsAndNoSecrets() {
        val logs = listOf(
            log(day = "2026-12-10", status = "SUCCESS", message = "早安"),
            log(day = "2026-12-10", status = "FAILED", direction = "B2A", message = "晚安")
        )
        val text = RecordModel.exportText(logs)
        assertTrue(text.contains("火花盒发送记录"))
        assertTrue(text.contains("成功"))
        assertTrue(text.contains("A→B"))
        assertTrue(text.contains("B→A"))
        assertFalse(text.contains("Cookie"))
        assertFalse(text.contains("sessionid"))
        assertFalse(text.contains("sid_guard"))
    }

    @Test
    fun labelsMapToChinese() {
        assertEquals("需登录", RecordModel.statusLabel("NEED_LOGIN"))
        assertEquals("限流", RecordModel.statusLabel("LIMIT"))
        assertEquals("A→B", RecordModel.directionLabel("A2B"))
        assertEquals("B→A", RecordModel.directionLabel("B2A"))
    }
}
