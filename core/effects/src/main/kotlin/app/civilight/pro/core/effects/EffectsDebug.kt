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
    /** 거짓이면 늘 도는 무대의 자동 품질 내리기를 끈다(에뮬레이터에서 원래 품질 보기). */
    val autoDowngrade = mutableStateOf(true)
    /** 무대 이름 → 자동 내리기가 잰 가운데값 · 결과 품질. */
    val frameMedian = mutableStateMapOf<String, String>()
    /** 셰이더 이름 → 컴파일 오류 글(성공이면 null). */
    val compileResults = mutableStateMapOf<String, String?>()
    /** 셰이더 이름 → 첫 컴파일에 걸린 ms. */
    val compileMs = mutableStateMapOf<String, Long>()
    /** 무대 이름 → 마지막 오프스크린 크기(px). */
    val stagePixels = mutableStateMapOf<String, String>()
}
