package app.civilight.pro.core.link

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/** 스캔 없이 다시 이을 수 있는 컴퓨터 하나. 열쇠는 밖에 내놓지 않는다. */
data class KeptBrowser(
    /** 그 브라우저가 스스로 지은 무작위 이름. 같은 컴퓨터를 다시 스캔해도 같다. */
    val id: String,
    /** 화면에 보일 이름(예: 「Chrome · macOS」). */
    val name: String,
    /** 마지막으로 이어진 시각(1970년부터 밀리초). */
    val lastUsed: Long,
)

/** 기억한 것을 지우기까지. 마지막으로 이은 때부터 센다. 웹(link.js가 있는 갈래)도 같은 날수를 쓴다. */
internal const val KEEP_MS = 30L * 24 * 60 * 60 * 1000

/**
 * 기억한 컴퓨터의 장부(순수한 값). 컴퓨터마다 열쇠는 **하나**뿐이다.
 *
 * 열쇠를 바꾸는 약속: 휴대폰은 웹이 새 열쇠를 적었다고(`kept`) 한 뒤에만 제 것을 바꾼다. 웹은 휴대폰이 아직 쥐고 있을 수 있는
 * 앞의 열쇠를 버리지 않고 함께 기다린다. 그래서 어느 쪽지에서 끊겨도 휴대폰의 열쇠는 늘 웹이 기다리는 것 가운데 있다.
 */
internal data class KeptBook(
    /** 이 휴대폰의 무작위 이름. 웹이 같은 휴대폰을 두 번 적지 않게 한다. 한 번도 기억하지 않았으면 null. */
    val me: String? = null,
    val entries: List<Entry> = emptyList(),
) {
    data class Entry(val browser: KeptBrowser, val code: LinkCode)

    /** 최근에 이은 것부터. */
    val browsers: List<KeptBrowser> get() = entries.map { it.browser }.sortedByDescending { it.lastUsed }

    fun code(id: String): LinkCode? = entries.firstOrNull { it.browser.id == id }?.code

    fun named(): KeptBook = if (me != null) this else copy(me = randomBytes(12).toHex())

    /** [id]를 새 열쇠로 적는다(있으면 갈아 끼움). */
    fun keep(id: String, name: String, code: LinkCode, now: Long): KeptBook =
        copy(entries = entries.filter { it.browser.id != id } + Entry(KeptBrowser(id, name, now), code))

    fun used(id: String, now: Long): KeptBook =
        copy(entries = entries.map { if (it.browser.id == id) it.copy(browser = it.browser.copy(lastUsed = now)) else it })

    fun forget(id: String): KeptBook = copy(entries = entries.filter { it.browser.id != id })

    /** 30일 동안 쓰지 않은 것을 뺀다. 시계가 뒤로 돌아가 앞날에 쓴 것이 되어 있으면 지금 쓴 것으로 본다. */
    fun fresh(now: Long): KeptBook = copy(
        entries = entries.map { if (it.browser.lastUsed > now) it.copy(browser = it.browser.copy(lastUsed = now)) else it }
            .filter { now - it.browser.lastUsed < KEEP_MS },
    )

    fun write(): String {
        val rows = entries.map { (b, code) ->
            JsonObject(
                mapOf(
                    "id" to JsonPrimitive(b.id), "name" to JsonPrimitive(b.name), "lastUsed" to JsonPrimitive(b.lastUsed),
                    "r" to JsonPrimitive(code.roomText), "k" to JsonPrimitive(code.secretText),
                ),
            )
        }
        return JsonObject(listOfNotNull("v" to JsonPrimitive(1), me?.let { "me" to JsonPrimitive(it) }, "browsers" to JsonArray(rows)).toMap()).toString()
    }

    companion object {
        private val ID = Regex("[A-Za-z0-9_-]{8,64}")

        fun isId(text: String?): Boolean = text != null && ID.matches(text)

        /** 읽지 못하면 null. 줄 하나가 깨졌으면 그 줄만 뺀다. 오류의 글에는 원문이 섞이므로 밖으로 던지지 않는다. */
        fun read(text: String): KeptBook? = runCatching {
            val o = Json.parseToJsonElement(text).jsonObject
            KeptBook(
                me = o.str("me")?.takeIf(::isId),
                entries = o["browsers"]?.jsonArray.orEmpty().mapNotNull { e ->
                    val b = e as? JsonObject ?: return@mapNotNull null
                    val id = b.str("id")?.takeIf(::isId) ?: return@mapNotNull null
                    val code = LinkCode.of(b.str("r"), b.str("k")) ?: return@mapNotNull null
                    Entry(KeptBrowser(id, b.str("name").orEmpty(), (b["lastUsed"] as? JsonPrimitive)?.longOrNull ?: 0L), code)
                }.distinctBy { it.browser.id },
            )
        }.getOrNull()
    }
}
