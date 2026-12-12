package app.civilight.pro.core.link

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** 데이터 채널 한 번에 보내는 글자 수(웹 link.js `CHUNK`와 같음 — 브라우저 한도 256KB보다 넉넉히 작게). */
internal const val CHUNK = 48_000

/**
 * 큰 내용(`b`, base64)을 나눠 보낼 쪽지들(웹 link.js `sendBig`과 같게).
 * - `b`가 없거나(null → `b: null`) [CHUNK] 이하면 한 쪽지, `more` 없음.
 * - 길면 [CHUNK]씩, 마지막만 `more: false` · 나머지는 `more: true`.
 */
internal fun chunked(base: JsonObject, b: String?, size: Int = CHUNK): List<JsonObject> {
    if (b == null || b.length <= size) return listOf(JsonObject(base + ("b" to (b?.let(::JsonPrimitive) ?: JsonNull))))
    return (b.indices step size).map { i ->
        JsonObject(base + mapOf("b" to JsonPrimitive(b.substring(i, minOf(i + size, b.length))), "more" to JsonPrimitive(i + size < b.length)))
    }
}

/**
 * 나눠 온 쪽지 잇기(웹 link.js `wrapChannel`과 같게). `more`가 있는 쪽지만 모으고,
 * 열쇠 = `t` + (`s`가 있으면 `s`, 없으면 `p`). 마지막 조각에서 `b`를 이어 붙이고 `more`를 뺀 쪽지를 돌려준다.
 */
internal class Reassembler {
    private val parts = HashMap<String, StringBuilder>()

    /** 다 모였으면 온전한 쪽지, 아직이면 null. `more`가 없는 쪽지는 그대로. */
    fun accept(m: JsonObject): JsonObject? {
        val more = m["more"] ?: return m
        val id = (m["s"] as? JsonPrimitive)?.contentOrNull ?: m.str("p")
        val key = "${m.str("t")}|$id"
        val sb = parts.getOrPut(key) { StringBuilder() }
        m.str("b")?.let(sb::append)
        if ((more as? JsonPrimitive)?.booleanOrNull == true) return null
        parts.remove(key)
        return JsonObject(m - "more" + ("b" to JsonPrimitive(sb.toString())))
    }

    fun clear() = parts.clear()
}
