package com.sparkbox.domain

/**
 * 根据聊天页注入脚本回传的 evidence 判定结果。
 * evidence 形如：chat_ready=true; echo=true; login_hint=; rate_limit=false
 */
object ResultJudge {

    private val LOGIN_HINTS = listOf("登录", "验证码", "安全验证", "身份验证", "扫码登录", "请先登录")
    private val RATE_HINTS = listOf("操作频繁", "访问频繁", "请求频繁", "发送太频繁", "稍后再试", "限流")

    fun judge(evidence: String, expected: String): SendStatus {
        val fields = parse(evidence)
        val echo = fields["echo"]
        val chatReady = fields["chat_ready"]
        val rateLimited = fields["rate_limit"]
        val loginHint = fields["login_hint"].orEmpty()

        if (rateLimited == "true") return SendStatus.LIMIT
        if (chatReady == "false") return SendStatus.NEED_LOGIN
        if (loginHint.isNotBlank() && detectLoginHint(loginHint)) return SendStatus.NEED_LOGIN
        if (echo == "true" && expected.isNotBlank()) return SendStatus.SUCCESS
        if (echo == "false") return SendStatus.PENDING
        // 回显字段缺失：按不确定处理，当天不重发
        return SendStatus.PENDING
    }

    fun detectLoginHint(text: String): Boolean = LOGIN_HINTS.any { text.contains(it) }

    fun detectRateLimit(text: String): Boolean = RATE_HINTS.any { text.contains(it) }

    private fun parse(evidence: String): Map<String, String> {
        val map = HashMap<String, String>()
        evidence.split(';', '\n').forEach { part ->
            val index = part.indexOf('=')
            if (index > 0) {
                map[part.substring(0, index).trim()] = part.substring(index + 1).trim()
            }
        }
        return map
    }
}
