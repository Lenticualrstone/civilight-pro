package app.civilight.pro.core.effects.stage

import app.civilight.pro.core.effects.EffectQuality
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 품질 사다리 · 이어받기 · 발열 판단 · 픽셀 상한 · 10초 문. */
class StageLadderTest {
    @Test
    fun ladderFor60EndsAt067At30() {
        val l = StageLadder.ladder(60)
        assertEquals(listOf(1.34f, 1f, .8f, .67f, .67f), l.map { it.density })
        assertEquals(listOf(60, 60, 60, 60, 30), l.map { it.fps })
        assertEquals(listOf(EffectQuality.High, EffectQuality.Medium, EffectQuality.Medium, EffectQuality.Low, EffectQuality.Low), l.map { it.quality })
        assertEquals(l.indices.toList(), l.map { it.step })
    }

    @Test
    fun ladderFor120HalvesFpsAtBottom() {
        val l = StageLadder.ladder(120)
        assertEquals(listOf(120, 120, 120, 120, 60, 30), l.map { it.fps })
        assertEquals(.67f, l.last().density)
    }

    @Test
    fun ladderFor30HasNoExtraStep() {
        val l = StageLadder.ladder(30)
        assertEquals(4, l.size)
        assertTrue(l.all { it.fps == 30 })
    }

    @Test
    fun userQualityIsStartStep() {
        val l = StageLadder.ladder(60)
        assertEquals(1.34f, l[StageLadder.startStep(EffectQuality.High)].density)
        assertEquals(1f, l[StageLadder.startStep(EffectQuality.Medium)].density)
        assertEquals(.67f, l[StageLadder.startStep(EffectQuality.Low)].density)
        assertEquals(60, l[StageLadder.startStep(EffectQuality.Low)].fps)
    }

    @Test
    fun inheritedStepIsSettledOrOneBelowStart() {
        val n = StageLadder.ladder(60).size
        assertEquals(1, StageLadder.inheritedStep(null, EffectQuality.High, n))
        assertEquals(2, StageLadder.inheritedStep(null, EffectQuality.Medium, n))
        assertEquals(4, StageLadder.inheritedStep(null, EffectQuality.Low, n))
        assertEquals(3, StageLadder.inheritedStep(3, EffectQuality.High, n))
        // 사다리가 짧아져도(120 → 30) 범위 안
        assertEquals(3, StageLadder.inheritedStep(5, EffectQuality.High, StageLadder.ladder(30).size))
    }

    @Test
    fun lowerStopsAtBottom() {
        val n = StageLadder.ladder(60).size
        assertEquals(1, StageLadder.lower(0, n))
        assertEquals(n - 1, StageLadder.lower(n - 1, n))   // 맨 아래 = 그대로 계속(정지 그림 없음)
    }

    @Test
    fun thermalSteps() {
        val n = StageLadder.ladder(60).size
        assertEquals(0, StageLadder.thermalStep(0, .5f, n))
        assertEquals(0, StageLadder.thermalStep(0, .849f, n))
        assertEquals(1, StageLadder.thermalStep(0, .85f, n))
        assertEquals(2, StageLadder.thermalStep(1, .9f, n))
        assertEquals(n - 1, StageLadder.thermalStep(0, .95f, n))
        assertEquals(n - 1, StageLadder.thermalStep(1, 1.3f, n))
        assertEquals(n - 1, StageLadder.thermalStep(n - 1, .9f, n))
        // NaN · 0 · 음수 · 무한 = 무시
        for (h in listOf(Float.NaN, 0f, -1f, Float.POSITIVE_INFINITY)) assertEquals(2, StageLadder.thermalStep(2, h, n), "$h")
    }

