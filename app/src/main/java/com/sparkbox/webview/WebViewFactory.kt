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
        val baseUa = settings.userAgentString ?: ""
        if (!baseUa.contains("SparkBox/")) {
            settings.userAgentString = baseUa + " SparkBox/0.1"
        }
    }
}
