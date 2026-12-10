package app.civilight.pro.feature.wiki.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.effects.liquid.SolveMoment
import app.civilight.pro.core.effects.liquid.rememberSolveMoment
import app.civilight.pro.core.effects.ribbon.GoldRibbonStage
import app.civilight.pro.core.effects.ribbon.rememberGoldRibbonState
import app.civilight.pro.core.ui.Fx
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 띠가 머무는 시간(금 리본 감기 1800ms)과 사라지는 시간(스플래시 교차 페이드와 같은 350ms). */
private const val HOLD_MS = 1800L
private const val FADE_MS = 350

/**
 * 사건 해결 — 사건 분류 문서를 보관(탐정 몰입 용어 「종결」)한 순간 한 번(사용자 결정 2026-12-09).
 * 문서 위 가운데 220dp 띠에 금 액체 리본이 감기고(windIn), 띠 가운데 가로선 양 끝에서 은 줄기 둘이 자라 맞붙는다(SolveMoment 900ms).
 * 1.8초 뒤 350ms 동안 사라진다. 누르면 바로 닫힌다. 화면 읽기에는 읽히지 않는다(보관 알림 문구만 읽힘).
 * 큰 연출이 꺼져 있거나 동작 줄이기면 부르지 않는다(부르는 쪽).
 */
@Composable
internal fun CaseSolvedBand(fx: Fx, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val done by rememberUpdatedState(onDone)
    val ribbon = rememberGoldRibbonState()
    val solve = rememberSolveMoment()
    val alpha = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        ribbon.windIn()
        solve.play()
        delay(HOLD_MS)
        alpha.animateTo(0f, tween(FADE_MS, easing = CvMotion.EmphasizedAccelerate))
        done()
    }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(220.dp)
            .graphicsLayer { this.alpha = alpha.value }
            .clearAndSetSemantics { }
            .pointerInput(Unit) {
                detectTapGestures { scope.launch { alpha.animateTo(0f, tween(FADE_MS / 2)); done() } }
            },
    ) {
        GoldRibbonStage(Modifier.fillMaxSize(), quality = fx.quality, reducedMotion = false, state = ribbon)
        val px = with(LocalDensity.current) { maxWidth.toPx() to maxHeight.toPx() }
        if (solve.playing || !solve.done) SolveMoment(
            from = Offset(px.first * 0.2f, px.second * 0.5f),
            to = Offset(px.first * 0.8f, px.second * 0.5f),
            modifier = Modifier.fillMaxSize(),
            state = solve,
            thickness = fx.link,
            dark = true,
            quality = fx.quality,
            reducedMotion = false,
        )
    }
}

