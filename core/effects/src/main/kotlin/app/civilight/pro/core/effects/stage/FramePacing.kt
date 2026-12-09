package app.civilight.pro.core.effects.stage

/**
 * 늘 도는 무대의 60fps 상한 · 자동 품질 내리기 재기(안드로이드에 기대지 않는 순수 코드 — 단위 테스트).
 *
 * 상한(cap60)은 직전에 그린 뒤 [CAP_MS] 안이면 그리지 않는다. 그래서 부하가 없어도 그리는 간격은 화면 주사율마다 다르다:
 * 60Hz 16.7ms(매번) · 90Hz 22.2ms(두 번에 한 번) · 120Hz 16.7ms(두 번에 한 번) · 144Hz 20.8ms(세 번에 한 번).
 * 그래서 받은 간격을 16.7ms 예산과 견주지 않고, 상한 뒤 **기대 간격**([expectedGapMs])의 [SLACK]배를 예산으로 쓴다.
 */
internal object FramePacing {
    /** 60fps 상한: 직전에 그린 뒤 이만큼(ms) 안이면 그리지 않는다(원본 cap60). */
    const val CAP_MS = 15L
    /** 기대 간격의 몇 배까지 봐줄지. */
    const val SLACK = 1.2f
    /** 시작 직후(셰이더 준비 · 첫 그리기)는 재지 않는다. */
    const val WARMUP_MS = 300L
    /** 시작부터 이만큼 지나면 판단(재는 동안 = [WARMUP_MS] 뒤 1.5초). */
    const val JUDGE_AFTER_MS = 1800L
    const val MIN_SAMPLES = 5

    /** 한 화면 주기(ms). 모르는 값(0 · NaN · 너무 낮음)이면 60Hz로 본다. */
    fun vsyncMs(refreshHz: Float): Float = 1000f / (if (refreshHz.isFinite() && refreshHz >= 20f) refreshHz else 60f)

    /** 부하가 없을 때 상한을 거친 뒤 실제로 그리는 간격(ms) = 화면 주기 × ([CAP_MS]를 넘는 첫 배수). */
    fun expectedGapMs(refreshHz: Float, cap60: Boolean): Float {
        val v = vsyncMs(refreshHz)
        if (!cap60) return v
        var k = 1
        while (k * v < CAP_MS - 1e-3f) k++
        return k * v
    }

    /** 이 화면에서 쓸 예산(ms) = 기대 간격 × [SLACK]. */
    fun budgetMs(refreshHz: Float, cap60: Boolean): Float = expectedGapMs(refreshHz, cap60) * SLACK

    /** 모은 간격들의 가운데값이 예산을 넘으면 내린다. */
    fun shouldDowngrade(medianGapMs: Float, refreshHz: Float, cap60: Boolean): Boolean = medianGapMs > budgetMs(refreshHz, cap60)

    fun median(gaps: List<Float>): Float = gaps.sorted()[gaps.size / 2]
}

/**
 * 한 번 재기(품질 한 단계 동안). [onFrame]에 프레임 시각을 넣으면 그릴지(상한 통과)를 돌려주고, 그린 프레임 사이 간격을 모은다.
 * [verdict]가 [Verdict.Downgrade]면 한 단계 내리고 새로 잰다. [Verdict.Pass]면 더 재지 않는다.
 * [refreshHz]는 재기를 시작할 때의 화면 주사율(커버 ↔ 펼친 화면에서 바뀔 수 있어 잴 때마다 새로 읽는다).
 */
internal class FrameMeter(private val cap60: Boolean, private val refreshHz: Float, private val adaptive: Boolean) {
    enum class Verdict { Measuring, Pass, Downgrade }

    val budgetMs: Float = FramePacing.budgetMs(refreshHz, cap60)
    var medianMs = 0f; private set
    var verdict = Verdict.Measuring; private set

    private var last = 0L
    private var startMs = -1L
    private val gaps = ArrayList<Float>(128)

    /** 프레임 시각(ms) → 이 프레임을 그릴지. */
    fun onFrame(ms: Long): Boolean {
        if (startMs < 0) startMs = ms
        if (cap60 && ms - last < FramePacing.CAP_MS) return false
        val measuring = adaptive && verdict == Verdict.Measuring
        if (measuring && last > 0 && ms - startMs > FramePacing.WARMUP_MS) gaps += (ms - last).toFloat()
        last = ms
        if (measuring && last - startMs > FramePacing.JUDGE_AFTER_MS && gaps.size >= FramePacing.MIN_SAMPLES) {
            medianMs = FramePacing.median(gaps)
            verdict = if (FramePacing.shouldDowngrade(medianMs, refreshHz, cap60)) Verdict.Downgrade else Verdict.Pass
            gaps.clear()
        }
        return true
    }
}
