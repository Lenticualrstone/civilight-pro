package app.civilight.pro.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 움직임의 값. 스프링은 모두 튕기지 않는다(감쇠 1). 자리가 바뀌는 것은 스프링, 투명도 · 색은 [IN] · [OUT].
 */
object CvMotion {
    const val IN = 80
    const val OUT = 50
    /** 「여기」라고 짚어 주는 옅은 면이 머무는 동안(ms). 찾아간 줄 · 막 만든 줄 · 가져온 것이 모두 같다. */
    const val POINT = 900L
    /** 누른 표시가 적어도 머무는 동안(ms). 빠르게 톡 눌러도 눌린 것이 보이게. */
    const val HOLD = 80L

    /** 스위치의 손잡이(약 0.12초). */
    fun <T> quick(threshold: T? = null): FiniteAnimationSpec<T> = spring(1f, 2300f, threshold)
    /** 비켜 주는 줄 · 던져 닫은 시트(약 0.17초). */
    fun <T> normal(threshold: T? = null): FiniteAnimationSpec<T> = spring(1f, 1200f, threshold)
    /** 던져 연 서랍(약 0.22초). */
    fun <T> slow(threshold: T? = null): FiniteAnimationSpec<T> = spring(1f, SLOW, threshold)
    /** 끌던 것을 놓았을 때(시트 · 덜 민 알림). 빠르기는 [landing]으로 줄여 넘긴다. */
    fun <T> drop(threshold: T? = null): FiniteAnimationSpec<T> = slow(threshold)

    fun <T> appear(): FiniteAnimationSpec<T> = tween(IN)
    fun <T> vanish(): FiniteAnimationSpec<T> = tween(OUT)

    internal const val SLOW = 700f
}

/** [gap]만큼 떨어진 자리로 [CvMotion.drop]이 갈 때, 그 자리를 넘어가지 않는 가장 빠른 속도까지만. */
internal fun landing(speed: Float, gap: Float): Float { val most = abs(gap) * sqrt(CvMotion.SLOW); return speed.coerceIn(-most, most) }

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

/** 같은 자리의 작은 부품을 [target]에 맞춰 바로 바꾼다. [key]가 달라지면 속을 새로 짠다. */
@Composable
fun <T> CvSwap(target: T, modifier: Modifier = Modifier, align: Alignment = Alignment.Center, key: (T) -> Any? = { it }, content: @Composable (T) -> Unit) {
    val id = key(target)
    Box(modifier, contentAlignment = align) { androidx.compose.runtime.key(id) { content(target) } }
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
fun rememberCvPresence(visible: Boolean, open: AnimationSpec<Float> = CvMotion.appear(), close: AnimationSpec<Float> = CvMotion.vanish()): CvPresence {
    val p = remember { CvPresence() }
    val reduced = Cv.reducedMotion
    if (visible) p.present = true
    LaunchedEffect(visible) {
        p.settled = false
        if (visible) {
            p.anim.animateTo(1f, if (reduced) CvMotion.appear() else open)
            p.settled = true
        } else if (p.present) {
            val push = p.push
            p.push = 0f
            p.anim.animateTo(0f, if (reduced) CvMotion.vanish() else if (push != 0f) CvMotion.normal(0.001f) else close, if (reduced) 0f else push)
            p.present = false
        }
    }
    return p
}
