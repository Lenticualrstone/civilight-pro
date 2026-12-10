package app.civilight.pro.core.effects.liquid

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.EffectsDebug
import app.civilight.pro.core.effects.Ease
import app.civilight.pro.core.effects.clamp01
import app.civilight.pro.core.effects.mix
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.seg as sg
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt





/**
 * 공통 틀: 재생 중에만 그린다(스플래시는 [holdEnd]로 끝 그림 유지). 동작 줄이기면 움직임 없이 끝 그림을 150ms 페이드로 보였다 숨김.
 * 시각 uT = 2 + t(원본과 같음).
 */
@Composable
private fun Moment(
    modifier: Modifier, state: MomentState, tag: String, dark: Boolean, quality: EffectQuality, reducedMotion: Boolean,
    atlas: Boolean = false, holdEnd: Boolean = false,
    build: LiqParts.(t: Float, wDp: Float, hDp: Float, density: Float) -> Unit,
) {
    val density = LocalDensity.current.density
    val fade = remember { Animatable(1f) }
    LaunchedEffect(state.startAt, reducedMotion) {
        if (state.startAt < 0) return@LaunchedEffect
        if (reducedMotion) {
            state.done = true; state.playing = false
            fade.snapTo(0f); fade.animateTo(1f, tween(MomentDurations.REDUCED_FADE, easing = LinearEasing))
            if (!holdEnd) fade.animateTo(0f, tween(MomentDurations.REDUCED_FADE, 450, LinearEasing))
            return@LaunchedEffect
        }
        fade.snapTo(1f)
        val dDone = (state.durationMs * state.doneAt).toLong()
        delay(dDone); state.done = true
        delay(state.durationMs - dDone + 32L); state.playing = false
    }
    val freeze = EffectsDebug.freezeProgress.value
    val show = freeze != null || state.startAt >= 0 && (state.playing || holdEnd || reducedMotion)
    LiqOverlay(modifier.graphicsLayer { alpha = fade.value }, tag, dark, quality, state.playing && !reducedMotion, needsAtlas = atlas, inheritTier = false) { f, now, w, h ->
        if (!show) return@LiqOverlay false
        val t = freeze ?: if (reducedMotion) 1f else state.progressAt(now)
        f.t = 2f + t
        f.build(t, w, h, density)
        true
    }
}
@Composable
actual fun SplashMoment(
    modifier: Modifier,
    state: MomentState,
    dark: Boolean,
    quality: EffectQuality,
    reducedMotion: Boolean,
) = Moment(modifier, state, "스플래시", dark, quality, reducedMotion, atlas = true, holdEnd = true) { t, W, H0, _ ->
    val H = min(H0, W * .62f); val cx = W / 2; val cy = H0 * .5f
    val s1 = H * .5f / 192; val s2 = min(W * .86f / 768, H * .42f / 192)
    var a = LiqAtlas.BLOB; var b = LiqAtlas.LETTER_C; var m = Ease.EMD(sg(t, .05f, .45f)); var sc = s1
    if (t > .5f) { a = LiqAtlas.LETTER_C; b = LiqAtlas.WORD; m = Ease.EMD(sg(t, .5f, .92f)); sc = mix(s1, s2, m) }
    atl(cx, cy, sc, a, b, m, 13 * sc)
    val bo = sin(PI.toFloat() * m)
    for (i in 0 until 4) { val an = t * 5 + i * 1.57f; cir(cx + cos(an) * H * .3f, cy + sin(an) * H * .16f, H * .016f * bo, H * .06f) }
}

@Composable
actual fun SaveMoment(
    line: Rect,
    modifier: Modifier,
    state: MomentState,
    dark: Boolean,
    quality: EffectQuality,
    reducedMotion: Boolean,
) = Moment(modifier, state, "저장", dark, quality, reducedMotion) { t, _, _, d ->
    val lx = line.left / d; val lw = line.width / d; val cy = line.center.y / d
    val x = lx + lw * .62f
    seg(lx, cy, lx + lw, cy, 2f, 2f, 2f)
    val fa = sg(t, 0f, .42f); val u = sg(t, .42f, 1f)
    if (t < .42f) { val y = mix(-20f, cy - 8, Ease.EMA(fa)); val len = 6 + 22 * Ease.EMA(fa); seg(x, y - len, x, y, 3.4f, 8f, 8f, 0f) }
    else {
        val e = Ease.EMD(u)
        if (u < .97f) { cir(x, cy, 9 * (1 - e), 9 * (1 - e), 7f); cir(x - lw * .5f * e, cy, 5 * (1 - u), 6 * (1 - u)); cir(x + lw * .36f * e, cy, 5 * (1 - u), 6 * (1 - u)) }
        rip(x, cy, (t - .42f) * .9f, 1.2f)
    }
}

