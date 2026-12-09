package com.sparkbox.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.sparkbox.MainActivity
import com.sparkbox.data.SendLog

/** 本地通知：执行汇总、需重新登录、20:00 未完成提醒。文案不含 Cookie 与消息全文。 */
object SparkNotifier {
    private const val CHANNEL_ID = "sparkbox_status"
    private const val CHANNEL_NAME = "火花盒状态"

    fun summary(context: Context, logs: List<SendLog>) {
        val success = logs.count { it.status == "SUCCESS" }
        val pending = logs.count { it.status == "PENDING" }
        val failed = logs.count { it.status == "FAILED" }
        val needLogin = logs.count { it.status == "NEED_LOGIN" }
        val title = if (success == 2) "今日火花已续" else "火花盒执行完成"
        val text = "成功 " + success + " · 待确认 " + pending +
            " · 失败 " + failed + " · 需登录 " + needLogin
        notify(context, 1001, title, text)
    }

    fun needLogin(context: Context, slot: Int) {
        val name = if (slot == 0) "账号 A" else "账号 B"
        notify(context, 1002, "需要重新登录", name + " 登录已失效，请打开火花盒重新扫码")
    }

    fun reminder(context: Context) {
        notify(context, 1003, "今天火花还没续", "打开火花盒看看今天的续火花状态")
    }

    private fun notify(context: Context, id: Int, title: String, text: String) {
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // 用户未授予通知权限时静默失败
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT)
                )
            }
        }
    }
}
