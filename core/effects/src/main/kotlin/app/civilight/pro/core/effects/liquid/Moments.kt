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

/** 연결선 굵기(설정 › 화면 효과 › 연결선 굵기) — 자라는 끝 · 맞붙는 방울에 곱함. */
enum class LinkThickness(internal val k: Float) { Thin(.4f), Normal(1f), Thick(2.1f) }

/**
 * 순간 효과 하나의 재생 상태. [play]로 시작, [progress]는 0‥1(선형 시간), [done]은 끝 상태를 보여 줄 때(효과마다 문턱이 다름 —
 * 저장 .8 · 해결 · 연결 .7 · 새 단서 .55 · 스플래시 .92). 부르는 쪽은 [done]이 참이 되면 자기 끝 상태(「저장됨」 · 연결선 · 별)를 보인다.
 */
@Stable
class MomentState internal constructor(internal val durationMs: Int, internal val doneAt: Float) {
    internal var startAt by mutableLongStateOf(-1L)
    /** 끝 상태를 보일 때(재생 시작 뒤 문턱 시각부터). */
    var done by mutableStateOf(false); internal set
    /** 재생 중인지. */
    var playing by mutableStateOf(false); internal set
    internal fun progressAt(now: Long): Float = if (startAt < 0) 0f else clamp01((now - startAt).toFloat() / durationMs)
    fun play() { startAt = SystemClock.uptimeMillis(); done = false; playing = true }
}

object MomentDurations {
    const val SPLASH = 1600
    /** 스플래시가 끝나고 서재로 넘어가는 교차 페이드(부르는 쪽이 함). */
    const val SPLASH_CROSSFADE = 350
    const val SAVE = 900
    const val SOLVE = 900
    const val LINK = 900
    const val CLUE = 700
    /** 동작 줄이기: 끝 상태로 바로, 150ms 페이드. */
    const val REDUCED_FADE = 150
}

@Composable fun rememberSplashMoment() = remember { MomentState(MomentDurations.SPLASH, .92f) }
@Composable fun rememberSaveMoment() = remember { MomentState(MomentDurations.SAVE, .8f) }
@Composable fun rememberSolveMoment() = remember { MomentState(MomentDurations.SOLVE, .7f) }
@Composable fun rememberLinkMoment() = remember { MomentState(MomentDurations.LINK, .7f) }
@Composable fun rememberClueMoment() = remember { MomentState(MomentDurations.CLUE, .55f) }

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
/** 스플래시 — 물방울 → 「C」 → Civilight 글자(1600ms, 강조 감속 모양 섞기 · 은 방울 넷이 돎). 끝 그림을 유지한다. */
@Composable
fun SplashMoment(
    modifier: Modifier = Modifier,
    state: MomentState = rememberSplashMoment(),
    dark: Boolean = true,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
) = Moment(modifier, state, "스플래시", dark, quality, reducedMotion, atlas = true, holdEnd = true) { t, W, H0, _ ->
    val H = min(H0, W * .62f); val cx = W / 2; val cy = H0 * .5f
    val s1 = H * .5f / 192; val s2 = min(W * .86f / 768, H * .42f / 192)
    var a = LiqAtlas.BLOB; var b = LiqAtlas.LETTER_C; var m = Ease.EMD(sg(t, .05f, .45f)); var sc = s1
    if (t > .5f) { a = LiqAtlas.LETTER_C; b = LiqAtlas.WORD; m = Ease.EMD(sg(t, .5f, .92f)); sc = mix(s1, s2, m) }
    atl(cx, cy, sc, a, b, m, 13 * sc)
    val bo = sin(PI.toFloat() * m)
    for (i in 0 until 4) { val an = t * 5 + i * 1.57f; cir(cx + cos(an) * H * .3f, cy + sin(an) * H * .16f, H * .016f * bo, H * .06f) }
}

/**
 * 저장 — 은 방울이 떨어져(강조 가속) 장 제목 밑 선에 닿아 퍼짐(강조 감속), 900ms.
 * @param line 밑선의 자리(이 덮개 안 px). 방울은 선 길이의 62% 자리에 떨어진다.
 */
@Composable
fun SaveMoment(
    line: Rect,
    modifier: Modifier = Modifier,
    state: MomentState = rememberSaveMoment(),
    dark: Boolean = false,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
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

/**
 * 사건 해결 — 두 노드에서 은 줄기가 자라 가운데서 맞붙고 가늘어짐(900ms, 강조 감속). 6판 굵기 상한(기본 반지름 2.2 · 끝 3.0).
 * @param from 앞 노드 오른쪽 가운데, [to] 뒤 노드 왼쪽 가운데(이 덮개 안 px)
 */
@Composable
fun SolveMoment(
    from: Offset, to: Offset,
    modifier: Modifier = Modifier,
    state: MomentState = rememberSolveMoment(),
    thickness: LinkThickness = LinkThickness.Normal,
    dark: Boolean = false,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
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

/** 연결 성공 — 앞 노드에서 은 줄이 뻗어 뒤 노드에 닿고, 방울 하나가 줄을 따라 건너감(900ms). */
@Composable
fun LinkMoment(
    from: Offset, to: Offset,
    modifier: Modifier = Modifier,
    state: MomentState = rememberLinkMoment(),
    thickness: LinkThickness = LinkThickness.Normal,
    dark: Boolean = false,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
) = Moment(modifier, state, "연결 성공", dark, quality, reducedMotion) { t, _, _, d ->
    val x1 = from.x / d; val y1 = from.y / d; val x2 = to.x / d; val y2 = to.y / d; val f = thickness.k
    val g = Ease.EMD(clamp01(t / .55f)); val ex = mix(x1, x2, g); val ey = mix(y1, y2, g)
    seg(x1, y1, ex, ey, 1.5f, 1.5f + 1.1f * f * (1 - g), 1.6f, 0f); cir(x1, y1, 3.4f, 2f); cir(ex, ey, 1.6f + 1f * f * (1 - g), 1f)
    if (t > .5f && t < 1f) { val u = Ease.EMD(sg(t, .5f, 1f)); cir(mix(x1, x2, u), mix(y1, y2, u), (.9f + f) * sin(PI.toFloat() * u) + .3f, 2 * sqrt(f)) }
}

/** 새 단서 도착 — 오른쪽 밖에서 은 방울이 미끄러져 들어와 넘쳤다 안착(감쇠 6.5, 700ms) + 작은 방울 둘. [badge] = 표식 가운데(px). */
@Composable
fun ClueMoment(
    badge: Offset,
    modifier: Modifier = Modifier,
    state: MomentState = rememberClueMoment(),
    dark: Boolean = false,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
) = Moment(modifier, state, "새 단서", dark, quality, reducedMotion) { t, W, _, d ->
    val bx = badge.x / d; val by = badge.y / d
    val k = 1 - exp(-t * 7.5f) * cos(t * 6.5f); val x = mix(W + 12, bx, k); val vx = abs(exp(-t * 7.5f) * 9)
    seg(x, by, x + min(34f, vx * 4.5f), by, 6.2f, 2.6f, 6.2f, 0f)
    for (i in 0 until 2) { val td = .12f + i * .12f; val u = sg(t, td, td + .45f); if (u > 0f && u < 1f) cir(mix(W - 10 - i * 30, bx + 8, Ease.EMD(u)), by, 3.4f * (1 - u), 7f) }
}
