package app.civilight.pro.weblink

import app.civilight.pro.core.link.LinkFail
import app.civilight.pro.core.link.LinkPhase
import app.civilight.pro.core.link.LinkStatus
import app.civilight.pro.core.link.LinkVia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 상태 → 단계 → 글 · 버튼 표(시안 19쪽 「문구」). */
class LinkTextTest {
    private fun stage(p: LinkPhase, before: BeforeLink? = null, more: Boolean = false, asking: Boolean = false) =
        stageOf(LinkStatus(p, channelOpen = p == LinkPhase.Open), before, more, asking)

    @Test fun `연결 상태마다 한 단계`() {
        assertEquals(LinkStage.Off, stage(LinkPhase.Idle))
        assertEquals(LinkStage.Find, stage(LinkPhase.Relay))
        assertEquals(LinkStage.Find, stage(LinkPhase.Knocking))
        assertEquals(LinkStage.Ask, stage(LinkPhase.Confirming))
        assertEquals(LinkStage.Join, stage(LinkPhase.Answering))
        assertEquals(LinkStage.Live, stage(LinkPhase.Open))
        assertEquals(LinkStage.Failed, stage(LinkPhase.Failed))
        // 끊김은 판이 아니라 알림
        assertEquals(LinkStage.Off, stage(LinkPhase.Lost))
    }

    @Test fun `스캐너 앞의 단계와 자세히`() {
        assertEquals(LinkStage.Address, stage(LinkPhase.Idle, BeforeLink.Address))
        assertEquals(LinkStage.Fetching, stage(LinkPhase.Idle, BeforeLink.Fetching))
        assertEquals(LinkStage.NoScanner, stage(LinkPhase.Failed, BeforeLink.NoScanner(NoScannerWhy.NoPlay)))
        assertEquals(LinkStage.More, stage(LinkPhase.Open, more = true))
        // 이어져 있으면 주소 안내가 남아 있어도 막대가 먼저
        assertEquals(LinkStage.Live, stage(LinkPhase.Open, BeforeLink.Address))
        // 권한 창에 답하는 동안은 「연결하는 중」
        assertEquals(LinkStage.Join, stage(LinkPhase.Confirming, asking = true))
    }

    @Test fun `막대만 화면을 막지 않는다`() {
        assertEquals(setOf(LinkStage.Off, LinkStage.Live), LinkStage.entries.filterNot { it.modal }.toSet())
        assertEquals(setOf(LinkStage.Live, LinkStage.More), LinkStage.entries.filter { it.held }.toSet())
    }

    @Test fun `시안의 문구 그대로`() {
        assertEquals(LinkWords("컴퓨터에서 웹 버전 열기", "lenticualrstone.github.io/civilight-pro", "열린 화면의 QR을 스캔하면 연결 · 글은 이 기기에만 저장", "주소 보내기", "QR 스캔", true), wordsOf(LinkStage.Address))
        assertEquals(LinkWords("브라우저를 찾는 중", "방금 스캔한 QR", "최대 30초 · 컴퓨터의 웹 버전은 열어 둔 채로", "취소", "연결", false), wordsOf(LinkStage.Find))
        assertEquals(LinkWords("이 브라우저와 연결", "크롬 · 맥", "연결하는 동안 여기서는 읽기 전용 · 직접 띄운 QR이 아니면 취소", "취소", "연결", true), wordsOf(LinkStage.Ask, "Chrome · macOS"))
        assertEquals("다음 창에서 「주변 기기」를 허용하면 같은 와이파이로 연결 · 직접 띄운 QR이 아니면 취소", wordsOf(LinkStage.Ask, "Chrome · macOS", first = true).note)
        assertEquals(LinkWords("연결하는 중", "크롬 · 맥", "같은 와이파이부터 · 안 되면 모바일 데이터", "취소", "연결", false), wordsOf(LinkStage.Join, "Chrome · macOS"))
        assertEquals(LinkWords("브라우저를 찾지 못함", "컴퓨터의 QR이 바뀌었을 수 있음", "QR은 5분마다 새로 바뀜 · 컴퓨터 화면의 새 QR로 다시", "닫기", "다시 스캔", true), wordsOf(LinkStage.Failed, fail = LinkFail.NotFound))
        val live = wordsOf(LinkStage.Live, "Chrome · macOS")
        assertEquals(listOf("웹에서 편집 중", "크롬 · 맥 · 여기서는 읽기 전용", "연결 끊기"), listOf(live.title, live.who, live.right))
    }

    @Test fun `까닭마다 할 일 하나`() {
        val right = LinkFail.entries.associateWith { wordsOf(LinkStage.Failed, fail = it).right }
        assertEquals("다시 스캔", right[LinkFail.OtherQr])
        assertEquals("다시 시도", right[LinkFail.NoInternet])
        assertEquals("다시 스캔", right[LinkFail.ConfirmTimeout])
        // 웹이 새 QR을 띄우므로 앞의 QR로는 다시 이을 수 없다
        assertEquals("다시 스캔", right[LinkFail.ConnectFailed])
        assertEquals("다시 스캔", right[LinkFail.Lost])
        assertEquals(LinkFail.entries.size - 1, LinkFail.entries.map { wordsOf(LinkStage.Failed, fail = it).title }.toSet().size) // Lost는 ConnectFailed와 같은 글
    }

