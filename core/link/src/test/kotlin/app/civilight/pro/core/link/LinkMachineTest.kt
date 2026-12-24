package app.civilight.pro.core.link

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** 연결 단계가 바뀌는 규칙([reduce]) — WebRTC · 소켓 없이. */
class LinkMachineTest {
    private val qr = LinkCode.parse("CVL1.qMBgdb70AIEtqVh4.fNW8uOaiuyUHlLL9k0ievQ")!!
    private val newQr = LinkCode.parse("CVL1.AAAAAAAAAAAAAAAA.fNW8uOaiuyUHlLL9k0ievQ")!!

    /** 상태 기계를 [PhoneLink]처럼 돌린다. 할 일은 하지 않고 모으기만 한다. */
    private class Run {
        var now = 1_000_000L
        var state = LinkState()
        val status get() = state.status
        val gen get() = state.gen
        /** 마지막 한 걸음의 할 일. */
        var last: List<LinkEffect> = emptyList()
        val all = mutableListOf<LinkEffect>()

        fun on(e: LinkEvent, after: Long = 0): Run {
            now += after
            val step = reduce(state, e, now)
            state = step.state
            last = step.effects
            all += step.effects
            return this
        }

        fun farewells() = all.filterIsInstance<LinkEffect.End>().map { it.farewell }
    }

    private fun Run.scan(code: LinkCode? = qr, confirm: Boolean = true) = on(LinkEvent.Connect(code, "시험 휴대폰", confirm, files = true))
    private fun Run.relays() = on(LinkEvent.RelaysUp(gen, 2), after = 1_500)
    private fun Run.offer() = on(LinkEvent.Offer(gen, "v=0", "Chrome · macOS"), after = 1_500)
    private fun Run.accept(after: Long = 2_000) = on(LinkEvent.Accept, after)
    private fun Run.open() = on(LinkEvent.ChannelOpen(gen), after = 1_000)

    /** 이름 붙은 단계까지 데려간다. */
    private fun at(phase: LinkPhase): Run = Run().apply {
        if (phase == LinkPhase.Idle) return@apply
        scan(); if (phase == LinkPhase.Relay) return@apply
        relays(); if (phase == LinkPhase.Knocking) return@apply
        offer(); if (phase == LinkPhase.Confirming) return@apply
        accept(); if (phase == LinkPhase.Answering) return@apply
        open()
    }.also { assertEquals(phase, it.status.phase) }

    // ── 정상 흐름 ──

    @Test fun normalFlow() {
        val r = Run().scan()
        assertEquals(LinkPhase.Relay, r.status.phase)
        assertTrue(r.status.filesMode)
        assertEquals(listOf(LinkEffect.Begin(r.gen, qr, "시험 휴대폰"), LinkEffect.Wait(LinkPhase.Knocking, 30_000)), r.last)

        r.relays()
        assertEquals(LinkPhase.Knocking, r.status.phase)
        assertEquals(2, r.status.relays)
        assertEquals(listOf<LinkEffect>(LinkEffect.Knock), r.last)

        r.offer()
        assertEquals(LinkPhase.Confirming, r.status.phase)
        assertEquals("Chrome · macOS", r.status.browser)
        assertEquals(r.now + 55_000, r.status.confirmUntil)
        assertEquals(listOf(LinkEffect.Prepare("v=0"), LinkEffect.Wait(LinkPhase.Confirming, 55_000)), r.last, "확인 전에는 answer를 보내지 않는다")

        r.accept()
        assertEquals(LinkPhase.Answering, r.status.phase)
        assertNull(r.status.confirmUntil)
        assertEquals(listOf(LinkEffect.SendAnswer, LinkEffect.Wait(LinkPhase.Answering, 30_000)), r.last)

        r.open()
        assertEquals(LinkPhase.Open, r.status.phase)
        assertTrue(r.status.channelOpen)
        assertEquals(6_000, r.status.openAfterMs)
        assertEquals("Chrome · macOS", r.status.browser)
        assertEquals(listOf<LinkEffect>(LinkEffect.GoLive), r.last)
        assertNull(r.status.fail)

        r.on(LinkEvent.Stop)
        assertEquals(LinkPhase.Idle, r.status.phase)
        assertFalse(r.status.channelOpen)
        assertEquals(listOf<LinkEffect>(LinkEffect.End(Farewell.Bye)), r.last)
    }

