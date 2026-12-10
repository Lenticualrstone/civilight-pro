package app.civilight.pro.core.effects.liquid

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.EffectsDebug
import app.civilight.pro.core.effects.Ease
import app.civilight.pro.core.effects.clamp01
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.seg as sg
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin




private fun hs(n: Int): Float { val x = sin(n * 127.1 + 311.7) * 43758.5453; return (x - floor(x)).toFloat() }

@Composable
actual fun LiquidTransition(
    state: LiquidTransitionState,
    kind: LiquidTransitionKind,
    modifier: Modifier,
    dark: Boolean,
    quality: EffectQuality,
    reducedMotion: Boolean,
    outgoing: @Composable () -> Unit,
    incoming: @Composable () -> Unit,
) {
    val dur = if (reducedMotion) 150 else if (state.reverse) kind.backMs else kind.forwardMs
    LaunchedEffect(state.startAt, reducedMotion) {
        if (state.startAt < 0 || !state.running) return@LaunchedEffect
        delay(dur + 32L); state.running = false
    }
    val clock = rememberRunClock(state.running)
    val frozen = EffectsDebug.freezeProgress.value != null
    val active = state.running || frozen
    Box(modifier) {
        val showOut = active || !state.showingIncoming
        val showIn = active || state.showingIncoming
        if (showOut) Box(Modifier.fillMaxSize()) { outgoing() }
        if (showIn) {
            val inMod = if (reducedMotion) Modifier.fillMaxSize().graphicsLayer {
                val now = clock.value
                alpha = if (!state.running) 1f else { val u = clamp01((now - state.startAt) / 150f); if (state.reverse) 1 - u else u }
            } else Modifier.fillMaxSize().graphicsLayer {
                val t = state.t(clock.value, kind)
                clip = active; shape = TransitionClip(kind, t)
                alpha = if (active && clipEmpty(kind, t, size.width / density, size.height / density)) 0f else 1f   // 빈 모양은 자르지 못함 → 아예 숨김
            }
            Box(inMod) { incoming() }
        }
        if (active && !reducedMotion) {
            LiqOverlay(Modifier.fillMaxSize(), "전환 · ${kind.name}", dark, quality, running = true) { f, now, w, h ->
                val t = state.t(now, kind)
                if (t <= 0f && !state.reverse) return@LiqOverlay false
                when (kind) {
                    LiquidTransitionKind.PageWave -> wave(f, t, w, h)
                    LiquidTransitionKind.BlackSun -> sun(f, t, w, h)
                    LiquidTransitionKind.MercuryVeil -> sweep(f, t, w, h)
                }
                true
            }
        }
    }
}

/** 들어오는 화면을 자르는 모양 — 물결 경계 아래 · 둥근 문 안. 진행 [t]마다 새 값(같은 t면 같은 모양). */
private data class TransitionClip(val kind: LiquidTransitionKind, val t: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val d = density.density; val W = size.width / d; val H = size.height / d
        val path = Path()
        when (kind) {
            LiquidTransitionKind.BlackSun -> {
                val cx = W / 2; val cy = H * .46f; val f = Ease.EMD(sg(t, 0f, .24f)); val o = Ease.SP(sg(t, .2f, 1f))
                val R = 6 + 16 * f + (hypot(W, H) * .62f - 22) * o; val r = max(0f, (R - 2) * o) * d
                path.addOval(androidx.compose.ui.geometry.Rect(cx * d - r, cy * d - r, cx * d + r, cy * d + r))
            }
            LiquidTransitionKind.PageWave -> {
                val a = sg(t, 0f, .36f); val b = sg(t, .5f, 1f); val ph = t * 9
                val yB = H + 60 - Ease.SP(b) * (H + 130); val amp = 13 * sin(PI.toFloat() * a) * (1 - b) + 13 * sin(PI.toFloat() * b) + 2
                clipBelow(path, yB, W, H, amp, .022f, ph, d)
            }
            LiquidTransitionKind.MercuryVeil -> {
                val Hb = 16f; val u = Ease.SP(t); val lead = H + 8 - u * (H + Hb + 24); val tr = lead + Hb
                clipBelow(path, tr, W, H, (9 * sin(PI.toFloat() * t) + 2) * .8f, .028f, t * 7, d)
            }
        }
        return Outline.Generic(path)
    }
}

