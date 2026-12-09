package com.sparkbox.diag

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 轻量落盘日志：崩溃、主线程卡顿、业务事件。所有写入前统一脱敏，
 * 报告里不出现 Cookie/token/手机号。只写应用私有目录，不联网。
 */
object CrashLogger {

    private const val TAG = "SparkBox"
    private const val DIR = "sparkbox-logs"
    private const val FILE = "events.log"
    private const val MAX_BYTES = 1_000_000L

    private val installed = AtomicBoolean(false)
    private val writeLock = Any()

    @Volatile
    private var appContext: Context? = null

    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val app = context.applicationContext
        appContext = app
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            event("crash", "未捕获异常 thread=" + thread.name, throwable)
            previous?.uncaughtException(thread, throwable)
        }
        startWatchdog(app)
    }

    fun breadcrumb(message: String) = event("crumb", message, null)

    fun event(kind: String, message: String, e: Throwable? = null) {
        val context = appContext ?: return
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val stack = e?.let {
            val writer = StringWriter()
            it.printStackTrace(PrintWriter(writer))
            writer.toString()
        }.orEmpty()
        val line = sanitize(timestamp + " [" + kind + "] " + message + if (stack.isBlank()) "" else " | " + stack)
        append(context, line + "\n")
        Log.println(Log.INFO, TAG, line)
    }

    fun recentReports(context: Context, limit: Int = 100): List<String> {
        val file = File(File(context.filesDir, DIR), FILE)
        if (!file.exists()) return emptyList()
        return try {
            file.readLines().takeLast(limit.coerceAtLeast(1))
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** 统一脱敏：Cookie/token 头、登录态键、手机号。 */
    fun sanitize(text: String): String {
        val noHeaders = SENSITIVE.replace(text) { match ->
            match.groupValues[1] + "=***"
        }
        return PHONE.replace(noHeaders, "***")
    }

    private val SENSITIVE = Regex(
        "(?i)\\b(cookie|set-cookie|authorization|token|sessionid|sid_guard|sid_tt|passport_csrf_token)\\b\\s*[:=]\\s*[^\\r\\n]+"
    )
    private val PHONE = Regex("\\b1[3-9]\\d{9}\\b")

    private fun append(context: Context, text: String) {
        synchronized(writeLock) {
            try {
                val dir = File(context.filesDir, DIR).apply { mkdirs() }
                val file = File(dir, FILE)
                if (file.exists() && file.length() > MAX_BYTES) {
                    val rotated = File(dir, FILE + ".1")
                    if (rotated.exists()) rotated.delete()
                    file.renameTo(rotated)
                }
                file.appendText(text, Charsets.UTF_8)
            } catch (e: Exception) {
                Log.w(TAG, "日志写入失败", e)
            }
        }
    }

    private fun startWatchdog(context: Context) {
        val handler = Handler(Looper.getMainLooper())
        var lastTick = System.currentTimeMillis()
        val tick = object : Runnable {
            override fun run() {
                val now = System.currentTimeMillis()
                val blockedMs = now - lastTick - WATCHDOG_INTERVAL_MS
                if (blockedMs > WATCHDOG_THRESHOLD_MS) {
                    event("watchdog", "主线程可能阻塞约 " + blockedMs + "ms", null)
                }
                lastTick = now
                handler.postDelayed(this, WATCHDOG_INTERVAL_MS)
            }
        }
        handler.postDelayed(tick, WATCHDOG_INTERVAL_MS)
    }

    private const val WATCHDOG_INTERVAL_MS = 5_000L
    private const val WATCHDOG_THRESHOLD_MS = 5_000L
}
