package com.sparkbox.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResultJudgeTest {

    @Test
    fun echoTrueIsSuccess() {
        assertEquals(SendStatus.SUCCESS, ResultJudge.judge("chat_ready=true; echo=true", "早安"))
    }

    @Test
    fun chatNotReadyIsNeedLogin() {
        assertEquals(SendStatus.NEED_LOGIN, ResultJudge.judge("chat_ready=false; echo=false", "早安"))
    }

    @Test
    fun rateLimitWins() {
        assertEquals(SendStatus.LIMIT, ResultJudge.judge("chat_ready=true; echo=true; rate_limit=true", "早安"))
    }

    @Test
    fun echoFalseIsPending() {
        assertEquals(SendStatus.PENDING, ResultJudge.judge("chat_ready=true; echo=false", "早安"))
    }

    @Test
    fun missingEchoIsPending() {
        assertEquals(SendStatus.PENDING, ResultJudge.judge("chat_ready=true", "早安"))
    }

    @Test
    fun loginHintInEvidenceIsNeedLogin() {
        assertEquals(
            SendStatus.NEED_LOGIN,
            ResultJudge.judge("chat_ready=true; echo=false; login_hint=请先登录后操作", "早安")
        )
    }

    @Test
    fun detectsChineseLoginKeywords() {
        assertTrue(ResultJudge.detectLoginHint("请先登录"))
        assertTrue(ResultJudge.detectLoginHint("需要验证码"))
        assertTrue(ResultJudge.detectLoginHint("安全验证"))
        assertFalse(ResultJudge.detectLoginHint("今天天气不错"))
    }

    @Test
    fun detectsChineseRateLimitKeywords() {
        assertTrue(ResultJudge.detectRateLimit("操作频繁，请稍后再试"))
        assertTrue(ResultJudge.detectRateLimit("发送太频繁"))
        assertFalse(ResultJudge.detectRateLimit("发送成功"))
    }
}
