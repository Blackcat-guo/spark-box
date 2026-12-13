package com.sparkbox.domain

import java.util.Calendar
import java.util.Random
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * RiskPolicy 单测：参数、时间窗边界、日上限、最小间隔、补发闸门、脏数据兜底、随机延迟。
 *
 * 所有时刻都固定在 2026-12-10 的 Asia/Shanghai，避免依赖机器当前时间与时区。
 */
class RiskPolicyTest {

    private lateinit var original: TimeZone

    @Before
    fun setUp() {
        original = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(original)
    }

    /** 2026-12-10 当天的 hour:minute。 */
    private fun at(hour: Int, minute: Int, second: Int = 0): Long =
        Calendar.getInstance().apply {
            clear()
            set(2026, 11, 10, hour, minute, second)
        }.timeInMillis

    private fun allow(decision: SendDecision): SendDecision.Allow {
        assertTrue("期望允许发送，实际为 $decision", decision is SendDecision.Allow)
        return decision as SendDecision.Allow
    }

    private fun skip(decision: SendDecision): SkipReason {
        assertTrue("期望跳过，实际为 $decision", decision is SendDecision.Skip)
        return (decision as SendDecision.Skip).reason
    }

    // ---------- 参数 ----------

    @Test
    fun `保守模式参数为每天一条六小时间隔五分钟抖动窄窗口且不补发`() {
        val params = RiskPolicy.paramsFor(RiskMode.CONSERVATIVE)
        assertEquals(RiskMode.CONSERVATIVE, params.mode)
        assertEquals(1, params.dailyLimit)
        assertEquals(6L * 60 * 60 * 1000, params.minIntervalMs)
        assertEquals(5L * 60 * 1000, params.jitterMaxMs)
        assertEquals(9, params.windowStart)
        assertEquals(20, params.windowEnd)
        assertEquals(0, params.retryLimit)
    }

    @Test
    fun `平衡模式参数为每天一条四小时间隔三十秒抖动宽窗口且补发一次`() {
        val params = RiskPolicy.paramsFor(RiskMode.BALANCED)
        assertEquals(RiskMode.BALANCED, params.mode)
        assertEquals(1, params.dailyLimit)
        assertEquals(4L * 60 * 60 * 1000, params.minIntervalMs)
        assertEquals(30L * 1000, params.jitterMaxMs)
        assertEquals(9, params.windowStart)
        assertEquals(22, params.windowEnd)
        assertEquals(1, params.retryLimit)
    }

    // ---------- 时间窗边界 ----------

    @Test
    fun `保守模式九点整点算窗口内`() {
        val params = RiskPolicy.paramsFor(RiskMode.CONSERVATIVE)
        assertTrue(RiskPolicy.isWithinWindow(at(9, 0), params))
    }

    @Test
    fun `保守模式二十点整点仍算窗口内`() {
        val params = RiskPolicy.paramsFor(RiskMode.CONSERVATIVE)
        assertTrue(RiskPolicy.isWithinWindow(at(20, 0), params))
    }

    @Test
    fun `保守模式二十点零一分算窗口外`() {
        val params = RiskPolicy.paramsFor(RiskMode.CONSERVATIVE)
        assertFalse(RiskPolicy.isWithinWindow(at(20, 1), params))
    }

    @Test
    fun `保守模式八点五十九分算窗口外`() {
        val params = RiskPolicy.paramsFor(RiskMode.CONSERVATIVE)
        assertFalse(RiskPolicy.isWithinWindow(at(8, 59), params))
    }

    @Test
    fun `平衡模式二十二点整点算窗口内而二十二点零一分算窗口外`() {
        val params = RiskPolicy.paramsFor(RiskMode.BALANCED)
        assertTrue(RiskPolicy.isWithinWindow(at(22, 0), params))
        assertFalse(RiskPolicy.isWithinWindow(at(22, 1), params))
    }

    @Test
    fun `窗口外直接跳过而不再看其它条件`() {
        val decision = RiskPolicy.decide(
            now = at(21, 0),
            mode = RiskMode.CONSERVATIVE,
            lastSuccessAt = null,
            sentTodayCount = 0,
            retryEnabled = true,
            isRetry = false
        )
        assertEquals(SkipReason.OUT_OF_WINDOW, skip(decision))
    }

    // ---------- 当天上限 ----------

