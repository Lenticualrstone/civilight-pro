package app.civilight.pro.core.effects.stage

import app.civilight.pro.core.effects.EffectQuality
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 품질 사다리의 한 칸.
 * - [density] 오프스크린 밀도(px/dp, 화면 밀도를 넘지 않음)
 * - [quality] 짝지은 품질 칸(걸음 수 · 유리 안 걷기 · 바닥 되비침 · 먼지 · 봉인 표본)
 * - [fps] 이 칸에서 그리는 횟수 상한
 */
internal data class StageTier(val step: Int, val density: Float, val quality: EffectQuality, val fps: Int) {
    val label: String get() = "${step + 1}단계 · ${"%.2f".format(density)} px/dp · ${fps}fps"
}

/**
 * 늘 도는 무대의 품질 사다리(안드로이드에 기대지 않는 순수 코드 — 단위 테스트).
 *
 * 실기기(Z 폴드8 커버, 홈 무대) 측정: 0.67 px/dp → 60fps, 1.34 → 약 40fps, 2.0 → 19fps.
 * 그래서 밀도를 1.34 → 1.0 → 0.8 → 0.67로 내리고, 그래도 넘치면 0.67에서 그리는 횟수를 반씩(30까지) 줄인다.
 * 맨 아래에서도 예산을 넘으면 그 칸 그대로 계속 돈다(정지 그림으로 가지 않음).
 * 정지 그림은 「큰 연출」을 끄거나 동작 줄이기일 때만이다.
 */
internal object StageLadder {
    /** 밀도 칸(px/dp). */
    val DENSITY = floatArrayOf(1.34f, 1f, .8f, .67f)
    /** 밀도 칸마다 짝지은 품질 칸. 0.8은 보통(바닥 되비침 끔)과, 맨 아래 0.67은 낮음(유리 안 걷기 생략)과 짝. */
    val QUALITY = arrayOf(EffectQuality.High, EffectQuality.Medium, EffectQuality.Medium, EffectQuality.Low)
    /** 그리는 횟수의 바닥. */
    const val MIN_FPS = 30
    /**
     * 칸별 픽셀 상한의 기준 넓이(dp²) = 잰 화면(폴드 커버 전체 화면 약 41만 dp²).
     * 펼친 화면(약 66만 dp²)도 같은 칸이면 커버와 같은 픽셀 수까지만 그린다 — 밀도가 조금 내려가는 대신 비용이 커버와 같다.
     */
    const val REF_AREA_DP2 = 410_000f

    /** 목표 fps([targetFps])로 짠 사다리. 60 → 밀도 넷 @60 + 0.67@30. 120 → 밀도 넷 @120 + 0.67@60 + 0.67@30. 30 → 밀도 넷 @30. */
    fun ladder(targetFps: Int): List<StageTier> {
        val top = max(MIN_FPS, targetFps)
        val out = ArrayList<StageTier>(6)
        for (i in DENSITY.indices) out += StageTier(i, DENSITY[i], QUALITY[i], top)
        var f = top
        while (f > MIN_FPS) {
            f = max(MIN_FPS, f / 2)
            out += StageTier(out.size, DENSITY.last(), QUALITY.last(), f)
        }
        return out
    }

    /** 사용자 「연출 품질」 = 시작 칸. 높음 1.34부터, 보통 1.0부터, 낮음 0.67부터. */
    fun startStep(user: EffectQuality): Int = when (user) {
        EffectQuality.High -> 0
        EffectQuality.Medium -> 1
        EffectQuality.Low -> DENSITY.lastIndex
    }

    /**
     * 재는 무대(홈 등)의 시작 칸. 같은 맥락([StageContext] = 사용자 품질 · 평소 주사율 · 화면 크기)에서 자리 잡은 칸이
     * 기억돼 있으면 그 칸에서 시작한다(다시 들어올 때마다 높은 칸부터 재며 끊기지 않게 — 재기는 계속하되 내려가기만).
     * 맥락이 다르거나(품질을 바꿈 · 커버 ↔ 펼침) 기억이 없으면(앱을 새로 시작) 사용자 설정 칸에서 다시 올려 본다.
     * 사용자 설정 칸보다 높이 시작하지는 않는다.
     */
    fun leadStartStep(user: EffectQuality, remembered: Int?, rememberedIn: StageContext?, now: StageContext, size: Int): Int {
        val start = startStep(user)
        val step = if (remembered != null && rememberedIn == now) max(remembered, start) else start
        return step.coerceIn(0, size - 1)
    }

