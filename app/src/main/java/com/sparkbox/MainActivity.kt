package com.sparkbox

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sparkbox.ui.screens.HomeScreen
import com.sparkbox.ui.screens.MainViewModel
import com.sparkbox.ui.screens.RecordsScreen
import com.sparkbox.ui.screens.SettingsScreen
import com.sparkbox.ui.theme.IosColors
import com.sparkbox.ui.theme.SparkBoxTheme

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SparkBoxTheme {
                AppRoot(vm)
            }
        }
    }
}

@Composable
private fun AppRoot(vm: MainViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(0) }
    val context = LocalContext.current

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("火花盒", fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.weight(1f))
            Text("v0.1", fontSize = 13.sp, color = Color.Gray)
        }
        TabBar(tab) { tab = it }
        when (tab) {
            0 -> HomeScreen(
                state = state,
                onNowRun = vm::nowRun,
                onCheckLogin = vm::checkLogin,
                onLogin = { slot -> vm.note("账号 " + (if (slot == 0) "A" else "B") + " 登录页将在下一步接入") },
                onBind = { vm.note("会话绑定页将在下一步接入") }
            )
            1 -> RecordsScreen(state.logs) { text -> shareText(context, text) }
            else -> SettingsScreen(
                state = state,
                onScheduleHour = vm::setScheduleHour,
                onRetryEnabled = vm::setRetryEnabled,
                onRandomDelay = vm::setRandomDelayMax,
                onTemplates = vm::setTemplates,
                onBackup = { vm.note("加密备份页将在加固任务接入") },
                onDiagnostics = { vm.note("诊断页将在加固任务接入") },
                onRisk = { vm.note("已确认风险声明") }
            )
        }
    }
}

@Composable
private fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp)),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        listOf("首页", "记录", "设置").forEachIndexed { index, label ->
            val isSelected = selected == index
            Surface(
                modifier = Modifier.weight(1f).clickable { onSelect(index) },
                shape = RoundedCornerShape(8.dp),
                color = if (isSelected) IosColors.Accent else Color.Transparent
            ) {
                Box(Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "导出火花记录"))
}