/** 자르는 모양이 비었는지(들어오는 화면이 아직 하나도 안 보임). */
private fun clipEmpty(kind: LiquidTransitionKind, t: Float, W: Float, H: Float): Boolean = when (kind) {
    LiquidTransitionKind.BlackSun -> { val f = Ease.EMD(sg(t, 0f, .24f)); val o = Ease.SP(sg(t, .2f, 1f)); (6 + 16 * f + (hypot(W, H) * .62f - 22) * o - 2) * o <= 0f }
    LiquidTransitionKind.PageWave -> H + 60 - Ease.SP(sg(t, .5f, 1f)) * (H + 130) >= H + 30
    LiquidTransitionKind.MercuryVeil -> H + 8 - Ease.SP(t) * (H + 40) + 16 >= H + 30
}

/** 원본 clipBelow: 물결 경계(점 25개) 아래만. */
private fun clipBelow(path: Path, y: Float, W: Float, H: Float, amp: Float, fr: Float, ph: Float, d: Float) {
    if (y >= H + 30) return
    if (y <= -60) { path.addRect(androidx.compose.ui.geometry.Rect(0f, 0f, W * d, H * d)); return }
    for (i in 0..24) { val x = W * i / 24; val yy = y + LiqParts.wave(x, amp, fr, ph); if (i == 0) path.moveTo(x * d, yy * d) else path.lineTo(x * d, yy * d) }
    path.lineTo(W * d, H * d); path.lineTo(0f, H * d); path.close()
}

private fun wave(f: LiqParts, t: Float, W: Float, H: Float) {
    val a = sg(t, 0f, .36f); val b = sg(t, .5f, 1f); val ph = t * 9
    val yT = if (t <= 0f) H + 60 else H + 16 - Ease.SP(a) * (H + 70); val yB = H + 60 - Ease.SP(b) * (H + 130)
    val amp = 13 * sin(PI.toFloat() * a) * (1 - b) + 13 * sin(PI.toFloat() * b) + 2
    val sw = sin(PI.toFloat() * sg(t, .3f, .62f))   // 너울: 가득 덮인 동안 가장 셈
    if (!(t <= 0f || yB < -40)) f.band(yT, yB, amp, .022f, ph, 9f)
    if (b > 0f && b < 1f) for (i in 0 until 4) {
        val x = W * (.14f + .24f * i); val dd = (t * 3 + hs(i)) % 1f
        f.cir(x, yB + LiqParts.wave(x, amp, .022f, ph) + 8 + 34 * dd, 3.4f * (1 - dd) * sin(PI.toFloat() * b), 7f)
    }
    if (sw > .02f) f.rip(W / 2, H * .45f, t * 2.2f, 10 + 1.8f * sw)
}

private fun sun(f: LiqParts, t: Float, W: Float, H: Float) {
    val cx = W / 2; val cy = H * .46f; val fa = Ease.EMD(sg(t, 0f, .24f)); val o = Ease.SP(sg(t, .2f, 1f))
    val R = 6 + 16 * fa + (hypot(W, H) * .62f - 22) * o
    val a = min(fa, 1 - sg(t, .78f, 1f))
    if (a < .01f || t <= 0f) return
    f.ring(cx, cy, R, R, R, 1.6f * a + .2f, 2f, 0f)
    f.rays(cx, cy, R + 6, 34 * a + 6, 72f, .7f * a + .15f, t * .6f, 1f)
}

private fun sweep(f: LiqParts, t: Float, W: Float, H: Float) {
    val Hb = 16f; val u = Ease.SP(t); val lead = H + 8 - u * (H + Hb + 24); val tr = lead + Hb; val ph = t * 7
    val amp = 9 * sin(PI.toFloat() * t) + 2
    f.band(lead, tr, amp, .028f, ph, Hb * .62f)
    for (i in 0 until 3) { val x = W * (.2f + .3f * i); val y = tr + LiqParts.wave(x, amp * .8f, .028f, ph) + 6 + 8 * sin(t * 9 + i); f.cir(x, y, 3.2f * sin(PI.toFloat() * t), 9f) }
}
