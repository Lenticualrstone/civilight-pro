package app.civilight.pro.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.luminance
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.EffectsPacing
import app.civilight.pro.core.effects.backdrop.BackdropMode
import app.civilight.pro.core.effects.backdrop.FrostStrength
import app.civilight.pro.core.effects.liquid.LinkThickness
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.model.AppSettings
import app.civilight.pro.core.model.BackdropMode as BackdropSetting
import app.civilight.pro.core.model.EffectQuality as QualitySetting
import app.civilight.pro.core.model.FrameRates
import app.civilight.pro.core.model.FrostLevel
import app.civilight.pro.core.model.LinkWidth

/*
 * 설정 › 화면 효과(core:model)와 실시간 연출(core:effects) 사이의 변환 · 켜짐 판단을 한곳에.
 * 기능 모듈은 [rememberFx]만 보고 연출을 고른다 — 「큰 연출」이 꺼져 있거나 시스템 동작 줄이기(애니메이터 배율 0)면
 * [Fx.live]가 거짓이라 Material 기본 · 끝 그림으로 간다.
 */

/** 지금 화면에 쓸 연출 값. */
@Immutable
data class Fx(
    /** 큰 연출을 움직여 보여도 되는지(설정 켬 + 동작 줄이기 아님). 거짓이면 전환은 Material 기본, 순간 효과는 생략. */
    val live: Boolean,
    /** 설정 「큰 연출」 값 그대로(끝 그림을 보일지 — 봉인 등). */
    val bigEffects: Boolean,
    /** 시스템 동작 줄이기(애니메이터 배율 0 · 앱 관례). 연출에 `reducedMotion`으로 넘긴다. */
    val reduced: Boolean,
    val quality: EffectQuality,
    /** 평소 무대 · 전환 주사율 · 자동 해상도 조절 · 유리. 앱 뿌리에서 `LocalEffectsPacing`으로 넣는다. */
    val pacing: EffectsPacing,
    val link: LinkThickness,
    /** 노드의 쉬는 연결선 굵기 배수(시안 7판 불투명 폭 비율, 보통 = 1). */
    val edgeScale: Float,
    val backdrop: BackdropMode,
    val frost: FrostStrength,
    /** 화면 바탕이 어두운지(은 반사 환경). */
    val dark: Boolean,
)

fun QualitySetting.toEffect(): EffectQuality = when (this) {
    QualitySetting.High -> EffectQuality.High
    QualitySetting.Medium -> EffectQuality.Medium
    QualitySetting.Low -> EffectQuality.Low
}

fun LinkWidth.toEffect(): LinkThickness = when (this) {
    LinkWidth.Thin -> LinkThickness.Thin
    LinkWidth.Normal -> LinkThickness.Normal
    LinkWidth.Thick -> LinkThickness.Thick
}

/**
 * 노드의 쉬는 연결선 굵기 배수. 시안 7판 2절 표(노드 연결선 수은 줄기 불투명 폭 4.7 · 6.0 · 7.3px)를 보통으로 나눈 값 —
 * 보통은 지금 굵기(1.5 · 고르면 2.5dp) 그대로.
 */
val LinkWidth.edgeScale: Float get() = when (this) {
    LinkWidth.Thin -> 4.7f / 6.0f
    LinkWidth.Normal -> 1f
    LinkWidth.Thick -> 7.3f / 6.0f
}

fun BackdropSetting.toEffect(): BackdropMode = when (this) {
    BackdropSetting.Dim -> BackdropMode.DimOnly
    BackdropSetting.Blur -> BackdropMode.Blur
    BackdropSetting.Frost -> BackdropMode.Frosted
}

fun FrostLevel.toEffect(): FrostStrength = when (this) {
    FrostLevel.Strong -> FrostStrength.Strong
    FrostLevel.Medium -> FrostStrength.Medium
    FrostLevel.Weak -> FrostStrength.Weak
}

/** 설정 값 하나로 [Fx]를 만든다(동작 줄이기 · 바탕 밝기는 부르는 쪽이 넘김). */
fun AppSettings.toFx(reduced: Boolean, dark: Boolean): Fx = Fx(
    live = bigEffects && !reduced,
    bigEffects = bigEffects,
    reduced = reduced,
    quality = effectQuality.toEffect(),
    pacing = EffectsPacing(FrameRates.stage(stageFps), FrameRates.transition(transitionFps), autoScale = autoScale, clearGlass = clearGlass),
    link = linkWidth.toEffect(),
    edgeScale = linkWidth.edgeScale,
    backdrop = backdrop.toEffect(),
    frost = frostLevel.toEffect(),
    dark = dark,
)

/** 지금 설정 · 시스템 동작 줄이기 · 테마 밝기로 [Fx]. */
@Composable
fun rememberFx(): Fx {
    val app = LocalAppContainer.current
    val settings by app.settings.settings.collectAsState()
    val reduced = Cv.reducedMotion || rememberReducedMotion()
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return remember(settings, reduced, dark) { settings.toFx(reduced, dark) }
}
