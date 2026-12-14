package com.sparkbox.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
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
 * 登录中间页：抖音页面只在 1dp 的隐藏 WebView 里跑，用户看到的是本 App 自己的界面。
 *
 * 扫码：从抖音登录弹窗里取出二维码 SVG，在本页直接画出来（页面其余部分一律不显示）。
 * 账号：本页用原生输入框收集手机号 / 验证码（或密码），再通过 JS 填进抖音表单并点提交。
 * 登录成功：轮询到登录 Cookie 后自动保存并回调 onDone。
 */
@Composable
fun BridgeLoginScreen(
    slot: Int,
    method: LoginMethod = LoginMethod.QR,
    onDone: (String) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val browser = remember { BrowserController(context) }
    val scope = rememberCoroutineScope()
    val label = if (slot == 0) "A" else "B"

    var status by remember { mutableStateOf("正在准备登录…") }
    var loggedIn by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var reloadTick by remember { mutableStateOf(0) }
    var triedLoginClick by remember { mutableStateOf(false) }
    var panelIsolated by remember { mutableStateOf(false) }
    var lastIsolated by remember { mutableStateOf("") }
    var qrSvg by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var isPasswordMode by remember { mutableStateOf(false) }

    LaunchedEffect(reloadTick) {
        status = "正在准备登录…"
        loggedIn = false
        panelIsolated = false
        triedLoginClick = false
        lastIsolated = ""
        qrSvg = ""
        try {
            browser.clearStorage()
            browser.load("https://www.douyin.com/")
        } catch (e: Exception) {
            error = "网络连接失败，请检查后重试"
        }
        while (isActive) {
            try {
                val cookies = LoginFlow.captureCookies(browser)
                loggedIn = LoginFlow.hasLoginCookie(cookies)
                if (!triedLoginClick && !loggedIn) {
                    if (browser.eval(LOGIN_BUTTON_JS)?.trim() == "clicked") triedLoginClick = true
                }
                if (triedLoginClick && !loggedIn) {
                    val r = browser.eval(loginPanelScript(method))?.trim().orEmpty()
                    if (r.startsWith(ISOLATED_PREFIX)) {
                        panelIsolated = true
                        lastIsolated = r.removePrefix(ISOLATED_PREFIX).substringBefore('|')
                        isPasswordMode = lastIsolated == ISOLATED_PASSWORD
                        if (method == LoginMethod.QR && qrSvg.isBlank()) {
                            qrSvg = browser.eval(QR_SVG_JS)?.trim().orEmpty()
                        }
                    }
                }
                status = when {
                    loggedIn -> "登录成功，正在保存…"
                    panelIsolated && method == LoginMethod.QR && qrSvg.isNotBlank() -> "请用抖音 App 扫码"
                    panelIsolated && method == LoginMethod.QR -> "二维码加载中…"
                    panelIsolated -> if (isPasswordMode) "请输入手机号与密码" else "请输入手机号与验证码"
                    method == LoginMethod.ACCOUNT -> "正在打开账号登录…"
                    else -> "正在生成二维码…"
                }
                if (loggedIn) {
                    saveAndFinish(context, browser, slot, onDone) { msg ->
                        error = msg
                        busy = false
                    }
                    break
                }
            } catch (e: Exception) {
                status = "等待页面加载…"
            }
            delay(1500)
        }
    }

    Column(Modifier.fillMaxSize().background(Color.White)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) { Text("取消") }
            Spacer(Modifier.weight(1f))
            Text(
                "登录账号 " + label + " · " + (if (method == LoginMethod.QR) "扫码登录" else "账号登录"),
                fontSize = 16.sp
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { reloadTick++ }, enabled = !busy) { Text("刷新") }
        }

        Text(
            "只登录你本人或已获得明确授权的账号。登录态只保存在本机加密数据库。",
            Modifier.padding(horizontal = 16.dp),
            fontSize = 12.sp,
            color = Color.Gray
        )
        Spacer(Modifier.height(8.dp))
        Text(
            status,
            Modifier.padding(horizontal = 16.dp),
            fontSize = 14.sp,
            color = if (loggedIn) IosColors.Success else Color.Gray
        )

        if (error.isNotBlank()) {
            Text(
                error,
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                fontSize = 13.sp,
                color = IosColors.Danger
            )
        }

        if (method == LoginMethod.QR) {
            Box(
                Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                if (qrSvg.isNotBlank()) {
                    AndroidView(
                        factory = { ctx ->
                            android.webkit.WebView(ctx).apply {
                                settings.javaScriptEnabled = false
                                setBackgroundColor(android.graphics.Color.WHITE)
                            }
                        },
                        update = { wv ->
                            wv.loadDataWithBaseURL(
                                null,
                                "<html><body style='margin:0;display:flex;align-items:center;justify-content:center;background:#fff'>" +
                                    qrSvg.replace("width=\"40\"", "width=\"260\"").replace("height=\"40\"", "height=\"260\"") +
                                    "</body></html>",
                                "text/html", "utf-8", null
                            )
                        },
                        modifier = Modifier.size(260.dp)
                    )
                } else {
                    Text("二维码生成中…", color = Color.Gray, fontSize = 14.sp)
                }
            }
        } else {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { c -> c.isDigit() }.take(11) },
                    label = { Text("手机号") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = secret,
                    onValueChange = { secret = it.take(if (isPasswordMode) 64 else 6) },
                    label = { Text(if (isPasswordMode) "密码" else "验证码") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!isPasswordMode) {
                        Button(
                            onClick = {
                                error = ""
                                if (phone.length < 11) {
                                    error = "请输入 11 位手机号"
                                } else scope.launch {
                                    val r = browser.eval(fillAccountJs(phone, null))
                                    val c = browser.eval(clickButtonJs("获取验证码"))
                                    if (r != "ok") error = "表单还没准备好，请稍等"
                                    else if (c != "ok") error = "没找到「获取验证码」按钮"
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            enabled = panelIsolated && !busy
                        ) { Text("获取验证码") }
                    }
                    Button(
                        onClick = {
                            error = ""
                            if (phone.length < 11) {
                                error = "请输入 11 位手机号"
                                return@Button
                            }
                            if (secret.isBlank()) {
                                error = if (isPasswordMode) "请输入密码" else "请输入验证码"
                                return@Button
                            }
                            scope.launch {
                                val r = browser.eval(fillAccountJs(phone, secret))
                                val c = browser.eval(clickButtonJs("登录"))
                                if (r != "ok") error = "表单还没准备好，请稍等"
                                else if (c != "ok") error = "没找到「登录」按钮"
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        enabled = panelIsolated && !busy
                    ) { Text("登录") }
                }
            }
        }

        // 隐藏的抖音 WebView：只用来跑页面与 JS，不显示给用户。
        AndroidView(
            factory = { browser.webView },
            modifier = Modifier.size(1.dp)
        )
        Spacer(Modifier.height(16.dp))
    }
}

