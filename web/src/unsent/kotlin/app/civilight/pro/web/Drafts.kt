package app.civilight.pro.web

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 입력 칸에 쓰던 글(앱의 `session.json`, `SessionStore`). 휴대폰으로 가지 않으므로 이 창이 끝까지 맡는다.
 *
 * 앱은 켤 때마다 서재에 없는 것(장 · 페이지 …)에 쓰던 글을 치운다(`SessionStore.tidy`). 웹에서는 숨긴 프로젝트를 잠그거나 다시 이을 때마다 앱을 새로 띄우므로,
 * 지금 보이지 않는 것의 글은 여기 따로 두었다가([carry]) 그것이 다시 보일 때 돌려준다.
 *
 * 있던 글을 고치던 것(`editing`)은 넘기지 않는다. 고친 데까지는 이미 파일로 적혔고, 그 사이 휴대폰에서 같은 글을 고쳤을 수 있다 —
 * 옛 글을 쥔 편집이 되살아나면 화면을 떠날 때 휴대폰의 것을 덮는다. 편집하느라 옆에 둔 새 글(`…+new`)은 제자리로 돌려놓는다.
 */
internal class Drafts {
    private val parked = LinkedHashMap<String, JsonElement>()

    /** 새로 띄울 앱에 줄 `session.json`. [last] = 앞의 앱이 남긴 것, [paths] = 새 앱의 파일들. */
    fun carry(last: ByteArray?, paths: Set<String>): ByteArray? {
        val o = parse(last)
        val living = paths.flatMapTo(HashSet()) { p -> p.split('/').map { it.substringBefore('.') } }
        // 앱의 규칙과 같다: 화면이 id 뒤에 무엇을 붙였을 수 있으므로 앞부분이라도 있는 것이면 보이는 것이다.
        fun seen(key: String) = IdInKey.findAll(key).all { m -> m.groupValues[1].let { id -> id.indices.any { id.substring(0, it + 1) in living } } }
        val all = parked + settled(draftsIn(o))
        parked.clear()
        val here = all.filter { (key, d) -> seen(key).also { if (!it) parked[key] = d } }
        if (o == null && here.isEmpty()) return null
        return JsonObject(o.orEmpty() + (DRAFTS to JsonObject(here))).toString().encodeToByteArray()
    }

    /** 아직 원고에 넣지 않은 새 글이 있는지. 있던 글을 고치던 것은 끊기 전에 파일로 적히므로 세지 않는다. */
    fun any(session: ByteArray?): Boolean = (parked + settled(draftsIn(parse(session)))).values.any { !it.str("text").isNullOrBlank() }

    fun forget() = parked.clear()

    private fun settled(drafts: Map<String, JsonElement>): Map<String, JsonElement> {
        val edits = drafts.filterValues { it.str("editing") != null }.keys
        return LinkedHashMap(drafts).apply { for (k in edits) { remove(k); remove(k + ASIDE)?.let { put(k, it) } } }
    }

    private fun JsonElement.str(k: String): String? = ((this as? JsonObject)?.get(k) as? JsonPrimitive)?.contentOrNull
    private fun draftsIn(o: JsonObject?): Map<String, JsonElement> = (o?.get(DRAFTS) as? JsonObject).orEmpty()
    private fun parse(bytes: ByteArray?): JsonObject? = bytes?.let { b -> runCatching { Json.parseToJsonElement(b.decodeToString()) as? JsonObject }.getOrNull() }

    private companion object {
        const val DRAFTS = "drafts"
        /** 원고 화면이 편집하는 동안 옆에 둔 새 글의 열쇠 끝(`Writer.asideKey`). */
        const val ASIDE = "+new"
        /** `SessionStore.IdInKey`와 같다. */
        val IdInKey = Regex("(?:^|[^a-z0-9_-])((?:prj|ch|pg|nt|map)_[a-z0-9_-]+)")
    }
}
