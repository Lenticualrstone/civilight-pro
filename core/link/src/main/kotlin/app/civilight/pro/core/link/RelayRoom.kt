package app.civilight.pro.core.link

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import kotlin.math.abs

/**
 * 방 하나: 공개 중계 둘에 모두 붙고, 암호화한 쪽지(JSON)를 주고받는다(웹 link.js의 relayRoom).
 * - 받은 쪽지: 못 열거나 · 내가 보낸 것(`from`) · 이미 받은 것(`id`) · 2분 넘은 것(`ts`)은 버린다.
 * - 보낼 쪽지: `from` · `id`(무작위 8바이트 hex) · `ts`(밀리초)를 붙여 봉하고 붙은 중계 모두에 보낸다.
 * 중계는 방 번호(무작위)와 암호문만 본다.
 */
internal class RelayRoom(
    code: LinkCode,
    private val me: String,
    private val http: OkHttpClient,
    private val scope: CoroutineScope,
    /** 진단 한 줄. 소켓 스레드에서도 부른다. */
    private val onDiag: (String) -> Unit,
    private val onNote: suspend (JsonObject) -> Unit,
) : LinkRoom {
    private val key = NoteKey(code.secret, code.room)
    private val topic = code.topic
    private val seen = HashSet<String>()
    /** 붙는 중인 것까지 모두 — 붙는 도중에 [close]해도 소켓이 남지 않는다. */
    private var relays: List<MqttRelay> = emptyList()

    override suspend fun open(): List<String> = open(RELAYS)

    /** 중계 모두에 동시에 붙어 본다. 붙은 중계 주소 목록(비면 실패 · 도중에 닫음). */
    suspend fun open(urls: List<String>): List<String> {
        val tried = urls.map { url ->
            MqttRelay(url, topic, http, scope, onDiag, onPayload = { bytes -> scope.launch { receive(bytes) } })
        }
        relays = tried
        val joined = tried.map { r -> scope.async { if (r.connect()) r else null } }.awaitAll().filterNotNull()
        relays = joined
        return joined.map { it.url }
    }

    private suspend fun receive(bytes: ByteArray) {
        val plain = key.open(bytes) ?: return
        val m = runCatching { Json.parseToJsonElement(plain.toString(Charsets.UTF_8)).jsonObject }.getOrNull() ?: return
        val id = m.str("id") ?: return
        val ts = m["ts"]?.jsonPrimitive?.doubleOrNull ?: return
        if (m.str("from") == me || abs(System.currentTimeMillis() - ts) > 120_000) return
        if (!seen.add(id)) return
        onNote(m)
    }

    override fun send(fields: Map<String, JsonElement>) {
        val obj = JsonObject(
            mapOf(
                "from" to JsonPrimitive(me),
                "id" to JsonPrimitive(randomBytes(8).toHex()),
                "ts" to JsonPrimitive(System.currentTimeMillis()),
            ) + fields,
        )
        val sealed = key.seal(obj.toString().toByteArray(Charsets.UTF_8))
        relays.forEach { it.publish(sealed) }
    }

    override fun close() {
        relays.forEach { it.close() }
        relays = emptyList()
    }

    companion object {
        /** 공개 시험용 브로커 — 계정 없이 쓰고 언제든 막힐 수 있다. 하나만 붙어도 된다. */
        val RELAYS = listOf("wss://broker.emqx.io:8084/mqtt", "wss://broker.hivemq.com:8884/mqtt")
    }
}

internal fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
