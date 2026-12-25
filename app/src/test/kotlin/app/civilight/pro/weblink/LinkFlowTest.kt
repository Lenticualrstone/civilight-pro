package app.civilight.pro.weblink

import app.civilight.pro.core.link.KeptBrowser
import app.civilight.pro.core.link.LinkFail
import app.civilight.pro.core.link.LinkPhase
import app.civilight.pro.core.link.LinkStatus
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 누름과 연결 상태가 섞일 때의 흐름. 화면 · 스캐너 · 연결은 가짜. */
class LinkFlowTest {
    private class Fake : LinkEngine, LinkScanner {
        override val status = MutableStateFlow(LinkStatus())
        override val kept = MutableStateFlow(emptyList<KeptBrowser>())
        val codes = ArrayList<String>()
        /** 기억한 컴퓨터로 이으려 한 것들. */
        val known = ArrayList<String>()
        val accepts = ArrayList<Boolean>()
        val accepted get() = accepts.size
        var stopped = 0
        var scans = 0
        var answer: ((ScanResult) -> Unit)? = null
        lateinit var flow: LinkFlow
        fun be(phase: LinkPhase, fail: LinkFail? = null, saved: Int = 0, kept: String? = null) {
            status.value = LinkStatus(phase, channelOpen = phase == LinkPhase.Open, fail = fail, saved = saved, kept = kept)
            flow.see(status.value)
        }
        fun knows(vararg ids: String) { kept.value = ids.map { KeptBrowser(it, "Chrome · macOS", 1L) }; flow.know(kept.value) }
        override fun connect(code: String) { codes += code; be(LinkPhase.Relay) }
        override fun connectKept(id: String) { known += id; be(LinkPhase.Relay, kept = id) }
        override fun accept(keep: Boolean) { accepts += keep }
        override fun forget(id: String) = knows(*kept.value.map { it.id }.filter { it != id }.toTypedArray())
        override fun cancel() = be(LinkPhase.Idle)
        override fun openVault() = Unit
        override fun closeVault(why: String) = Unit
        override fun scan(onResult: (ScanResult) -> Unit) { scans++; answer = onResult }
        override fun stop() { stopped++; answer = null }
    }

    private var clock = 1_000_000L
    private val fake = Fake()
    private val flow = LinkFlow({ fake }, { fake }, { clock }).also { fake.flow = it }
    private fun later(ms: Long = 1000) { clock += ms }

    @Test fun `처음에는 주소 안내부터`() {
        assertTrue(flow.start(seen = false))
        assertEquals(LinkStage.Address, flow.stage)
        assertEquals(0, fake.scans)
        flow.scan()
        assertEquals(1, fake.scans)
        assertEquals(LinkStage.Address, flow.stage) // 스캐너 뒤에 그대로
        fake.answer!!(ScanResult.Code("A"))
        assertEquals(LinkStage.Find, flow.stage)
        assertEquals(listOf("A"), fake.codes)
    }

    @Test fun `주소를 본 뒤에는 바로 스캐너, 닫으면 주소 안내`() {
        assertFalse(flow.start(seen = true))
        assertEquals(LinkStage.Off, flow.stage)
        fake.answer!!(ScanResult.Closed)
        assertEquals(LinkStage.Address, flow.stage)
        flow.dismiss()
        assertEquals(LinkStage.Off, flow.stage)
    }

    @Test fun `두 번 눌러도 스캐너는 하나`() {
        flow.start(true); flow.start(true)
        assertEquals(1, fake.scans)
        later(); flow.start(true)
        assertEquals(2, fake.scans)
    }

    @Test fun `스캐너를 받는 중에 취소`() {
        flow.start(true)
        val late = fake.answer!!
        late(ScanResult.Fetching)
        assertEquals(LinkStage.Fetching, flow.stage)
        flow.dismiss()
        assertEquals(LinkStage.Off, flow.stage)
        assertEquals(1, fake.stopped)
    }

    @Test fun `권한 창에 답할 때까지 연결을 보내지 않는다`() {
        fake.be(LinkPhase.Confirming)
        assertTrue(flow.ask())
        assertEquals(LinkStage.Join, flow.stage)
        assertEquals(0, fake.accepted)
        assertFalse(flow.ask()) // 두 번 누름
        flow.accept()
        assertEquals(1, fake.accepted)
    }

