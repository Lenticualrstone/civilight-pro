package app.civilight.pro.core.link

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 「이 컴퓨터 기억」: 장부([KeptBook])의 셈과, 진짜 [PhoneLink]가 언제 적고 언제 바꾸는지. 중계 · WebRTC · 디스크는 가짜. */
class KeptTest {
    private val qr = "CVL1.qMBgdb70AIEtqVh4.fNW8uOaiuyUHlLL9k0ievQ"
    private val laptop = "browser-laptop-1"
    private val now get() = System.currentTimeMillis()

    private val book = Book()
    private val ports = FakePorts(book)
    private val links = mutableListOf<PhoneLink>()
    private var link = open()

    private fun open() = PhoneLink(ports, FakeFiles(book)).also { links += it }

    @After fun tearDown() = links.forEach { it.release() }

    private fun phase(p: LinkPhase): LinkStatus = runBlocking { withTimeout(10_000) { link.status.first { it.phase == p } } }
    private fun kept(ok: (List<KeptBrowser>) -> Boolean): List<KeptBrowser> = runBlocking { withTimeout(10_000) { link.kept.first(ok) } }
    private fun saved(): KeptBook = KeptBook.read(ports.disk!!)!!

    /** QR로 [n]번째 시도를 연다. */
    private fun scan(n: Int, keep: Boolean?, code: String = qr) {
        link.connect(code, "시험 휴대폰", confirm = true)
        book.await("room$n join")
        ports.rooms[n - 1].offer()
        phase(LinkPhase.Confirming)
        link.accept(keep)
        go(n)
    }

    private fun tapKept(n: Int, id: String = laptop) {
        link.connectKept(id, "시험 휴대폰")
        book.await("room$n join")
        ports.rooms[n - 1].offer()
        go(n)
    }

    private fun go(n: Int) {
        book.await("room$n answer")
        ports.peer(n).events.onChannel(true)
        phase(LinkPhase.Open)
        book.await("peer$n hello")
    }

    private fun offer(n: Int) = ports.peer(n).also { book.await("peer$n keep") }.sent.first { it.str("t") == "keep" }
    private fun answer(n: Int, id: String = laptop, room: String? = offer(n).str("r")) =
        ports.peer(n).events.onMessage("""{"t":"kept","me":"$id","r":"$room"}""")
    private fun end() { link.disconnect(); phase(LinkPhase.Idle) }
    /** 앞서 보낸 것이 모두 지나갔다. */
    private fun settle(n: Int) {
        val before = ports.peer(n).sent.count { it.str("t") == "snapEnd" }
        ports.peer(n).events.onMessage("""{"t":"ready"}""")
        val until = System.nanoTime() + 10_000_000_000
        while (ports.peer(n).sent.count { it.str("t") == "snapEnd" } == before) { check(System.nanoTime() < until); Thread.sleep(5) }
    }

    @Test fun bookSurvivesDiskAndForgetsAfterThirtyDays() {
        val day = 24 * 60 * 60 * 1000L
        val t = 1_000 * day
        val b = KeptBook().named().keep("computer-1", "Chrome · macOS", LinkCode.fresh(), t).keep("computer-2", "Edge · Windows", LinkCode.fresh(), t + day)
        val back = KeptBook.read(b.write())!!
        assertEquals(b.me, back.me)
        assertEquals(b.browsers, back.browsers)
        assertEquals(b.code("computer-1")!!.secretText, back.code("computer-1")!!.secretText)
        assertEquals(listOf("computer-2", "computer-1"), b.browsers.map { it.id }, "최근에 이은 것부터")

        assertEquals(2, b.fresh(t + 30 * day - 1).entries.size)
        assertEquals(listOf("computer-2"), b.fresh(t + 30 * day).browsers.map { it.id })
        assertEquals(2, b.used("computer-1", t + 29 * day).used("computer-2", t + 29 * day).fresh(t + 58 * day).entries.size, "쓰면 다시 30일")
        // 앞날에 적힌 것(시계를 되돌림)은 지금 쓴 것으로 본다 — 영영 남지 않게.
        assertEquals(t - day, b.fresh(t - day).browsers.first { it.id == "computer-1" }.lastUsed)

        assertNull(KeptBook.read("망가짐"))
        val torn = b.write().replace(b.code("computer-1")!!.roomText, "x")
        assertEquals(listOf("computer-2"), KeptBook.read(torn)!!.browsers.map { it.id }, "깨진 줄만 뺀다")
    }