    /** 이어받는 칸: 무대가 잰 칸([settled])이 있으면 그것, 아직 없으면 시작 칸의 한 칸 아래(보수적). */
    fun inheritedStep(settled: Int?, user: EffectQuality, size: Int): Int =
        (settled ?: (startStep(user) + 1)).coerceIn(0, size - 1)

    /** 한 칸 아래. 맨 아래면 그대로. */
    fun lower(step: Int, size: Int): Int = min(step + 1, size - 1)

    /**
     * 발열 여유(ADPF `getThermalHeadroom`) → 새 칸. 0.85 이상이면 한 칸 내림, 0.95 이상이면 맨 아래.
     * NaN · 0 이하(지원 안 함 · 너무 자주 부름)는 무시. 여유가 돌아와도 올리지 않는다.
     */
    fun thermalStep(step: Int, headroom: Float, size: Int): Int = when {
        !headroom.isFinite() || headroom <= 0f -> step
        headroom >= THERMAL_SEVERE -> size - 1
        headroom >= THERMAL_LIGHT -> lower(step, size)
        else -> step
    }

    const val THERMAL_LIGHT = .85f
    const val THERMAL_SEVERE = .95f

    /**
     * 칸을 나눠 줘도 되는지. 내리는 쪽(지금 나눠 쓰는 칸 이하)은 늘 되고,
     * 올리는 쪽(아직 아무도 안 잼 · 더 높은 칸)은 칸 픽셀 상한의 [REPRESENTATIVE] 이상을 그린 무대만 된다 —
     * 설정 미리보기 · 색 고치기처럼 작은 무대가 적은 픽셀로 통과한 높은 칸을 화면 전체 녹음 · 전환이 이어받지 않게.
     */
    fun mayPublish(step: Int, settled: Int?, drawnPx: Int, density: Float): Boolean =
        (settled != null && step >= settled) || drawnPx >= REPRESENTATIVE * pixelCap(density)

    /** 「화면만큼 그렸다」고 볼 몫(칸 픽셀 상한 대비). 미리보기 · 색 고치기 무대는 약 .15–.2, 홈 「무대 안」 카드는 약 .5. */
    const val REPRESENTATIVE = .4f

    /** 칸 밀도의 픽셀 상한(px) = 밀도² × [REF_AREA_DP2]. */
    fun pixelCap(density: Float): Float = density * density * REF_AREA_DP2

    /**
     * 오프스크린 밀도(px/dp) = min(화면 밀도, [density]), 다만 픽셀 수가 [budget](px)을 넘지 않게.
     * [budget]이 0 이하이면 상한 없음.
     */
    fun scale(screenDensity: Float, wDp: Float, hDp: Float, density: Float, budget: Float): Float {
        var s = min(screenDensity, density)
        if (budget > 0f) s = min(s, sqrt(budget / max(1f, wDp * hDp)))
        return s
    }
}

/** 자리 잡은 칸을 다시 쓸 수 있는 맥락. [screenKey]는 화면 크기(dp, 돌려도 같게 짧은 변 · 긴 변). */
internal data class StageContext(val user: EffectQuality, val stageFps: Int, val screenKey: Long) {
    companion object {
        fun screenKey(wDp: Int, hDp: Int): Long = minOf(wDp, hDp).toLong() * 100_000L + maxOf(wDp, hDp)
    }
}

/**
 * 「10초에 한 번까지」 문(ADPF 발열 여유는 더 자주 부르면 NaN). 순수 코드 — 시각은 부르는 쪽이 넘긴다.
 */
internal class CallGate(private val intervalMs: Long) {
    private var lastAt = Long.MIN_VALUE

    /** 지금 불러도 되는지. 참이면 부른 것으로 친다. */
    fun tryPass(nowMs: Long): Boolean {
        if (lastAt != Long.MIN_VALUE && nowMs - lastAt < intervalMs) return false
        lastAt = nowMs
        return true
    }

    /** 다음에 부를 수 있을 때까지 남은 ms(바로 되면 0). */
    fun waitMs(nowMs: Long): Long = if (lastAt == Long.MIN_VALUE) 0L else max(0L, intervalMs - (nowMs - lastAt))
}