    @Test fun `「연결」을 누르지 않았으면 권한의 답만으로 이어지지 않는다`() {
        fake.be(LinkPhase.Confirming)
        flow.accept()
        assertEquals(0, fake.accepted)
    }

    @Test fun `권한 창을 띄운 채 시간이 지나면 까닭을 말한다`() {
        fake.be(LinkPhase.Confirming)
        flow.ask()
        fake.be(LinkPhase.Failed, LinkFail.ConfirmTimeout)
        assertEquals(LinkStage.Failed, flow.stage)
        flow.accept()
        assertEquals(0, fake.accepted)
    }

    @Test fun `어느 단계에서든 취소`() {
        for (p in listOf(LinkPhase.Relay, LinkPhase.Knocking, LinkPhase.Confirming, LinkPhase.Answering)) {
            fake.be(p)
            flow.dismiss()
            assertEquals("$p", LinkStage.Off, flow.stage)
        }
        fake.be(LinkPhase.Failed, LinkFail.NotFound)
        flow.dismiss()
        assertEquals(LinkStage.Off, flow.stage)
    }

    @Test fun `자세히에서 물러나면 막대로, 막대에서는 끊기지 않는다`() {
        fake.be(LinkPhase.Open)
        flow.start(true)
        assertEquals(LinkStage.More, flow.stage)
        flow.dismiss()
        assertEquals(LinkStage.Live, flow.stage)
        flow.dismiss()
        assertEquals(LinkStage.Live, flow.stage)
        assertFalse(flow.cut)
        flow.disconnect()
        assertEquals(LinkStage.Off, flow.stage)
        assertTrue(flow.cut)
    }

    @Test fun `저절로 끊겨도 한 번만 알린다`() {
        fake.be(LinkPhase.Open)
        flow.start(true)
        fake.be(LinkPhase.Lost, LinkFail.Lost)
        assertEquals(LinkStage.Off, flow.stage)
        assertTrue(flow.cut)
        flow.told()
        assertFalse(flow.cut)
        assertEquals(LinkPhase.Idle, flow.status.phase)
        // 다시 이어졌을 때 자세히가 펼쳐진 채로 시작하지 않는다
        fake.be(LinkPhase.Open)
        assertEquals(LinkStage.Live, flow.stage)
    }

    @Test fun `웹이 같은 QR을 아직 띄우고 있을 때만 그 QR로 다시`() {
        flow.start(true)
        fake.answer!!(ScanResult.Code("A"))
        fake.be(LinkPhase.Failed, LinkFail.NoInternet)
        later(); flow.retry()
        assertEquals(listOf("A", "A"), fake.codes)
        assertEquals(1, fake.scans)
        // 다시 들어가기 전이라도 연결하지 못한 것이면 스캔부터
        fake.be(LinkPhase.Failed, LinkFail.ConnectFailed)
        later(); flow.retry()
        assertEquals(2, fake.codes.size)
        assertEquals(2, fake.scans)
        fake.answer!!(ScanResult.Code("A2"))
        // 방에 들어간 뒤의 실패: 웹은 새 QR을 띄운다
        fake.be(LinkPhase.Knocking)
        fake.be(LinkPhase.Failed, LinkFail.NoInternet)
        later(); flow.retry()
        assertEquals(3, fake.codes.size)
        assertEquals(3, fake.scans)
        // 오래된 QR
        fake.answer!!(ScanResult.Code("B"))
        fake.be(LinkPhase.Failed, LinkFail.NoInternet)
        later(6 * 60_000); flow.retry()
        assertEquals(4, fake.scans)
    }

    @Test fun `기억한 컴퓨터가 있으면 스캔 없이 가장 최근 것부터`() {
        fake.knows("a", "b")
        assertFalse(flow.start(seen = false))
        assertEquals(listOf("a"), fake.known)
        assertEquals(0, fake.scans)
        assertEquals(LinkStage.Find, flow.stage)
        fake.be(LinkPhase.Answering, kept = "a")
        assertEquals(LinkStage.Join, flow.stage) // 확인을 묻지 않는다
        fake.be(LinkPhase.Open, kept = "a")
        assertEquals(LinkStage.Live, flow.stage)
        assertEquals(0, fake.accepted)
    }

