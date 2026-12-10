package app.civilight.pro.core.effects

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf

/** 확인 화면(디버그)용 — 셰이더 컴파일 결과와 대체 경로 강제. 앱 화면에서는 쓰지 않는다. */
object EffectsDebug {
    /** 참이면 API 33 이상에서도 대체 그림(셰이더 없음)으로 그린다. */
    val forceFallback = mutableStateOf(false)
    /** 디버그: 순간 · 전환 · 녹음의 진행을 이 값(0‥1)에 멈춰 그림(null이면 끔). 느린 에뮬레이터에서 단계별 정지 그림을 찍는 용도. */
    val freezeProgress = mutableStateOf<Float?>(null)
    /** 참이면 셰이더를 일부러 깨뜨려 만든다 — 실패하면 대체 그림으로 내려가는지 확인용. */
    val forceShaderFailure = mutableStateOf(false)
    /** 거짓이면 늘 도는 무대의 자동 품질 내리기 · 발열 내리기를 끈다(에뮬레이터에서 시작 칸 그대로 보기). */
    val autoDowngrade = mutableStateOf(true)
    /** 무대 이름 → 자동 내리기가 잰 가운데값 · 예산 · 판단. */
    val frameMedian = mutableStateMapOf<String, String>()
    /** 무대 이름 → 지금 칸(단계 · 밀도 · 그리는 횟수). */
    val stageTier = mutableStateMapOf<String, String>()
    /** 나눠 쓰는 칸(마지막으로 자리 잡은 무대 → 칸). */
    val sharedTier = mutableStateOf("")
    /** 마지막 발열 여유 읽기와 판단. */
    val thermal = mutableStateOf("")
    /** 셰이더 이름 → 컴파일 오류 글(성공이면 null). */
    val compileResults = mutableStateMapOf<String, String?>()
    /** 셰이더 이름 → 첫 컴파일에 걸린 ms. */
    val compileMs = mutableStateMapOf<String, Long>()
    /** 디버그(실기기 측정): 오프스크린 밀도(px/dp)를 이 값으로 고정. null이면 끔. */
    val scaleOverride = mutableStateOf<Float?>(null)
    /** 디버그(실기기 측정): uQ4 덮어쓰기(걸음 · 유리 안 걷기 · 바닥 되비침 · 먼지). 음수 칸은 그대로 둠. */
    val q4Override = mutableStateOf<FloatArray?>(null)
    /** 무대 이름 → 마지막 오프스크린 크기(px). */
    val stagePixels = mutableStateMapOf<String, String>()
    /** 디버그(실기기 원인 가르기): 3D 무대 셰이더의 디버그 색 번호(0이면 끔). 번호별 뜻은 `Lq3Shader.kt` 머리 주석. */
    val shaderDebug = mutableStateOf(0f)
    /** 디버그(전후 그림 비교): 모래시계 무대의 시각(ms)을 이 값에 고정. 모래 위상 = 이 값 % 6200, 움직임 시각 = 이 값 / 1000. null이면 끔. */
    val fixedClockMs = mutableStateOf<Double?>(null)
}

/** 디버그: 모든 셰이더를 한 번씩 만들어 본다(이름 → 오류 글, 성공이면 null). API 33 미만이면 빈 목록. */
fun compileAllEffectShaders(): List<Pair<String, String?>> {
    if (android.os.Build.VERSION.SDK_INT < 33) return emptyList()
    return listOf(
        "3D 무대(lq3)" to app.civilight.pro.core.effects.stage.LQ3_AGSL,
        "현상 액자(card)" to app.civilight.pro.core.effects.card.CARD_AGSL,
        "액체 은 2D(liq)" to app.civilight.pro.core.effects.liquid.LIQ_AGSL,
        "밀랍 봉인(seal)" to app.civilight.pro.core.effects.seal.SEAL_AGSL,
    ).map { (n, src) -> n to try { android.graphics.RuntimeShader(src); null } catch (e: Throwable) { e.message ?: e.toString() } }
}
