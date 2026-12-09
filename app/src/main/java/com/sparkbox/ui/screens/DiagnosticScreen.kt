package com.sparkbox.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkbox.BuildConfig
import com.sparkbox.diag.CrashLogger
import com.sparkbox.ui.components.IosRow
import com.sparkbox.ui.components.SectionCard
import com.sparkbox.webview.DouyinDomScript

@Composable
fun DiagnosticScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var refreshKey by remember { mutableStateOf(0) }
    val reports = remember(refreshKey) { CrashLogger.recentReports(context, 100) }
    val selectors = listOf(
        "会话行（新版）" to DouyinDomScript.SAAS_ROW,
        "标题（新版）" to DouyinDomScript.SAAS_TITLE,
        "输入框（新版）" to DouyinDomScript.SAAS_INPUT,
        "会话行（旧版）" to DouyinDomScript.LEGACY_ROW,
        "标题（旧版）" to DouyinDomScript.LEGACY_TITLE
    )

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("返回") }
            Text(
                "诊断与自检",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
            TextButton(onClick = { refreshKey++ }) { Text("刷新") }
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        ) {
            SectionCard("版本") {
                IosRow("SparkBox") { Text(BuildConfig.VERSION_NAME, fontSize = 15.sp) }
                IosRow("包名") { Text(BuildConfig.APPLICATION_ID, fontSize = 13.sp, color = Color.Gray) }
            }

            SectionCard("聊天页选择器") {
                selectors.forEach { (name, selector) ->
                    IosRow(name) {
                        Text(
                            selector,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color.Gray
                        )
                    }
                }
                Text(
                    "页面改版导致选择器失效时，只需更新 DouyinDomScript.kt 一处；本页仅展示当前使用的选择器。",
                    Modifier.padding(16.dp),
                    fontSize = 12.sp,
                    color = Color.Gray
                )
            }

            SectionCard("最近日志") {
                if (reports.isEmpty()) {
                    Text("暂无日志", Modifier.padding(16.dp), fontSize = 13.sp, color = Color.Gray)
                } else {
                    reports.forEach { line ->
                        Text(
                            line,
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color.Gray
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
