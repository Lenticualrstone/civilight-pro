package app.civilight.pro.core.brand

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion

// 시작 장면 「먹 한 방울」. 시간표는 artifact 저장소 design/features/gen/motion.py 의 Splash 절
// (T_SP · DROP · DISC_KF · flame_kf · RISE · SLIT · HOLE · CORE · page_kf · SPLASH)을 그대로 옮겼다.
// 시간 단위는 초. 각 키의 곡선은 "그 키에서 다음 키까지" 구간에 쓴다(CSS keyframes와 같음). null = 선형.

/** 장면 길이(초). */
private const val T_SP = 1.6f

/** 퇴장(아이콘 0.9배 + 사라짐) 길이(초). */
private const val T_OUT = 0.25f

/** 장면 바탕 원 지름. 108dp 캔버스의 가운데 72칸(18 ~ 90)이 이 크기로 보인다. */
private val DISC = 160.dp

private val Std: Easing = CvMotion.Standard
private val EmDec: Easing = CvMotion.EmphasizedDecelerate
private val EmAcc: Easing = CvMotion.EmphasizedAccelerate

/** 떨어짐(가속) — motion.py EZ["drop"]. */
private val DropEase: Easing = CubicBezierEasing(0.5f, 0f, 1f, 1f)

private class Key(val t: Float, val tf: Tf, val ease: Easing? = null)

private class Track(vararg keys: Key) {
    private val keys = keys.toList()

    fun at(t: Float): Tf {
        if (t <= keys.first().t) return keys.first().tf
        for (i in 0 until keys.lastIndex) {
            val a = keys[i]
            val b = keys[i + 1]
            if (t < b.t) {
                val f = (a.ease ?: LinearEasing).transform((t - a.t) / (b.t - a.t))
                return lerp(a.tf, b.tf, f)
            }
        }
        return keys.last().tf
    }
}

private fun l(a: Float, b: Float, f: Float) = a + (b - a) * f

// 변형 함수 목록이 다른 키 사이(예: scale(.98) rotate(2deg) → rotate(-1.5deg))도 성분별로 잇는다.
private fun lerp(a: Tf, b: Tf, f: Float) = Tf(
    tx = l(a.tx, b.tx, f), ty = l(a.ty, b.ty, f),
    sx = l(a.sx, b.sx, f), sy = l(a.sy, b.sy, f),
    rot = l(a.rot, b.rot, f), alpha = l(a.alpha, b.alpha, f),
)

private val ID = Tf.Identity
private fun s(v: Float) = Tf(sx = v, sy = v)

/** 방울: 떨어지며 길쭉 → 닿아 납작 → 제 모양 → 작아지며 사라짐(바탕 원 · 불꽃이 이어받음). */
private val DROP = Track(
    Key(0f, Tf(ty = -70f, sx = 0.8f, sy = 1.3f, alpha = 0f)),
    Key(0.04f, Tf(ty = -70f, sx = 0.8f, sy = 1.3f), DropEase),
    Key(0.38f, Tf(sx = 0.8f, sy = 1.3f), EmDec),
    Key(0.46f, Tf(sx = 1.5f, sy = 0.6f), Std),
    Key(0.6f, ID, Std),
    Key(0.72f, Tf(sx = 0.6f, sy = 0.6f, alpha = 0f)),
    Key(T_SP, Tf(sx = 0.6f, sy = 0.6f, alpha = 0f)),
)

/** 바탕 원 번짐: 0 → 1.03 → 1. */
private val DISC_KF = Track(Key(0f, s(0f)), Key(0.4f, s(0f), EmDec), Key(0.84f, s(1.03f), Std), Key(1f, ID), Key(T_SP, ID))

/** 불꽃이 솟음(늘어남 → 살짝 기울어 자리 잡음). [d] = 늦춤(초). */
private fun flame(d: Float = 0f) = Track(
    Key(0f, s(0f)),
    Key(0.56f + d, s(0f), EmDec),
    Key(0.98f + d, Tf(sx = 1.05f, sy = 1.12f), Std),
    Key(1.14f + d, Tf(sx = 0.98f, sy = 0.98f, rot = 2f), Std),
    Key(1.34f + d * 0.5f, Tf(rot = -1.5f), Std),
    Key(1.5f, ID),
    Key(T_SP, ID),
)

/** 펜촉 · 펜촉 빈자리가 아래에서 올라옴. */
private val RISE = Track(
    Key(0f, Tf(ty = 14f, alpha = 0f)), Key(0.8f, Tf(ty = 14f, alpha = 0f), EmDec), Key(1.12f, ID), Key(T_SP, ID),
)

/** 틈이 위에서 아래로 그어짐. */
private val SLIT = Track(Key(0f, Tf(sy = 0f)), Key(1.1f, Tf(sy = 0f), Std), Key(1.36f, ID), Key(T_SP, ID))

