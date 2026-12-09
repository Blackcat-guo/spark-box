package com.sparkbox.domain

/** 消息模板：只支持四个内置变量，未知变量原样保留；输出硬上限 50 个字符（抖音私信风控保守值）。 */
object TemplateEngine {
    const val MAX_MESSAGE_CHARS = 50
    private val VARIABLES = Regex("\\{(date|days|nickname|time)\\}")

    fun render(template: String, ctx: Map<String, String>): String {
        val replaced = VARIABLES.replace(template) { match ->
            ctx[match.groupValues[1]] ?: match.value
        }
        return if (replaced.length > MAX_MESSAGE_CHARS) replaced.take(MAX_MESSAGE_CHARS) else replaced
    }

    /**
     * 从模板列表随机挑一条。random 返回 [0,1)，默认 Math.random；
     * 注入固定值即可在单测中断言选择结果。
     */
    fun pickRandom(templates: List<String>, random: () -> Double = { Math.random() }): String {
        require(templates.isNotEmpty()) { "模板列表不能为空" }
        if (templates.size == 1) return templates[0]
        val value = random().coerceIn(0.0, 0.999999999999)
        return templates[(value * templates.size).toInt()]
    }
}
