package app.civilight.pro.core.effects

/**
 * 연출 품질(설정 › 화면 효과 › 연출 품질). 원본 품질 표(apply6 · gl.py CVQ)의 품질 칸.
 * 해상도는 여기서 정하지 않고 품질 사다리(`stage.StageLadder`)가 정한다 — 이 값은 사다리의 시작 칸이자,
 * 사다리 칸마다 짝지은 품질 칸이다(1.34 px/dp 높음 · 1.0 · 0.8 보통 · 0.67 낮음).
 * - [steps] 레이마칭 걸음 수 · [glassWalk] 유리 벽 안을 걸어 두께 · 법선(0이면 식으로)
 * - [floorReflect] 바닥 되비침 · [dust] 현상 액자 먼지 비율
 * - [sealRes] · [sealSamples] 밀랍 봉인 멈춘 그림 해상도 배율 · 그림자 표본 수
 */
enum class EffectQuality(
    internal val steps: Float,
    internal val glassWalk: Float,
    internal val floorReflect: Float,
    internal val dust: Float,
    internal val sealRes: Float,
    internal val sealSamples: Float,
) {
    /** 높음 — 처음 값. 1.34 px/dp부터 시작. */
    High(100f, 1f, 1f, 1f, 1f, 4f),
    /** 보통 — 걸음 80 · 바닥 되비침 끔. 1.0 px/dp부터 시작. */
    Medium(80f, 1f, 0f, 1f, .85f, 3f),
    /** 낮음 — 발열 · 배터리 절약: 걸음 56 · 유리 안 걷기 생략. 0.67 px/dp부터 시작. */
    Low(56f, 0f, 0f, .5f, .65f, 2f),
}
