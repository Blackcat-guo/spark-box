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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.sparkbox.ui.components.IosRow
import com.sparkbox.ui.components.IosSwitch
import com.sparkbox.ui.components.SectionCard
import java.util.Locale

@Composable
fun SettingsScreen(
    state: HomeState,
    onScheduleHour: (Int) -> Unit,
    onRetryEnabled: (Boolean) -> Unit,
    onRandomDelay: (Int) -> Unit,
    onTemplatesManage: () -> Unit,
    onBackup: () -> Unit,
    onDiagnostics: () -> Unit,
    onRisk: () -> Unit
) {
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(8.dp))

        SectionCard("每日发送时间") {
            IosRow("执行时刻") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onScheduleHour((state.scheduleHour + 23) % 24) }) {
                        Text("−")
                    }
                    Text(
                        String.format(Locale.CHINA, "%02d:00", state.scheduleHour),
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { onScheduleHour((state.scheduleHour + 1) % 24) }) {
                        Text("+")
                    }
                }
            }
            IosRow("失败后补发一次") {
                IosSwitch(state.retryEnabled, onRetryEnabled)
            }
            IosRow("随机等待上限") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onRandomDelay(state.randomDelayMax - 30) }) {
                        Text("−")
                    }
                    Text(state.randomDelayMax.toString() + " 秒", fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { onRandomDelay(state.randomDelayMax + 30) }) {
                        Text("+")
                    }
                }
            }
        }

        SectionCard("消息模板") {
            IosRow("已配置 " + state.templates.size + " 条模板") {
                TextButton(onClick = onTemplatesManage) { Text("管理") }
            }
        }

        SectionCard("数据与安全") {
            IosRow("加密备份") {
                TextButton(onClick = onBackup) { Text("导出 / 导入") }
            }
            IosRow("诊断与自检") {
                TextButton(onClick = onDiagnostics) { Text("查看") }
            }
        }

        SectionCard("风险声明") {
            Text(
                "抖音用户协议不支持自动化操作，可能触发验证、限流、功能限制或封号。" +
                    "请只登录你本人或已获得明确授权的账号；每个账号每天只发一条。" +
                    "遇到验证码、滑块或安全验证时，App 会立即停止，不会识别或绕过。",
                Modifier.padding(16.dp),
                fontSize = 13.sp,
                color = Color.Gray
            )
            TextButton(onClick = onRisk, modifier = Modifier.padding(horizontal = 16.dp)) {
                Text("已了解")
            }
        }

        Text(
            "SparkBox 火花盒 v0.1.0",
            Modifier.fillMaxWidth().padding(16.dp),
            fontSize = 12.sp,
            color = Color.Gray
        )
    }
}
