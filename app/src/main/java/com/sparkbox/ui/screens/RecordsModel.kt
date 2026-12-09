package com.sparkbox.ui.screens

import com.sparkbox.data.SendLog

/** 记录页的纯函数：按日分组、状态筛选、导出文本。 */
object RecordModel {

    data class DayGroup(val day: String, val logs: List<SendLog>)

    fun groups(logs: List<SendLog>): List<DayGroup> =
        logs.groupBy { it.day }
            .map { (day, items) -> DayGroup(day, items.sortedByDescending { it.createdAt }) }
            .sortedByDescending { it.day }

    fun filter(logs: List<SendLog>, status: String?): List<SendLog> =
        if (status == null) logs else logs.filter { it.status == status }

    fun exportText(logs: List<SendLog>): String {
        val body = logs.sortedBy { it.createdAt }.map { log ->
            listOf(
                log.day,
                directionLabel(log.direction),
                statusLabel(log.status),
                log.targetName,
                log.message.take(50)
            ).joinToString(" ")
        }
        return (listOf("火花盒发送记录（共 " + logs.size + " 条）") + body).joinToString("\n")
    }

    fun statusLabel(status: String): String = when (status) {
        "SUCCESS" -> "成功"
        "PENDING" -> "待确认"
        "FAILED" -> "失败"
        "NEED_LOGIN" -> "需登录"
        "LIMIT" -> "限流"
        "SKIPPED" -> "已跳过"
        else -> status
    }

    fun directionLabel(direction: String): String = when (direction) {
        "A2B" -> "A→B"
        "B2A" -> "B→A"
        else -> direction
    }
}
