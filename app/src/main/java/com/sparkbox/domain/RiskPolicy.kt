package com.sparkbox.domain

import java.util.Random

/**
 * 风控模式。settingValue 为写入 Setting 表的原始字符串（risk_mode）。
 *
 * 设计原则：未知/脏数据一律兜底为 [CONSERVATIVE]，绝不因为配置损坏而变得激进。
 */
enum class RiskMode(val settingValue: String) {
    CONSERVATIVE("conservative"),
    BALANCED("balanced");

    companion object {
        /** 从设置字符串解析；大小写不敏感、忽略首尾空格，未知值或 null 兜底为保守模式。 */
        fun fromSetting(raw: String?): RiskMode {
            val key = raw?.trim()?.lowercase()
            return values().firstOrNull { it.settingValue == key } ?: CONSERVATIVE
        }
    }
}

/**
 * 某一风控模式下的全部发送参数（纯数据，无 Android 依赖）。
 *
 * @param mode 该组参数对应的模式，便于写进 SendLog.mode 事后核查
 * @param dailyLimit 每账号每天最多成功发送条数
 * @param minIntervalMs 同账号同方向两次成功发送的最小间隔（毫秒）
 * @param jitterMaxMs 发送前随机延迟的上限（毫秒），实际取值落在 [0, jitterMaxMs]
 * @param windowStart 发送时间窗开始小时（含）
 * @param windowEnd 发送时间窗结束小时（含）
 * @param retryLimit 失败后当天最多补发次数（0 表示当天不补发）
 */
data class RiskParams(
    val mode: RiskMode,
    val dailyLimit: Int,
    val minIntervalMs: Long,
    val jitterMaxMs: Long,
    val windowStart: Int,
    val windowEnd: Int,
    val retryLimit: Int
)

/** 本次判定的结果：允许发送（附随机延迟）或跳过（附原因）。 */
sealed class SendDecision {
    /** 允许发送；delayMs 为发送前应随机等待的毫秒数。 */
    data class Allow(val delayMs: Long) : SendDecision()

    /** 跳过发送；reason 说明具体原因。 */
    data class Skip(val reason: SkipReason) : SendDecision()
}

/** 跳过发送的原因。 */
enum class SkipReason(val message: String) {
    OUT_OF_WINDOW("不在发送时间窗内"),
    DAILY_LIMIT_REACHED("今日已达发送上限"),
    INTERVAL_NOT_ELAPSED("距上次成功发送不足最小间隔"),
    RETRY_DISABLED_BY_MODE("当前风控模式当天不补发"),
    RETRY_DISABLED_BY_SWITCH("补发开关未开启")
}

/**
 * 风控双模式的纯逻辑判定，不依赖 Android API，便于纯 JVM 单测。
 *
 * 保守（CONSERVATIVE）：每天 1 条、间隔 6 小时、随机延迟 0–5 分钟、窗口 09:00–20:00、失败当天不补发。
 * 平衡（BALANCED）：每天 1 条、间隔 4 小时、随机延迟 0–30 秒、窗口 09:00–22:00、窗口内失败补发 1 次。
 *
 * 两种模式都只改变「发不发、什么时候发」，不涉及验证码/滑块识别——遇到即停由上层负责。
 */
object RiskPolicy {

    private const val MINUTE_SECONDS = 60L
    private const val HOUR_MS = 60L * 60L * 1000L

    /** 保守模式参数。 */
    private val CONSERVATIVE_PARAMS = RiskParams(
        mode = RiskMode.CONSERVATIVE,
        dailyLimit = 1,
        minIntervalMs = 6 * HOUR_MS,
        jitterMaxMs = 5 * MINUTE_SECONDS * 1000L,
        windowStart = 9,
        windowEnd = 20,
        retryLimit = 0
    )

