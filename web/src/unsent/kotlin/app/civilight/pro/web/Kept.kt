package app.civilight.pro.web

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/**
 * 이 브라우저가 기억한 휴대폰의 장부(순수한 값). 휴대폰에서 「이 컴퓨터 기억」을 켰을 때만 생긴다.
 *
 * 휴대폰은 열쇠를 하나만 쥐고, 이쪽이 새 열쇠를 적었다고(`kept`) 한 뒤에야 제 것을 바꾼다. 그 답이 가다가 사라졌을 수 있으므로
 * 이쪽은 휴대폰이 아직 쥐고 있을 수 있는 앞의 열쇠([Phone.keys])도 함께 기다린다. 휴대폰이 어느 하나로 들어오면
 * 그것이 휴대폰의 열쇠이니 나머지는 버린다([entered]). 그래서 어느 쪽지에서 끊겨도 휴대폰의 열쇠는 늘 여기 있다.
 */
data class KeptPhones(
    /** 이 브라우저의 무작위 이름. 휴대폰이 같은 컴퓨터를 두 번 적지 않게 한다. */
    val me: String? = null,
    val phones: List<Phone> = emptyList(),
) {
    /** 방 하나의 이름과 비밀(base64url). QR에 든 것과 같은 꼴. */
    data class Key(val room: String, val secret: String)

    /** [keys]는 새것부터. */
    data class Phone(val id: String, val device: String, val lastUsed: Long, val keys: List<Key>)

    val rooms: List<Key> get() = phones.flatMap { it.keys }

    fun of(room: String): Phone? = phones.firstOrNull { p -> p.keys.any { it.room == room } }

    /** 휴대폰이 [room]으로 들어왔다. */
    fun entered(room: String, now: Long): KeptPhones = copy(
        phones = phones.map { p -> p.keys.firstOrNull { it.room == room }?.let { p.copy(lastUsed = now, keys = listOf(it)) } ?: p },
    )

    /** 휴대폰 [id]가 새 열쇠를 건넸다. 앞의 것은 아직 버리지 않는다. 처음이면 이 브라우저의 이름을 [name]으로 짓는다. */
    fun keep(id: String, device: String, key: Key, now: Long, name: String): KeptPhones {
        val old = phones.firstOrNull { it.id == id }?.keys.orEmpty().filter { it.room != key.room }
        val next = Phone(id, device, now, (listOf(key) + old).take(KEYS))
        return copy(me = me ?: name, phones = (listOf(next) + phones.filter { it.id != id }).sortedByDescending { it.lastUsed }.take(PHONES))
    }

    fun forget(id: String): KeptPhones = phones.filter { it.id != id }.let { if (it.isEmpty()) KeptPhones() else copy(phones = it) }

    /** 30일 동안 쓰지 않은 것을 뺀다. 시계가 뒤로 돌아가 앞날에 쓴 것이 되어 있으면 지금 쓴 것으로 본다. */
    fun fresh(now: Long): KeptPhones {
        val left = phones.map { if (it.lastUsed > now) it.copy(lastUsed = now) else it }.filter { now - it.lastUsed < KEEP_MS }
        return if (left.isEmpty()) KeptPhones() else copy(phones = left)
    }

    /** 적을 것이 없으면 null(자리째 지운다). */
    fun write(): String? = if (phones.isEmpty()) null else JsonObject(
        mapOf(
            "v" to JsonPrimitive(1), "me" to JsonPrimitive(me),
            "phones" to JsonArray(phones.map { p ->
                JsonObject(mapOf(
                    "id" to JsonPrimitive(p.id), "device" to JsonPrimitive(p.device), "lastUsed" to JsonPrimitive(p.lastUsed),
                    "keys" to JsonArray(p.keys.map { JsonObject(mapOf("r" to JsonPrimitive(it.room), "k" to JsonPrimitive(it.secret))) }),
                ))
            }),
        ),
    ).toString()

    companion object {
        const val KEEP_MS = 30L * 24 * 60 * 60 * 1000
        private const val PHONES = 3
        /** 보통은 둘(새것과 앞의 것). 답을 잃은 뒤 QR로 다시 이으면 휴대폰의 열쇠가 무엇인지 몰라 더 쌓인다. */
        private const val KEYS = 4
        private val ID = Regex("[A-Za-z0-9_-]{8,64}")
        private val ROOM = Regex("[A-Za-z0-9_-]{16}")
        private val SECRET = Regex("[A-Za-z0-9_-]{22}")

        fun isId(text: String?): Boolean = text != null && ID.matches(text)

        /** 12바이트 방 · 16바이트 비밀이 아니면 null. */
        fun key(room: String?, secret: String?): Key? =
            if (room != null && secret != null && ROOM.matches(room) && SECRET.matches(secret)) Key(room, secret) else null

        /** 읽지 못하면 빈 장부. 깨진 줄만 뺀다. */
        fun read(text: String?): KeptPhones = runCatching {
            fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
            val o = Json.parseToJsonElement(text ?: return KeptPhones()).jsonObject
            val me = o.text("me")?.takeIf(::isId) ?: return KeptPhones()
            val phones = o["phones"]?.jsonArray.orEmpty().mapNotNull { e ->
                val p = e as? JsonObject ?: return@mapNotNull null
                val id = p.text("id")?.takeIf(::isId) ?: return@mapNotNull null
                val keys = (p["keys"] as? JsonArray).orEmpty().mapNotNull { k -> (k as? JsonObject)?.let { key(it.text("r"), it.text("k")) } }
                if (keys.isEmpty()) null else Phone(id, p.text("device") ?: "휴대폰", (p["lastUsed"] as? JsonPrimitive)?.longOrNull ?: 0L, keys.take(KEYS))
            }.distinctBy { it.id }.take(PHONES)
            if (phones.isEmpty()) KeptPhones() else KeptPhones(me, phones)
        }.getOrDefault(KeptPhones())
    }
}
