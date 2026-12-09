package com.sparkbox.webview

/** Cookie 头解析/序列化/脱敏。日志与 UI 只允许使用 maskCookie 后的文本。 */
object CookieCodec {

    fun parseCookieHeader(header: String): List<Pair<String, String>> {
        if (header.isBlank()) return emptyList()
        return header.split(';').mapNotNull { part ->
            val index = part.indexOf('=')
            if (index <= 0) null
            else {
                val name = part.substring(0, index).trim()
                val value = part.substring(index + 1).trim()
                if (name.isEmpty()) null else name to value
            }
        }
    }

    fun toCookieHeader(cookies: List<Pair<String, String>>): String =
        cookies.joinToString("; ") { it.first + "=" + it.second }

    /** 键保留、值统一替换为 ***，用于日志与日志导出。 */
    fun maskCookie(header: String): String =
        parseCookieHeader(header).joinToString("; ") { it.first + "=***" }
}