    /** 연결 시험 화면(확인 없음): offer를 받으면 바로 answer. 0.5.0.0처럼 중계에 붙은 때부터 50초(붙는 데 걸린 1.5초는 세지 않는다). */
    @Test fun directFlowSkipsConfirm() {
        val r = Run().scan(confirm = false).relays().offer()
        assertEquals(LinkPhase.Answering, r.status.phase)
        assertEquals(listOf(LinkEffect.Prepare("v=0"), LinkEffect.SendAnswer, LinkEffect.Wait(LinkPhase.Answering, 48_500)), r.last)
        assertEquals(LinkPhase.Open, r.open().status.phase)
    }

    // ── 취소 ──

    @Test fun cancelAtEachStage() {
        val expected = mapOf(
            LinkPhase.Relay to Farewell.None, LinkPhase.Knocking to Farewell.Decline,
            LinkPhase.Confirming to Farewell.Decline, LinkPhase.Answering to Farewell.Decline,
            LinkPhase.Open to Farewell.Bye,
        )
        for ((phase, farewell) in expected) {
            val r = at(phase)
            r.on(LinkEvent.Stop)
            assertEquals(LinkPhase.Idle, r.status.phase, "$phase")
            assertNull(r.status.fail, "$phase: 스스로 그만둔 것은 실패가 아니다")
            assertNull(r.status.confirmUntil, "$phase")
            assertFalse(r.status.channelOpen, "$phase")
            assertEquals(0, r.status.relays, "$phase")
            assertEquals(listOf<LinkEffect>(LinkEffect.End(farewell)), r.last, "$phase")
        }
    }

    @Test fun lateNewsAfterCancelIsDropped() {
        for (phase in listOf(LinkPhase.Relay, LinkPhase.Knocking, LinkPhase.Confirming, LinkPhase.Answering, LinkPhase.Open)) {
            val r = at(phase)
            val old = r.gen
            val idle = r.on(LinkEvent.Stop).state
            for (late in lateNews(old)) {
                r.on(late)
                assertSame(idle, r.state, "$phase 취소 뒤 $late")
                assertEquals(emptyList(), r.last, "$phase 취소 뒤 $late")
            }
            r.on(LinkEvent.Accept) // 취소와 엇갈린 「연결」
            assertSame(idle, r.state)
        }
    }

    @Test fun reconnectRightAfterCancel() {
        for (phase in listOf(LinkPhase.Relay, LinkPhase.Knocking, LinkPhase.Confirming, LinkPhase.Answering)) {
            val r = at(phase)
            val old = r.gen
            r.on(LinkEvent.Stop).scan() // 같은 QR이라도 취소한 뒤면 새로 시작
            assertEquals(LinkStatus(LinkPhase.Relay, filesMode = true), r.status, "$phase: 지난 시도의 값이 남지 않는다")
            assertNotEquals(old, r.gen)
            // 지난 시도의 소식은 새 시도를 건드리지 않는다.
            val fresh = r.state
            lateNews(old).forEach { r.on(it) }
            assertSame(fresh, r.state, "$phase")
            assertEquals(LinkPhase.Open, r.relays().offer().accept().open().status.phase)
        }
    }

    private fun lateNews(gen: Int) = listOf(
        LinkEvent.RelaysUp(gen, 2), LinkEvent.RelaysDown(gen, online = false), LinkEvent.Offer(gen, "v=0", "Chrome"),
        LinkEvent.ChannelOpen(gen), LinkEvent.Dropped(gen),
        LinkEvent.TimeUp(gen, LinkPhase.Knocking, online = true), LinkEvent.TimeUp(gen, LinkPhase.Confirming, online = true),
        LinkEvent.TimeUp(gen, LinkPhase.Answering, online = true),
    )

    // ── 두 번 누름 ──

