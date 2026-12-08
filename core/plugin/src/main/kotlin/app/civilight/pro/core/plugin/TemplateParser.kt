package app.civilight.pro.core.plugin

import app.civilight.pro.core.model.PageTemplate
import app.civilight.pro.core.model.TemplateField
import app.civilight.pro.core.model.TemplateSection
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * 페이지 템플릿(`*.template.json`, 형식 `civilight-template/1`)을 읽는다. 데이터만 — 실행 코드는 받지 않는다.
 * 지금은 앱에 들어 있는 것(사건)만 쓰고, 설치 화면은 없다.
 */
object TemplateParser {
    const val FORMAT = "civilight-template/1"
    const val MAX_BYTES = 64 * 1024
    private const val MAX_ROWS = 20
    private const val MAX_TEXT = 200

    class InvalidTemplate(message: String) : Exception(message)

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): PageTemplate {
        if (text.length > MAX_BYTES) throw InvalidTemplate("파일이 너무 큽니다")
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrElse { throw InvalidTemplate("JSON 형식이 아닙니다") }
        if (root.str("format") != FORMAT) throw InvalidTemplate("템플릿 파일이 아닙니다")
        val id = root.str("id")?.takeIf { it.isSafeId() } ?: throw InvalidTemplate("id가 없습니다")
        val kind = root.str("kind")?.takeIf { it.isSafeId() } ?: throw InvalidTemplate("kind가 없습니다")
        val infobox = (root["infobox"] as? JsonArray).orEmpty().take(MAX_ROWS).mapNotNull { e ->
            (e as? JsonObject)?.str("label")?.trim()?.take(MAX_TEXT)?.takeIf { it.isNotEmpty() }?.let(::TemplateField)
        }
        val sections = (root["sections"] as? JsonArray).orEmpty().take(MAX_ROWS).mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val h = o.str("heading")?.trim()?.take(MAX_TEXT)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            TemplateSection(h, o.str("hint")?.trim()?.take(MAX_TEXT).orEmpty())
        }
        return PageTemplate(id, kind, infobox, sections)
    }

    private fun String.isSafeId() = isNotEmpty() && length <= 64 && all { it.isLetterOrDigit() || it == '_' || it == '-' }
    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
}
