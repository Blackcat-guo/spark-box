package com.sparkbox

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sparkbox.ui.screens.BackupScreen
import com.sparkbox.ui.screens.BridgeLoginScreen
import com.sparkbox.ui.screens.BindScreen
import com.sparkbox.ui.screens.CookieLoginScreen
import com.sparkbox.ui.screens.DiagnosticScreen
import com.sparkbox.ui.screens.FriendScreen
import com.sparkbox.ui.screens.HomeScreen
import com.sparkbox.ui.screens.HomeState
import com.sparkbox.ui.screens.LoginMethodPicker
import com.sparkbox.ui.screens.LoginScreen
import com.sparkbox.ui.screens.MainViewModel
import com.sparkbox.ui.screens.RecordsScreen
import com.sparkbox.ui.screens.SettingsScreen
import com.sparkbox.ui.screens.TemplateScreen
import com.sparkbox.ui.theme.IosColors
import com.sparkbox.ui.theme.SparkBoxTheme
import com.sparkbox.webview.LoginMethod

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            SparkBoxTheme {
                AppRoot(vm)
            }
        }
    }
}

private sealed class Route {
    data object Main : Route()
    data class Login(val slot: Int, val method: LoginMethod = LoginMethod.QR) : Route()
    data object Bind : Route()
    data object Friends : Route()
    data object Templates : Route()
    data object Backup : Route()
    data object Diagnostic : Route()
}

@Composable
private fun AppRoot(vm: MainViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    var route by remember { mutableStateOf<Route>(Route.Main) }
    var pickerSlot by remember { mutableStateOf<Int?>(null) }
    val context = LocalContext.current

    Box(Modifier.fillMaxSize()) {
        when (val current = route) {
            is Route.Login -> {
                val onDone = { nickname: String ->
                    vm.note("账号 " + (if (current.slot == 0) "A" else "B") + " 已登录：" + nickname)
                    route = Route.Main
                }
                if (current.method == LoginMethod.COOKIE) {
                    CookieLoginScreen(
                        slot = current.slot,
                        onDone = onDone,
                        onCancel = { route = Route.Main },
                        onWebLogin = { route = Route.Login(current.slot, LoginMethod.QR) }
                    )
                } else {
                    // 中间页：抖音页面只在 1dp 隐藏 WebView 里跑，用户看到的是本 App 的界面
                    BridgeLoginScreen(
                        slot = current.slot,
                        method = current.method,
                        onDone = onDone,
                        onCancel = { route = Route.Main }
                    )
                }
            }

            Route.Friends -> FriendScreen(
                state = state,
                onLoad = vm::loadConversationsForSlot,
                onSave = { accountId, conversations ->
                    vm.saveFriends(accountId, conversations)
                    vm.note("已保存 " + conversations.size + " 位好友")
                },
                onToggle = vm::setFriendEnabled,
                onDelete = {
                    vm.deleteFriend(it)
                    vm.note("已删除该好友")
                },
                onSparkEnabled = vm::setSparkEnabled,
                onBack = { route = Route.Main }
            )

            Route.Bind -> BindScreen(
                accountA = state.accounts.firstOrNull { it.slot == 0 },
                accountB = state.accounts.firstOrNull { it.slot == 1 },
                onLoad = vm::loadConversationsForSlot,
                onSave = { binding ->
                    vm.saveBinding(binding)
                    vm.note("绑定已保存")
                    route = Route.Main
                },
                onCancel = { route = Route.Main }
            )

            Route.Templates -> TemplateScreen(
                initial = state.templates,
                onSave = { templates ->
                    vm.setTemplates(templates)
                    vm.note("模板已保存")
                    route = Route.Main
                },
                onCancel = { route = Route.Main }
            )

            Route.Backup -> BackupScreen(onBack = { route = Route.Main })

            Route.Diagnostic -> DiagnosticScreen(onBack = { route = Route.Main })

            Route.Main -> MainScaffold(
                state = state,
                context = context,
                onNowRun = vm::nowRun,
                onCheckLogin = vm::checkLogin,
                onScheduleHour = vm::setScheduleHour,
                onRetryEnabled = vm::setRetryEnabled,
                onRandomDelay = vm::setRandomDelayMax,
                onRiskMode = vm::setRiskMode,
                onLogin = { slot -> pickerSlot = slot },
                onBind = {
                    if (state.accounts.size < 2) {
                        vm.note("请先登录账号 A 和账号 B")
                    } else {
                        route = Route.Bind
                    }
                },
                onTemplates = { route = Route.Templates },
                onBackup = { route = Route.Backup },
                onDiagnostics = { route = Route.Diagnostic },
                onFriends = { route = Route.Friends },
                onRisk = { vm.note("已确认风险声明") }
            )
        }
        pickerSlot?.let { slot ->
            LoginMethodPicker(
                slot = slot,
                preferred = com.sparkbox.webview.LoginMethod.values()
                    .firstOrNull { it.name == state.loginMethodDefault },
                onSelect = { method ->
                    vm.setLoginMethodDefault(method)
                    pickerSlot = null
                    route = Route.Login(slot, method)
                },
                onCancel = { pickerSlot = null }
            )
        }
    }
}

@Composable
private fun MainScaffold(
    state: HomeState,
    context: Context,
    onNowRun: () -> Unit,
    onCheckLogin: () -> Unit,
    onScheduleHour: (Int) -> Unit,
    onRetryEnabled: (Boolean) -> Unit,
    onRandomDelay: (Int) -> Unit,
    onRiskMode: (com.sparkbox.domain.RiskMode) -> Unit,
    onLogin: (Int) -> Unit,
    onBind: () -> Unit,
    onTemplates: () -> Unit,
    onBackup: () -> Unit,
    onDiagnostics: () -> Unit,
    onFriends: () -> Unit,
    onRisk: () -> Unit
) {
    var tab by remember { mutableStateOf(0) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("火花盒", fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.weight(1f))
            Text("v0.2", fontSize = 13.sp, color = Color.Gray)
        }
        TabBar(tab) { tab = it }
        when (tab) {
            0 -> HomeScreen(
                state = state,
                onNowRun = onNowRun,
                onCheckLogin = onCheckLogin,
                onLogin = onLogin,
                onBind = onBind
            )
            1 -> RecordsScreen(state.logs) { text -> shareText(context, text) }
            else -> SettingsScreen(
                state = state,
                onScheduleHour = onScheduleHour,
                onRetryEnabled = onRetryEnabled,
                onRandomDelay = onRandomDelay,
                onRiskMode = onRiskMode,
                onTemplatesManage = onTemplates,
                onFriends = onFriends,
                onBackup = onBackup,
                onDiagnostics = onDiagnostics,
                onRisk = onRisk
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
