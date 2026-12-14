package com.sparkbox.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkbox.ui.theme.IosColors
import com.sparkbox.webview.BrowserController
import com.sparkbox.webview.CookieCodec
import com.sparkbox.webview.LoginFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Cookie 导入登录：离线粘贴抖音 Cookie 头，先用登录态字段做预检，
 * 再注入 WebView 打开聊天页做真实校验，通过后与扫码登录共用 LoginSaver 落库。
 */
@Composable
fun CookieLoginScreen(
    slot: Int,
    onDone: (String) -> Unit,
    onCancel: () -> Unit,
    onWebLogin: () -> Unit = {}
) {
    val context = LocalContext.current
    val browser = remember { BrowserController(context) }
    val scope = rememberCoroutineScope()
    val label = if (slot == 0) "A" else "B"

    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("粘贴 Cookie 后点「校验并保存」") }
    var error by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        // 预置空 WebView，避免首次校验时初始化抖动。
        try {
            browser.clearStorage()
        } catch (e: Exception) {
            // 忽略：首次清理失败不影响后续校验
        }
    }

    fun pasteFromClipboard() {
        try {
            val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = manager?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
            if (clip.isBlank()) {
                error = "剪贴板为空，请先复制抖音 Cookie"
            } else {
                input = clip
                error = ""
            }
        } catch (e: Exception) {
            error = "读取剪贴板失败：" + (e.message ?: e.javaClass.simpleName)
        }
    }

    fun submit() {
        if (busy) return
        val header = input.trim()
        if (header.isBlank()) {
            error = "请先粘贴 Cookie"
            return
        }
        if (!LoginFlow.isLoginCookieHeader(header)) {
            error = "Cookie 里没有登录态字段（如 sessionid、sid_guard），请检查复制的内容"
            return
        }
        busy = true
        error = ""
        status = "正在注入 Cookie 并校验聊天页…"
        scope.launch {
            try {
                val cookies = CookieCodec.parseCookieHeader(header)
                val ok = withContext(Dispatchers.Default) {
                    LoginFlow.verifyCookies(browser, cookies)
                }
                if (!ok) {
                    status = "校验未通过"
                    error = "Cookie 可能已失效，或当前网络无法打开抖音聊天页，请重新获取 Cookie 再试"
                    busy = false
                    return@launch
                }
                val fresh = LoginFlow.captureCookies(browser)
                val profile = LoginFlow.captureProfile(browser)
                val storage = browser.saveLocalStorage()
                val account = LoginSaver.save(context, slot, fresh, profile, storage)
                try {
                    browser.clearStorage()
                } catch (e: Exception) {
                    // 清理失败不影响已保存的账号
                }
                busy = false
                onDone(account.nickname)
            } catch (e: Exception) {
                busy = false
                error = "保存失败：" + (e.message ?: e.javaClass.simpleName)
            }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) { Text("取消") }
            Text(
                "Cookie 导入 · 账号 " + label,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 17.sp
            )
            Spacer(Modifier.width(48.dp))
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
        ) {
            Text(
                "在已登录抖音的浏览器开发者工具里复制 Cookie，或从其他设备导出后粘贴到这里。Cookie 只保存在本机加密数据库，不会上传。",
                fontSize = 12.sp,
                color = Color.Gray
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onWebLogin,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("不想手动复制？网页登录后自动获取 Cookie", fontSize = 14.sp)
            }
            Text(
                "会打开扫码/账号登录页，登录成功后自动拿到 Cookie 并保存，无需自己复制。",
                fontSize = 11.sp,
                color = Color.Gray,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = input,
                onValueChange = { input = it; error = "" },
                modifier = Modifier.fillMaxWidth().height(180.dp),
                placeholder = { Text("sessionid=…; sid_guard=…; ttwid=…", fontSize = 12.sp) },
                label = { Text("抖音 Cookie") },
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { pasteFromClipboard() }, enabled = !busy) {
                    Text("从剪贴板粘贴")
                }
                TextButton(onClick = { input = ""; error = "" }, enabled = !busy) {
                    Text("清空")
                }
            }
            Text(
                status,
                fontSize = 13.sp,
                color = if (error.isBlank()) Color.Gray else IosColors.Danger
            )
            if (error.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(error, fontSize = 13.sp, color = IosColors.Danger)
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { submit() },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (busy) "正在校验…" else "校验并保存", fontSize = 16.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
