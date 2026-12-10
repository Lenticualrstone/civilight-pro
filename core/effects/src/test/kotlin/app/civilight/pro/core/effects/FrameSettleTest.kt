package app.civilight.pro.core.effects

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 시작 장면 → 첫 화면 사이 「프레임이 다시 고르게 나올 때까지」 판단([FrameSettle]).
 * 프레임 시각(ms) 목록을 넣고, 끝났다고 본 시점 · 기다린 시간을 본다.
 */
class FrameSettleTest {
    /** [frames]를 차례로 넣고, 끝났다고 본 프레임 번호(없으면 -1)와 판단기를 돌려준다. */
    private fun run(frames: List<Long>, maxWaitMs: Long = FrameSettle.MAX_WAIT_MS): Pair<Int, FrameSettle> {
        val s = FrameSettle(maxWaitMs)
        frames.forEachIndexed { i, ms -> s.onFrame(ms); if (s.settled) return i to s }
        return -1 to s
    }

    /** [start]부터 [gap]ms 간격으로 [n]개. */
    private fun steady(start: Long, gap: Long, n: Int) = List(n) { start + it * gap }

    @Test
    fun smoothFramesSettleQuickly() {
        // 부하 없는 120Hz: 첫 프레임 + 고른 틈 두 번이면 끝(약 17ms).
        val (at, s) = run(steady(1_000, 8, 10))
        assertEquals(FrameSettle.NEED, at)
        assertEquals(16, s.waitedMs)
    }

    @Test
    fun waitsThroughLongFirstFrames() {
        // 첫 화면 구성(400ms) → GPU 프로그램 준비(600ms) → 그 뒤 60Hz로 고름. 긴 틈 둘을 지난 뒤 고른 틈 두 번째에서 끝.
        val frames = listOf(1_000L, 1_400L, 2_000L) + steady(2_017, 17, 5)
        val (at, s) = run(frames)
        assertEquals(4, at)
        assertEquals(2_034 - 1_000, s.waitedMs)
    }

    @Test
    fun oneSmoothGapIsNotEnough() {
        // 고른 틈 하나 뒤 다시 긴 틈이면 처음부터 다시 센다.
        val frames = listOf(1_000L, 1_016L, 1_400L, 1_416L, 1_432L)
        val (at, _) = run(frames)
        assertEquals(4, at)
    }

    @Test
    fun boundaryGapCountsAsSmooth() {
        val frames = listOf(0L, FrameSettle.GAP_OK_MS, 2 * FrameSettle.GAP_OK_MS)
        assertEquals(2, run(frames).first)
        val slow = listOf(0L, FrameSettle.GAP_OK_MS + 1, 2 * FrameSettle.GAP_OK_MS + 2)
        assertEquals(-1, run(slow).first)
    }

    @Test
    fun givesUpAtMaxWait() {
        // 계속 느리면(틈 80ms) 상한에서 그냥 끝 — 시작 장면이 영영 끝 그림에 머물지 않게.
        val (at, s) = run(steady(0, 80, 100), maxWaitMs = 1_500)
        assertTrue(at > 0)
        assertTrue(s.waitedMs in 1_500L..1_580L, "기다림 ${s.waitedMs}")
    }

    @Test
    fun ignoresFramesAfterSettledAndBackwardsTime() {
        val s = FrameSettle()
        s.onFrame(100); s.onFrame(90); s.onFrame(110)   // 시각이 거꾸로 가면 고른 틈으로 치지 않음
        assertFalse(s.settled)
        s.onFrame(120); s.onFrame(130)
        assertTrue(s.settled)
        val waited = s.waitedMs
        s.onFrame(10_000)
        assertEquals(waited, s.waitedMs)
    }
}
