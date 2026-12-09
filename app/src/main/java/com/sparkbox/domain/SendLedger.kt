package com.sparkbox.domain

import com.sparkbox.data.SendLog

/** 发送方向。 */
enum class Direction(val value: String) {
    A2B("A2B"),
    B2A("B2A")
}

/** 发送结果。PENDING 表示回显不明，当天不再自动重发。 */
enum class SendStatus { SUCCESS, PENDING, FAILED, NEED_LOGIN, LIMIT }

/** 台账判定：同一方向当天成功或待定时阻断，失败则按最小间隔决定是否补发。 */
object SendLedger {

    fun latestStatus(logs: List<SendLog>, day: String, direction: Direction): SendStatus? =
        logs.asSequence()
            .filter { it.day == day && it.direction == direction.value }
            .maxByOrNull { it.createdAt }
            ?.let { statusOf(it.status) }

    fun statusOf(raw: String): SendStatus? =
        SendStatus.values().firstOrNull { it.name == raw }

    fun isBlocked(status: SendStatus?): Boolean =
        status == SendStatus.SUCCESS || status == SendStatus.PENDING

    fun shouldSend(lastLog: SendLog?, now: Long, minIntervalMs: Long, day: String): Boolean {
        if (lastLog == null) return true
        if (lastLog.day == day && isBlocked(statusOf(lastLog.status))) return false
        if (minIntervalMs > 0 && now - lastLog.createdAt < minIntervalMs) return false
        return true
    }
}
