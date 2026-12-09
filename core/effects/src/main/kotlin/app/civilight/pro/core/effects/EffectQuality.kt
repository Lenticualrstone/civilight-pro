package app.civilight.pro.core.effects

/**
 * 연출 품질(설정 › 화면 효과 › 연출 품질). 원본 품질 표(apply6 · gl.py CVQ)를 그대로 옮김.
 * - [res] 픽셀 상한에 곱하는 배율
 * - [steps] 레이마칭 걸음 수 · [glassWalk] 유리 벽 안을 걸어 두께 · 법선(0이면 식으로)
 * - [floorReflect] 바닥 되비침 · [dust] 현상 액자 먼지 비율
 * - [sealRes] · [sealSamples] 밀랍 봉인 해상도 · 그림자 표본 수
 */
enum class EffectQuality(
    internal val res: Float,
    internal val steps: Float,
    internal val glassWalk: Float,
    internal val floorReflect: Float,
    internal val dust: Float,
    internal val sealRes: Float,
    internal val sealSamples: Float,
) {
    /** 높음 — 처음 값(Z 폴드8 기준). */
    High(1f, 100f, 1f, 1f, 1f, 1f, 4f),
    /** 보통 — 0.7배 · 걸음 80 · 바닥 되비침 끔. */
    Medium(.7f, 80f, 1f, 0f, 1f, .85f, 3f),
    /** 낮음 — 발열 · 배터리 절약: 0.45배 · 걸음 56 · 유리 안 걷기 생략. */
    Low(.45f, 56f, 0f, 0f, .5f, .65f, 2f),
}
