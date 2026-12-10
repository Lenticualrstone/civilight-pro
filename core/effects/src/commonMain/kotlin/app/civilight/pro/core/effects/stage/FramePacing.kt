package app.civilight.pro.core.effects.stage

/**
 * 늘 도는 무대의 그리는 횟수 상한 · 자동 품질 내리기 재기(안드로이드에 기대지 않는 순수 코드 — 단위 테스트).
 *
 * 상한은 목표 fps로 정한다: 직전에 그린 뒤 [capMs](목표 간격의 0.9배, 60fps면 원본 cap60과 같은 15ms) 안이면 그리지 않는다.
 * 그래서 부하가 없어도 그리는 간격은 화면 주사율마다 다르다(60fps 목표:
 * 60Hz 16.7ms(매번) · 90Hz 22.2ms(두 번에 한 번) · 120Hz 16.7ms(두 번에 한 번) · 144Hz 20.8ms(세 번에 한 번)).
 * 그래서 받은 간격을 목표 간격과 견주지 않고, 상한 뒤 **기대 간격**([expectedGapMs])의 [SLACK]배를 예산으로 쓴다.
 */
internal object FramePacing {
    /** 목표 간격 중 상한으로 쓰는 몫. 60fps → 15ms(원본 cap60). */
    const val CAP_FRACTION = .9f
    /** 기대 간격의 몇 배까지 봐줄지. */
    const val SLACK = 1.2f
    /** 시작 직후(셰이더 준비 · 첫 그리기 · 스플래시가 사라지는 중)는 재지 않는다. 0.4.0.3까지 300ms — 실기기에서 괜히 내려감. */
    const val WARMUP_MS = 1000L
    /** 한 번 재는 길이(ms). */
    const val WINDOW_MS = 1500L
    /** 시작부터 이만큼 지나면 첫 판단. */
    const val JUDGE_AFTER_MS = WARMUP_MS + WINDOW_MS
    const val MIN_SAMPLES = 5
    /** 내리려면 연달아 넘어야 하는 재기 수(한 번 튄 것으로는 내리지 않음). */
    const val STRIKES = 2

    /** 목표 fps → 상한(ms). 0 이하면 상한 없음(0). */
    fun capMs(fps: Int): Float = if (fps <= 0) 0f else 1000f * CAP_FRACTION / fps

    /** 한 화면 주기(ms). 모르는 값(0 · NaN · 너무 낮음)이면 60Hz로 본다. */
    fun vsyncMs(refreshHz: Float): Float = 1000f / (if (refreshHz.isFinite() && refreshHz >= 20f) refreshHz else 60f)

    /** 부하가 없을 때 상한을 거친 뒤 실제로 그리는 간격(ms) = 화면 주기 × ([capMs]를 넘는 첫 배수). */
    fun expectedGapMs(refreshHz: Float, capMs: Float): Float {
        val v = vsyncMs(refreshHz)
        if (capMs <= 0f) return v
        var k = 1
        while (k * v < capMs - 1e-3f) k++
        return k * v
    }

    /** 이 화면에서 쓸 예산(ms) = 기대 간격 × [SLACK]. */
    fun budgetMs(refreshHz: Float, capMs: Float): Float = expectedGapMs(refreshHz, capMs) * SLACK

    /** 모은 간격들의 가운데값이 예산을 넘으면 내린다. */
    fun shouldDowngrade(medianGapMs: Float, refreshHz: Float, capMs: Float): Boolean = medianGapMs > budgetMs(refreshHz, capMs)

    fun median(gaps: List<Float>): Float = gaps.sorted()[gaps.size / 2]
}

/**
 * 한 번 재기(사다리 한 칸 동안). [onFrame]에 프레임 시각을 넣으면 그릴지(상한 통과)를 돌려주고, 그린 프레임 사이 간격을 모은다.
 * 연달아 [FramePacing.STRIKES]번 예산을 넘어야 [Verdict.Downgrade] — 그러면 한 칸 내리고 새로 잰다. [Verdict.Pass]면 더 재지 않는다.
 * [refreshHz]는 재기를 시작할 때의 화면 주사율(커버 ↔ 펼친 화면에서 바뀔 수 있어 잴 때마다 새로 읽는다).
 * [capMs]는 [FramePacing.capMs](목표 fps)로 만든 상한(0이면 상한 없음).
 */
internal class FrameMeter(private val capMs: Float, private val refreshHz: Float, private val adaptive: Boolean) {
    enum class Verdict { Measuring, Pass, Downgrade }

    val budgetMs: Float = FramePacing.budgetMs(refreshHz, capMs)
    var medianMs = 0f; private set
    var verdict = Verdict.Measuring; private set

    private var last = 0L
    private var hasLast = false
    private var startMs = -1L
    /** 지금 재는 구간의 끝을 셀 기준(첫 구간은 시작 시각 — 예열이 따로 빠짐). */
    private var windowFrom = -1L
    private var strikes = 0
    private val gaps = ArrayList<Float>(128)

    /** 프레임 시각(ms) → 이 프레임을 그릴지. */
    fun onFrame(ms: Long): Boolean {
        if (startMs < 0) { startMs = ms; windowFrom = ms }
        if (capMs > 0f && hasLast && ms - last < capMs) return false
        val measuring = adaptive && verdict == Verdict.Measuring
        if (measuring && hasLast && ms - startMs > FramePacing.WARMUP_MS) gaps += (ms - last).toFloat()
        last = ms; hasLast = true
        val judgeAfter = if (windowFrom == startMs) FramePacing.JUDGE_AFTER_MS else FramePacing.WINDOW_MS
        if (measuring && last - windowFrom > judgeAfter && gaps.size >= FramePacing.MIN_SAMPLES) {
            medianMs = FramePacing.median(gaps)
            gaps.clear()
            if (!FramePacing.shouldDowngrade(medianMs, refreshHz, capMs)) verdict = Verdict.Pass
            else if (++strikes >= FramePacing.STRIKES) verdict = Verdict.Downgrade
            else windowFrom = last   // 한 번 넘음 — 한 번 더 잰다
        }
        return true
    }
}
