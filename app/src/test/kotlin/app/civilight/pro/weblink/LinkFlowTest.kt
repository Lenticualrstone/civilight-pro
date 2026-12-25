package app.civilight.pro.weblink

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
        val codes = ArrayList<String>()
        var accepted = 0
        var stopped = 0
        var scans = 0
        var answer: ((ScanResult) -> Unit)? = null
        lateinit var flow: LinkFlow
        fun be(phase: LinkPhase, fail: LinkFail? = null, saved: Int = 0) {
            status.value = LinkStatus(phase, channelOpen = phase == LinkPhase.Open, fail = fail, saved = saved)
            flow.see(status.value)
        }
        override fun connect(code: String) { codes += code; be(LinkPhase.Relay) }
        override fun accept() { accepted++ }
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
        // 방에 들어간 뒤의 실패: 웹은 새 QR을 띄운다
        fake.be(LinkPhase.Knocking)
        fake.be(LinkPhase.Failed, LinkFail.ConnectFailed)
        later(); flow.retry()
        assertEquals(2, fake.codes.size)
        assertEquals(2, fake.scans)
        // 오래된 QR
        fake.answer!!(ScanResult.Code("B"))
        fake.be(LinkPhase.Failed, LinkFail.NoInternet)
        later(6 * 60_000); flow.retry()
        assertEquals(3, fake.scans)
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
