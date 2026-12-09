package com.sparkbox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkbox.data.SendLog
import com.sparkbox.ui.components.StatusPill
import com.sparkbox.ui.components.StatusTone
import com.sparkbox.ui.theme.IosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val FILTERS = listOf(
    null to "全部",
    "SUCCESS" to "成功",
    "PENDING" to "待确认",
    "FAILED" to "失败",
    "NEED_LOGIN" to "需登录",
    "LIMIT" to "限流"
)

@Composable
fun RecordsScreen(logs: List<SendLog>, onExport: (String) -> Unit) {
    var filter by remember { mutableStateOf<String?>(null) }
    val filtered = RecordModel.filter(logs, filter)
    val groups = RecordModel.groups(filtered)

    Column(Modifier.fillMaxSize()) {
        LazyRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(FILTERS) { pair ->
                FilterChip(
                    selected = filter == pair.first,
                    onClick = { filter = pair.first },
                    label = { Text(pair.second) }
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("共 " + filtered.size + " 条", Modifier.weight(1f), color = Color.Gray, fontSize = 13.sp)
            TextButton(onClick = { onExport(RecordModel.exportText(filtered)) }) { Text("导出") }
        }
        HorizontalDivider(color = Color(0xFFE5E5EA))
        LazyColumn(Modifier.weight(1f)) {
            if (groups.isEmpty()) {
                item {
                    Text(
                        "暂无记录",
                        Modifier.fillMaxWidth().padding(32.dp),
                        color = Color.Gray,
                        fontSize = 14.sp
                    )
                }
            }
            groups.forEach { group ->
                item(key = "day-" + group.day) {
                    Text(
                        group.day,
                        Modifier.padding(start = 16.dp, top = 16.dp, bottom = 6.dp),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Gray
                    )
                }
                items(group.logs, key = { it.id.toString() + "-" + it.createdAt }) { log ->
                    RecordRow(log)
                    HorizontalDivider(color = Color(0xFFE5E5EA))
                }
            }
        }
    }
}

@Composable
private fun RecordRow(log: SendLog) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                RecordModel.directionLabel(log.direction) + " · " + log.targetName,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            if (log.message.isNotBlank()) {
                Text(
                    log.message.take(50),
                    fontSize = 13.sp,
                    color = Color.Gray,
                    maxLines = 1
                )
            }
            Text(
                SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(log.createdAt)),
                fontSize = 11.sp,
                color = Color.Gray
            )
        }
        StatusPill(RecordModel.statusLabel(log.status), statusTone(log.status))
    }
}

private fun statusTone(status: String): StatusTone = when (status) {
    "SUCCESS" -> StatusTone.Success
    "PENDING", "SKIPPED" -> StatusTone.Warning
    "FAILED", "NEED_LOGIN", "LIMIT" -> StatusTone.Danger
    else -> StatusTone.Muted
}
