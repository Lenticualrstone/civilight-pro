package app.civilight.pro.core.link

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * [PhoneLink]가 상태 기계의 할 일을 옳은 순서로 하는지 — 닫기 · 인사 · 쓰는 중 끊기 · [PhoneLink.release].
 * 중계 · WebRTC · 파일은 가짜, 스레드(`civ-link`)와 시간은 진짜다. 시간은 아래쪽 한계만 본다(느린 기계에서도 같게).
 */
class PhoneLinkTest {
    private val qr = "CVL1.qMBgdb70AIEtqVh4.fNW8uOaiuyUHlLL9k0ievQ"
    private val newQr = "CVL1.AAAAAAAAAAAAAAAA.fNW8uOaiuyUHlLL9k0ievQ"

    private val book = Book()
    private val ports = FakePorts(book)
    private val files = FakeFiles(book)
    private val link = PhoneLink(ports, files)

    @After fun tearDown() {
        files.gate.countDown()
        link.release()
    }

    private fun phase(p: LinkPhase): LinkStatus = runBlocking { withTimeout(10_000) { link.status.first { it.phase == p } } }

    /** [n]번째 시도를 확인까지 데려간다. */
    private fun toConfirming(n: Int, code: String = qr) {
        link.connect(code, "시험 휴대폰", confirm = true)
        book.await("room$n join")
        ports.rooms[n - 1].offer()
        phase(LinkPhase.Confirming)
        book.await("peer$n answer")
    }

    private fun toOpen(n: Int, code: String = qr) {
        toConfirming(n, code)
        assertFalse("room$n answer" in book, "확인 전에는 answer를 보내지 않는다")
        link.accept()
        book.await("room$n answer")
        ports.peer(n).events.onChannel(true)
        phase(LinkPhase.Open)
        book.await("peer$n hello")
    }

    @Test fun openThenDisconnect() {
        toOpen(1)
        assertTrue("room1 close" in book, "채널이 열리면 중계를 끊는다")
        assertEquals(book.count("warm open"), book.count("warm close"), "미리 데우던 것도 닫는다")
        assertFalse("peer1 close" in book)

        link.disconnect()
        phase(LinkPhase.Idle)
        book.await("peer1 close")
        book.gap("peer1 bye", "peer1 close", atLeast = 90)
        assertEquals(1, book.count("room1 close"))
        assertEquals(1, book.count("peer1 close"))
    }

    /** 확인에서 취소: `decline`이 나갈 틈을 두고 닫는다. 늦게 온 소식은 새로 이은 것을 건드리지 않는다. */
    @Test fun cancelWhileConfirmingThenReconnect() {
        toConfirming(1)
        link.cancel()
        phase(LinkPhase.Idle)
        // 틈이 다 가기 전에 새 QR로 다시 잇는다.
        toConfirming(2, newQr)
        ports.rooms[0].offer()
        ports.peer(1).events.onChannel(true)
        ports.peer(1).events.onMessage("""{"t":"ready"}""")
        link.accept()
        book.await("room2 answer")
        ports.peer(2).events.onChannel(true)
        phase(LinkPhase.Open)
        book.await("peer2 hello")

        book.await("room1 close")
        book.gap("room1 decline", "room1 close", atLeast = 280)
        assertEquals(1, book.count("peer1 close"))
        assertFalse("room1 answer" in book)
        assertFalse("peer1 hello" in book, "접은 시도의 채널은 되살아나지 않는다")
        assertFalse("peer2 close" in book)
        assertEquals(LinkPhase.Open, link.status.value.phase)
    }

    /** 중계에 붙는 도중에 취소: join 없이 닫고, 같은 QR로 바로 다시 이을 수 있다. */
    @Test fun cancelWhileJoiningRelaysThenReconnect() {
        ports.holdRooms = true
        link.connect(qr, "시험 휴대폰", confirm = true)
        book.await("room1 open")
        link.cancel()
        phase(LinkPhase.Idle)
        book.await("room1 close")
        ports.rooms[0].joined.complete(listOf("wss://fake.test:1/mqtt")) // 취소와 엇갈려 붙음
        ports.holdRooms = false
        toOpen(2)
        assertFalse("room1 join" in book)
        assertEquals(1, book.count("room1 close"))
    }

