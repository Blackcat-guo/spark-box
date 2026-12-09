package com.sparkbox.domain

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 模板列表与 Setting(templates_json) 的编解码，纯 JVM 可测。 */
object TemplatePersistence {

    fun encode(templates: List<String>): String =
        Json.encodeToString(templates.map { it.trim() }.filter { it.isNotEmpty() })

    fun decode(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            Json.decodeFromString<List<String>>(json)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