/** 숨구멍이 열림. */
private val HOLE = Track(Key(0f, s(0f)), Key(1f, s(0f), EmDec), Key(1.2f, ID), Key(T_SP, ID))

/** 속불 · 심지가 한 박자 늦게 차오름. */
private val CORE = Track(Key(0f, s(0f)), Key(0.76f, s(0f), EmDec), Key(1.08f, s(1.1f), Std), Key(1.24f, ID), Key(T_SP, ID))

/** 책장이 책등에서 펼쳐짐. */
private fun page(d: Float = 0f) = Track(
    Key(0f, Tf(sx = 0f)), Key(0.48f + d, Tf(sx = 0f), EmDec), Key(0.88f + d, Tf(sx = 1.04f), Std), Key(1.02f + d, ID), Key(T_SP, ID),
)

private val NIB_TRACKS = mapOf(Part.FLAME to flame(), Part.CUT to RISE, Part.HOLE to HOLE, Part.SLIT to SLIT)
private val FLAME_TRACKS = mapOf(Part.FLAME to flame(), Part.CORE to CORE)
private val BOOK_TRACKS = mapOf(Part.PAGE_L to page(), Part.PAGE_R to page(0.06f), Part.FLAME to flame(0.1f), Part.CORE to CORE)

/** 아이콘별 움직임(motion.py SPLASH의 kf). 표에 없는 묶음은 처음부터 끝 모습. */
private val SCENES: Map<String, Map<Part, Track>> = mapOf(
    "nib-flame-mono" to mapOf(Part.FLAME to flame(), Part.NIB to RISE, Part.SLIT to SLIT),
    "nib" to NIB_TRACKS,
    // 원안에는 숨구멍 움직임이 없어 첫 프레임부터 흰 점이 보인다(다크 바탕에서 특히). 빈 바탕에서 시작하도록 HOLE을 더함.
    "nib-flame" to mapOf(Part.FLAME to flame(), Part.CORE to CORE, Part.NIB to RISE, Part.HOLE to HOLE, Part.SLIT to SLIT),
    "book" to BOOK_TRACKS,
    "flame2" to FLAME_TRACKS,
    "flame-ink" to FLAME_TRACKS,
    "nib-ink" to NIB_TRACKS,
    "book-ink" to BOOK_TRACKS,
)

/**
 * 「먹 한 방울」 장면. 시계 하나(0 → [T_SP] + [T_OUT]초, 선형)로 모든 묶음을 그린다.
 * 누르면 건너뛰기 없음(강제 재생), 반복 없음. 동작 줄이기면 그리지 않고 바로 [onFinished].
 */
@Composable
internal fun InkDropScene(iconId: String, onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val reduced = Cv.reducedMotion
    val finish by rememberUpdatedState(onFinished)
    val clock = remember { Animatable(0f) }
    val called = remember { booleanArrayOf(false) }
    // 아이콘 id가 바뀌어도 다시 시작하지 않는다(키 = Unit). 끝나면 한 번만 알린다.
    LaunchedEffect(Unit) {
        if (!reduced) {
            clock.animateTo(T_SP + T_OUT, tween(((T_SP + T_OUT) * 1000).toInt(), easing = LinearEasing))
        }
        if (!called[0]) {
            called[0] = true
            finish()
        }
    }
    val glyph = remember(iconId) { glyphOf(iconId) }
    val tracks = SCENES[AppIcons.byId(iconId).id].orEmpty()
    Box(modifier.background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        if (reduced) return@Box
        Canvas(
            Modifier
                .size(DISC)
                // 퇴장: 아이콘 0.9배 + 사라짐(강조 가속). 층 하나로 묶어 겹친 조각이 비치지 않게.
                .graphicsLayer {
                    val out = EmAcc.transform(((clock.value - T_SP) / T_OUT).coerceIn(0f, 1f))
                    alpha = 1f - out
                    scaleX = 1f - 0.1f * out
                    scaleY = 1f - 0.1f * out
                },
        ) {
            val t = clock.value
            if (t >= T_SP + T_OUT) return@Canvas
            val unit = size.width / 72f
            // 캔버스 좌표 → 108dp 아이콘 좌표(가운데 72칸 = 캔버스 전체)
            withTransform({
                scale(unit, unit, Offset.Zero)
                translate(-18f, -18f)
            }) {
                // 바탕 원(지름 160dp)
                val disc = DISC_KF.at(t)
                if (!disc.invisible) transformed(disc, 54f, 54f) { drawCircle(glyph.bg, 36f, Offset(54f, 54f)) }
                // 아이콘 그림(묶음마다 시간표)
                drawGlyph(glyph) { part -> tracks[part]?.at(t) ?: Tf.Identity }
                // 방울(맨 위)
                val drop = DROP.at(t)
                if (!drop.invisible) {
                    transformed(drop, 54f, 64f) { drawCircle(glyph.drop, 4.2f, Offset(54f, 64f), alpha = drop.alpha) }
                }
            }
        }
    }
}
