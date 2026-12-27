package app.civilight.pro.core.format; import app.civilight.pro.core.jvm.*

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 이 앱이 모르는 칸 지키기. [CvltJson]은 모르는 칸을 건너뛰므로 읽은 것을 그대로 다시 쓰면 그 칸이 없어진다
 * (더 새로운 앱이나 다른 프로그램이 더한 칸). 그런 칸이 있던 것만 원문을 기억했다가 다시 쓸 때 제자리에 붙인다.
 * 안쪽의 칸도 지킨다 — 목록 안의 것은 `id`로 짝을 찾는다. 기억은 읽은 폴더([ProjectFolder])가 살아 있는 동안만.
 */
internal class UnknownKeys {
    /** 읽은 원문([old])과, 그 가운데 이 앱이 아는 것만 다시 적은 모양([known]). */
    private class Strange(val old: JsonElement, val known: JsonElement)

    private val strange = HashMap<String, Strange>()

    /** [text]를 읽는다. 읽지 못하면 null. 모르는 칸이 있었으면 [key]로 기억한다. */
    fun <T : Any> decode(serializer: KSerializer<T>, text: String, key: (T) -> String): T? {
        // 거의 모든 파일은 여기서 끝난다: 모르는 칸이 하나도 없다.
        runCatching { Strict.decodeFromString(serializer, text) }.getOrNull()?.let { strange -= key(it); return it }
        val value = runCatching { CvltJson.decodeFromString(serializer, text) }.getOrNull() ?: return null
        strange[key(value)] = Strange(CvltJson.parseToJsonElement(text), CvltJson.encodeToJsonElement(serializer, value))
        return value
    }

    /** [value]를 적는다. [key]로 기억한 모르는 칸이 있으면 함께. */
    fun <T : Any> encode(serializer: KSerializer<T>, value: T, key: String): String {
        val s = strange[key] ?: return CvltJson.encodeToString(serializer, value)
        return graft(CvltJson.encodeToJsonElement(serializer, value), s.old, s.known).toString()
    }

    internal companion object {
        private val Strict = Json(CvltJson) { ignoreUnknownKeys = false }

        /** 지금 쓸 [now]에, 원문 [old]에는 있으나 앱이 아는 [known]에는 없던 칸을 붙인다. 사용자가 비우거나 뺀 것은 [known]에 있으므로 되살아나지 않는다. */
        fun graft(now: JsonElement, old: JsonElement?, known: JsonElement?): JsonElement = when {
            now is JsonObject && old is JsonObject && known is JsonObject ->
                JsonObject(now.mapValues { (k, v) -> graft(v, old[k], known[k]) } + old.filter { (k, v) -> k !in known && k !in now && v !is JsonNull })
            now is JsonArray && old is JsonArray && known is JsonArray && old.size == known.size -> {
                val ids = known.map(::idOf)
                JsonArray(
                    now.mapIndexed { i, v ->
                        // id가 없는 목록은 길이가 그대로일 때만 차례로 짝짓는다.
                        val at = idOf(v)?.let(ids::indexOf) ?: if (now.size == known.size) i else -1
                        graft(v, old.getOrNull(at), known.getOrNull(at))
                    },
                )
            }
            else -> now
        }

        private fun idOf(e: JsonElement): String? = ((e as? JsonObject)?.get("id") as? JsonPrimitive)?.content
    }
}