    /** 平衡模式参数。 */
    private val BALANCED_PARAMS = RiskParams(
        mode = RiskMode.BALANCED,
        dailyLimit = 1,
        minIntervalMs = 4 * HOUR_MS,
        jitterMaxMs = 30 * 1000L,
        windowStart = 9,
        windowEnd = 22,
        retryLimit = 1
    )

    /** 取某模式的参数组。 */
    fun paramsFor(mode: RiskMode): RiskParams = when (mode) {
        RiskMode.CONSERVATIVE -> CONSERVATIVE_PARAMS
        RiskMode.BALANCED -> BALANCED_PARAMS
    }

    /** now 是否在参数组的时间窗内（端点包含），复用 [ScheduleMath.isWithinWindow]。 */
    fun isWithinWindow(now: Long, params: RiskParams): Boolean =
        ScheduleMath.isWithinWindow(now, params.windowStart, params.windowEnd)

    /**
     * 随机延迟，落在 [0, params.jitterMaxMs] 的闭区间内。
     *
     * random 必须由调用方注入：测试传固定种子拿确定性结果，生产传共享的 Random。
     * 不用全局 Random，也不用 Random.nextLong(bound)——后者在 Android API 26 上不存在。
     */
    fun jitterMillis(params: RiskParams, random: Random): Long {
        val max = params.jitterMaxMs
        if (max <= 0L) return 0L
        // nextDouble() 落在 [0, 1)，乘以 max+1 后取整，结果均匀落在 [0, max]
        return (random.nextDouble() * (max + 1)).toLong().coerceIn(0L, max)
    }

    /**
     * 判定「此刻该不该发」。
     *
     * @param now 当前时刻（毫秒）
     * @param mode 当前风控模式
     * @param lastSuccessAt 该账号该方向上一次成功发送的时刻；没有则为 null
     * @param sentTodayCount 该账号今日已**成功**发送的条数（失败/跳过不计入）
     * @param retryEnabled 设置里的补发总开关，是总闸
     * @param isRetry 本次是否为失败后的补发
     * @param random 随机延迟来源，默认新建一个；测试请注入固定种子
     *
     * 规则：补发必须同时满足「总开关 retryEnabled」与「模式补发上限 > 0」，两者取小；
     * 保守模式即使 retryEnabled=true 也不补发。时间窗对首发与补发都生效。
     */
    fun decide(
        now: Long,
        mode: RiskMode,
        lastSuccessAt: Long?,
        sentTodayCount: Int,
        retryEnabled: Boolean,
        isRetry: Boolean,
        random: Random = Random(),
        ignoreWindow: Boolean = false
    ): SendDecision {
        val params = paramsFor(mode)

        // 1. 时间窗是所有自动发送（含补发）的前提；用户手动触发时由调用方显式跳过
        if (!ignoreWindow && !isWithinWindow(now, params)) {
            return SendDecision.Skip(SkipReason.OUT_OF_WINDOW)
        }

        // 2. 补发闸门：总开关是总闸，模式上限是上限，两者取小
        if (isRetry) {
            if (!retryEnabled) {
                return SendDecision.Skip(SkipReason.RETRY_DISABLED_BY_SWITCH)
            }
            if (params.retryLimit <= 0) {
                return SendDecision.Skip(SkipReason.RETRY_DISABLED_BY_MODE)
            }
        }

        // 3. 当天上限（按成功条数计，这样失败后的补发不会被自己的失败占掉名额）
        if (sentTodayCount >= params.dailyLimit) {
            return SendDecision.Skip(SkipReason.DAILY_LIMIT_REACHED)
        }

        // 4. 最小间隔；时钟回拨（now 早于 lastSuccessAt）同样视为未满足，偏保守
        if (lastSuccessAt != null && now - lastSuccessAt < params.minIntervalMs) {
            return SendDecision.Skip(SkipReason.INTERVAL_NOT_ELAPSED)
        }

        return SendDecision.Allow(jitterMillis(params, random))
    }
}
