package app.civilight.pro.core.effects

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf

/** 확인 화면(디버그)용 — 셰이더 컴파일 결과와 대체 경로 강제. 앱 화면에서는 쓰지 않는다. */
object EffectsDebug {
    /** 참이면 API 33 이상에서도 대체 그림(셰이더 없음)으로 그린다. */
    val forceFallback = mutableStateOf(false)
    /** 셰이더 이름 → 컴파일 오류 글(성공이면 null). */
    val compileResults = mutableStateMapOf<String, String?>()
    /** 셰이더 이름 → 첫 컴파일에 걸린 ms. */
    val compileMs = mutableStateMapOf<String, Long>()
    /** 무대 이름 → 마지막 오프스크린 크기(px). */
    val stagePixels = mutableStateMapOf<String, String>()
}
