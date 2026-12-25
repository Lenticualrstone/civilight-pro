package app.civilight.pro.core.format

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 깨진 JSON에서 읽히는 것만 살리는 도우미(순수 함수). */
internal object Salvage {
    /** 살려 낸 값과, 통째로든 일부든 잃은 칸 이름. */
    class Result<T>(val value: T, val lost: Set<String>)

    /** JSON 물건이면 그것, 아니면(끊김 · 다른 모양) null. */
    fun obj(text: String): JsonObject? = runCatching { CvltJson.parseToJsonElement(text) as? JsonObject }.getOrNull()

    /**
     * 칸마다 따로 읽는다. 읽지 못하는 칸은 처음 값, 목록이면 읽히는 항목만 남긴다.
     * [base]는 꼭 있어야 하는 칸(처음 값이 없는 것) — [obj]에 읽히는 값이 있으면 그것이 이긴다.
     */
    fun <T> byField(serializer: KSerializer<T>, obj: JsonObject, base: Map<String, JsonElement> = emptyMap()): Result<T>? {
        fun read(m: Map<String, JsonElement>): T? = runCatching { CvltJson.decodeFromJsonElement(serializer, JsonObject(m)) }.getOrNull()
        read(base + obj)?.let { return Result(it, emptySet()) }
        val good = LinkedHashMap(base)
        val lost = LinkedHashSet<String>()
        for ((key, value) in obj) {
            if (read(base + (key to value)) != null) { good[key] = value; continue }
            lost += key
            if (value is JsonArray) {
                val items = value.filter { read(base + (key to JsonArray(listOf(it)))) != null }
                if (items.isNotEmpty()) good[key] = JsonArray(items)
            }
        }
        return read(good)?.let { Result(it, lost) }
    }

    /** 글 칸 하나. 파일이 도중에 끊겨도 그 칸까지 남아 있으면 찾는다(맨 처음 나오는 것). */
    fun string(text: String, key: String): String? {
        (obj(text)?.get(key) as? JsonPrimitive)?.takeIf { it.isString }?.let { return it.content }
        val raw = Regex("\"" + key + "\"\\s*:\\s*(\"[^\"\\\\]*(?:\\\\.[^\"\\\\]*)*\")").find(text)?.groupValues?.get(1) ?: return null
        return runCatching { (CvltJson.parseToJsonElement(raw) as JsonPrimitive).content }.getOrNull()
    }
}
