package app.civilight.pro.web

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * 같은 파일을 휴대폰과 웹이 따로 고쳤을 때 하나로 합친다. 셋을 견준다: 갈라지기 전([base]) · 휴대폰의 지금 것 · 웹의 것.
 *
 * - 한쪽만 고친 칸은 고친 쪽. 한쪽이 지우고 다른 쪽이 고친 것은 고친 쪽(지우는 것보다 남기는 것이 낫다).
 * - 목록은 원소의 `id`로(없으면 값 그대로) 맞춘다. 양쪽이 더한 것은 모두 남는다.
 * - 같은 글을 양쪽이 다르게 고쳤으면 합칠 수 없다: 휴대폰의 것을 두고 [clash]를 세운다. 부르는 쪽이 웹의 것을 따로 둔다.
 *   숫자 · 켬끔은 글이 아니므로 휴대폰의 것(고친 때 `…At`은 늦은 것)으로 하고 만다.
 */
internal class JsonMerge {
    var clash = false
        private set

    fun of(base: JsonElement?, phone: JsonElement?, web: JsonElement?, name: String = ""): JsonElement? = when {
        phone == web || web == base -> phone
        phone == base -> web
        phone == null || phone is JsonNull -> web
        web == null || web is JsonNull -> phone
        phone is JsonObject && web is JsonObject -> fields(base as? JsonObject, phone, web)
        phone is JsonArray && web is JsonArray -> items(base as? JsonArray, phone, web)
        phone is JsonPrimitive && web is JsonPrimitive && !phone.isString && !web.isString -> {
            val p = phone.longOrNull
            val w = web.longOrNull
            if (name.endsWith("At") && p != null && w != null) JsonPrimitive(maxOf(p, w)) else phone
        }
        else -> { clash = true; phone }
    }

    private fun fields(base: JsonObject?, phone: JsonObject, web: JsonObject) = JsonObject(buildMap {
        for (k in phone.keys + web.keys) of(base?.get(k), phone[k], web[k], k)?.let { put(k, it) }
    })

    private fun items(base: JsonArray?, phone: JsonArray, web: JsonArray): JsonArray {
        val b = base.orEmpty().associateBy(::keyOf)
        val p = phone.associateBy(::keyOf)
        val w = web.associateBy(::keyOf)
        // 같은 원소가 둘 있으면 어느 것이 어느 것인지 알 수 없다.
        if (p.size != phone.size || w.size != web.size) { clash = true; return phone }
        fun stays(k: JsonElement): Boolean = when {
            k in p && k in w -> true
            k in p -> k !in b || p[k] != b[k]
            else -> k !in b || w[k] != b[k]
        }
        // 차례를 바꾼 쪽의 차례를 따른다. 둘 다 바꿨으면 휴대폰의 차례.
        val (first, second) = if (p.keys.toList() == b.keys.toList()) w.keys to p.keys else p.keys to w.keys
        val order = first.filterTo(ArrayList(), ::stays)
        var before: JsonElement? = null
        for (k in second) {
            if (k !in first) {
                if (!stays(k)) continue
                order.add(before?.let { order.indexOf(it) + 1 } ?: 0, k)
            }
            if (k in order) before = k
        }
        return JsonArray(order.map { k -> of(b[k], p[k], w[k])!! })
    }

    private fun keyOf(e: JsonElement): JsonElement = (e as? JsonObject)?.get("id")?.takeIf { (it as? JsonPrimitive)?.contentOrNull != null } ?: e
}
