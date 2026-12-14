package com.sparkbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
    var panelIsolated by remember { mutableStateOf(false) }
    var lastIsolated by remember { mutableStateOf("") }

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
                    // （按钮文字在 <button><span><p>登录</p></span></button> 里，不能只看叶子节点）
                    if (browser.eval(LOGIN_BUTTON_JS)?.trim() == "clicked") triedLoginClick = true
                }
                if (triedLoginClick && !loggedIn) {
                    // 弹窗出现后把它单独留出来：扫码只留二维码 / 账号只留输入框，其余整页隐藏。
                    // 返回的 isol[bar] 会告诉我们到底隔离到了什么，用于判断「该显示的没显示出来」。
                    val r = browser.eval(loginPanelScript(method))?.trim().orEmpty()
                    if (r.startsWith(ISOLATED_PREFIX)) {
                        panelIsolated = true
                        lastIsolated = r.removePrefix(ISOLATED_PREFIX).substringBefore('|')
                    }
                }
                pageTitle = browser.eval("document.title") ?: ""
                status = if (loggedIn) {
                    "已检测到登录，请点下方「完成登录」"
                } else if (panelIsolated) {
                    val wantAccount = method == LoginMethod.ACCOUNT
                    val gotOk = if (wantAccount) {
                        lastIsolated == ISOLATED_ACCOUNT || lastIsolated == ISOLATED_PASSWORD
                    } else {
                        lastIsolated == ISOLATED_QRCODE
                    }
                    when {
                        !gotOk && wantAccount ->
                            "抖音的账号登录面板没加载出来，点「重新加载页面」再试"
                        !gotOk ->
                            "二维码还没加载出来，稍等几秒；一直不出来就点「重新加载页面」"
                        wantAccount && lastIsolated == ISOLATED_PASSWORD ->
                            "输入手机号与密码，点「登录」"
                        wantAccount -> "输入手机号与验证码，勾选同意后点「登录」"
                        else -> "请用抖音 App 扫码登录"
                    }
                } else if (method == LoginMethod.ACCOUNT) {
                    "正在打开账号登录框…"
                } else {
                    "正在打开扫码登录框…"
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
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 280.dp, max = if (method == LoginMethod.ACCOUNT) 620.dp else 460.dp)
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
internal const val LOGIN_BUTTON_JS = """(function(){try{
var b=document.querySelectorAll('button');
for(var i=0;i<b.length;i++){if((b[i].textContent||'').trim()==='登录'){b[i].click();return 'clicked';}}
var a=document.querySelectorAll('a,span,div,p');
for(var j=0;j<a.length;j++){var e=a[j];
if(e.children.length===0&&(e.textContent||'').trim()==='登录'){e.click();return 'clicked';}}
return 'none';}catch(e){return 'err';}})()"""

/**
 * 登录弹窗出现后的「裁剪」脚本：
 *  - 扫码：只留 #douyin_login_comp_scan_code_qrcode（二维码容器），其余全隐藏；
 *  - 账号：点「验证码登录」页签，只留 #douyin_login_comp_mobile_code_login_content（手机号+验证码输入框）。
 * 抖音 2026-12 的登录弹窗：容器 #login-panel-new，扫码页签 #douyin_login_comp_scan_title，
 * 验证码页签 #douyin_login_comp_mobile_title，扫码内容 #douyin_login_comp_scan_code_login_content，
 * 验证码内容 #douyin_login_comp_mobile_code_login_content。
 */
internal fun loginPanelScript(mode: LoginMethod): String {
    // 账号模式：先切到抖音的「验证码登录」，再看有没有「密码登录」页签，有就切过去。
    // 扫码模式：切到「扫码登录」，只留二维码容器。
    val body = if (mode == LoginMethod.ACCOUNT) ACCOUNT_PANEL_JS else SCAN_PANEL_JS
    return PANEL_PREFIX + body + PANEL_SUFFIX
}

private const val PANEL_PREFIX = """(function(){try{
var panel=document.getElementById('login-panel-new')||document.querySelector('[id^="login-full-panel"]');
if(!panel) return 'none';
var keep=null, selected='qrcode';
"""

private const val PANEL_SUFFIX = """
if(!keep) return 'none';
var root=panel; while(root.parentElement&&root.parentElement!==document.body) root=root.parentElement;
for(var i=0;i<document.body.children.length;i++){var c=document.body.children[i]; if(c!==root&&!c.contains(panel)) c.style.display='none';}
document.documentElement.style.background='#fff'; document.body.style.background='#fff';
var p=keep;
while(p&&p!==panel){var par=p.parentElement; if(!par) break;
  for(var j=0;j<par.children.length;j++){var sib=par.children[j]; if(sib!==p) sib.style.display='none';}
  p=par;}
var help=document.getElementById('douyin_login_comp_scan_help_button'); if(help) help.style.display='none';
return 'isolated:'+selected+'|ok';
}catch(e){return 'err:'+e;}})()"""

/** 扫码：只留二维码容器。 */
private const val SCAN_PANEL_JS = """
var scanTab=document.getElementById('douyin_login_comp_scan_title'); if(scanTab) scanTab.click();
keep=document.getElementById('douyin_login_comp_scan_code_qrcode');
"""

/** 账号：优先切到密码登录（跨轮询等 React 渲染），切不过去就停在验证码登录；只留对应的输入区。 */
private const val ACCOUNT_PANEL_JS = """
var pw=document.getElementById('douyin_login_comp_account_pwd_login_content');
var code=document.getElementById('douyin_login_comp_mobile_code_login_content');
if(pw){ keep=pw; selected='password'; }
else if(code){
  if(!window.__sparkboxPwTried){
    window.__sparkboxPwTried=true;
    var pwTab=null;
    var els=document.querySelectorAll('span,div,a,button');
    for(var i=0;i<els.length;i++){
      if(els[i].children.length===0 && (els[i].textContent||'').trim()==='密码登录'){ pwTab=els[i]; break; }
    }
    if(pwTab){ try{pwTab.click();}catch(e){} }
    return 'pending';
  }
  keep=code; selected='account';
} else {
  var acctTab=document.getElementById('douyin_login_comp_mobile_title'); if(acctTab) acctTab.click();
  return 'pending';
}
"""

/** 隔离脚本返回值的固定前缀（isolated:<account|password|qrcode>|ok）。 */
internal const val ISOLATED_PREFIX = "isolated:"
internal const val ISOLATED_ACCOUNT = "account"
internal const val ISOLATED_PASSWORD = "password"
internal const val ISOLATED_QRCODE = "qrcode"