    @Test
    fun `当天已达上限时跳过`() {
        val decision = RiskPolicy.decide(
            now = at(12, 0),
            mode = RiskMode.BALANCED,
            lastSuccessAt = null,
            sentTodayCount = 1,
            retryEnabled = true,
            isRetry = false
        )
        assertEquals(SkipReason.DAILY_LIMIT_REACHED, skip(decision))
    }

    // ---------- 最小间隔 ----------

    @Test
    fun `保守模式间隔五小时五十九分仍不足`() {
        val decision = RiskPolicy.decide(
            now = at(14, 59),
            mode = RiskMode.CONSERVATIVE,
            lastSuccessAt = at(9, 0),
            sentTodayCount = 0,
            retryEnabled = true,
            isRetry = false
        )
        assertEquals(SkipReason.INTERVAL_NOT_ELAPSED, skip(decision))
    }

    @Test
    fun `保守模式间隔正好六小时允许`() {
        val decision = RiskPolicy.decide(
            now = at(15, 0),
            mode = RiskMode.CONSERVATIVE,
            lastSuccessAt = at(9, 0),
            sentTodayCount = 0,
            retryEnabled = true,
            isRetry = false
        )
        allow(decision)
    }

    @Test
    fun `平衡模式间隔四小时允许而三小时五十九分拒绝`() {
        val notEnough = RiskPolicy.decide(
            now = at(12, 59),
            mode = RiskMode.BALANCED,
            lastSuccessAt = at(9, 0),
            sentTodayCount = 0,
            retryEnabled = true,
            isRetry = false
        )
        assertEquals(SkipReason.INTERVAL_NOT_ELAPSED, skip(notEnough))

        val enough = RiskPolicy.decide(
            now = at(13, 0),
            mode = RiskMode.BALANCED,
            lastSuccessAt = at(9, 0),
            sentTodayCount = 0,
            retryEnabled = true,
            isRetry = false
        )
        allow(enough)
    }

    @Test
    fun `时钟回拨时按未满足间隔处理`() {
        val decision = RiskPolicy.decide(
            now = at(9, 0),
            mode = RiskMode.BALANCED,
            lastSuccessAt = at(11, 0),
            sentTodayCount = 0,
            retryEnabled = true,
            isRetry = false
        )
        assertEquals(SkipReason.INTERVAL_NOT_ELAPSED, skip(decision))
    }

    // ---------- 补发闸门 ----------

    @Test
    fun `保守模式即使补发开关打开也拒绝补发`() {
        val decision = RiskPolicy.decide(
            now = at(12, 0),
            mode = RiskMode.CONSERVATIVE,
            lastSuccessAt = null,
            sentTodayCount = 0,
            retryEnabled = true,
            isRetry = true
        )
        assertEquals(SkipReason.RETRY_DISABLED_BY_MODE, skip(decision))
    }

    @Test
    fun `保守模式补发开关关闭同样拒绝补发`() {
        val decision = RiskPolicy.decide(
            now = at(12, 0),
            mode = RiskMode.CONSERVATIVE,
            lastSuccessAt = null,
            sentTodayCount = 0,
            retryEnabled = false,
            isRetry = true
        )
        // 总闸先于模式上限：开关关着就按开关报原因
        assertEquals(SkipReason.RETRY_DISABLED_BY_SWITCH, skip(decision))
    }

    @Test
    fun `平衡模式补发开关关闭时拒绝补发`() {
        val decision = RiskPolicy.decide(
            now = at(12, 0),
            mode = RiskMode.BALANCED,
            lastSuccessAt = null,
            sentTodayCount = 0,
            retryEnabled = false,
            isRetry = true
        )
        assertEquals(SkipReason.RETRY_DISABLED_BY_SWITCH, skip(decision))
    }

    @Test
    fun `平衡模式补发开关打开且窗口内允许补发`() {
        val decision = RiskPolicy.decide(
            now = at(21, 30),
            mode = RiskMode.BALANCED,
            lastSuccessAt = null,
            sentTodayCount = 0,
            retryEnabled = true,
            isRetry = true
        )
        allow(decision)
    }

    @Test
    fun `平衡模式补发窗口外仍拒绝`() {
        val decision = RiskPolicy.decide(
            now = at(22, 30),
            mode = RiskMode.BALANCED,
            lastSuccessAt = null,
            sentTodayCount = 0,
            retryEnabled = true,
            isRetry = true
        )
        assertEquals(SkipReason.OUT_OF_WINDOW, skip(decision))
    }

