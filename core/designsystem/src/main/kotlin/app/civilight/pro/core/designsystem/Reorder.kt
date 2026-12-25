package app.civilight.pro.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 목록의 순서를 손으로 옮기기. 잡은 것은 종이처럼 떠올라 손가락을 그대로 따라오고, 이웃은 비켜 주기만 한다.
 * 놓으면 던진 속도를 이어받아 제자리에 앉는다. 가장자리에서는 목록이 저절로 넘어간다.
 *
 * 쓰는 법: 화면이 옮기는 동안의 순서를 갖고 있다가([rememberReorder]의 `onMove`에서 바로 바꿈) `onDrop`에서 저장한다.
 * 줄에는 `reorderItem(reorder, key)`, 잡는 자리(손잡이나 줄 전체)에는 `Modifier.reorderHandle(reorder, key)`. key는 LazyColumn의 key와 같은 값.
 */
@Stable
class Reorder internal constructor(val list: LazyListState, private val scope: CoroutineScope) {
    internal var onMove: (from: Any, to: Any) -> Boolean = { _, _ -> false }
    internal var onDrop: (key: Any) -> Unit = {}
    internal var haptic: HapticFeedback? = null
    internal var edge = 0f
    internal var reduced = false

    /** 지금 손에 들린 것. */
    var dragging by mutableStateOf<Any?>(null)
        private set
    /** 막 내려앉은 것과 그 횟수. 테두리 빛(`landingLight`)의 열쇠로 쓴다. */
    var landed by mutableStateOf<Any?>(null)
        private set
    var landings by mutableIntStateOf(0)
        private set

    private var top by mutableFloatStateOf(0f)
    private var begun = 0f
    private var settling by mutableStateOf<Any?>(null)
    private val settle = Animatable(0f)
    internal val lift = Animatable(0f)
    private var askedAt = -1
    private var auto: Job? = null

    fun moving(key: Any): Boolean = dragging == key || settling == key

    private fun info(key: Any): LazyListItemInfo? = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    /** 그리기 단계에서 읽는다: 자리는 바뀌어도 손가락 아래에 그대로. */
    internal fun shift(key: Any): Float = when (key) {
        dragging -> info(key)?.let { top - it.offset } ?: 0f
        settling -> settle.value
        else -> 0f
    }

    internal fun start(key: Any) {
        val it = info(key) ?: return
        settling = null
        top = it.offset.toFloat()
        begun = top
        dragging = key
        askedAt = -1
        haptic?.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch { lift.animateTo(1f, tween(if (reduced) 0 else CvMotion.OUT)) }
        auto?.cancel()
        auto = scope.launch { while (true) { withFrameNanos { }; autoScroll() } }
    }

    internal fun drag(by: Float) { if (dragging == null) return; top += by; swap() }

