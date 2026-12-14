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
import com.sparkbox.ui.theme.IosColors
import com.sparkbox.webview.BrowserController
import com.sparkbox.webview.DouyinDomScript
import com.sparkbox.webview.LoginFlow
import com.sparkbox.webview.LoginMethod
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 网页登录页：WebView 打开抖音网页版，支持扫码 / 手机号验证码 / 账号密码。
 * 轮询检测登录 Cookie，点「完成登录」后抓 Cookie + localStorage + 昵称头像，
 * 交给 LoginSaver 加密入库并清理 WebView。
 */
@Composable
fun LoginScreen(
    slot: Int,
    method: LoginMethod = LoginMethod.QR,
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
    var reloadTick by remember { mutableStateOf(0) }
    var pageTitle by remember { mutableStateOf("") }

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

    LaunchedEffect(reloadTick) {
        try {
            browser.clearStorage()
        } catch (e: Exception) {
            // 清空失败不阻断登录
        }
        try {
            // 桌面版首页：右上角有「登录」入口，点开就是扫码弹窗。
            browser.load("https://www.douyin.com/")
        } catch (e: Exception) {
            status = "页面加载失败，请检查网络"
        }
        var triedLoginClick = false
        while (isActive) {
            try {
                val cookies = LoginFlow.captureCookies(browser)
                loggedIn = LoginFlow.hasLoginCookie(cookies)
                if (!triedLoginClick && !loggedIn) {
                    // 未登录时首页不会自动弹登录框，帮用户点一下「登录」按钮
                    if (browser.eval(LOGIN_BUTTON_JS)?.trim() == "clicked") triedLoginClick = true
                }
                pageTitle = browser.eval("document.title") ?: ""
                status = if (loggedIn) {
                    "已检测到登录，请点下方「完成登录」"
                } else if (method == LoginMethod.ACCOUNT) {
                    "请在页面选择「手机号验证码」或「账号密码」登录"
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
        if (pageTitle.isNotBlank()) {
            Text(
                "页面标题：" + pageTitle,
                Modifier.padding(horizontal = 16.dp),
                fontSize = 11.sp,
                color = Color.Gray
            )
        }
        AndroidView(
            factory = { browser.webView },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
        TextButton(
            onClick = { reloadTick++ },
            modifier = Modifier.align(Alignment.End).padding(end = 8.dp)
        ) { Text("重新加载页面") }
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
                        val account = LoginSaver.save(context, slot, cookies, profile, storage)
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
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(if (busy) "正在保存…" else "完成登录", fontSize = 16.sp)
        }
    }
}

/**
 * 在首页点一下「登录」按钮，帮用户把扫码弹窗叫出来。
 * 只点文字恰好是「登录」的最内层元素，点不到就返回 none 下次再试。
 */
private const val LOGIN_BUTTON_JS = """(function(){try{
var all=document.querySelectorAll('button,a,span,div');
for(var i=0;i<all.length;i++){var e=all[i];
if(e.children.length===0&&(e.textContent||'').trim()==='登录'){e.click();return 'clicked';}}
return 'none';}catch(e){return 'err';}})()"""