    /** 웹이 적었다고 한 뒤에야 기억한 것이다. */
    @Test fun keepsOnlyAfterTheWebSaysSo() {
        scan(1, keep = true)
        val m = offer(1)
        assertTrue(book.at("peer1 hello") < book.at("peer1 keep"))
        settle(1)
        assertTrue(link.kept.value.isEmpty())
        assertNull(link.status.value.kept)

        ports.peer(1).events.onMessage("""{"t":"kept","me":"$laptop","r":"${LinkCode.fresh().roomText}"}""") // 다른 열쇠의 답
        settle(1)
        assertTrue(link.kept.value.isEmpty())

        answer(1)
        val k = kept { it.isNotEmpty() }.single()
        assertEquals(laptop, k.id)
        assertEquals("Chrome · macOS", k.name)
        assertEquals(m.str("k"), saved().code(laptop)!!.secretText)
        assertEquals(m.str("me"), saved().me)
        assertEquals(laptop, link.status.value.kept)
    }

    /** 처음 값은 꺼짐: 쪽지를 보내지 않고, 웹이 먼저 말해도 적지 않는다. */
    @Test fun offByDefault() {
        scan(1, keep = null)
        ports.peer(1).events.onMessage("""{"t":"kept","me":"$laptop","r":"${LinkCode.fresh().roomText}"}""")
        settle(1)
        assertFalse("peer1 keep" in book)
        assertNull(ports.disk)
        assertTrue(link.kept.value.isEmpty())
    }

    /** 확인 판의 스위치가 connect에 준 값보다 뒤에 온 말이다. */
    @Test fun theSwitchInTheConfirmPlateWins() {
        link.connect(qr, "시험 휴대폰", confirm = true, keep = true)
        book.await("room1 join")
        ports.rooms[0].offer()
        phase(LinkPhase.Confirming)
        link.accept(keep = false)
        go(1)
        settle(1)
        assertFalse("peer1 keep" in book)
    }

    /** 옛 웹은 `keep`에 답하지 않는다 → 기억하지 않고 지금처럼 이어진다. */
    @Test fun anOldWebIsNotKept() {
        scan(1, keep = true)
        settle(1)
        end()
        assertTrue(link.kept.value.isEmpty())
        assertTrue(saved().entries.isEmpty())
        val me = saved().me
        scan(2, keep = true, code = "CVL1.AAAAAAAAAAAAAAAA.fNW8uOaiuyUHlLL9k0ievQ")
        assertEquals(me, offer(2).str("me"), "이 휴대폰의 이름은 그대로 — 답을 잃은 웹이 두 번 적지 않게")
    }

    /** 이을 때마다 새 열쇠. 답을 못 받고 끊기면 앞의 열쇠로 다시 간다. */
    @Test fun changesTheKeyEveryTimeButOnlyWhenAnswered() {
        scan(1, keep = true)
        answer(1); kept { it.isNotEmpty() }; end()
        val first = saved().code(laptop)!!

        tapKept(2)
        assertEquals(first.topic, ports.topics[1])
        assertFalse(LinkPhase.Confirming.name in ports.lines, "확인은 묻지 않는다")
        offer(2) // 답 없이 끊김
        ports.peer(2).events.onChannel(false)
        phase(LinkPhase.Lost)
        assertEquals(first.secretText, saved().code(laptop)!!.secretText)

        tapKept(3)
        assertEquals(first.topic, ports.topics[2])
        answer(3); settle(3)
        val second = saved().code(laptop)!!
        assertNotEquals(first.secretText, second.secretText)
        assertEquals(1, link.kept.value.size)
        end()

        // 앱을 다시 켠 뒤에도.
        link.release()
        link = open()
        assertEquals(laptop, kept { it.isNotEmpty() }.single().id)
        tapKept(4)
        assertEquals(second.topic, ports.topics[3])
    }

