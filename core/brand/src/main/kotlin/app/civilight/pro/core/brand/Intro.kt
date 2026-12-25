package app.civilight.pro.core.brand

import androidx.compose.ui.geometry.Offset
import app.civilight.pro.core.designsystem.CvMotion
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * 시작 장면의 시간표(밀리초)와 셈. 시안 anim/splash.py · ic/book.py를 그대로 옮긴 것.
 * 0 빈 바탕 → 책이 기대며 열리고 빛무리가 번짐 → 0.7초 빛 한 방울이 떨어지고 책은 이름 옆으로 → 1초 바닥에 닿아 번짐 → 1.3초 메인 홈.
 */
internal const val LEAVE = 700f
/** 책이 이름 옆 자리로 떠나는 때 · 이름이 책 뒤에서 나오는 때. */
internal const val SIT = 820f
internal const val WORD = 1010f
/** 책이 다 앉아 이름 옆의 표식이 이어받고, 화면을 누를 수 있는 때. */
internal const val SEATED = 1300f
/** 메인 홈이 아닌 화면으로 돌아올 때: 책이 옅어지며 바로 비킨다. */
internal const val FADE = 200f

/** 스프링으로 0에서 1로. [damping] · [stiffness]는 CvMotion과 같은 뜻, [ms] = 시작한 뒤 지난 시간. */
internal fun settle(ms: Float, damping: Float, stiffness: Float): Float {
    if (ms <= 0f) return 0f
    val s = ms / 1000
    val w = sqrt(stiffness)
    if (damping >= 1f) return 1 - (1 + w * s) * exp(-w * s)
    val d = w * sqrt(1 - damping * damping)
    return 1 - exp(-damping * w * s) * (cos(d * s) + damping * w / d * sin(d * s))
}

internal fun part(t: Float, from: Float, to: Float) = CvMotion.Standard.transform(((t - from) / (to - from)).coerceIn(0f, 1f))

/** 책의 자세: 세워 둔 책이 기대며 나타나고, 표지가 들리고, 책장으로 빛이 번진다. */
internal fun bookAt(t: Float): BookPose {
    val lean = settle(t, .8f, 420f)
    return BookPose(lean, lift = settle(t - 250, .8f, 420f), glow = settle(t - 250, 1f, 260f), alpha = lean.coerceIn(0f, 1f))
}

/** 책을 감싸는 빛무리: 자리(108 칸) · 반지름 · 짙기. */
internal class Halo(val at: Offset, val r: Float, val a: Float)

internal fun haloAt(t: Float): Halo {
    val p = part(t, 250f, 630f)
    val out = part(t, LEAVE, LEAVE + 200)
    return Halo(Offset(48 + 16 * p, 68 - 3 * p), (8 + 16 * p) * (1 - out) + 6 * out, p * (1 - out))
}

/** 빛방울(길이 dp, 초): 살짝 솟았다가 떨어진다. 떠난 뒤의 높이와 빠르기. */
private const val TOSS = -170f
private const val FALL = 7600f
internal fun dropped(ms: Float): Float = (ms / 1000).let { TOSS * it + FALL / 2 * it * it }
internal fun dropSpeed(ms: Float): Float = TOSS + FALL * ms / 1000

/** [depth]dp 아래의 바닥에 닿을 때까지(밀리초). */
internal fun fallTime(depth: Float): Float = 1000 * (-TOSS + sqrt(TOSS * TOSS + 2 * FALL * depth.coerceAtLeast(0f))) / FALL

/** [i]번째 묶음이 바닥의 빛이 번진 뒤 올라온 만큼 0–1(조금 넘을 수 있다). [since] = 빛방울이 닿은 뒤 지난 시간. */
internal fun risen(since: Float, i: Int): Float = settle(since - (i * 15f).coerceAtMost(180f), .9f, 300f)

/** 모든 묶음이 다 올라오는 데 걸리는 시간. */
internal const val RISEN = 800f
