package com.sparkbox.webview

import android.annotation.SuppressLint
import android.os.Build
import android.os.Looper
import android.webkit.WebSettings
import android.webkit.WebView

/**
 * WebView 统一安全配置。所有 WebView 必须经这里创建/配置：
 * 只允许 douyin.com 的 https 页面，禁用 file/content 访问与混合内容，开 Safe Browsing。
 */
object WebViewFactory {

    fun requireMainThread() {
        check(Looper.myLooper() == Looper.getMainLooper()) { "WebView 只能在主线程创建和操作" }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun configure(webView: WebView) {
        requireMainThread()
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        @Suppress("DEPRECATION")
        settings.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        settings.allowUniversalAccessFromFileURLs = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.setSupportMultipleWindows(false)
        settings.setGeolocationEnabled(false)
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.safeBrowsingEnabled = true
        }
        webView.isHorizontalScrollBarEnabled = false

        // 抖音会按 UA 分流：手机 UA 只给「下载 APP」落地页，没有二维码也没有聊天页。
        // 这里固定成桌面 Chrome，网页版登录面板与 /chat 才会正常渲染。
        settings.userAgentString = DESKTOP_UA

        // 桌面页面在手机上会被缩得很小，必须开宽视口 + 缩放，否则二维码看不清、点不准。
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
    }

    /** 桌面版 Chrome UA。不追加自定义标识，避免与真实浏览器指纹产生差异。 */
    const val DESKTOP_UA: String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/131.0.0.0 Safari/537.36"
}