    /** 파일을 쓰는 사이에 끊으면 다 쓴 뒤에 끊긴다 — 휴대폰의 읽기 전용이 풀린 뒤에 파일이 바뀌지 않게. */
    @Test fun endsOnlyAfterTheFileBeingWritten() {
        val ways = mapOf<LinkPhase, (FakePeer) -> Unit>(
            LinkPhase.Idle to { link.disconnect() },
            LinkPhase.Lost to { it.events.onChannel(false) },
        )
        var n = 0
        for ((end, stop) in ways) {
            n++
            files.gate = CountDownLatch(1)
            toOpen(n, if (n == 1) qr else newQr)
            val peer = ports.peer(n)
            peer.events.onMessage("""{"t":"ready"}""")
            book.await("peer$n snapEnd")
            peer.put(1, "notes/$n-first.md")
            peer.put(2, "notes/$n-second.md")
            book.await("write notes/$n-first.md")
            stop(peer)
            Thread.sleep(200)
            assertEquals(LinkPhase.Open, link.status.value.phase, "$end: 쓰는 동안에는 아직 이어져 있다")
            assertFalse("peer$n close" in book, "$end")

            files.gate.countDown()
            phase(end)
            assertTrue("wrote notes/$n-first.md" in book, "$end: 다 쓴 뒤에 끊김")
            book.await("peer$n close")
            assertTrue(book.at("peer$n ack") < book.at("peer$n close"), "$end: 저장했다는 말은 보낸다")
            Thread.sleep(200)
            assertFalse("write notes/$n-second.md" in book, "$end: 끊긴 뒤에는 쓰지 않는다")
        }
        // 끊긴 시도가 쥐고 있던 차례가 다음 시도를 막지 않는다.
        toOpen(3, qr)
        ports.peer(3).events.onMessage("""{"t":"ready"}""")
        book.await("peer3 snapEnd")
    }

    /** `ready` 앞에 온 것은 앞 연결의 것: 모아서 한꺼번에 견주고, 서재보다 먼저 답한다. 적지 못한 것에는 답하지 않는다. */
    @Test fun resentBeforeReadyIsTakenTogether() {
        toOpen(1)
        val peer = ports.peer(1)
        peer.put(7, "notes/a.md")
        peer.put(8, "settings.json")
        peer.put(9, "projects/prj_h/project.json")
        peer.put(10, "notes/full.md")
        Thread.sleep(100)
        assertEquals(0, files.resent.size)
        peer.events.onMessage("""{"t":"ready"}""")
        book.await("peer1 snapEnd")
        assertEquals(listOf(7L to "notes/a.md", 9L to "projects/prj_h/project.json", 10L to "notes/full.md"), files.resent)
        val said = peer.sent.filter { it.str("t") in setOf("ack", "nak") }.map { "${it.str("t")} ${it["s"]} ${it.str("why")}" }
        assertEquals(listOf("ack 7 null", "nak 8 locked", "nak 9 locked"), said)
        assertTrue(book.at("peer1 ack") < book.at("peer1 file"))
        peer.put(11, "notes/b.md")
        book.await("wrote notes/b.md")
        assertEquals(3, files.resent.size, "ready 뒤의 것은 보통의 저장")
    }

    /** 편집 중에 [PhoneLink.release]: `bye`가 나갈 틈을 준 뒤 닫고, 스레드를 놓는다. */
    @Test fun releaseSaysByeFirst() {
        toOpen(1)
        link.release()
        link.connect(newQr, "시험 휴대폰", confirm = true) // 엇갈린 누름
        book.await("released")
        book.gap("peer1 bye", "peer1 close", atLeast = 90)
        assertTrue(book.at("peer1 close") <= book.at("released"))
        assertEquals(1, ports.rooms.size, "release 뒤에는 새로 잇지 않는다")
        threadEnds()
    }

    @Test fun releaseSaysDeclineFirst() {
        toConfirming(1)
        link.release()
        book.await("released")
        book.gap("room1 decline", "room1 close", atLeast = 280)
        assertTrue(book.at("room1 close") <= book.at("released"))
        assertTrue("peer1 close" in book)
        threadEnds()
    }

    private fun threadEnds() {
        val t = ports.thread!!
        assertEquals("civ-link", t.name)
        t.join(10_000)
        assertFalse(t.isAlive, "스레드가 남음")
    }
}

/** 일어난 일을 온 순서대로 적는다. 여러 스레드에서 적는다. */
internal class Book {
    private val lines = CopyOnWriteArrayList<Pair<String, Long>>()

    fun add(line: String) { lines += line to System.nanoTime() }
    operator fun contains(line: String) = lines.any { it.first == line }
    fun count(line: String) = lines.count { it.first == line }
    fun at(line: String): Int = lines.indexOfFirst { it.first == line }.also { if (it < 0) fail("없음: $line · $this") }

    fun await(line: String) {
        val until = System.nanoTime() + 10_000_000_000
        while (line !in this) {
            if (System.nanoTime() > until) fail("오지 않음: $line · $this")
            Thread.sleep(5)
        }
    }

