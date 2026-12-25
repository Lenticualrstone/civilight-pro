package app.civilight.pro.core.ui

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.ResizeMode
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion

/** 화면 사이에 남는 것(얼굴 · 이름)을 잇는 자리. 껍데기가 넣는다. 사이드 보기 · 목록 옆 칸에서는 null. */
val LocalShared = staticCompositionLocalOf<SharedTransitionScope?> { null }

/**
 * 손가락으로 미는 뒤로 가기. 앞 화면이 민 만큼 둥근 종이로 작아지고([PULL]까지), 놓으면 얼굴과 이름이 목록의 제자리로 돌아간다.
 * 모든 조각이 0–1의 한 진행을 함께 보므로, 되밀거나 놓아도 보이던 자리에서 이어진다.
 */
@Stable
class Peel {
    /** 미는 동안과, 놓은 뒤 다 돌아갈 때까지. */
    var on by mutableStateOf(false)

    companion object {
        /** 끝까지 저절로 갈 때 걸리는 시간. */
        const val TIME = 560
        /** 진행의 [from]–[to] 사이에만 움직이는 조각. 길이가 모두 같아야 손가락의 자리와 맞는다. */
        fun <T> part(from: Float, to: Float): FiniteAnimationSpec<T> = tween(TIME, easing = { smooth(from, to, it) })
        fun smooth(from: Float, to: Float, at: Float): Float { val t = ((at - from) / (to - from)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
    }
}

val LocalPeel = staticCompositionLocalOf { Peel() }

/** 화면이 들어오는 진행: 1에서 0으로(다 오면 0). 그리는 단계에서 읽는다. */
val LocalArrival = staticCompositionLocalOf<State<Float>?> { null }

/** 새 화면의 본문이 이만큼 아래에서 올라온다. */
internal val RISE = 8.dp

/** 본문은 올라와도 이것(위 막대)은 제자리에 있다. */
@Composable
internal fun Modifier.holds(): Modifier {
    val a = LocalArrival.current ?: return this
    return graphicsLayer { translationY = -a.value * RISE.toPx() }
}

/** 화면 전체의 들어옴: 본문이 살짝 아래에서 올라온다. 껍데기가 단다. */
fun Modifier.rises(arrival: State<Float>): Modifier = graphicsLayer { translationY = arrival.value * RISE.toPx() }

/** 본문의 묶음이나 줄이 조금씩 늦게 올라오는 한 차례. 다 오면 1. */
@Stable
class Arrivals internal constructor(internal val at: Animatable<Float, AnimationVector1D>)

/** [play]면 이 자리가 처음 생길 때 한 번 흐른다. 접고 펴거나 되돌아온 화면에서는 다시 흐르지 않는다. */
@Composable
fun rememberArrivals(play: Boolean): Arrivals {
    var fresh by rememberSaveable { mutableStateOf(true) }
    val calm = Cv.reducedMotion
    val a = remember { Arrivals(Animatable(if (fresh && play && !calm) 0f else 1f)) }
    LaunchedEffect(a) { fresh = false; a.at.animateTo(1f, tween(480, easing = LinearOutSlowInEasing)) }
    return a
}

/** 화면이 지금 막 들어오는 중인지(앱을 켤 때 처음부터 보이던 화면은 아니다). */
@Composable
fun arriving(): Boolean = LocalArrival.current.let { a -> remember { a != null && a.value > 0f } }

/** [i]번째로 올라오는 것. [from] = 얼마나 아래에서. */
fun Modifier.arrives(a: Arrivals, i: Int, from: Dp = 24.dp): Modifier = graphicsLayer {
    val v = a.at.value
    if (v >= 1f) return@graphicsLayer
    val late = (i * 0.03f).coerceAtMost(0.15f)
    val p = Peel.smooth(0.25f + late, 0.8f + late, v)
    alpha = p; translationY = from.toPx() * (1f - p)
}

/**
 * 목록의 얼굴과 이름이 자리를 옮겨 페이지의 제목이 된다. 두 화면에서 같은 [key]를 단다(예: `"face-$pageId"`).
 * 한 화면에 같은 [key]를 둘 두지 않는다. 동작 줄이기에서는 아무 일도 없다.
 */
@Composable
fun Modifier.shared(key: Any): Modifier = between(key, remeasure)

/**
 * 크기가 다른 두 글(목록의 이름 ↔ 페이지의 제목)을 잇는다. 글줄은 다시 나누지 않고 배율만 바뀐다.
 * [own] = 이 글의 모양, [other] = 건너편 글의 모양. 건너편은 한 줄로 본다.
 */
@Composable
fun Modifier.sharedText(key: Any, own: TextStyle, other: TextStyle): Modifier {
    if (LocalShared.current == null) return this
    val density = LocalDensity.current
    val mode = remember(own, other, density) { with(density) { textScale(own.fontSize.toPx(), own.lineHeight.toPx(), other.fontSize.toPx(), other.lineHeight.toPx()) } }
    return between(key, mode)
}

/** 화면을 옮겨도 그 자리에 그대로 있는 것(위 막대의 아이콘 · 선): 옅어지지도 않는다. */
@Composable
internal fun Modifier.stays(key: Any): Modifier = between(key, remeasure, still = true)

/** 화면을 옮겨도 그 자리에서 겹쳐 바뀌는 것(장에서 장으로 갈 때의 입력 막대). 빈 순간이 없고, 본문처럼 올라오지 않는다. */
@Composable
fun Modifier.keeps(key: Any): Modifier {
    val bg = Cv.colors.bg
    val s = LocalShared.current
    return holds().between(key, remeasure, still = true, enter = fadeIn(CvMotion.appear())).drawBehind { if (s?.isTransitionActive == true) drawRect(bg) }
}

@OptIn(ExperimentalSharedTransitionApi::class)
private val remeasure = ResizeMode.RemeasureToBounds

@OptIn(ExperimentalSharedTransitionApi::class)
private fun textScale(font: Float, line: Float, otherFont: Float, otherLine: Float): ResizeMode = ResizeMode.scaleToBounds(
    object : ContentScale {
        /** 높이가 어디까지 왔는지로 글씨 크기를 셈한다. 두 줄짜리 제목도 한 줄짜리 이름과 같은 크기에서 출발한다. */
        override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor {
            val far = otherLine - srcSize.height
            val t = if (far == 0f) 0f else ((dstSize.height - srcSize.height) / far).coerceIn(0f, 1f)
            val s = 1 + (otherFont / font - 1) * t
            return ScaleFactor(s, s)
        }
    },
    Alignment.CenterStart,
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.between(key: Any, resize: ResizeMode, still: Boolean = false, enter: EnterTransition = EnterTransition.None): Modifier {
    val scope = LocalShared.current ?: return this
    if (Cv.reducedMotion || LocalInPane.current) return this
    val peel = LocalPeel.current.on
    // 미는 동안 위 막대는 종이와 함께 작아진다.
    if (still && peel) return this
    val visibility = LocalNavAnimatedContentScope.current
    return with(scope) {
        this@between.sharedBounds(
            rememberSharedContentState(key), visibility,
            enter = if (still) enter else if (peel) fadeIn(Peel.part(0.35f, 0.75f)) else fadeIn(CvMotion.appear()),
            exit = if (still) ExitTransition.None else if (peel) fadeOut(Peel.part(0.45f, 0.8f)) else fadeOut(CvMotion.appear()),
            boundsTransform = { _, _ -> if (peel) Peel.part<Rect>(0.3f, 0.85f) else CvMotion.normal() },
            resizeMode = resize,
            // 미는 동안에는 저마다 제 종이 위에 그린다(위로 띄우면 작아지는 종이에서 떨어져 보인다).
            renderInOverlayDuringTransition = !peel,
            // 제자리에서 겹쳐 바뀌는 것은 새것이 위에서 나타나 앞의 것을 덮는다.
            zIndexInOverlay = if (still && visibility.transition.targetState == EnterExitState.Visible) 1f else 0f,
        )
    }
}