@Composable
actual fun SolveMoment(
    from: Offset, to: Offset,
    modifier: Modifier,
    state: MomentState,
    thickness: LinkThickness,
    dark: Boolean,
    quality: EffectQuality,
    reducedMotion: Boolean,
) = Moment(modifier, state, "사건 해결", dark, quality, reducedMotion) { t, _, _, d ->
    val ax = from.x / d; val ay = from.y / d; val bx = to.x / d; val by = to.y / d; val mx = (ax + bx) / 2; val my = (ay + by) / 2
    val l0 = 2.2f; val cap = 3f; val f = thickness.k
    val g = Ease.EMD(sg(t, 0f, .22f)); val r = Ease.EMD(sg(t, .12f, .6f)); val s = Ease.EMD(sg(t, .55f, 1f))
    val nr = 3.6f + 1.2f * g * (1 - s); val tip = mix(l0 + (cap - l0) * f * sin(PI.toFloat() / 2 * r), l0, s)
    cir(ax, ay, nr, 2f); cir(bx, by, nr, 2f)
    if (r > 0f) {
        val kk = 2 * min(f, 1.4f) * (1 - s)
        seg(ax, ay, mix(ax, mx, r), mix(ay, my, r), l0, tip, tip, kk); seg(bx, by, mix(bx, mx, r), mix(by, my, r), l0, tip, tip, kk)
    }
    if (t > .58f && t < .95f) rip(mx, my, (t - .58f) * .9f, .6f)
}

@Composable
actual fun LinkMoment(
    from: Offset, to: Offset,
    modifier: Modifier,
    state: MomentState,
    thickness: LinkThickness,
    dark: Boolean,
    quality: EffectQuality,
    reducedMotion: Boolean,
) = Moment(modifier, state, "연결 성공", dark, quality, reducedMotion) { t, _, _, d ->
    val x1 = from.x / d; val y1 = from.y / d; val x2 = to.x / d; val y2 = to.y / d; val f = thickness.k
    val g = Ease.EMD(clamp01(t / .55f)); val ex = mix(x1, x2, g); val ey = mix(y1, y2, g)
    seg(x1, y1, ex, ey, 1.5f, 1.5f + 1.1f * f * (1 - g), 1.6f, 0f); cir(x1, y1, 3.4f, 2f); cir(ex, ey, 1.6f + 1f * f * (1 - g), 1f)
    if (t > .5f && t < 1f) { val u = Ease.EMD(sg(t, .5f, 1f)); cir(mix(x1, x2, u), mix(y1, y2, u), (.9f + f) * sin(PI.toFloat() * u) + .3f, 2 * sqrt(f)) }
}

@Composable
actual fun ClueMoment(
    badge: Offset,
    modifier: Modifier,
    state: MomentState,
    dark: Boolean,
    quality: EffectQuality,
    reducedMotion: Boolean,
) = Moment(modifier, state, "새 단서", dark, quality, reducedMotion) { t, W, _, d ->
    val bx = badge.x / d; val by = badge.y / d
    val k = 1 - exp(-t * 7.5f) * cos(t * 6.5f); val x = mix(W + 12, bx, k); val vx = abs(exp(-t * 7.5f) * 9)
    seg(x, by, x + min(34f, vx * 4.5f), by, 6.2f, 2.6f, 6.2f, 0f)
    for (i in 0 until 2) { val td = .12f + i * .12f; val u = sg(t, td, td + .45f); if (u > 0f && u < 1f) cir(mix(W - 10 - i * 30, bx + 8, Ease.EMD(u)), by, 3.4f * (1 - u), 7f) }
}