private suspend fun saveAndFinish(
    context: android.content.Context,
    browser: BrowserController,
    slot: Int,
    onDone: (String) -> Unit,
    onError: (String) -> Unit
) {
    try {
        val cookies = LoginFlow.captureCookies(browser)
        if (!LoginFlow.hasLoginCookie(cookies)) {
            onError("登录态未就绪，请重试")
            return
        }
        val profile = LoginFlow.captureProfile(browser)
        val storage = browser.saveLocalStorage()
        val account = LoginSaver.save(context, slot, cookies, profile, storage)
        try {
            browser.clearStorage()
        } catch (e: Exception) {
            // 清理失败不影响已保存账号
        }
        onDone(account.nickname)
    } catch (e: Exception) {
        onError("保存失败：" + (e.message ?: e.javaClass.simpleName))
    }
}

/** 把手机号 / 验证码（或密码）填进抖音登录表单，返回 ok / no。 */
private fun fillAccountJs(phone: String, secret: String?): String {
    val p = phone.replace("\\", "\\\\").replace("'", "\\'")
    val s = (secret ?: "").replace("\\", "\\\\").replace("'", "\\'")
    return """(function(){try{
function setv(el,v){ if(!el) return false;
  var d=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value');
  d.set.call(el,v); el.dispatchEvent(new Event('input',{bubbles:true})); return true; }
var phoneEl=document.querySelector('input[placeholder="请输入手机号"]');
var codeEl=document.querySelector('input[placeholder="请输入验证码"]');
var pwEl=document.querySelector('input[type="password"]');
var ok1=setv(phoneEl,'$p');
var ok2=false;
if('$s'.length){ ok2 = pwEl ? setv(pwEl,'$s') : setv(codeEl,'$s'); }
return (ok1 && ok2) ? 'ok' : 'no';
}catch(e){return 'no';}})()"""
}

/** 点击弹窗里文字等于 [text] 的按钮。 */
private fun clickButtonJs(text: String): String = """(function(){try{
var bs=document.querySelectorAll('button');
for(var i=0;i<bs.length;i++){ if((bs[i].textContent||'').trim()==='$text'){ bs[i].click(); return 'ok'; } }
return 'no';
}catch(e){return 'no';}})()"""

/** 取二维码 SVG（抖音把二维码画成内联 svg）。 */
private const val QR_SVG_JS = """(function(){try{
var c=document.getElementById('douyin_login_comp_scan_code_qrcode');
if(!c) return '';
var s=c.querySelector('svg');
return s ? s.outerHTML : '';
}catch(e){return '';}})()"""
