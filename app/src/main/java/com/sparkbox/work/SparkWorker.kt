package com.sparkbox.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sparkbox.data.SendLog
import com.sparkbox.data.SparkDatabase
import com.sparkbox.domain.RiskMode
import com.sparkbox.domain.RiskPolicy
import com.sparkbox.domain.SparkService
import com.sparkbox.domain.TemplatePersistence
import com.sparkbox.webview.WebSessionGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 每日自动续火花。WebView 必须在主线程创建，发送引擎内部自行切线程。
 * 失败只在发送窗口内补发一次（由 SparkScheduler.enqueueRetry 安排）。
 */
class SparkWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = SparkDatabase.getInstance(applicationContext)
        val binding = db.bindingDao().active() ?: return Result.success()
        val templates = TemplatePersistence.decode(db.settingDao().get(KEY_TEMPLATES))
        val gateway = withContext(Dispatchers.Main) { WebSessionGateway(applicationContext) }
        return try {
            val service = SparkService.create(applicationContext, gateway)
            val isRetry = inputData.getBoolean(KEY_RETRY, false)
            val logs = service.runScheduled(binding, templates, System.currentTimeMillis(), isRetry)
            scheduleRetryIfAllowed(db, isRetry, logs)
            withContext(Dispatchers.Main) {
                SparkNotifier.summary(applicationContext, logs)
                logs.firstOrNull { it.status == "NEED_LOGIN" }?.let { log ->
                    SparkNotifier.needLogin(applicationContext, if (log.direction == "A2B") 0 else 1)
                }
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (runAttemptCount < 1) Result.retry() else Result.failure()
        } finally {
            withContext(Dispatchers.Main) { gateway.destroy() }
        }
    }

    /**
     * 失败后是否排一次补发：必须同时满足「补发总开关开启」「当前模式允许补发」
     * 「此刻仍在发送时间窗内」，三者缺一不补。补发执行时会再走一遍完整风控。
     */
    private suspend fun scheduleRetryIfAllowed(
        db: SparkDatabase,
        alreadyRetry: Boolean,
        logs: List<SendLog>
    ) {
        if (alreadyRetry) return
        if (logs.none { it.status == "FAILED" }) return
        val mode = RiskMode.fromSetting(db.settingDao().get(SparkService.KEY_RISK_MODE))
        val retryEnabled = db.settingDao().get(SparkService.KEY_RETRY_ENABLED)
            ?.toBooleanStrictOrNull() ?: true
        val params = RiskPolicy.paramsFor(mode)
        if (!retryEnabled || params.retryLimit <= 0) return
        if (!RiskPolicy.isWithinWindow(System.currentTimeMillis(), params)) return
        SparkScheduler.enqueueRetry(applicationContext, RETRY_DELAY_MS)
    }

    companion object {
        const val KEY_RETRY = "retry"
        const val KEY_TEMPLATES = "templates_json"

        /** 失败后等 10 分钟再补发，避开瞬时风控与网络抖动。 */
        const val RETRY_DELAY_MS = 10 * 60 * 1000L
    }
}

/** 20:00 检查当天是否两个方向都已完成；未完成就本地提醒。 */
class SparkReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = SparkDatabase.getInstance(applicationContext)
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val logs = db.sendLogDao().byDay(day)
        val a2bDone = logs.any { it.direction == "A2B" && it.status == "SUCCESS" }
        val b2aDone = logs.any { it.direction == "B2A" && it.status == "SUCCESS" }
        if (!a2bDone || !b2aDone) {
            withContext(Dispatchers.Main) { SparkNotifier.reminder(applicationContext) }
        }
        return Result.success()
    }
}