    @Test fun doubleTaps() {
        // 스캐너가 같은 QR을 두 번 알림: 이미 두드리던 시도를 버리지 않는다.
        for (phase in listOf(LinkPhase.Relay, LinkPhase.Knocking, LinkPhase.Confirming, LinkPhase.Answering, LinkPhase.Open)) {
            val r = at(phase)
            val before = r.state
            r.scan()
            assertSame(before, r.state, "$phase")
            assertEquals(emptyList(), r.last, "$phase")
        }
        // 「연결」 두 번: answer는 한 번만.
        val a = at(LinkPhase.Confirming).accept().accept(after = 50)
        assertEquals(1, a.all.count { it == LinkEffect.SendAnswer })
        assertEquals(LinkPhase.Answering, a.status.phase)
        // 「취소」 두 번: decline은 한 번만.
        val c = at(LinkPhase.Confirming).on(LinkEvent.Stop).on(LinkEvent.Stop, after = 50)
        assertEquals(listOf(Farewell.Decline), c.farewells())
        // 겹쳐 온 offer: 피어는 하나만.
        val o = at(LinkPhase.Knocking).offer().offer()
        assertEquals(1, o.all.count { it is LinkEffect.Prepare })
        // 채널 열림이 두 번 와도 hello는 한 번만.
        val g = at(LinkPhase.Open).open()
        assertEquals(1, g.all.count { it == LinkEffect.GoLive })
    }

    @Test fun anotherQrReplacesTheCurrentAttempt() {
        val expected = mapOf(LinkPhase.Knocking to Farewell.Decline, LinkPhase.Confirming to Farewell.Decline, LinkPhase.Open to Farewell.Bye)
        for ((phase, farewell) in expected) {
            val r = at(phase)
            r.scan(newQr)
            assertEquals(LinkPhase.Relay, r.status.phase)
            assertEquals(LinkEffect.End(farewell), r.last.first(), "$phase: 앞의 것을 닫고 나서 시작")
            assertEquals(LinkEffect.Begin(r.gen, newQr, "시험 휴대폰"), r.last[1])
        }
    }

    // ── 까닭 ──

    @Test fun otherQr() {
        val r = Run().scan(code = null)
        assertEquals(LinkStatus(LinkPhase.Failed, fail = LinkFail.OtherQr), r.status)
        assertEquals(emptyList(), r.last)
        // 확인 중에 엉뚱한 QR: 기다리던 웹에는 알리고 접는다.
        val c = at(LinkPhase.Confirming).scan(code = null)
        assertEquals(LinkFail.OtherQr, c.status.fail)
        assertEquals(listOf<LinkEffect>(LinkEffect.End(Farewell.Decline)), c.last)
        // 편집 중이면 그대로 잇는다.
        val o = at(LinkPhase.Open)
        val before = o.state
        assertSame(before, o.scan(code = null).state)
    }

    @Test fun noInternetIsNotTheSameAsNoAnswer() {
        fun fail(r: Run, e: LinkEvent): LinkFail? = r.on(e).also { assertEquals(LinkPhase.Failed, it.status.phase) }.status.fail
        at(LinkPhase.Relay).let { assertEquals(LinkFail.NoInternet, fail(it, LinkEvent.RelaysDown(it.gen, online = false))) }
        at(LinkPhase.Relay).let { assertEquals(LinkFail.ConnectFailed, fail(it, LinkEvent.RelaysDown(it.gen, online = true)), "인터넷은 되는데 중계만 막힘") }
        at(LinkPhase.Knocking).let { assertEquals(LinkFail.NotFound, fail(it, LinkEvent.TimeUp(it.gen, LinkPhase.Knocking, online = true))) }
        at(LinkPhase.Knocking).let { assertEquals(LinkFail.NoInternet, fail(it, LinkEvent.TimeUp(it.gen, LinkPhase.Knocking, online = false)), "찾는 동안 끊어짐") }
    }