    @Test fun `왼쪽은 늘 물러나는 쪽, 기다리는 단계에서는 오른쪽이 꺼짐`() {
        val all = LinkStage.entries.filter { it.modal }.map { it to wordsOf(it, fail = LinkFail.NotFound) }
        for ((s, w) in all) {
            assertTrue("$s", w.left in setOf("취소", "닫기", "주소 보내기"))
            assertEquals("$s", s !in setOf(LinkStage.Fetching, LinkStage.Find, LinkStage.Join), w.ready)
        }
    }

    @Test fun `개발자용 말과 요체를 쓰지 않는다`() {
        val texts = buildList {
            for (s in LinkStage.entries) add(wordsOf(s, first = true))
            for (f in LinkFail.entries) add(wordsOf(LinkStage.Failed, fail = f))
            add(wordsOf(LinkStage.Find, kept = true)); add(wordsOf(LinkStage.Failed, fail = LinkFail.NotFound, kept = true))
            for (n in NoScannerWhy.entries) add(wordsOf(LinkStage.NoScanner, noScanner = n))
        }.flatMap { listOf(it.title, it.who, it.note, it.left, it.right) } +
            LinkVia.entries.flatMap { listOf(wayText(it, true), wayText(it, false)) } + vaultWords(true, false, false).desc + KEEP + KEEP_NOTE
        for (t in texts) {
            assertFalse(t, Regex("WebRTC|STUN|TURN|MQTT|ICE|릴레이|중계|피어|SDP|채널", RegexOption.IGNORE_CASE).containsMatchIn(t))
            assertFalse(t, Regex("((?<!필)요|니다)([ .·]|$)").containsMatchIn(t))
        }
    }

    @Test fun `기억한 컴퓨터로 이을 때는 스캔했다고 말하지 않고 스캔할 길을 연다`() {
        val find = wordsOf(LinkStage.Find, "Chrome · macOS", kept = true)
        assertEquals(listOf("크롬 · 맥", "취소", "QR 스캔"), listOf(find.who, find.left, find.right))
        assertTrue(find.ready)
        val lost = wordsOf(LinkStage.Failed, "Chrome · macOS", fail = LinkFail.NotFound, kept = true)
        assertEquals(listOf("브라우저를 찾지 못함", "크롬 · 맥", "QR 스캔"), listOf(lost.title, lost.who, lost.right))
        for (w in listOf(find, lost)) assertFalse(w.note, "방금 스캔한" in w.who + w.note)
        // 그 밖의 실패는 스캔했을 때와 같은 글
        assertEquals(wordsOf(LinkStage.Failed, fail = LinkFail.NoInternet), wordsOf(LinkStage.Failed, fail = LinkFail.NoInternet, kept = true))
    }

    @Test fun `브라우저 이름`() {
        assertEquals("크롬 · 맥", browserName("Chrome · macOS"))
        assertEquals("엣지 · 윈도우", browserName("Edge · Windows"))
        assertEquals("삼성 인터넷 · 안드로이드", browserName("Samsung Internet · Android"))
        assertEquals("Vivaldi · 리눅스", browserName("Vivaldi · Linux"))
        for (none in listOf(null, "", "  ", " · ", "\n")) assertEquals(DEFAULT_BROWSER, browserName(none))
    }

    @Test fun `상대가 보낸 이름으로 판의 글을 흉내 내지 못한다`() {
        assertEquals("가나", browserName("가\n나"))
        assertEquals("ab", browserName("a\u202Eb\u200B"))
        assertTrue(browserName("x".repeat(500)).length <= 40)
    }

    @Test fun `연결 방법`() {
        assertEquals("같은 와이파이", wayText(LinkVia.SameWifi, nearby = false))
        assertEquals("같은 와이파이 · 오늘 14:20 받음", wayText(LinkVia.SameWifi, nearby = true, savedAt = "오늘 14:20"))
        assertEquals("모바일 데이터 · 「주변 기기」 권한 없음", wayText(LinkVia.MobileData, nearby = false, savedAt = "오늘 14:20"))
        // 와이파이에 있어도 바깥을 돌아 이어졌으면 같은 와이파이라고 하지 않는다
        assertEquals("인터넷으로 연결 · 오늘 14:20 받음", wayText(LinkVia.Internet, nearby = true, savedAt = "오늘 14:20"))
        assertTrue(needsNearby(LinkVia.MobileData, nearby = false))
        assertFalse(needsNearby(LinkVia.MobileData, nearby = true))
        assertFalse(needsNearby(LinkVia.SameWifi, nearby = false))
        assertFalse(needsNearby(null, nearby = false))
    }

    @Test fun `숨긴 프로젝트`() {
        assertEquals(VaultWords("웹에서 안 보임", "웹에서 열기"), vaultWords(any = true, open = false, sending = false))
        assertEquals(null, vaultWords(any = false, open = false, sending = false).action)
        assertTrue(vaultWords(any = true, open = false, sending = true).busy)
        assertEquals("잠그기", vaultWords(any = true, open = true, sending = false).action)
    }
}