    /** 디스크가 꽉 차 새 열쇠를 적지 못하면 앞의 것을 쥔다. 적지 못한 것을 적었다고 하지 않는다. */
    @Test fun aFullDiskKeepsTheOldKey() {
        scan(1, keep = true)
        answer(1); kept { it.isNotEmpty() }; end()
        val first = saved().code(laptop)!!
        tapKept(2)
        offer(2)
        ports.diskFull = true
        answer(2); settle(2)
        end()
        assertEquals(first.secretText, saved().code(laptop)!!.secretText)
        tapKept(3)
        assertEquals(first.topic, ports.topics[2])
    }

    @Test fun forgettingOnEitherSide() {
        scan(1, keep = true)
        answer(1); kept { it.isNotEmpty() }
        link.forget(laptop)
        kept { it.isEmpty() }
        book.await("peer1 forget")
        assertTrue(saved().entries.isEmpty())
        assertEquals(LinkPhase.Open, link.status.value.phase, "연결은 그대로")
        end()

        scan(2, keep = true)
        answer(2); kept { it.isNotEmpty() }
        ports.peer(2).events.onMessage("""{"t":"forget"}""")
        kept { it.isEmpty() }
        assertNull(link.status.value.kept)
        assertFalse("peer2 forget" in book)
        end()

        // 이어져 있지 않을 때. 디스크가 꽉 차 줄여 적지 못해도 지운 것은 되살아나지 않는다.
        scan(3, keep = true)
        answer(3); kept { it.isNotEmpty() }; end()
        ports.diskFull = true
        link.forget(laptop)
        kept { it.isEmpty() }
        assertNull(ports.disk)
    }

    /** 새 열쇠를 건넨 뒤 답이 오기 전에 지우면, 늦게 온 답이 되살리지 않는다. */
    @Test fun aLateAnswerDoesNotBringItBack() {
        scan(1, keep = true)
        answer(1); kept { it.isNotEmpty() }; end()
        tapKept(2)
        val room = offer(2).str("r")
        link.forget(laptop)
        book.await("peer2 forget")
        answer(2, room = room); settle(2)
        assertTrue(link.kept.value.isEmpty())
        assertTrue(saved().entries.isEmpty())
    }

    @Test fun aForgottenComputerSaysNotFound() {
        link.connectKept(laptop, "시험 휴대폰")
        val s = phase(LinkPhase.Failed)
        assertEquals(LinkFail.NotFound, s.fail)
        assertEquals(laptop, s.kept)
        assertNull(s.browser)
        assertTrue(ports.rooms.isEmpty())
    }

    /** 30일이 지난 것은 켤 때 디스크에서도 사라진다. */
    @Test fun oldOnesAreGoneFromDisk() {
        link.release()
        ports.disk = KeptBook().named().keep(laptop, "Chrome · macOS", LinkCode.fresh(), now - KEEP_MS - 1).keep("computer-2", "Edge", LinkCode.fresh(), now).write()
        link = open()
        assertEquals("computer-2", kept { it.size == 1 }.single().id)
        assertEquals(1, saved().entries.size)
    }

    @Test fun cancelRightAfterTap() {
        scan(1, keep = true)
        answer(1); kept { it.isNotEmpty() }; end()
        link.connectKept(laptop, "시험 휴대폰")
        link.cancel()
        Thread.sleep(200)
        assertEquals(LinkPhase.Idle, link.status.value.phase)
        assertFalse("peer2 hello" in book)
    }

    /** 방 이름 · 비밀은 어느 기록에도 남지 않는다. */
    @Test fun nothingSecretIsLogged() {
        scan(1, keep = true)
        answer(1); kept { it.isNotEmpty() }; end()
        tapKept(2); answer(2); settle(2)
        ports.peer(2).events.onMessage("""{"t":"forget"}""")
        kept { it.isEmpty() }
        val lines = ports.lines + link.log.value
        val secrets = (1..2).flatMap { n -> listOf(offer(n).str("k")!!, offer(n).str("r")!!) }
        assertTrue(lines.isNotEmpty())
        for (s in secrets) assertTrue(lines.none { s in it }, "비밀이 기록에 남음")
        assertNotNull(secrets.first())
    }
}
