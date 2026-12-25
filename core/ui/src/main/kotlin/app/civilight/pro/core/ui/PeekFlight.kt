package app.civilight.pro.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvFlyer
import app.civilight.pro.core.designsystem.CvMotion
import kotlinx.coroutines.flow.first

/**
 * 넓은 화면의 사이드 보기: 관계도에서 연 카드의 얼굴과 이름이 옆 칸의 제목으로 날아가고, 닫으면 카드로 돌아간다.
 * 껍데기가 하나 두고 [PeekReturns]를 화면 위에 놓는다. 화면을 옮기며 닫힐 때는 돌아갈 카드가 없으므로 [cut]을 켠다.
 */
@Stable
class PeekFlight {
    internal val seats = HashMap<String, LayoutCoordinates>()
    internal val back = mutableStateListOf<Return>()
    var cut = false

    /** 지금 [key]가 보이는 자리(창 기준, 배율을 셈한 크기). */
    internal fun seat(key: String): Rect? = seats[key]?.takeIf { it.isAttached }?.windowRect()

    internal class Return(val key: String, val from: Rect, val size: DpSize, val whole: Size, val locals: CompositionLocalContext, val content: @Composable () -> Unit) { val p = Animatable(0f) }

    /** 돌아가는 것이 지금 보이는 자리. */
    internal fun at(r: Return): Rect? = seat(r.key)?.let { lerp(r.from, it, r.p.value) }
}

private fun LayoutCoordinates.windowRect(): Rect = Rect(localToWindow(Offset.Zero), localToWindow(Offset(size.width.toFloat(), size.height.toFloat())))

val LocalPeekFlight = staticCompositionLocalOf<PeekFlight?> { null }

/** 이 속은 이미 다른 페이지에 자리를 내준 것이라 옅어져 가는 중이다. */
val LocalPeekLeft = staticCompositionLocalOf { false }

/** 떠나는 쪽(관계도의 카드). [key]는 `"face-$pageId"` · `"name-$pageId"`. */
@Composable
fun Modifier.peekFrom(key: String): Modifier {
    val seats = LocalPeekFlight.current?.seats ?: return this
    val me = remember(key) { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(seats, key) { onDispose { if (seats[key] === me[0]) seats.remove(key) } }
    return onPlaced { me[0] = it; seats[key] = it }
}

/**
 * 앉는 쪽(사이드 보기의 제목). 떠난 자리가 보이지 않으면 그냥 제자리에 있다.
 * 날아가는 도중에 닫거나 다른 카드로 바꾸면 보이던 자리에서 카드로 되돌아간다.
 */
@Composable
fun PeekLanding(key: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val flight = LocalPeekFlight.current
    if (flight == null || !LocalInPane.current || !LocalShell.current.wide || Cv.reducedMotion) { Box(modifier) { content() }; return }
    key(key) { Landing(flight, key, modifier, content) }
}

@Composable
private fun Landing(flight: PeekFlight, key: String, modifier: Modifier, content: @Composable () -> Unit) {
    var from by remember { mutableStateOf(flight.seat(key)) }
    val p = remember { Animatable(if (from == null) 1f else 0f) }
    var seat by remember { mutableStateOf<Rect?>(null) }
    var flying by remember { mutableStateOf(from != null) }
    var left by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val locals = currentCompositionLocalContext
    val body by rememberUpdatedState(content)
    val shell = LocalShell.current
    val leave = {
        val to = seat
        // 접으면 옆 칸은 시트가 되어 그대로 열려 있다: 닫은 것이 아니므로 날아가지 않는다.
        if (!left && to != null && !flight.cut && shell.wide && flight.seat(key) != null) {
            left = true
            val now = from?.let { lerp(it, to, p.value) } ?: to
            flight.back += PeekFlight.Return(key, now, with(density) { to.size.toDpSize() }, to.size, locals, body)
        }
    }
    val closing = shell.peek == null || LocalPeekLeft.current
    DisposableEffect(Unit) { onDispose { leave() } }
    LaunchedEffect(closing) {
        if (closing) { leave(); return@LaunchedEffect }
        if (left) {
            // 닫히는 도중에 다시 열었다: 카드로 돌아가던 것을 보이던 자리에서 되부른다.
            from = flight.back.lastOrNull { it.key == key }?.let(flight::at)
            flying = from != null
            p.snapTo(if (flying) 0f else 1f)
            flight.back.removeAll { it.key == key }
            left = false
        }
        if (!flying) return@LaunchedEffect
        snapshotFlow { seat }.first { it != null }
        p.animateTo(1f, CvMotion.normal(0.002f))
        flying = false
    }
    Box(modifier.onGloballyPositioned { seat = it.windowRect() }.graphicsLayer { alpha = if (flying || left) 0f else 1f }) { content() }
    val to = seat; val start = from
    if (flying && !left && start != null && to != null) Flyer(with(density) { to.size.toDpSize() }, to.size, { lerp(start, seat ?: to, p.value) }, content)
}

/** 카드로 돌아가는 것들. 화면 위에 하나 둔다. 돌아가는 동안 판이 움직여도 카드를 따라간다. */
@Composable
fun PeekReturns(flight: PeekFlight) {
    for (r in flight.back) key(r) {
        LaunchedEffect(Unit) { r.p.animateTo(1f, CvMotion.normal(0.002f)); flight.back -= r }
        CompositionLocalProvider(r.locals) {
            // 다 와서는 카드의 제 얼굴에 자리를 넘기며 옅어진다.
            Flyer(r.size, r.whole, { flight.at(r) }, r.content) { 1f - Peel.smooth(0.7f, 0.95f, r.p.value) }
        }
    }
}

/** [content]를 [size]로 재어 두고, [at]의 높이에 맞춘 배율로 그 왼쪽 위에 그린다. 이름의 폭은 두 자리에서 다르므로 높이만 본다. */
@Composable
private fun Flyer(size: DpSize, whole: Size, at: () -> Rect?, content: @Composable () -> Unit, seen: () -> Float = { 1f }) = CvFlyer {
    Box(contentAlignment = Alignment.TopStart) {
        Box(
            Modifier.graphicsLayer {
                val r = at()
                if (r == null) { alpha = 0f; return@graphicsLayer }
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = r.height / whole.height.coerceAtLeast(1f); scaleY = scaleX
                translationX = r.left; translationY = r.top; alpha = seen()
            }.requiredSize(size),
        ) { content() }
    }
}