    @Test
    fun `补发在无同日成功记录时通过间隔检查`() {
        // 上次成功是前一天 09:00，今天 09:30 失败补发：间隔早已满足，允许
        val decision = RiskPolicy.decide(
            now = at(9, 30),
            mode = RiskMode.BALANCED,
            lastSuccessAt = at(9, 0) - 86_400_000L,
            sentTodayCount = 0,
            retryEnabled = true,
            isRetry = true
        )
        allow(decision)
    }

    @Test
    fun `补发同样受最小间隔约束`() {
        // 极端情况：同日 09:00 已成功，09:30 又要求补发——间隔闸门仍然生效，宁可不发
        val decision = RiskPolicy.decide(
            now = at(9, 30),
            mode = RiskMode.BALANCED,
            lastSuccessAt = at(9, 0),
            sentTodayCount = 0,
            retryEnabled = true,
            isRetry = true
        )
        assertEquals(SkipReason.INTERVAL_NOT_ELAPSED, skip(decision))
    }

    // ---------- 模式解析 ----------

    @Test
    fun `未知字符串兜底为保守模式`() {
        assertEquals(RiskMode.CONSERVATIVE, RiskMode.fromSetting("aggressive"))
        assertEquals(RiskMode.CONSERVATIVE, RiskMode.fromSetting(""))
        assertEquals(RiskMode.CONSERVATIVE, RiskMode.fromSetting("   "))
        assertEquals(RiskMode.CONSERVATIVE, RiskMode.fromSetting(null))
    }

    @Test
    fun `已知字符串解析且忽略大小写与空格`() {
        assertEquals(RiskMode.CONSERVATIVE, RiskMode.fromSetting("conservative"))
        assertEquals(RiskMode.CONSERVATIVE, RiskMode.fromSetting("CONSERVATIVE"))
        assertEquals(RiskMode.BALANCED, RiskMode.fromSetting("balanced"))
        assertEquals(RiskMode.BALANCED, RiskMode.fromSetting(" Balanced "))
    }

    // ---------- 随机延迟 ----------

    @Test
    fun `固定种子产出的抖动延迟确定且落在区间内`() {
        val conservative = RiskPolicy.paramsFor(RiskMode.CONSERVATIVE)
        val first = RiskPolicy.jitterMillis(conservative, Random(42L))
        val second = RiskPolicy.jitterMillis(conservative, Random(42L))
        assertEquals(first, second)
        assertTrue("延迟 $first 超出 [0, ${conservative.jitterMaxMs}]", first in 0..conservative.jitterMaxMs)
    }

    @Test
    fun `多次抽取的抖动延迟都不超过上限`() {
        for (mode in RiskMode.values()) {
            val params = RiskPolicy.paramsFor(mode)
            val random = Random(2026L)
            repeat(2000) {
                val delay = RiskPolicy.jitterMillis(params, random)
                assertTrue("$mode 延迟 $delay 超出 [0, ${params.jitterMaxMs}]", delay in 0..params.jitterMaxMs)
            }
        }
    }

    @Test
    fun `抖动上限为零时延迟恒为零`() {
        val params = RiskParams(
            mode = RiskMode.BALANCED,
            dailyLimit = 1,
            minIntervalMs = 0L,
            jitterMaxMs = 0L,
            windowStart = 9,
            windowEnd = 22,
            retryLimit = 1
        )
        repeat(100) {
            assertEquals(0L, RiskPolicy.jitterMillis(params, Random(it.toLong())))
        }
    }

    @Test
    fun `允许发送时带上注入随机源的延迟`() {
        val mode = RiskMode.CONSERVATIVE
        val params = RiskPolicy.paramsFor(mode)
        val decision = RiskPolicy.decide(
            now = at(12, 0),
            mode = mode,
            lastSuccessAt = null,
            sentTodayCount = 0,
            retryEnabled = true,
            isRetry = false,
            random = Random(7L)
        )
        val allowed = allow(decision)
        assertEquals(RiskPolicy.jitterMillis(params, Random(7L)), allowed.delayMs)
        assertTrue(allowed.delayMs in 0..params.jitterMaxMs)
    }

    @Test
    fun `保守模式二十点整点走完整判定仍允许`() {
        val decision = RiskPolicy.decide(
            now = at(20, 0),
            mode = RiskMode.CONSERVATIVE,
            lastSuccessAt = null,
            sentTodayCount = 0,
            retryEnabled = false,
            isRetry = false
        )
        allow(decision)
    }
}