    @Test
    fun pixelCapKeepsUnfoldedCostLikeCover() {
        val coverW = 410f; val coverH = 1000f        // 커버 전체 화면 41만 dp²
        val unfoldW = 933f; val unfoldH = 704f       // 펼친 화면 약 66만 dp²
        for (d in StageLadder.DENSITY) {
            val cap = StageLadder.pixelCap(d)
            val sc = StageLadder.scale(2.625f, coverW, coverH, d, cap)
            assertEquals(d, sc, 1e-3f, "커버는 칸 밀도 그대로 $d")
            val su = StageLadder.scale(2.625f, unfoldW, unfoldH, d, cap)
            assertTrue(su < d, "펼친 화면은 밀도를 낮춰 $d → $su")
            assertTrue(su * su * unfoldW * unfoldH <= cap * 1.001f, "펼친 화면 픽셀 수 ≤ 상한")
        }
    }

    @Test
    fun scaleNeverExceedsScreenDensity() {
        assertEquals(1f, StageLadder.scale(1f, 400f, 800f, 1.34f, 0f))
        assertEquals(1.34f, StageLadder.scale(3f, 400f, 800f, 1.34f, 0f))
    }

    @Test
    fun gateAllowsOncePer10s() {
        val g = CallGate(10_000)
        assertTrue(g.tryPass(1_000))
        assertEquals(10_000L, g.waitMs(1_000))
        assertEquals(false, g.tryPass(5_000))
        assertEquals(6_000L, g.waitMs(5_000))
        assertEquals(false, g.tryPass(10_999))
        assertTrue(g.tryPass(11_000))
        assertEquals(0L, CallGate(10_000).waitMs(0))
    }

    /** 작은 무대(설정 미리보기)는 칸을 올리지 못하고, 내리는 것은 늘 된다. */
    @Test
    fun smallStageCannotRaiseSharedStep() {
        val d = 1.34f
        val full = StageLadder.pixelCap(d).toInt()
        val preview = (d * d * 330f * 176f).toInt()   // 미리보기 약 330 × 176 dp
        assertEquals(false, StageLadder.mayPublish(0, null, preview, d))
        assertEquals(false, StageLadder.mayPublish(0, 3, preview, d))
        assertTrue(StageLadder.mayPublish(0, null, full, d))
        assertTrue(StageLadder.mayPublish(0, 3, (full * .7f).toInt(), d))
        // 내림 · 같음은 크기와 상관없이
        assertTrue(StageLadder.mayPublish(3, 1, preview, .67f))
        assertTrue(StageLadder.mayPublish(1, 1, 0, 1f))
    }

    /** 다시 들어올 때: 같은 맥락이면 자리 잡은 칸(발열로 내린 칸 포함)부터, 맥락이 바뀌거나 기억이 없으면 설정 칸부터. */
    @Test
    fun leadStartsFromRememberedStepInSameContext() {
        val n = StageLadder.ladder(60).size
        val cover = StageContext(EffectQuality.High, 60, StageContext.screenKey(411, 960))
        assertEquals(0, StageLadder.leadStartStep(EffectQuality.High, null, null, cover, n))           // 앱 새로 시작
        assertEquals(2, StageLadder.leadStartStep(EffectQuality.High, 2, cover, cover, n))             // 같은 맥락 → 기억한 칸
        assertEquals(4, StageLadder.leadStartStep(EffectQuality.High, 4, cover, cover, n))             // 발열로 내린 맨 아래도
        assertEquals(2, StageLadder.leadStartStep(EffectQuality.High, 2, cover, cover.copy(screenKey = StageContext.screenKey(960, 411)), n))   // 돌려도 같은 화면
        val unfold = cover.copy(screenKey = StageContext.screenKey(933, 704))
        assertEquals(0, StageLadder.leadStartStep(EffectQuality.High, 2, cover, unfold, n))            // 커버 → 펼침: 다시 올려 봄
        val medium = cover.copy(user = EffectQuality.Medium)
        assertEquals(1, StageLadder.leadStartStep(EffectQuality.Medium, 2, cover, medium, n))          // 품질 바꿈: 설정 칸
        assertEquals(0, StageLadder.leadStartStep(EffectQuality.High, 2, cover, cover.copy(stageFps = 120), StageLadder.ladder(120).size))
        // 설정 칸보다 높이 시작하지 않음
        val low = cover.copy(user = EffectQuality.Low)
        assertEquals(3, StageLadder.leadStartStep(EffectQuality.Low, 1, low, low, n))
    }
}
