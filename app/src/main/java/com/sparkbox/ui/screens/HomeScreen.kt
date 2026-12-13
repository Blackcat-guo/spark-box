package com.sparkbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sparkbox.ui.components.IosButton
import com.sparkbox.ui.components.IosListIcon
import com.sparkbox.ui.components.IosListRow
import com.sparkbox.ui.components.IosListSection
import com.sparkbox.ui.components.IosTextButton
import com.sparkbox.ui.components.IosTheme
import com.sparkbox.ui.components.StatusPill
import com.sparkbox.ui.components.StatusTone
import com.sparkbox.ui.theme.IosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 首页：iOS 大标题 + 分组列表。
 *
 * 信息优先级（从上到下）：今天续没续上 → 两个方向各自的状态 → 下次何时跑 →
 * 账号与绑定 → 主操作按钮。原来这里是 Material 的 Card 堆叠，
 * 改成 iOS 的「大标题 + 大留白 + 分组列表」后，一屏能看到的东西更多，
 * 但视觉噪音更少。
 */
@Composable
fun HomeScreen(
    state: HomeState,
    onNowRun: () -> Unit,
    onCheckLogin: () -> Unit,
    onLogin: (Int) -> Unit,
    onBind: () -> Unit
) {
    val palette = IosTheme.colors
    val typography = IosTheme.typography

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        // ---- 今日状态 ----
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                todayLabel(state),
                style = typography.largeTitle.copy(color = todayColor(state))
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "下次执行 " + nextRunText(state.nextRunAt),
                style = typography.subheadline.copy(color = palette.secondaryLabel)
            )
        }

        Spacer(Modifier.height(16.dp))

        // ---- 两个方向 ----
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DirectionTile("A → B", state.todayStatus("A2B"), Modifier.weight(1f))
            DirectionTile("B → A", state.todayStatus("B2A"), Modifier.weight(1f))
        }

        Spacer(Modifier.height(20.dp))

        // ---- 账号 ----
        IosListSection(title = "账号") {
            for (slot in listOf(0, 1)) {
                val row = state.accounts.firstOrNull { it.slot == slot }
                val label = if (slot == 0) "A" else "B"
                IosListRow(
                    label = "账号 " + label + if (row?.nickname.isNullOrBlank()) "" else " · " + row!!.nickname,
                    subtitle = when {
                        row == null -> "未登录，点击登录"
                        row.loggedIn -> "已登录 · 会话正常"
                        row.needLogin -> "需重新登录，点击处理"
                        else -> "未登录，点击登录"
                    },
                    subtitleColor = if (row?.needLogin == true) palette.systemRed else null,
                    leading = {
                        IosListIcon(
                            label,
                            tint = if (slot == 0) palette.systemBlue else palette.systemPurple
                        )
                    },
                    chevron = true,
                    onClick = { onLogin(slot) },
                    trailing = {
                        StatusPill(
                            if (row?.loggedIn == true) "在线" else "未登录",
                            if (row?.loggedIn == true) StatusTone.Success else StatusTone.Warning
                        )
                    }
                )
            }
        }

        // ---- 绑定 ----
        IosListSection(
            title = "绑定关系",
            footer = if (state.binding == null) "绑定后由 A 与 B 两个会话互相发送，保持火花不断。" else null
        ) {
            if (state.binding == null) {
                IosListRow(
                    label = "尚未绑定对方会话",
                    leading = { IosListIcon("🔗", tint = palette.systemOrange) },
                    chevron = true,
                    showDivider = false,
                    onClick = onBind
                )
            } else {
                IosListRow(
                    label = "A → " + state.binding.targetNameA,
                    leading = { IosListIcon("A", tint = palette.systemBlue) },
                    trailing = { StatusPill("已绑定", StatusTone.Success) }
                )
                IosListRow(
                    label = "B → " + state.binding.targetNameB,
                    leading = { IosListIcon("B", tint = palette.systemPurple) },
                    showDivider = false,
                    trailing = { StatusPill("已绑定", StatusTone.Success) }
                )
            }
        }

        if (state.message.isNotBlank()) {
            Text(
                state.message,
                Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                style = typography.footnote.copy(color = palette.secondaryLabel)
            )
        }

        Spacer(Modifier.height(24.dp))

        // ---- 主操作 ----
        Column(Modifier.padding(horizontal = 16.dp)) {
            IosButton(
                text = "立即续火花",
                onClick = onNowRun,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.running,
                loading = state.running
            )
            Spacer(Modifier.height(8.dp))
            IosTextButton(
                text = "检查登录状态",
                onClick = onCheckLogin,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.running
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}

/** 方向状态小卡片：标题 + 状态胶囊，底色跟随状态。 */
@Composable
private fun DirectionTile(title: String, status: String?, modifier: Modifier = Modifier) {
    val palette = IosTheme.colors
    val typography = IosTheme.typography
    Column(
        modifier
            .background(
                color = palette.secondarySystemGroupedBackground,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(16.dp)
    ) {
        Text(title, style = typography.subheadline.copy(color = palette.secondaryLabel))
        Spacer(Modifier.height(8.dp))
        Text(
            statusText(status),
            style = typography.title3.copy(color = toneFor(status))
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

private fun toneFor(status: String?): Color = when (status) {
    "SUCCESS" -> IosColors.Success
    "NEED_LOGIN", "LIMIT", "FAILED" -> IosColors.Danger
    null -> IosColors.Warning
    else -> IosColors.Warning
}

private fun statusText(status: String?): String =
    if (status == null) "待续" else RecordModel.statusLabel(status)

private fun nextRunText(nextRunAt: Long): String {
    if (nextRunAt <= 0) return "未设置"
    return SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(nextRunAt))
}
