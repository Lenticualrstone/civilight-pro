package app.civilight.pro.core.link

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.io.ByteArrayOutputStream

/**
 * 최소 MQTT 3.1.1 패킷(OASIS 표준) — QoS 0만. 웹 link.js의 mqttStr · mqttPacket과 같은 바이트를 만든다.
 * 필요한 것: CONNECT · SUBSCRIBE · PUBLISH · PINGREQ · DISCONNECT 보내기, CONNACK · SUBACK · PUBLISH 읽기.
 */
internal object MqttCodec {
    const val CONNACK = 2
    const val PUBLISH = 3
    const val SUBACK = 9

    val PINGREQ = byteArrayOf(0xC0.toByte(), 0)
    val DISCONNECT = byteArrayOf(0xE0.toByte(), 0)

    fun str(s: String): ByteArray {
        val b = s.toByteArray(Charsets.UTF_8)
        return byteArrayOf((b.size shr 8).toByte(), (b.size and 0xff).toByte()) + b
    }

    /** 첫 바이트 + 남은 길이(가변 길이 정수) + 몸통. */
    fun packet(first: Int, vararg parts: ByteArray): ByteArray {
        val len = parts.sumOf { it.size }
        val out = ByteArrayOutputStream(len + 5)
        out.write(first)
        var x = len
        do {
            var d = x % 128
            x /= 128
            if (x > 0) d = d or 128
            out.write(d)
        } while (x > 0)
        parts.forEach { out.write(it) }
        return out.toByteArray()
    }

    /** 프로토콜 "MQTT" · 수준 4(3.1.1) · 깨끗한 세션 · 생존 30초. */
    fun connect(clientId: String): ByteArray =
        packet(0x10, byteArrayOf(0, 4, 'M'.code.toByte(), 'Q'.code.toByte(), 'T'.code.toByte(), 'T'.code.toByte(), 4, 0x02, 0, 30), str(clientId))

    fun subscribe(topic: String): ByteArray = packet(0x82, byteArrayOf(0, 1), str(topic), byteArrayOf(0))

    fun publish(topic: String, payload: ByteArray): ByteArray = packet(0x30, str(topic), payload)

    class Packet(val type: Int, val flags: Int, val body: ByteArray) {
        /** PUBLISH 몸통에서 주제(와 QoS>0이면 패킷 번호)를 뺀 내용. */
        fun publishPayload(): ByteArray {
            val topicLen = ((body[0].toInt() and 0xff) shl 8) or (body[1].toInt() and 0xff)
            var k = 2 + topicLen
            if ((flags shr 1) and 3 > 0) k += 2
            return body.copyOfRange(k, body.size)
        }
    }

    /** 웹소켓 틀 경계와 MQTT 패킷 경계가 달라도 읽도록 이어 붙여 둔다. */
    class Reader {
        private var buf = ByteArray(0)

        fun feed(bytes: ByteArray): List<Packet> {
            buf += bytes
            val out = mutableListOf<Packet>()
            var i = 0
            while (i < buf.size) {
                var mul = 1
                var len = 0
                var j = i + 1
                var complete = false
                while (j < buf.size) {
                    val d = buf[j++].toInt() and 0xff
                    len += (d and 127) * mul
                    mul *= 128
                    if (d and 128 == 0) { complete = true; break }
                    if (mul > 128 * 128 * 128) throw IllegalStateException("MQTT 길이가 깨졌어요")
                }
                if (!complete || j + len > buf.size) break // 나머지는 다음 틀에서
                val first = buf[i].toInt() and 0xff
                out += Packet(first shr 4, first and 0x0f, buf.copyOfRange(j, j + len))
                i = j + len
            }
            buf = buf.copyOfRange(i, buf.size)
            return out
        }
    }
}

/**
 * 중계 하나(MQTT over WSS)에 붙어 주제 하나를 구독한다. 웹 link.js의 mqttConnect와 같은 순서:
 * 웹소켓(하위 규약 `mqtt`) → CONNECT → CONNACK → SUBSCRIBE → SUBACK(여기서 연결됨) → 20초마다 PINGREQ.
 */
internal class MqttRelay(
    val url: String,
    private val topic: String,
    private val http: OkHttpClient,
    private val scope: CoroutineScope,
    private val onPayload: (ByteArray) -> Unit,
) {
    private var ws: WebSocket? = null
    private var ping: Job? = null
    private val ready = CompletableDeferred<Boolean>()
    @Volatile private var closed = false

    /** 8초 안에 구독까지 끝나면 true. */
    suspend fun connect(timeoutMs: Long = 8_000): Boolean {
        val reader = MqttCodec.Reader()
        val req = Request.Builder().url(url).header("Sec-WebSocket-Protocol", "mqtt").build()
        ws = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(MqttCodec.connect("civ-" + randomBytes(6).toHex()).toByteString())
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val packets = try { reader.feed(bytes.toByteArray()) } catch (e: Exception) { webSocket.cancel(); return }
                for (p in packets) when (p.type) {
                    MqttCodec.CONNACK ->
                        if (p.body.size < 2 || p.body[1].toInt() != 0) { ready.complete(false); webSocket.close(1000, null) }
                        else webSocket.send(MqttCodec.subscribe(topic).toByteString())
                    MqttCodec.SUBACK -> if (ready.complete(true)) startPing(webSocket)
                    MqttCodec.PUBLISH -> onPayload(p.publishPayload())
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                // 주소 · 내용은 남기지 않고 실패 종류만(진단용).
                android.util.Log.w("CivLink", "중계 웹소켓 실패 ${url.substringAfter("//").substringBefore(':')}: ${t.javaClass.name} ${t.message.orEmpty().take(120)} · 응답 ${response?.code}")
                ended()
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { ended() }
        })
        val ok = withTimeoutOrNull(timeoutMs) { ready.await() } == true
        if (!ok) close()
        return ok
    }

    private fun startPing(webSocket: WebSocket) {
        ping = scope.launch {
            while (isActive) {
                delay(20_000)
                webSocket.send(MqttCodec.PINGREQ.toByteString())
            }
        }
    }

    private fun ended() {
        ready.complete(false)
        ping?.cancel()
    }

    fun publish(bytes: ByteArray) {
        if (!closed) ws?.send(MqttCodec.publish(topic, bytes).toByteString())
    }

    fun close() {
        if (closed) return
        closed = true
        ping?.cancel()
        ws?.let {
            it.send(MqttCodec.DISCONNECT.toByteString())
            it.close(1000, null)
        }
    }
}
