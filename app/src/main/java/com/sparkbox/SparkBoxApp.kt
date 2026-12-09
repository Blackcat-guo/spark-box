package com.sparkbox

import android.app.Application
import com.sparkbox.diag.CrashLogger

/** 应用入口：安装崩溃/卡顿日志，数据库与加密层按需初始化。 */
class SparkBoxApp : Application() {

    override fun onCreate() {
        super.onCreate()
        CrashLogger.install(this)
        CrashLogger.breadcrumb("SparkBox 启动 version=" + BuildConfig.VERSION_NAME)
    }
}
