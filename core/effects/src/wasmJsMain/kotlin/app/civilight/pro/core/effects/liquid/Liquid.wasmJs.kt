package app.civilight.pro.core.effects.liquid

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import app.civilight.pro.core.effects.EffectQuality
import kotlinx.coroutines.delay

/** 웹: 액체 전환 대신 150ms 교차 페이드(안드로이드 「동작 줄이기」와 같음). */
@Composable
actual fun LiquidTransition(
    state: LiquidTransitionState, kind: LiquidTransitionKind, modifier: Modifier, dark: Boolean, quality: EffectQuality,
    reducedMotion: Boolean, outgoing: @Composable () -> Unit, incoming: @Composable () -> Unit,
) {
    val fade = remember { Animatable(if (state.showingIncoming) 1f else 0f) }
    LaunchedEffect(state.startAt) {
        if (state.startAt < 0 || !state.running) return@LaunchedEffect
        fade.animateTo(if (state.showingIncoming) 1f else 0f, tween(150))
        delay(32); state.running = false
    }
    Box(modifier) {
        val active = state.running
        if (active || !state.showingIncoming) Box(Modifier.fillMaxSize()) { outgoing() }
        if (active || state.showingIncoming) Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (active) fade.value else 1f }) { incoming() }
    }
}

/** 웹: 순간 효과는 그리지 않고 끝 상태로 바로(안드로이드 「동작 줄이기」와 같음) — 부르는 쪽은 done을 보고 자기 끝 상태를 보인다. */
@Composable
private fun WebMoment(state: MomentState) {
    LaunchedEffect(state.startAt) {
        if (state.startAt < 0) return@LaunchedEffect
        state.done = true; state.playing = false
    }
}

@Composable actual fun SplashMoment(modifier: Modifier, state: MomentState, dark: Boolean, quality: EffectQuality, reducedMotion: Boolean) = WebMoment(state)
@Composable actual fun SaveMoment(line: Rect, modifier: Modifier, state: MomentState, dark: Boolean, quality: EffectQuality, reducedMotion: Boolean) = WebMoment(state)
@Composable actual fun SolveMoment(from: Offset, to: Offset, modifier: Modifier, state: MomentState, thickness: LinkThickness, dark: Boolean, quality: EffectQuality, reducedMotion: Boolean) = WebMoment(state)
@Composable actual fun LinkMoment(from: Offset, to: Offset, modifier: Modifier, state: MomentState, thickness: LinkThickness, dark: Boolean, quality: EffectQuality, reducedMotion: Boolean) = WebMoment(state)
@Composable actual fun ClueMoment(badge: Offset, modifier: Modifier, state: MomentState, dark: Boolean, quality: EffectQuality, reducedMotion: Boolean) = WebMoment(state)