    private fun swap() {
        val key = dragging ?: return
        val me = info(key) ?: return
        if (askedAt == me.index) return
        askedAt = -1
        val bottom = top + me.size
        val to = list.layoutInfo.visibleItemsInfo.let { items ->
            items.lastOrNull { it.index > me.index && bottom > it.offset + it.size / 2f }
                ?: items.firstOrNull { it.index < me.index && top < it.offset + it.size / 2f }
        } ?: return
        // 맨 위 줄이 바뀌면 목록이 그 줄을 따라가 버린다 → 보던 자리를 붙잡아 둔다.
        val first = list.firstVisibleItemIndex; val at = list.firstVisibleItemScrollOffset
        if (onMove(key, to.key)) {
            askedAt = me.index
            if (first == me.index || first == to.index) list.requestScrollToItem(first, at)
            haptic?.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    private suspend fun autoScroll() {
        val key = dragging ?: return
        val me = info(key) ?: return
        val from = list.layoutInfo.viewportStartOffset + list.layoutInfo.beforeContentPadding
        val to = list.layoutInfo.viewportEndOffset - list.layoutInfo.afterContentPadding
        // 가장자리의 줄을 꾹 누르고만 있을 때는 넘기지 않는다. 그쪽으로 끌어간 만큼만.
        val slack = edge / 9f
        val over = when {
            top < from + edge -> (top - (from + edge)).coerceAtLeast(top - begun + slack).coerceAtMost(0f)
            top + me.size > to - edge -> (top + me.size - (to - edge)).coerceAtMost(top - begun - slack).coerceAtLeast(0f)
            else -> 0f
        }
        if (over != 0f && edge > 0f) { list.scrollBy((over / edge).coerceIn(-1f, 1f) * edge * 0.22f); swap() }
    }

    internal fun end(velocity: Float) {
        val key = dragging ?: return
        auto?.cancel()
        val from = shift(key)
        settling = key
        dragging = null
        onDrop(key)
        haptic?.performHapticFeedback(HapticFeedbackType.GestureEnd)
        scope.launch { lift.animateTo(0f, tween(if (reduced) 0 else CvMotion.IN)) }
        scope.launch {
            settle.snapTo(from)
            if (!reduced && abs(from) > 0.5f) settle.animateTo(0f, CvMotion.normal(0.5f), initialVelocity = velocity) else settle.snapTo(0f)
            if (settling == key) settling = null
            landed = key; landings++
        }
    }
}

/** [onMove]는 옮긴 뒤 순서가 정말 바뀌었으면 true. 옮길 수 없는 줄(제목 등)을 가리키면 false. */
@Composable
fun rememberReorder(list: LazyListState, onMove: (from: Any, to: Any) -> Boolean, onDrop: (key: Any) -> Unit): Reorder {
    val scope = rememberCoroutineScope()
    val move by rememberUpdatedState(onMove)
    val drop by rememberUpdatedState(onDrop)
    val r = remember(list) { Reorder(list, scope).also { x -> x.onMove = { a, b -> move(a, b) }; x.onDrop = { drop(it) } } }
    r.haptic = LocalHapticFeedback.current
    r.edge = with(LocalDensity.current) { 72.dp.toPx() }
    r.reduced = Cv.reducedMotion

    return r
}

/** 옮길 수 있는 줄. 들린 동안 떠오르고, 이웃은 부드럽게 비켜난다. [shape] = 떠오른 것의 그림자 모양. */
@Composable
fun LazyItemScope.reorderItem(r: Reorder, key: Any, shape: Shape = RectangleShape): Modifier {
    val moving = r.moving(key)
    val base = if (moving) Modifier.zIndex(1f) else if (r.reduced) Modifier else Modifier.animateItem(fadeInSpec = tween(CvMotion.IN), placementSpec = CvMotion.quick(), fadeOutSpec = tween(CvMotion.OUT))
    return base.graphicsLayer {
        translationY = r.shift(key)
        if (moving) {
            this.shape = shape
            shadowElevation = 12.dp.toPx() * r.lift.value
            if (!r.reduced) { scaleX = 1f + 0.015f * r.lift.value; scaleY = scaleX }
        }
    }
}

/**
 * 잡는 자리. [hold]면 꾹 눌러야 잡히고(줄 전체에), 아니면 바로 잡힌다(손잡이).
 * [onHold] = 꾹 눌렀다가 움직이지 않고 뗐을 때(메뉴 열기). [onStep] = 끌지 않는 길: 읽어 주기의 「위로 · 아래로 옮기기」.
 */
fun Modifier.reorderHandle(r: Reorder, key: Any, hold: Boolean = false, enabled: Boolean = true, onHold: (() -> Unit)? = null, onStep: ((by: Int) -> Unit)? = null): Modifier = if (!enabled) this else composed {
    val held by rememberUpdatedState(onHold)
    val step by rememberUpdatedState(onStep)
    pointerInput(r, key, hold) {
        val speed = VelocityTracker()
        var far = 0f
        // 줄이 손가락을 따라 움직이므로 줄 안의 좌표로는 속도가 나오지 않는다 → 움직인 거리를 더해 잰다.
        var sum = 0f
        val start: () -> Unit = { far = 0f; sum = 0f; speed.resetTracking(); r.start(key) }
        val end: () -> Unit = {
            val still = far < viewConfiguration.touchSlop
            r.end(if (still) 0f else speed.calculateVelocity().y)
            if (still) held?.invoke()
        }
        val move: (PointerInputChange, Float) -> Unit = { change, dy -> change.consume(); sum += dy; speed.addPosition(change.uptimeMillis, Offset(0f, sum)); far += abs(dy); r.drag(dy) }
        if (hold) holdAndDrag(start, end, { r.end(0f) }, move)
        else detectDragGestures({ start() }, end, { r.end(0f) }) { c, d -> move(c, d.y) }
    }.then(
        if (onStep == null && onHold == null) Modifier else Modifier.semantics {
            if (onHold != null) onLongClick("메뉴 열기") { held?.invoke(); true }
            if (onStep != null) customActions = listOf(CustomAccessibilityAction("위로 옮기기") { step?.invoke(-1); true }, CustomAccessibilityAction("아래로 옮기기") { step?.invoke(1); true })
        },
    )
}

/**
 * 꾹 눌러 잡고 끌기. 잡은 뒤부터는 이 손가락을 먼저 보는 차례(Initial)에서 혼자 쓴다 —
 * 안쪽의 「누르기」가 손을 뗄 때 함께 눌려, 메뉴를 열거나 옮긴 줄이 그대로 열려 버리는 일을 막는다.
 */
private suspend fun PointerInputScope.holdAndDrag(start: () -> Unit, end: () -> Unit, cancel: () -> Unit, move: (PointerInputChange, Float) -> Unit) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    val id = awaitLongPressOrCancellation(down.id)?.id ?: return@awaitEachGesture
    start()
    var done = false
    try {
        while (!done) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == id } ?: break
            if (change.changedToUpIgnoreConsumed()) { change.consume(); done = true; end() }
            else move(change, change.positionChangeIgnoreConsumed().y)
        }
    } finally { if (!done) cancel() }
}
