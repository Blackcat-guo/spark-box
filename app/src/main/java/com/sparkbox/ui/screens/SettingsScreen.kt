package com.sparkbox.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sparkbox.domain.RiskMode
import com.sparkbox.domain.RiskPolicy
import com.sparkbox.ui.components.IosListIcon
import com.sparkbox.ui.components.IosListRow
import com.sparkbox.ui.components.IosListSection
import com.sparkbox.ui.components.IosRowValue
import com.sparkbox.ui.components.IosSegmentedControl
import com.sparkbox.ui.components.IosSwitch
import com.sparkbox.ui.theme.IosTheme
import java.util.Locale

/**
 * 设置页：iOS 分组列表样式。
 *
 * 风控模式的说明文字全部由 [RiskPolicy] 当前参数生成，
 * 这样「界面上写的规则」和「真正执行的规则」不可能对不上。
 */
@Composable
fun SettingsScreen(
    state: HomeState,
    onScheduleHour: (Int) -> Unit,
    onRetryEnabled: (Boolean) -> Unit,
    onRandomDelay: (Int) -> Unit,
    onRiskMode: (RiskMode) -> Unit,
    onTemplatesManage: () -> Unit,
    onFriends: () -> Unit,
    onBackup: () -> Unit,
    onDiagnostics: () -> Unit,
    onRisk: () -> Unit
) {
    val palette = IosTheme.colors
    val params = RiskPolicy.paramsFor(state.riskMode)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Spacer(Modifier.height(16.dp))

        IosListSection(title = "发送计划") {
            IosListRow(
                label = "执行时刻",
                leading = { IosListIcon("⏰", tint = palette.systemOrange) },
                trailing = {
                    Stepper(
                        text = String.format(Locale.CHINA, "%02d:00", state.scheduleHour),
                        onMinus = { onScheduleHour((state.scheduleHour + 23) % 24) },
                        onPlus = { onScheduleHour((state.scheduleHour + 1) % 24) }
                    )
                }
            )
            IosListRow(
                label = "失败后补发",
                subtitle = if (state.riskMode == RiskMode.CONSERVATIVE) {
                    "保守模式下即使开启也不补发"
                } else {
                    "平衡模式下窗口内补发一次"
                },
                leading = { IosListIcon("🔁", tint = palette.systemGreen) },
                trailing = { IosSwitch(state.retryEnabled, onRetryEnabled) }
            )
            IosListRow(
                label = "随机等待上限",
                subtitle = "只能收紧模式默认值，不会放大",
                leading = { IosListIcon("🎲", tint = palette.systemPurple) },
                showDivider = false,
                trailing = {
                    Stepper(
                        text = state.randomDelayMax.toString() + " 秒",
                        onMinus = { onRandomDelay(state.randomDelayMax - 30) },
                        onPlus = { onRandomDelay(state.randomDelayMax + 30) }
                    )
                }
            )
        }

        IosListSection(
            title = "风控模式",
            footer = modeFooter(params)
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                IosSegmentedControl(
                    options = listOf(RiskMode.CONSERVATIVE, RiskMode.BALANCED),
                    selected = state.riskMode,
                    onSelect = onRiskMode,
                    modifier = Modifier.fillMaxWidth(),
                    label = { modeName(it) }
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = modeNote(state.riskMode),
                    style = IosTheme.typography.footnote.copy(color = palette.secondaryLabel)
                )
            }
        }

        IosListSection(
            title = "好友续火花",
            footer = "可以只给一位好友续，也可以 A、B 各配各的。配了好友后按好友发送，\u0027配置了哪些就发哪些\u0027。".replace("\\u0027", "'")
        ) {
            IosListRow(
                label = "已选好友",
                leading = { IosListIcon("👥", tint = palette.systemPink) },
                chevron = true,
                showDivider = false,
                onClick = onFriends,
                trailing = {
                    IosRowValue(
                        if (state.friends.isEmpty()) "未配置" else state.friends.size.toString() + " 位"
                    )
                }
            )
        }

        IosListSection(title = "消息模板") {
            IosListRow(
                label = "已配置模板",
                leading = { IosListIcon("💬", tint = palette.systemBlue) },
                chevron = true,
                onClick = onTemplatesManage,
                trailing = { IosRowValue(state.templates.size.toString() + " 条") }
            )
        }

        IosListSection(title = "数据与安全") {
            IosListRow(
                label = "加密备份",
                subtitle = "导出 / 导入，全程 AES-GCM",
                leading = { IosListIcon("🔐", tint = palette.systemIndigo) },
                chevron = true,
                onClick = onBackup
            )
            IosListRow(
                label = "诊断与自检",
                subtitle = "会话状态、发送台账、脱敏日志",
                leading = { IosListIcon("🩺", tint = palette.systemTeal) },
                chevron = true,
                showDivider = false,
                onClick = onDiagnostics
            )
        }

        IosListSection(title = "风险与合规", footer = RISK_TEXT) {
            IosListRow(
                label = "我已了解风险",
                leading = { IosListIcon("⚠️", tint = palette.systemRed) },
                showDivider = false,
                chevron = true,
                onClick = onRisk
            )
        }

        Text(
            "火花盒 SparkBox v0.2.0",
            Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            style = IosTheme.typography.footnote.copy(color = palette.tertiaryLabel)
        )

        Spacer(Modifier.height(16.dp))
    }
}

/** iOS 风格步进器：−  值  + */
@Composable
private fun Stepper(text: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val palette = IosTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onMinus) { Text("−") }
        Text(
            text,
            style = IosTheme.typography.body.copy(
                color = palette.label,
                fontWeight = FontWeight.SemiBold
            )
        )
        TextButton(onClick = onPlus) { Text("+") }
    }
}

private fun modeName(mode: RiskMode): String = when (mode) {
    RiskMode.CONSERVATIVE -> "保守"
    RiskMode.BALANCED -> "平衡"
}

private fun modeNote(mode: RiskMode): String = when (mode) {
    RiskMode.CONSERVATIVE ->
        "宁可偶尔没续上，也不冒封号风险。发送时间更集中、抖动更长、当天不补发。"
    RiskMode.BALANCED ->
        "优先保证每天续上，接受稍高的风控暴露。时间窗更宽、允许窗口内补发一次。"
}

/** 说明文字由真实参数生成，避免「文档一套、代码一套」。 */
private fun modeFooter(params: com.sparkbox.domain.RiskParams): String {
    val window = String.format(
        Locale.CHINA,
        "%02d:00–%02d:00",
        params.windowStart,
        params.windowEnd
    )
    val interval = (params.minIntervalMs / HOUR_MS).toString() + " 小时"
    val jitter = if (params.jitterMaxMs >= 60_000L) {
        (params.jitterMaxMs / 60_000L).toString() + " 分钟"
    } else {
        (params.jitterMaxMs / 1_000L).toString() + " 秒"
    }
    val retry = if (params.retryLimit > 0) {
        "失败可在窗口内补发 " + params.retryLimit + " 次"
    } else {
        "当天不补发"
    }
    return "只在 $window 内发送；同账号同方向间隔 ≥ $interval；" +
        "每天上限 ${params.dailyLimit} 条；每次发送前随机等待 0–$jitter；$retry。"
}

private const val HOUR_MS = 3_600_000L

private const val RISK_TEXT =
    "抖音用户协议不支持自动化操作，可能触发验证、限流、功能限制或封号。" +
        "请只登录你本人或已获得明确授权的账号。遇到验证码、滑块或安全验证时，" +
        "App 会立即停止并通知你，不会识别、模拟或绕过。"
