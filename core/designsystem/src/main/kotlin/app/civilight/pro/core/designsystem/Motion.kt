package app.civilight.pro.core.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * 움직임의 값(시안 3쪽). 스프링은 감쇠 0.9(튕김이 보이지 않음), 세기 셋.
 * 자리 · 폭이 바뀌는 것은 스프링, 투명도 · 색은 [IN] · [OUT].
 */
object CvMotion {
    const val IN = 150
    const val OUT = 100

    /** 누름 · 스위치 · 메뉴(약 0.15초). */
    fun <T> quick(threshold: T? = null): FiniteAnimationSpec<T> = spring(0.9f, 1400f, threshold)
    /** 줄의 자리 · 목록에서 페이지로(약 0.2초). */
    fun <T> normal(threshold: T? = null): FiniteAnimationSpec<T> = spring(0.9f, 700f, threshold)
    /** 시트 · 사이드바 · 접고 펼 때의 칸(약 0.3초). */
    fun <T> slow(threshold: T? = null): FiniteAnimationSpec<T> = spring(0.9f, 300f, threshold)

    /** 던져 놓은 것이 앉을 때: 조금 지나쳤다가 돌아온다(시트 · 옮기던 줄 · 덜 민 알림). */
    fun <T> drop(threshold: T? = null): FiniteAnimationSpec<T> = spring(0.8f, 420f, threshold)

    fun <T> appear(): FiniteAnimationSpec<T> = tween(IN)
    fun <T> vanish(): FiniteAnimationSpec<T> = tween(OUT)

    // ── 옛 것(옮기는 동안만) ──
    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    const val Short = 150
    const val Medium = 300
    const val Long = 450
    const val Moment = 900
}

/** 끝([min] · [max])을 넘으면 고무줄처럼 조금만 따라온다. [room] = 아무리 끌어도 넘을 수 있는 만큼(모두 같은 단위). */
fun rubber(at: Float, min: Float, max: Float, room: Float): Float = when {
    at < min -> min - give(min - at, room)
    at > max -> max + give(at - max, room)
    else -> at
}

private fun give(over: Float, room: Float): Float = room * 0.55f * over / (room + 0.55f * over)

/** 던진 속도([speed], px/초)로 저절로 더 갈 거리(px). 놓은 자리가 아니라 닿을 자리로 멈출 곳을 고른다. */
fun toss(speed: Float): Float = speed * 0.099f

/** 동작 줄이기를 켠 기기에서는 자리와 폭을 바로 바꾼다. */
@Composable
fun <T> FiniteAnimationSpec<T>.orSnap(): FiniteAnimationSpec<T> = if (Cv.reducedMotion) snap() else this

/**
 * 같은 자리의 작은 부품이 바뀔 때: 겹쳐서 빈 순간 없이 교대한다. 크기는 바로 맞춘다(이웃이 흔들리지 않게 자리는 부르는 쪽이 잡아 둔다).
 */
@Composable
fun <T> CvSwap(target: T, modifier: Modifier = Modifier, align: Alignment = Alignment.Center, key: (T) -> Any? = { it }, content: @Composable (T) -> Unit) {
    AnimatedContent(
        target, modifier,
        transitionSpec = { fadeIn(tween(CvMotion.IN)).togetherWith(fadeOut(tween(CvMotion.OUT))).using(SizeTransform(clip = false) { _, _ -> snap() }) },
        contentAlignment = align, contentKey = key, label = "교대",
    ) { content(it) }
}

/**
 * 떠 있는 것의 열림과 닫힘. 닫혀도 사라지는 움직임이 끝날 때까지 [present]가 남는다.
 * 도중에 다시 열면 그 자리에서 방향만 바꾼다.
 */
@Stable
class CvPresence internal constructor() {
    internal val anim = Animatable(0f, 0.001f)
    /** 0 = 닫힘, 1 = 열림. */
    val progress: Float get() = anim.value
    var present by mutableStateOf(false)
        internal set
    /** 손가락으로 던져 닫을 때의 속도(진행/초). 닫히는 움직임이 그 속도에서 시작한다. */
    internal var push = 0f
    /** 다 열린 뒤 지난 때를 재기 위한 표시. */
    var settled by mutableStateOf(false)
        internal set

    /** 열리는 도중에 손가락이 잡았다: 남은 움직임을 그만두고 다 열린 것으로 친다. 보이던 자리는 부르는 쪽이 이어받는다. */
    internal suspend fun finish() { anim.snapTo(1f); settled = true }
}

@Composable
fun rememberCvPresence(visible: Boolean, open: AnimationSpec<Float> = spring(0.9f, Spring.StiffnessMediumLow), close: AnimationSpec<Float> = tween(CvMotion.OUT + 40)): CvPresence {
    val p = remember { CvPresence() }
    val reduced = Cv.reducedMotion
    if (visible) p.present = true
    LaunchedEffect(visible) {
        p.settled = false
        if (visible) {
            p.anim.animateTo(1f, if (reduced) tween(100) else open)
            p.settled = true
        } else if (p.present) {
            val push = p.push
            p.push = 0f
            p.anim.animateTo(0f, if (reduced) tween(100) else close, if (reduced) 0f else push)
            p.present = false
        }
    }
    return p
}
