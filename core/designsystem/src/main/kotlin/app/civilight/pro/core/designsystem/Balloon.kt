package app.civilight.pro.core.designsystem

import androidx.compose.animation.VectorConverter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/*
 * 풍선(시안 2쪽 「떠오르는 것」): 글 속에서 누른 것의 곁에 뜨는 짧은 글. 뒤를 어둡게 하지 않고 아무것도 막지 않는다.
 * 꾹 누르는 메뉴는 위가 먼저지만 풍선은 아래가 먼저다 — 읽던 앞줄을 가리지 않으려고.
 */

@Stable
class BalloonState {
    /** 지금 풍선이 차지한 자리(창 기준). 없으면 빈 네모. */
    internal var bounds: Rect = Rect.Zero
}

/**
 * 화면을 덮는 Box 안에 둔다. [seat] = 누른 것의 자리(창 기준: 좌우는 누른 것, 위아래는 그것이 든 줄), null이면 닫힘.
 * 떠 있는 동안 [seat]가 바뀌면 닫지 않고 그 자리로 옮겨 간다. 바깥 누름은 [watchOutside]가 본다.
 * [onClick]이 있으면 풍선 어디를 눌러도 부른다(속의 링크가 먼저다).
 */
@Composable
fun CvBalloon(state: BalloonState, seat: Rect?, onDismiss: () -> Unit, title: String, onClick: (() -> Unit)? = null, label: String? = null, content: @Composable () -> Unit) {
    val open = seat != null
    var last by remember { mutableStateOf(seat) }
    if (seat != null) last = seat
    val p = rememberCvPresence(open, CvMotion.quick(), tween(CvMotion.OUT))
    CvBack(open, onDismiss)
    val to = last
    if (!p.present || to == null) { state.bounds = Rect.Zero; return }

    val c = Cv.colors
    val at = remember { Animatable(to, Rect.VectorConverter) }
    val spec = CvMotion.normal<Rect>().orSnap()
    LaunchedEffect(to) { if (at.targetValue != to) at.animateTo(to, spec) }
    val shape = remember { UnfoldShape() }
    val calm = Cv.reducedMotion
    var origin by remember { mutableStateOf(Offset.Zero) }
    val window = LocalWindowInfo.current
    val insets = WindowInsets.safeDrawing.union(WindowInsets.ime)
    Layout(
        content = {
            Column(
                Modifier.onGloballyPositioned { state.bounds = it.boundsInWindow() }
                    .dropShadow(CardShape) { radius = 24.dp.toPx(); offset = Offset(0f, 4.dp.toPx()); color = Color.Black; alpha = 0.18f * smooth(0.6f, 1f, p.progress) }
                    .graphicsLayer {
                        shape.p = if (calm) 1f else p.progress
                        this.shape = shape
                        clip = true
                        alpha = (if (calm) p.progress else p.progress * 3f).coerceIn(0f, 1f)
                    }.background(c.menu).then(if (onClick != null) Modifier.tap(RectangleShape, onClick, label = label) else Modifier.pointerInput(Unit) { detectTapGestures {} })
                    // 누른 글에 읽어 주기의 초점을 둔 채로 속의 글만 읽는다.
                    .semantics { paneTitle = title; liveRegion = LiveRegionMode.Polite }
                    .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            ) { PanelLocals { content() } }
        },
        modifier = Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() },
    ) { ms, cons ->
        val w = window.containerSize
        val margin = 12.dp.toPx()
        // 이 자리가 창의 끝에 닿지 않으면 창의 여백에서 그만큼을 뺀다.
        val left = maxOf(margin, insets.getLeft(this, layoutDirection) - origin.x + margin)
        val right = minOf(cons.maxWidth - margin, w.width - insets.getRight(this, layoutDirection) - origin.x - margin)
        val top = maxOf(margin, insets.getTop(this) - origin.y + margin)
        val bottom = minOf(cons.maxHeight - margin, w.height - insets.getBottom(this) - origin.y - margin)
        val big = fontScale >= 1.5f
        val width = (right - left).let { if (big) it else minOf(it, 320.dp.toPx()) }.toInt().coerceAtLeast(0)
        val most = if (big) w.height * 0.4f else (24.sp.toPx() * 6 + 32.dp.toPx())
        val body = ms.first()
        val put = balloonPlace(to.translate(-origin), at.value.translate(-origin), body.maxIntrinsicHeight(width).toFloat().coerceAtMost(most), width.toFloat(), left, right, top, bottom, 8.dp.toPx())
        val m = body.measure(Constraints(width, width, 0, put.height.toInt()))
        val x = put.left.roundToInt()
        val y = (if (put.below) put.y else put.y - m.height).roundToInt()
        shape.from(Offset((at.value.center.x - origin.x - x).coerceIn(0f, width.toFloat()), if (put.below) 0f else m.height.toFloat()))
        layout(cons.maxWidth, cons.maxHeight) { m.place(x, y) }
    }
}

