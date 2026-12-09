package com.sparkbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.viewinterop.AndroidView
import com.sparkbox.data.Account
import com.sparkbox.data.SparkDatabase
import com.sparkbox.domain.SparkService
import com.sparkbox.security.AccountCipher
import com.sparkbox.security.KeystoreKeys
import com.sparkbox.ui.theme.IosColors
import com.sparkbox.webview.BrowserController
import com.sparkbox.webview.CookieCodec
import com.sparkbox.webview.DouyinDomScript
import com.sparkbox.webview.LoginFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 扫码登录页：WebView 打开抖音网页版，轮询检测登录 Cookie，
 * 点「完成登录」后抓 Cookie + localStorage + 昵称头像，加密入库并清理 WebView。
 */
@Composable
fun LoginScreen(
    slot: Int,
    onDone: (String) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val browser = remember { BrowserController(context) }
    val scope = rememberCoroutineScope()
    val label = if (slot == 0) "A" else "B"

    var status by remember { mutableStateOf("正在打开抖音登录页…") }
    var loggedIn by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            try {
                browser.webView.stopLoading()
                browser.webView.destroy()
            } catch (e: Exception) {
                // WebView 已释放
            }
        }
    }

    LaunchedEffect(Unit) {
        try {
            browser.clearStorage()
        } catch (e: Exception) {
            // 清空失败不阻断登录
        }
        try {
            browser.load("https://www.douyin.com/")
        } catch (e: Exception) {
            status = "页面加载失败，请检查网络"
        }
        while (isActive) {
            try {
                val cookies = LoginFlow.captureCookies(browser)
                loggedIn = LoginFlow.hasLoginCookie(cookies)
                status = if (loggedIn) {
                    "已检测到登录，请点下方「完成登录」"
                } else {
                    "请用抖音 App 扫码登录；若未看到二维码，请点页面右上角「登录」"
                }
            } catch (e: Exception) {
                status = "等待页面加载…"
            }
            delay(1500)
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) { Text("取消") }
            Text(
                "登录账号 " + label,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 17.sp
            )
            Spacer(Modifier.width(48.dp))
        }
        Text(
            "只登录你本人或已获得明确授权的账号。登录完成后会自动清理本机网页登录态。",
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            fontSize = 12.sp,
            color = Color.Gray
        )
        Text(
            status,
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            fontSize = 13.sp,
            color = if (loggedIn) IosColors.Success else Color.Gray
        )
        AndroidView(
            factory = { browser.webView },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
        if (error.isNotBlank()) {
            Text(
                error,
                Modifier.padding(horizontal = 16.dp),
                fontSize = 13.sp,
                color = IosColors.Danger
            )
        }
        Button(
            onClick = {
                if (!loggedIn) {
                    error = "尚未检测到登录态，请先在页面完成扫码登录"
                    return@Button
                }
                busy = true
                error = ""
                scope.launch {
                    try {
                        val chatLoaded = browser.load(DouyinDomScript.CHAT_URL)
                        val ready = LoginFlow.isChatReady(browser)
                        val cookies = LoginFlow.captureCookies(browser)
                        if (!chatLoaded || !ready || !LoginFlow.hasLoginCookie(cookies)) {
                            error = "登录未完全就绪，请稍后重试或重新扫码"
                            busy = false
                            return@launch
                        }
                        val profile = LoginFlow.captureProfile(browser)
                        val storage = browser.saveLocalStorage()
                        val cookieHeader = CookieCodec.toCookieHeader(cookies)
                        val nickname = profile.nickname.ifBlank { "账号 " + label }
                        withContext(Dispatchers.Default) {
                            val cipher = AccountCipher(
                                keySupplier = {
                                    KeystoreKeys.secretKey(SparkService.KEY_ALIAS, allowSlowWork = true)
                                },
                                persistent = true
                            )
                            val storageCipher = if (storage.isEmpty()) {
                                null
                            } else {
                                cipher.encryptCookie(Json.encodeToString(storage), slot)
                            }
                            val now = System.currentTimeMillis()
                            SparkDatabase.getInstance(context).accountDao().upsert(
                                Account(
                                    slot = slot,
                                    nickname = nickname,
                                    avatarUrl = profile.avatarUrl,
                                    cookieCipher = cipher.encryptCookie(cookieHeader, slot),
                                    storageCipher = storageCipher,
                                    lastLoginAt = now,
                                    lastCheckedAt = now,
                                    status = SparkService.ACCOUNT_STATUS_OK
                                )
                            )
                        }
                        try {
                            browser.clearStorage()
                        } catch (e: Exception) {
                            // 清理失败不影响已保存的账号
                        }
                        busy = false
                        onDone(nickname)
                    } catch (e: Exception) {
                        busy = false
                        error = "保存失败：" + (e.message ?: e.javaClass.simpleName)
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(if (busy) "正在保存…" else "完成登录", fontSize = 16.sp)
        }
    }
}