    @Test fun `기억한 컴퓨터를 찾는 동안 기다리지 않고 스캔으로`() {
        fake.knows("a")
        flow.start(true)
        flow.scan()
        // 스캐너가 앞에 있는 동안 뒤에서 이어지지 않는다
        assertEquals(LinkPhase.Idle, flow.status.phase)
        assertEquals(1, fake.scans)
        fake.answer!!(ScanResult.Code("B"))
        assertEquals(listOf("B"), fake.codes)
        assertEquals(LinkStage.Find, flow.stage)
        // 스캐너를 그냥 닫으면 주소 안내
        fake.be(LinkPhase.Idle); later(); flow.start(true); flow.scan()
        fake.answer!!(ScanResult.Closed)
        assertEquals(LinkStage.Address, flow.stage)
    }

    @Test fun `기억한 컴퓨터가 답하지 않으면 스캔, 인터넷이 없던 것이면 다시 그 컴퓨터`() {
        fake.knows("a")
        flow.start(true)
        fake.be(LinkPhase.Failed, LinkFail.NoInternet, kept = "a")
        later(); flow.retry()
        assertEquals(listOf("a", "a"), fake.known)
        fake.be(LinkPhase.Failed, LinkFail.NotFound, kept = "a")
        later(); flow.retry()
        assertEquals(2, fake.known.size)
        assertEquals(1, fake.scans)
    }

    @Test fun `지운 컴퓨터로는 잇지 않는다`() {
        fake.knows("a")
        flow.forget("a")
        assertTrue(flow.kept.isEmpty())
        flow.start(true)
        assertTrue(fake.known.isEmpty())
        assertEquals(1, fake.scans)
    }

    @Test fun `「이 컴퓨터 기억」은 켤 때만, 권한 창을 거쳐도 그대로`() {
        fake.be(LinkPhase.Confirming)
        assertFalse(flow.keep)
        flow.turnKeep(true)
        flow.ask()
        flow.turnKeep(false) // 누른 뒤에는 바뀌지 않는다
        flow.accept()
        assertEquals(listOf(true), fake.accepts)
    }

    @Test fun `「이 컴퓨터 기억」은 판이 뜰 때마다 꺼진 채로`() {
        fake.be(LinkPhase.Confirming)
        flow.turnKeep(true)
        flow.dismiss()
        fake.be(LinkPhase.Confirming)
        assertFalse(flow.keep)
        // 같은 판에 소식이 더 와도 켠 것은 남는다
        flow.turnKeep(true)
        fake.be(LinkPhase.Confirming, saved = 1)
        assertTrue(flow.keep)
        flow.ask(); flow.accept()
        fake.be(LinkPhase.Failed, LinkFail.ConfirmTimeout)
        fake.be(LinkPhase.Confirming)
        flow.ask(); flow.accept()
        assertEquals(listOf(true, false), fake.accepts)
    }

    @Test fun `다른 QR이면 늘 스캔부터`() {
        flow.start(true)
        fake.answer!!(ScanResult.Code("https://example.com"))
        fake.be(LinkPhase.Failed, LinkFail.OtherQr)
        later(); flow.retry()
        assertEquals(2, fake.scans)
        assertEquals(1, fake.codes.size)
        // 스캐너를 닫으면 까닭 대신 주소 안내
        fake.answer!!(ScanResult.Closed)
        assertEquals(LinkStage.Address, flow.stage)
        assertEquals(LinkPhase.Idle, flow.status.phase)
    }

    @Test fun `받은 때`() {
        fake.be(LinkPhase.Open)
        assertEquals(0L, flow.savedAt)
        later(); fake.be(LinkPhase.Open, saved = 1)
        assertEquals(clock, flow.savedAt)
        fake.be(LinkPhase.Lost, LinkFail.Lost)
        fake.be(LinkPhase.Open)
        assertEquals(0L, flow.savedAt)
    }
}
