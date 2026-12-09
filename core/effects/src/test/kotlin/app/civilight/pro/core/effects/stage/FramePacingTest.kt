package app.civilight.pro.core.effects.stage

import kotlin.math.floor
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 자동 품질 내리기 판단. 화면 주기마다 오는 프레임 시각(정수 ms로 자름, `ns / 1_000_000`과 같게)을
 * 실제 상한([FrameMeter.onFrame])에 넣어 본다.
 */
class FramePacingTest {
    private val rates = listOf(60f, 90f, 120f, 144f)

    /** [everyVsyncs] 주기마다 한 번 프레임이 온다(1 = 부하 없음). 판단이 날 때까지 돌린다. */
    private fun run(hz: Float, everyVsyncs: Int, cap60: Boolean = true, startMs: Double = 123_456.789): FrameMeter {
        val meter = FrameMeter(cap60, hz, adaptive = true)
        val v = 1000.0 / hz
        var n = 0
        while (meter.verdict == FrameMeter.Verdict.Measuring && n < 10_000) {
            meter.onFrame(floor(startMs + n * v).toLong())
            n += everyVsyncs
        }
        return meter
    }

    @Test
    fun expectedGapFollowsRefreshRate() {
        assertEquals(16.67f, FramePacing.expectedGapMs(60f, cap60 = true), .01f)
        assertEquals(22.22f, FramePacing.expectedGapMs(90f, cap60 = true), .01f)
        assertEquals(16.67f, FramePacing.expectedGapMs(120f, cap60 = true), .01f)
        assertEquals(20.83f, FramePacing.expectedGapMs(144f, cap60 = true), .01f)
        assertEquals(8.33f, FramePacing.expectedGapMs(120f, cap60 = false), .01f)
        // 모르는 주사율 → 60Hz
        assertEquals(16.67f, FramePacing.expectedGapMs(0f, cap60 = true), .01f)
        assertEquals(16.67f, FramePacing.expectedGapMs(Float.NaN, cap60 = true), .01f)
    }

    @Test
    fun noLoadNeverDowngrades() {
        for (hz in rates) for (start in listOf(0.0, 1.5, 123_456.789, 9_999_999.9)) {
            val m = run(hz, everyVsyncs = 1, startMs = start)
            assertEquals(FrameMeter.Verdict.Pass, m.verdict, "${hz}Hz 부하 없음(가운데값 ${m.medianMs}ms, 예산 ${m.budgetMs}ms)")
        }
    }

    @Test
    fun noLoadWithoutCapNeverDowngrades() {
        for (hz in rates) assertEquals(FrameMeter.Verdict.Pass, run(hz, everyVsyncs = 1, cap60 = false).verdict, "${hz}Hz 상한 없음")
    }

    /** 그릴 때마다 화면 주기를 하나씩 더 놓치면(상한 뒤 기대 간격 + 한 주기) 내려야 한다. */
    @Test
    fun missingOneVsyncPerDrawnFrameDowngrades() {
        for (hz in rates) {
            val k = Math.round(FramePacing.expectedGapMs(hz, cap60 = true) / FramePacing.vsyncMs(hz))
            val m = run(hz, everyVsyncs = k + 1)
            assertEquals(FrameMeter.Verdict.Downgrade, m.verdict, "${hz}Hz 부하(가운데값 ${m.medianMs}ms, 예산 ${m.budgetMs}ms)")
        }
    }

    /** 예전 판단(16.7ms × 1.2 고정)은 90 · 144Hz에서 부하 없이도 넘었다 — 같은 조건이 지금은 통과하는지. */
    @Test
    fun oldFixedBudgetWouldHaveFailedAt90And144() {
        for (hz in listOf(90f, 144f)) {
            val m = run(hz, everyVsyncs = 1)
            assertTrue(m.medianMs > 16.7f * 1.2f, "${hz}Hz 가운데값 ${m.medianMs}ms")
            assertEquals(FrameMeter.Verdict.Pass, m.verdict)
        }
    }

    @Test
    fun capDrawsAtMostAbout60fps() {
        for (hz in rates) {
            val meter = FrameMeter(cap60 = true, refreshHz = hz, adaptive = false)
            val v = 1000.0 / hz
            var drawn = 0
            var n = 0
            while (n * v < 1000.0) { if (meter.onFrame(floor(50_000.0 + n * v).toLong())) drawn++; n++ }
            assertTrue(drawn in 44..61, "${hz}Hz 1초에 $drawn 장")
        }
    }
}
