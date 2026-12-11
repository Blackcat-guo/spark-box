package com.sparkbox.webview

/** 抖音账号登录方式。扫码与账号登录走 WebView，Cookie 导入走离线校验。 */
enum class LoginMethod(val label: String, val detail: String) {
    QR("扫码登录", "打开抖音网页版，用抖音 App 扫码"),
    ACCOUNT("账号登录", "在抖音网页版用手机号验证码或账号密码登录"),
    COOKIE("Cookie 导入", "粘贴浏览器里的抖音 Cookie，校验通过后保存");
}
