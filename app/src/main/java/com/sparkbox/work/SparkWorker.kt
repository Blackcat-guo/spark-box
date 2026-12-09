package com.sparkbox.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sparkbox.data.SparkDatabase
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
            val logs = service.runScheduled(binding, templates, System.currentTimeMillis())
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

    companion object {
        const val KEY_RETRY = "retry"
        const val KEY_TEMPLATES = "templates_json"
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