    @Test fun confirmTimesOut() {
        val r = at(LinkPhase.Confirming)
        val old = r.gen
        // 찾기 시간 초과는 이미 찾은 뒤라 상관없다.
        r.on(LinkEvent.TimeUp(old, LinkPhase.Knocking, online = true), after = 27_000)
        assertEquals(LinkPhase.Confirming, r.status.phase)
        r.on(LinkEvent.TimeUp(old, LinkPhase.Confirming, online = true), after = 28_000)
        assertEquals(LinkPhase.Failed, r.status.phase)
        assertEquals(LinkFail.ConfirmTimeout, r.status.fail)
        assertNull(r.status.confirmUntil)
        assertEquals(listOf<LinkEffect>(LinkEffect.End(Farewell.None)), r.last)
        // 늦게 누른 「연결」은 answer를 보내지 않는다.
        r.accept()
        assertEquals(LinkFail.ConfirmTimeout, r.status.fail)
        assertFalse(LinkEffect.SendAnswer in r.all)
        // 「닫기」
        r.on(LinkEvent.Stop)
        assertEquals(LinkPhase.Idle, r.status.phase)
        assertNull(r.status.fail)
        assertEquals(emptyList(), r.last)
    }

    /** 늦게 확인해도(시작부터 50초 가까이) 그때부터 30초를 다 준다. */
    @Test fun lateAcceptStillGetsItsOwnTime() {
        val r = at(LinkPhase.Confirming).accept(after = 45_000)
        assertEquals(LinkEffect.Wait(LinkPhase.Answering, 30_000), r.last.last())
        assertEquals(1, r.all.count { it is LinkEffect.Wait && it.phase == LinkPhase.Answering })
        r.on(LinkEvent.TimeUp(r.gen, LinkPhase.Confirming, online = true), after = 10_000)
        assertEquals(LinkPhase.Answering, r.status.phase)
        r.on(LinkEvent.TimeUp(r.gen, LinkPhase.Answering, online = true), after = 20_000)
        assertEquals(LinkFail.ConnectFailed, r.status.fail)
    }

    @Test fun failsBeforeOpenAndIsLostAfter() {
        for (phase in listOf(LinkPhase.Relay, LinkPhase.Knocking, LinkPhase.Confirming, LinkPhase.Answering)) {
            val r = at(phase)
            r.on(LinkEvent.Dropped(r.gen))
            assertEquals(LinkPhase.Failed to LinkFail.ConnectFailed, r.status.phase to r.status.fail, "$phase")
        }
        val r = at(LinkPhase.Open)
        r.state = r.state.copy(status = r.status.copy(vaultOpen = true, saved = 3))
        r.on(LinkEvent.Dropped(r.gen))
        assertEquals(LinkPhase.Lost to LinkFail.Lost, r.status.phase to r.status.fail)
        assertFalse(r.status.channelOpen)
        assertFalse(r.status.vaultOpen, "끊기면 숨긴 프로젝트도 잠긴다")
        assertEquals("Chrome · macOS", r.status.browser, "끊긴 뒤에도 누구와 이어졌는지 보인다")
        assertEquals(3, r.status.saved)
        assertEquals(listOf<LinkEffect>(LinkEffect.End(Farewell.None)), r.last)
    }

    @Test fun reconnectAfterLost() {
        val r = at(LinkPhase.Open)
        val old = r.gen
        r.on(LinkEvent.Dropped(old)).on(LinkEvent.Dropped(old)) // 채널 닫힘 · 피어 닫힘이 잇달아 온다
        assertEquals(1, r.farewells().size)
        r.scan(newQr)
        assertNull(r.status.fail)
        assertNull(r.status.browser)
        r.on(LinkEvent.Dropped(old)) // 앞 연결의 늦은 소식
        assertEquals(LinkPhase.Relay, r.status.phase)
        assertEquals(LinkPhase.Open, r.relays().offer().accept().open().status.phase)
    }

    // ── 연결 방법 ──

    @Test fun linkViaFromRoute() {
        assertEquals(LinkVia.SameWifi, linkVia("host", "WIFI"))
        assertEquals(LinkVia.Internet, linkVia("srflx", "WIFI"))
        assertEquals(LinkVia.MobileData, linkVia("srflx", "CELLULAR_5G"))
        assertEquals(LinkVia.MobileData, linkVia("host", "CELLULAR"), "모바일 IPv6는 공유기가 없어 host로 나온다")
        assertEquals(LinkVia.Internet, linkVia("host", "VPN"))
    }
}