    /** [first] 뒤에 [then]이 [atLeast]밀리초 넘게 지나서 왔는지. */
    fun gap(first: String, then: String, atLeast: Long) {
        val ms = (lines[at(then)].second - lines[at(first)].second) / 1_000_000
        assertTrue(ms >= atLeast, "$first → $then: ${ms}ms · $this")
    }

    override fun toString() = lines.joinToString { it.first }
}

internal class FakeRoom(
    private val name: String,
    private val book: Book,
    private val hold: Boolean,
    private val scope: CoroutineScope,
    private val onNote: suspend (JsonObject) -> Unit,
) : LinkRoom {
    val joined = CompletableDeferred<List<String>>()
    @Volatile private var peerId = ""

    override suspend fun open(): List<String> {
        book.add("$name open")
        if (!hold) joined.complete(listOf("wss://fake.test:1/mqtt"))
        return joined.await()
    }

    override fun send(fields: Map<String, JsonElement>) {
        val m = JsonObject(fields)
        if (m.str("t") == "join") peerId = m.str("peer")!!
        book.add("$name ${m.str("t")}")
    }

    override fun close() = book.add("$name close")

    /** 웹의 offer가 도착함([RelayRoom]처럼 시도의 코루틴으로 넘긴다). */
    fun offer() {
        val m = mapOf("t" to "offer", "to" to peerId, "sdp" to "v=0", "device" to "Chrome · macOS")
        scope.launch { onNote(JsonObject(m.mapValues { JsonPrimitive(it.value) })) }
    }
}

internal class FakePeer(private val name: String, private val book: Book, val events: WebRtcPeer.Events) : LinkPeer {
    override suspend fun answer(offerSdp: String): String = "v=0".also { book.add("$name answer") }
    val sent = CopyOnWriteArrayList<JsonObject>()
    override fun send(text: String): Boolean {
        val m = Json.parseToJsonElement(text).jsonObject
        sent += m
        book.add("$name " + m.str("t"))
        return true
    }
    override fun buffered(): Long = 0
    override fun close() = book.add("$name close")

    fun put(s: Int, path: String) = events.onMessage("""{"t":"put","s":$s,"p":"$path","b":"aGk="}""")
}

internal class FakePorts(private val book: Book) : LinkPorts {
    val rooms = CopyOnWriteArrayList<FakeRoom>()
    private val peers = ConcurrentHashMap<Int, FakePeer>()
    @Volatile var holdRooms = false
    /** 연결 층의 스레드. */
    @Volatile var thread: Thread? = null
    /** 시도마다 들어간 방. */
    val topics = CopyOnWriteArrayList<String>()
    val lines = CopyOnWriteArrayList<String>()
    /** 기억한 컴퓨터의 장부가 놓인 디스크. */
    @Volatile var disk: String? = null
    @Volatile var diskFull = false

    /** [n]번째 시도의 피어. */
    fun peer(n: Int): FakePeer = peers.getValue(n)

    override fun readKept() = disk
    override fun writeKept(text: String?) { if (diskFull && text != null) throw java.io.IOException("꽉 참"); disk = text }
    override fun log(line: String, error: Throwable?) { lines += line; error?.let { book.add("오류 $line: $it") } }
    override fun online() = true
    override fun networks(): List<String> = emptyList()
    override fun loadEngine() {}
    override fun peer(events: WebRtcPeer.Events) = FakePeer("peer${rooms.size}", book, events).also { peers[rooms.size] = it }
    override fun warmUp(onDiag: (String) -> Unit): AutoCloseable {
        book.add("warm open")
        return AutoCloseable { book.add("warm close") }
    }
    override suspend fun room(
        code: LinkCode, scope: CoroutineScope, onDiag: (String) -> Unit, onNote: suspend (JsonObject) -> Unit,
    ): LinkRoom {
        thread = Thread.currentThread()
        topics += code.topic
        return FakeRoom("room${rooms.size + 1}", book, holdRooms, scope, onNote).also { rooms += it }
    }
    override fun release() = book.add("released")
}

/** 쓰기를 [gate]가 열릴 때까지 붙잡아 두는 파일 창구. */
internal class FakeFiles(private val book: Book) : LinkFiles {
    @Volatile var gate = CountDownLatch(0)
    override fun list(): Map<String, ByteArray> = mapOf("notes/a.md" to byteArrayOf(1))
    override fun hiddenIds(): Set<String> = emptySet()
    val resent = CopyOnWriteArrayList<Pair<Long, String>>()
    override fun resent(items: List<Resent>) = items.map {
        resent += it.s to it.path
        if ("full" in it.path) ResentAnswer.Failed else if ("prj_h" in it.path) ResentAnswer.Locked else ResentAnswer.Done
    }
    override fun write(path: String, bytes: ByteArray?) {
        book.add("write $path")
        gate.await(20, TimeUnit.SECONDS)
        book.add("wrote $path")
    }
}
