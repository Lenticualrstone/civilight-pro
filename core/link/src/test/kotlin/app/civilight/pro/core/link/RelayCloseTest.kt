package app.civilight.pro.core.link

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Test
import java.io.Closeable
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 취소한 뒤 소켓이 남지 않는지 — 이 기계 안의 가짜 중계와 진짜 웹소켓으로. */
class RelayCloseTest {
    private val code = LinkCode.parse("CVL1.qMBgdb70AIEtqVh4.fNW8uOaiuyUHlLL9k0ievQ")!!
    private val http = linkHttp()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))

    @After fun shutdown() {
        scope.cancel()
        http.shutdown()
    }

    private fun room() = RelayRoom(code, "phone", http, scope, onDiag = {}) {}

    /** 답하지 않는 중계에 붙는 동안 취소하면 8초를 기다리지 않고 바로 끊는다. */
    @Test fun closeWhileConnecting() = FakeBroker(Mute.Always).use { broker ->
        runBlocking {
            val room = room()
            val opening = scope.async { room.open(listOf(broker.url)) }
            assertTrue(broker.accepted.await(10, TimeUnit.SECONDS))
            room.close()
            assertEquals(emptyList(), withTimeout(6_000) { opening.await() })
            assertTrue(broker.gone.await(6, TimeUnit.SECONDS), "소켓이 남음")
        }
    }

    /** 시도의 코루틴이 멈춰도(release) 소켓이 닫힌다. */
    @Test fun cancelWhileConnecting() = FakeBroker(Mute.Always).use { broker ->
        runBlocking {
            val room = room()
            val opening = scope.async { room.open(listOf(broker.url)) }
            assertTrue(broker.accepted.await(10, TimeUnit.SECONDS))
            scope.cancel()
            withTimeoutOrNull(6_000) { opening.join() }
            assertTrue(broker.gone.await(6, TimeUnit.SECONDS), "소켓이 남음")
        }
    }

    /** 웹소켓은 열렸는데 MQTT CONNACK이 오지 않는 동안 취소: 바로 포기하고, 중계가 닫자는 말에 답하지 않아도 소켓을 놓는다. */
    @Test fun closeAfterSocketOpened() = FakeBroker(Mute.AfterHandshake).use { broker ->
        runBlocking {
            val room = room()
            val opening = scope.async { room.open(listOf(broker.url)) }
            assertEquals(1, broker.packets.poll(10, TimeUnit.SECONDS), "CONNECT까지는 보낸 뒤")
            room.close()
            assertEquals(emptyList(), withTimeout(6_000) { opening.await() })
            assertTrue(broker.gone.await(15, TimeUnit.SECONDS), "소켓이 남음")
            assertEquals(14, broker.packets.poll(), "DISCONNECT")
            assertNull(broker.packets.poll(), "붙지 못한 방에는 아무것도 보내지 않는다")
        }
    }

    /** 같은 때 시도의 코루틴이 멈춰도 소켓이 닫힌다. */
    @Test fun cancelAfterSocketOpened() = FakeBroker(Mute.AfterHandshake).use { broker ->
        runBlocking {
            val room = room()
            val opening = scope.async { room.open(listOf(broker.url)) }
            assertEquals(1, broker.packets.poll(10, TimeUnit.SECONDS))
            scope.cancel()
            withTimeout(6_000) { opening.join() }
            assertTrue(broker.gone.await(15, TimeUnit.SECONDS), "소켓이 남음")
        }
    }

    /** 취소할 때 보낸 `decline`은 중계가 받은 뒤에 소켓이 닫힌다. */
    @Test fun declineArrivesBeforeClose() = FakeBroker().use { broker ->
        runBlocking {
            val room = room()
            assertEquals(listOf(broker.url), withTimeout(10_000) { scope.async { room.open(listOf(broker.url)) }.await() })
            room.send(JsonObject(mapOf("t" to JsonPrimitive("decline"), "peer" to JsonPrimitive("aabbccddeeff0011"))))
            room.close()
            val note = assertNotNull(broker.published.poll(10, TimeUnit.SECONDS), "decline이 닿지 않음")
            val m = Json.parseToJsonElement(NoteKey(code.secret, code.room).open(note)!!.decodeToString()).jsonObject
            assertEquals("decline", m.str("t"))
            assertEquals("aabbccddeeff0011", m.str("peer"))
            assertTrue(broker.gone.await(10, TimeUnit.SECONDS), "소켓이 남음")
            withTimeout(10_000) { while (http.dispatcher.runningCallsCount() > 0) delay(20) } // 웹소켓 스레드도 끝난다
        }
    }
}

/** 가짜 중계가 언제부터 아무 말도 하지 않는지(닫자는 말에도). */
private enum class Mute { Never, Always, AfterHandshake }

/** 웹소켓 악수와 MQTT CONNACK · SUBACK만 하는 가짜 중계. */
private class FakeBroker(private val mute: Mute = Mute.Never) : Closeable {
    private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    val url = "ws://127.0.0.1:${server.localPort}/mqtt"
    val accepted = CountDownLatch(1)
    /** 휴대폰 쪽이 소켓을 닫음. */
    val gone = CountDownLatch(1)
    val published = LinkedBlockingQueue<ByteArray>()
    /** 받은 MQTT 패킷 종류. */
    val packets = LinkedBlockingQueue<Int>()

    init {
        thread(isDaemon = true) {
            runCatching {
                server.accept().use { s ->
                    accepted.countDown()
                    runCatching { serve(s) }
                    gone.countDown()
                }
            }
        }
    }

    private fun serve(s: Socket) {
        val input = DataInputStream(s.getInputStream())
        val out = s.getOutputStream()
        if (mute == Mute.Always) { while (input.read() >= 0) Unit; return }
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) head.append(input.readByte().toInt().toChar())
        val key = Regex("(?i)sec-websocket-key: (\\S+)").find(head)!!.groupValues[1]
        val accept = Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()),
        )
        out.write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Protocol: mqtt\r\nSec-WebSocket-Accept: $accept\r\n\r\n".toByteArray())
        val reader = MqttCodec.Reader()
        fun frame(op: Int, b: ByteArray) { if (mute != Mute.Never) return; out.write(byteArrayOf((0x80 or op).toByte(), b.size.toByte()) + b); out.flush() }
        while (true) {
            val op = input.readUnsignedByte() and 0x0f
            var len = input.readUnsignedByte() and 0x7f
            if (len == 126) len = input.readUnsignedShort()
            val mask = ByteArray(4).also(input::readFully)
            val body = ByteArray(len).also(input::readFully)
            for (i in body.indices) body[i] = (body[i].toInt() xor mask[i % 4].toInt()).toByte()
            if (op == 8) { frame(8, body); while (input.read() >= 0) Unit; return }
            for (p in reader.feed(body)) {
                packets += p.type
                when (p.type) {
                    1 -> frame(2, byteArrayOf(0x20, 2, 0, 0))
                    8 -> frame(2, byteArrayOf(0x90.toByte(), 3, 0, 1, 0))
                    MqttCodec.PUBLISH -> published += p.publishPayload()
                }
            }
        }
    }

    override fun close() = server.close()
}
