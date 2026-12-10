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
    private val cap60 = FramePacing.capMs(60)

    private fun run(hz: Float, everyVsyncs: Int, capMs: Float = cap60, startMs: Double = 123_456.789): FrameMeter {
        val meter = FrameMeter(capMs, hz, adaptive = true)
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
        assertEquals(15f, cap60, 1e-4f)   // 원본 cap60과 같음
        assertEquals(16.67f, FramePacing.expectedGapMs(60f, cap60), .01f)
        assertEquals(22.22f, FramePacing.expectedGapMs(90f, cap60), .01f)
        assertEquals(16.67f, FramePacing.expectedGapMs(120f, cap60), .01f)
        assertEquals(20.83f, FramePacing.expectedGapMs(144f, cap60), .01f)
        assertEquals(8.33f, FramePacing.expectedGapMs(120f, 0f), .01f)
        // 모르는 주사율 → 60Hz
        assertEquals(16.67f, FramePacing.expectedGapMs(0f, cap60), .01f)
        assertEquals(16.67f, FramePacing.expectedGapMs(Float.NaN, cap60), .01f)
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
        for (hz in rates) assertEquals(FrameMeter.Verdict.Pass, run(hz, everyVsyncs = 1, capMs = 0f).verdict, "${hz}Hz 상한 없음")
    }

    /** 그릴 때마다 화면 주기를 하나씩 더 놓치면(상한 뒤 기대 간격 + 한 주기) 내려야 한다. */
    @Test
    fun missingOneVsyncPerDrawnFrameDowngrades() {
        for (hz in rates) {
            val k = Math.round(FramePacing.expectedGapMs(hz, cap60) / FramePacing.vsyncMs(hz))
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

    /** 한 구간만 느리고(셰이더 준비 · 스플래시) 다음 구간이 정상이면 내리지 않는다. */
    @Test
    fun oneSlowWindowDoesNotDowngrade() {
        for (hz in rates) {
            val meter = FrameMeter(cap60, hz, adaptive = true)
            val v = 1000.0 / hz
            val k = Math.round(FramePacing.expectedGapMs(hz, cap60) / FramePacing.vsyncMs(hz)).toInt()
            var n = 0
            val slowUntil = FramePacing.JUDGE_AFTER_MS + 200
            while (meter.verdict == FrameMeter.Verdict.Measuring && n < 20_000) {
                val t = n * v
                meter.onFrame(floor(50_000.0 + t).toLong())
                n += if (t < slowUntil) k + 2 else 1
            }
            assertEquals(FrameMeter.Verdict.Pass, meter.verdict, "${hz}Hz")
        }
    }

    @Test
    fun capDrawsAtMostAbout60fps() {
        for (hz in rates) {
            val meter = FrameMeter(cap60, refreshHz = hz, adaptive = false)
            val v = 1000.0 / hz
            var drawn = 0
            var n = 0
            while (n * v < 1000.0) { if (meter.onFrame(floor(50_000.0 + n * v).toLong())) drawn++; n++ }
            assertTrue(drawn in 44..61, "${hz}Hz 1초에 $drawn 장")
        }
    }

    /** 목표 30 · 120fps의 기대 간격. 30이면 어느 주사율에서도 약 33ms. */
    @Test
    fun expectedGapFor30And120() {
        val c30 = FramePacing.capMs(30); val c120 = FramePacing.capMs(120)
        for (hz in listOf(60f, 90f, 120f)) assertEquals(33.33f, FramePacing.expectedGapMs(hz, c30), .01f, "${hz}Hz 30fps")
        assertEquals(8.33f, FramePacing.expectedGapMs(120f, c120), .01f)
        assertEquals(16.67f, FramePacing.expectedGapMs(60f, c120), .01f)
        assertEquals(11.11f, FramePacing.expectedGapMs(90f, c120), .01f)
    }

    /** 정수 ms로 자른 시각(120Hz = 8 · 9ms가 섞임)에서도 120fps 상한이 프레임을 버리지 않고, 부하가 없으면 통과. */
    @Test
    fun cap120KeepsEveryVsyncWithTruncatedMs() {
        val meter = FrameMeter(FramePacing.capMs(120), refreshHz = 120f, adaptive = false)
        val v = 1000.0 / 120
        var drawn = 0
        for (n in 0 until 120) if (meter.onFrame(floor(77_777.7 + n * v).toLong())) drawn++
        assertEquals(120, drawn)
        assertEquals(FrameMeter.Verdict.Pass, run(120f, everyVsyncs = 1, capMs = FramePacing.capMs(120)).verdict)
        // 한 주기씩 놓치면(16.7ms) 120 예산(10ms)을 넘는다
        assertEquals(FrameMeter.Verdict.Downgrade, run(120f, everyVsyncs = 2, capMs = FramePacing.capMs(120)).verdict)
    }

    /** 30fps 목표: 1초에 약 30장, 부하 없으면 통과, 두 배로 느리면 내림. */
    @Test
    fun cap30DrawsAbout30AndJudges() {
        val c30 = FramePacing.capMs(30)
        for (hz in rates) {
            val meter = FrameMeter(c30, refreshHz = hz, adaptive = false)
            val v = 1000.0 / hz
            var drawn = 0
            var n = 0
            while (n * v < 1000.0) { if (meter.onFrame(floor(50_000.0 + n * v).toLong())) drawn++; n++ }
            assertTrue(drawn in 26..31, "${hz}Hz 30fps 1초에 $drawn 장")
            assertEquals(FrameMeter.Verdict.Pass, run(hz, everyVsyncs = 1, capMs = c30).verdict, "${hz}Hz 30fps 부하 없음")
        }
        assertEquals(FrameMeter.Verdict.Downgrade, run(60f, everyVsyncs = 4, capMs = c30).verdict)
    }

    /** 시각이 0에서 시작해도 첫 프레임을 그린다. */
    @Test
    fun firstFrameAtZeroIsDrawn() {
        assertTrue(FrameMeter(cap60, 60f, adaptive = false).onFrame(0L))
    }
}
