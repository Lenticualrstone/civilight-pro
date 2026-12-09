package app.civilight.pro.core.effects

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 주사율 설정(설정 › 화면 효과) — 게임 그래픽 옵션처럼 두 가지를 따로 고른다.
 * - [stageFps] 평소 무대(모래시계 · 현상 액자 · 금 리본)가 1초에 그리는 횟수 상한이자 화면에 요청하는 주사율(30 · 60 · 120)
 * - [transitionFps] 전환 · 녹음 · 봉인 · 순간 효과가 **도는 동안만** 요청하는 주사율(60 · 120)
 * 요청은 Compose `Modifier.preferredFrameRate`(Android 15+ ARR)로 하고, 그보다 낮은 API에서는 그리는 횟수 상한만 지킨다.
 */
@Immutable
data class EffectsPacing(val stageFps: Int = 60, val transitionFps: Int = 120)

/** 앱 뿌리(Root)에서 설정 값으로 넣는다. 넣지 않으면 처음 값(평소 60 · 전환 120). */
val LocalEffectsPacing = staticCompositionLocalOf { EffectsPacing() }
