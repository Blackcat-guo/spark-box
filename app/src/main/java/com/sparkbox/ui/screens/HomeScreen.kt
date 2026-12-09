package com.sparkbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkbox.ui.components.IosRow
import com.sparkbox.ui.components.SectionCard
import com.sparkbox.ui.components.StatusPill
import com.sparkbox.ui.components.StatusTone
import com.sparkbox.ui.theme.IosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    state: HomeState,
    onNowRun: () -> Unit,
    onCheckLogin: () -> Unit,
    onLogin: (Int) -> Unit,
    onBind: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        SectionCard {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    todayLabel(state),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = todayColor(state)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "A→B " + statusText(state.todayStatus("A2B")) +
                        "    B→A " + statusText(state.todayStatus("B2A")),
                    fontSize = 14.sp,
                    color = Color.Gray
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "下次执行 " + nextRunText(state.nextRunAt),
                    fontSize = 13.sp,
                    color = Color.Gray
                )
            }
        }

        SectionCard("账号") {
            Column {
                for (slot in listOf(0, 1)) {
                    val row = state.accounts.firstOrNull { it.slot == slot }
                    AccountRowView(slot, row, onLogin)
                    if (slot == 0) HorizontalDivider(color = Color(0xFFE5E5EA))
                }
            }
        }

        SectionCard("绑定关系") {
            if (state.binding == null) {
                IosRow("尚未绑定对方会话") {
                    TextButton(onClick = onBind) { Text("去绑定") }
                }
            } else {
                IosRow("A → " + state.binding.targetNameA) {
                    StatusPill("已绑定", StatusTone.Success)
                }
                IosRow("B → " + state.binding.targetNameB) {
                    StatusPill("已绑定", StatusTone.Success)
                }
            }
        }

        if (state.message.isNotBlank()) {
            Text(
                state.message,
                modifier = Modifier.padding(16.dp),
                fontSize = 13.sp,
                color = Color.Gray
            )
        }

        Spacer(Modifier.weight(1f))

        Button(
            onClick = onNowRun,
            enabled = !state.running,
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(50.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(if (state.running) "正在执行…" else "立即续火花", fontSize = 17.sp)
        }
        TextButton(
            onClick = onCheckLogin,
            enabled = !state.running,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        ) {
            Text("检查登录状态")
        }
    }
}

@Composable
private fun AccountRowView(slot: Int, row: AccountRow?, onLogin: (Int) -> Unit) {
    val label = if (slot == 0) "A" else "B"
    Row(
        Modifier.fillMaxWidth().clickable { onLogin(slot) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(44.dp)
                .background(IosColors.Accent.copy(alpha = 0.12f), RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(label, color = IosColors.Accent, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val nickname = row?.nickname.orEmpty()
            Text(
                "账号 " + label + if (nickname.isBlank()) "" else " · " + nickname,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                when {
                    row?.loggedIn == true -> "已登录"
                    row?.needLogin == true -> "需重新登录，点击处理"
                    else -> "未登录，点击登录"
                },
                fontSize = 13.sp,
                color = if (row?.needLogin == true) IosColors.Danger else Color.Gray
            )
        }
        StatusPill(
            if (row?.loggedIn == true) "在线" else "未登录",
            if (row?.loggedIn == true) StatusTone.Success else StatusTone.Warning
        )
    }
}

private fun todayLabel(state: HomeState): String {
    val a = state.todayStatus("A2B")
    val b = state.todayStatus("B2A")
    if (a == "SUCCESS" && b == "SUCCESS") return "今日火花已续"
    if (a == "NEED_LOGIN" || b == "NEED_LOGIN") return "需要重新登录"
    if (a == "LIMIT" || b == "LIMIT") return "触发限流，今日暂停"
    return "今日待续"
}

private fun todayColor(state: HomeState): Color {
    val a = state.todayStatus("A2B")
    val b = state.todayStatus("B2A")
    if (a == "SUCCESS" && b == "SUCCESS") return IosColors.Success
    if (a == "NEED_LOGIN" || b == "NEED_LOGIN" || a == "LIMIT" || b == "LIMIT") {
        return IosColors.Danger
    }
    return IosColors.Warning
}

private fun statusText(status: String?): String =
    if (status == null) "待续" else RecordModel.statusLabel(status)

private fun nextRunText(nextRunAt: Long): String {
    if (nextRunAt <= 0) return "未设置"
    return SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(nextRunAt))
}
