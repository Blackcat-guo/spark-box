package com.sparkbox.domain

import java.util.Calendar

/**
 * 纯时间参数调度计算，不依赖系统当前时刻，便于单测。
 * 时间均为本地时区解释（App 只在本机使用）。
 */
object ScheduleMath {

    /** 返回距下一个 hour:00 的毫秒数；now 恰在整点时返回 24 小时。 */
    fun nextHourMillis(hour: Int, now: Long): Long {
        require(hour in 0..23) { "小时必须在 0..23" }
        val target = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now) add(Calendar.DAY_OF_MONTH, 1)
        }
        return target.timeInMillis - now
    }

    /** 当前小时是否在 [windowStart, windowEnd] 内（端点包含）。开始大于结束视为非法窗口，返回 false。 */
    fun isWithinWindow(now: Long, windowStart: Int, windowEnd: Int): Boolean {
        if (windowStart !in 0..23 || windowEnd !in 0..23) return false
        if (windowStart > windowEnd) return false
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return minuteOfDay in (windowStart * 60)..(windowEnd * 60)
    }
}
