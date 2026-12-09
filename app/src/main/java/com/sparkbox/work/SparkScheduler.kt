package com.sparkbox.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.sparkbox.domain.ScheduleMath
import java.util.concurrent.TimeUnit

/**
 * WorkManager 的唯一入口：每日主任务、失败补发、20:00 未完成提醒。
 * 改发送小时、开机或 App 启动时都应调用 schedule()；它用 unique work 保证不会重复。
 */
object SparkScheduler {
    const val UNIQUE_DAILY = "daily_spark"
    const val UNIQUE_RETRY = "daily_spark_retry"
    const val UNIQUE_REMINDER = "daily_spark_reminder"
    const val REMINDER_HOUR = 20

    fun dailyInitialDelayMs(hour: Int, now: Long): Long = ScheduleMath.nextHourMillis(hour, now)

    fun reminderInitialDelayMs(now: Long): Long = ScheduleMath.nextHourMillis(REMINDER_HOUR, now)

    fun retryDelayMs(delayMs: Long): Long = delayMs.coerceAtLeast(0L)

    fun schedule(context: Context, hour: Int) {
        val app = context.applicationContext
        val workManager = WorkManager.getInstance(app)

        val daily = PeriodicWorkRequestBuilder<SparkWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(dailyInitialDelayMs(hour, System.currentTimeMillis()), TimeUnit.MILLISECONDS)
            .setConstraints(networkConstraints())
            .addTag("sparkbox")
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_DAILY,
            ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
            daily
        )

        val reminder = PeriodicWorkRequestBuilder<SparkReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(reminderInitialDelayMs(System.currentTimeMillis()), TimeUnit.MILLISECONDS)
            .addTag("sparkbox")
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_REMINDER,
            ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
            reminder
        )
    }

    fun enqueueRetry(context: Context, delayMs: Long) {
        val request = OneTimeWorkRequestBuilder<SparkWorker>()
            .setInitialDelay(retryDelayMs(delayMs), TimeUnit.MILLISECONDS)
            .setConstraints(networkConstraints())
            .setInputData(workDataOf(SparkWorker.KEY_RETRY to true))
            .addTag("sparkbox")
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_RETRY, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        workManager.cancelUniqueWork(UNIQUE_DAILY)
        workManager.cancelUniqueWork(UNIQUE_RETRY)
        workManager.cancelUniqueWork(UNIQUE_REMINDER)
    }

    private fun networkConstraints(): Constraints =
        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
}