/** 풍선이 설 자리. [below]면 [y]는 위 끝, 아니면 아래 끝. [height] = 쓸 수 있는 높이. */
internal class BalloonPlace(val left: Float, val y: Float, val height: Float, val below: Boolean)

/** 누른 것([seat], 옮겨 가는 도중이면 지금은 [now])의 가운데에 맞추되 끝에서 떨어지고, 아래 → 위 → 넓은 쪽의 차례로 선다. 누른 줄은 덮지 않는다. */
internal fun balloonPlace(seat: Rect, now: Rect, need: Float, width: Float, left: Float, right: Float, top: Float, bottom: Float, gap: Float): BalloonPlace {
    val under = (bottom - seat.bottom - gap).coerceAtLeast(0f)
    val over = (seat.top - gap - top).coerceAtLeast(0f)
    val below = under >= need || (over < need && under >= over)
    return BalloonPlace((now.center.x - width / 2).coerceIn(left, maxOf(left, right - width)), if (below) now.bottom + gap else now.top - gap, minOf(need, if (below) under else over), below)
}

/**
 * 떠 있는 동안([on]) 이 화면의 다른 곳을 누르면 [onOut]. 누름을 막지 않으므로 누른 것은 제 일을 한다.
 * 그 누름으로 [now]가 바뀌었으면(다른 번호를 눌러 옮겨 감) 부르지 않는다. [drags]면 끌거나 휠을 굴려도 부른다. [inside] = 바깥이 아닌 자리(창 기준).
 */
fun Modifier.watchOutside(on: Boolean, now: () -> Any?, drags: Boolean, inside: (Offset) -> Boolean = { false }, onOut: () -> Unit): Modifier = composed {
    val token by rememberUpdatedState(now)
    val skip by rememberUpdatedState(inside)
    val moves by rememberUpdatedState(drags)
    val out by rememberUpdatedState(onOut)
    val me = remember { arrayOfNulls<LayoutCoordinates>(1) }
    if (!on) Modifier else Modifier.onGloballyPositioned { me[0] = it }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val first = awaitPointerEvent(PointerEventPass.Initial)
                val wheel = first.type == PointerEventType.Scroll
                val down = first.changes.firstOrNull { wheel || it.changedToDownIgnoreConsumed() } ?: continue
                val at = me[0]?.takeIf { it.isAttached }?.localToWindow(down.position) ?: down.position
                if (skip(at)) continue
                if (wheel) { if (moves) out(); continue }
                val before = token()
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: break
                    if ((e.position - down.position).getDistance() > viewConfiguration.touchSlop) { if (moves) out(); break }
                    if (!e.pressed) { if (token() === before) out(); break }
                }
            }
        }
    }
}

/** 풍선 위를 누른 것인지. */
fun BalloonState.has(at: Offset): Boolean = bounds.contains(at)

/** 풍선 속의 번호와 글 사이. */
val BalloonGap: Dp = 12.dp
