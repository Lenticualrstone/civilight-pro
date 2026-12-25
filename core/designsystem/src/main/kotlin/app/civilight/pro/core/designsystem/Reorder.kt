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
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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
    internal var onCancel: ((key: Any) -> Unit)? = null
    internal var haptic: HapticFeedback? = null
    internal var edge = 0f
    /** 목록의 맨 끝을 넘겨 끌 수 있는 만큼(px). */
    internal var spare = 0f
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

    /** 든 것이 목록 밖에 나가 있다([Carrying]): 이웃은 비키지 않고, 목록은 넘어가지 않고, 줄은 제 틈에 앉아 기다린다. */
    var away by mutableStateOf(false)
        private set

    fun moving(key: Any): Boolean = dragging == key || settling == key

    private fun info(key: Any): LazyListItemInfo? = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    /** 든 것이 보이는 자리. 더 넘길 것이 없는 목록의 끝에서는 고무줄처럼 조금만 따라온다. */
    private fun seen(me: LazyListItemInfo): Float {
        val all = list.layoutInfo.visibleItemsInfo
        return if (all.isEmpty()) top else rubberIn(
            top, me.size.toFloat(), if (list.canScrollBackward) null else all.first().offset.toFloat(),
            if (list.canScrollForward) null else all.last().let { it.offset + it.size }.toFloat(), spare,
        )
    }

    /** 그리기 단계에서 읽는다: 자리는 바뀌어도 손가락 아래에 그대로. */
    internal fun shift(key: Any): Float = when (key) {
        dragging -> if (away) 0f else info(key)?.let { seen(it) - it.offset } ?: 0f
        settling -> settle.value
        else -> 0f
    }

    internal fun start(key: Any) {
        val it = info(key) ?: return
        // 아직 내려앉는 중인 줄을 다시 잡으면 보이던 자리에서 이어진다.
        top = it.offset + if (settling == key) settle.value else 0f
        settling = null
        begun = top
        dragging = key
        askedAt = -1
        haptic?.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch { lift.animateTo(1f, tween(if (reduced) 0 else CvMotion.OUT)) }
        auto?.cancel()
        auto = scope.launch { while (true) { withFrameNanos { }; autoScroll() } }
    }

    internal fun drag(by: Float, out: Boolean = false) {
        if (dragging == null) return
        top += by
        if (out != away) {
            away = out
            askedAt = -1
            scope.launch { lift.animateTo(if (out) 0f else 1f, tween(if (reduced) 0 else CvMotion.OUT)) }
        }
        if (!out) swap()
    }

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
        val key = dragging?.takeIf { !away } ?: return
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

    /** 손짓을 빼앗겼다(시스템 손짓 · 접고 펴기 · 읽기 전용이 됨). 순서를 되돌릴 줄 아는 화면이면 모두 원래 자리로, 아니면 놓은 것으로 친다. */
    internal fun cancel() {
        val key = dragging ?: return
        val back = onCancel
        if (back == null) { end(0f); return }
        auto?.cancel()
        back(key)
        // 목록이 원래 순서로 놓인 뒤에, 보이던 자리에서 돌아간다. 그 사이 다시 잡으면 그만둔다([start]가 [auto]를 거둔다).
        auto = scope.launch { repeat(2) { withFrameNanos { } }; end(0f, taken = true) }
    }

    /** [taken] = 목록 밖에서 받아 갔거나 이미 되돌렸다: 순서는 저장하지 않는다. */
    internal fun end(velocity: Float, taken: Boolean = false) {
        val key = dragging ?: return
        auto?.cancel()
        val from = shift(key)
        settling = key
        dragging = null
        away = false
        if (!taken) onDrop(key)
        haptic?.performHapticFeedback(HapticFeedbackType.GestureEnd)
        scope.launch { lift.animateTo(0f, tween(if (reduced) 0 else CvMotion.IN)) }
        scope.launch {
            settle.snapTo(from)
            if (!reduced && abs(from) > 0.5f) settle.animateTo(0f, CvMotion.drop(0.5f), initialVelocity = velocity) else settle.snapTo(0f)
            if (settling == key) settling = null
            landed = key; landings++
        }
    }
}

/** 길이 [size]인 것의 위 끝 [top]을 [start]–[end] 안에 둔다. null인 쪽은 아직 더 넘어가므로 막지 않는다. */
internal fun rubberIn(top: Float, size: Float, start: Float?, end: Float?, spare: Float): Float {
    val min = start ?: Float.NEGATIVE_INFINITY
    return rubber(top, min, maxOf(min, (end ?: Float.POSITIVE_INFINITY) - size), spare)
}

/** 옮기던 것을 목록 밖으로 데리고 나가는 손(펼친 화면에서 사이드바의 장으로 끌기). 좌표는 모두 창 기준 px. */
interface Carrying {
    /** 끌기가 시작됐다. 잡은 줄은 [key]. */
    fun begin(key: Any, at: Offset)
    /** 손가락이 [at]으로 왔다([by] = 잡은 곳에서 온 거리). true면 목록 밖 — [Reorder.away]. */
    fun follow(at: Offset, by: Offset): Boolean
    /** 놓았다(취소면 [velocity]가 null). true면 받아 갔다: 목록은 순서를 저장하지 않는다. */
    fun release(velocity: Offset?): Boolean
}

/**
 * [onMove]는 옮긴 뒤 순서가 정말 바뀌었으면 true. 옮길 수 없는 줄(제목 등)을 가리키면 false.
 * [onCancel] = 놓지 않고 손짓을 빼앗겼을 때 옮기던 순서를 저장하지 않고 버린다. 주지 않으면 [onDrop]으로 친다.
 */
@Composable
fun rememberReorder(list: LazyListState, onMove: (from: Any, to: Any) -> Boolean, onDrop: (key: Any) -> Unit, onCancel: ((key: Any) -> Unit)? = null): Reorder {
    val scope = rememberCoroutineScope()
    val move by rememberUpdatedState(onMove)
    val drop by rememberUpdatedState(onDrop)
    val r = remember(list) { Reorder(list, scope).also { x -> x.onMove = { a, b -> move(a, b) }; x.onDrop = { drop(it) } } }
    r.onCancel = onCancel
    r.haptic = LocalHapticFeedback.current
    r.edge = with(LocalDensity.current) { 72.dp.toPx() }
    r.spare = with(LocalDensity.current) { 20.dp.toPx() }
    r.reduced = Cv.reducedMotion

    return r
}

/** 옮길 수 있는 줄. 들린 동안 떠오르고, 이웃은 부드럽게 비켜난다. [shape] = 떠오른 것의 그림자 모양. [still] = 줄의 높이가 스스로 접히고 펴지는 중이라 이웃을 바로 놓는다. */
@Composable
fun LazyItemScope.reorderItem(r: Reorder, key: Any, shape: Shape = RectangleShape, still: Boolean = false): Modifier {
    val moving = r.moving(key)
    val base = if (moving) Modifier.zIndex(1f) else if (r.reduced || still) Modifier else Modifier.animateItem(fadeInSpec = tween(CvMotion.IN), placementSpec = CvMotion.normal(), fadeOutSpec = tween(CvMotion.OUT))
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
 * [hold]라도 마우스는 누른 채 움직이면 바로 잡힌다. [onHold] = 꾹 눌렀다가 움직이지 않고 뗐을 때(메뉴 열기).
 * [onPull]을 주면 [onHold]는 꾹 누른 그 순간 불리고, 떼지 않고 [PULL] 넘게 끌면(또는 손짓이 취소되면) [onPull]이 불린다 — 연 메뉴를 접고 옮기기로 이어 간다.
 * [onStep] = 끌지 않는 길: 읽어 주기의 「위로 · 아래로 옮기기」. [carry] = 목록 밖으로도 끌 때.
 */
fun Modifier.reorderHandle(
    r: Reorder, key: Any, hold: Boolean = false, enabled: Boolean = true, onHold: (() -> Unit)? = null, onStep: ((by: Int) -> Unit)? = null,
    onPull: (() -> Unit)? = null, carry: Carrying? = null,
): Modifier = if (!enabled) this else composed {
    val held by rememberUpdatedState(onHold)
    val step by rememberUpdatedState(onStep)
    val pull by rememberUpdatedState(onPull)
    val out by rememberUpdatedState(carry)
    val spot = remember { arrayOfNulls<LayoutCoordinates>(1) }
    (if (carry == null) Modifier else Modifier.onPlaced { spot[0] = it }).pointerInput(r, key, hold) {
        val speed = VelocityTracker()
        val grip = Grip()
        fun window(p: Offset): Offset = spot[0]?.takeIf { it.isAttached }?.localToWindow(p) ?: Offset.Zero
        val start: (Offset, Boolean) -> Unit = { at, mouse ->
            grip.take(sure = mouse || pull == null)
            speed.resetTracking()
            r.start(key)
            if (grip.pulled) out?.begin(key, window(at)) else held?.invoke()
        }
        val end: () -> Unit = {
            val still = if (pull == null) grip.far < viewConfiguration.touchSlop else !grip.pulled
            val v = if (still) Velocity.Zero else speed.calculateVelocity()
            r.end(v.y, taken = grip.pulled && out?.release(Offset(v.x, v.y)) == true)
            if (still && pull == null) held?.invoke()
        }
        val cancel: () -> Unit = { if (grip.pulled) out?.release(null) else pull?.invoke(); r.cancel() }
        val move: (PointerInputChange, Offset) -> Unit = { c, d ->
            // 줄이 손가락을 따라 움직이므로 줄 안의 좌표로는 속도가 나오지 않는다 → 움직인 거리를 더해 잰다.
            val now = window(c.position)
            c.consume()
            if (grip.move(d, PULL.toPx())) { pull?.invoke(); out?.begin(key, now) }
            speed.addPosition(c.uptimeMillis, grip.gone)
            r.drag(d.y, out = grip.pulled && out?.follow(now, grip.gone) == true)
        }
        if (hold) holdAndDrag(start, end, cancel, move)
        else detectDragGestures({ start(it, false) }, end, cancel, move)
    }.then(
        if (onStep == null && onHold == null) Modifier else Modifier.semantics {
            if (onHold != null) onLongClick("메뉴 열기") { held?.invoke(); true }
            if (onStep != null) customActions = listOf(CustomAccessibilityAction("위로 옮기기") { step?.invoke(-1); true }, CustomAccessibilityAction("아래로 옮기기") { step?.invoke(1); true })
        },
    )
}

/** 꾹 눌러 연 메뉴를 접고 옮기기로 넘어가는 거리 · 마우스가 줄을 집어 드는 거리. */
private val PULL = 8.dp
private val PICK = 4.dp

/** 한 번 잡은 손이 온 거리와, 정말 끌기 시작했는지([pulled]). 떨리는 손은 끌기로 보지 않으려고 움직인 길이가 아니라 떨어진 거리로 가린다. */
internal class Grip {
    var pulled = false; private set
    var gone = Offset.Zero; private set
    /** 위아래로 움직인 길이. */
    var far = 0f; private set

    /** [sure] = 잡자마자 끌기(손잡이 · 마우스). */
    fun take(sure: Boolean) { pulled = sure; gone = Offset.Zero; far = 0f }

    /** 막 끌기가 된 그 한 번만 true. */
    fun move(by: Offset, slop: Float): Boolean {
        gone += by
        far += abs(by.y)
        if (pulled || gone.getDistance() <= slop) return false
        pulled = true
        return true
    }
}

/**
 * 꾹 눌러(마우스는 [PICK] 움직이면 바로) 잡고 끌기. 잡은 뒤부터는 이 손가락을 먼저 보는 차례(Initial)에서 혼자 쓴다 —
 * 안쪽의 「누르기」가 손을 뗄 때 함께 눌려, 메뉴를 열거나 옮긴 줄이 그대로 열려 버리는 일을 막는다.
 */
private suspend fun PointerInputScope.holdAndDrag(start: (Offset, Boolean) -> Unit, end: () -> Unit, cancel: () -> Unit, move: (PointerInputChange, Offset) -> Unit) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    val mouse = down.type == PointerType.Mouse
    val held = (if (!mouse) awaitLongPressOrCancellation(down.id) else if (currentEvent.buttons.isPrimaryPressed) awaitPick(down) else null) ?: return@awaitEachGesture
    start(held.position, mouse)
    carryOn(held.id, end, cancel, move)
}

/** 잡은 손가락을 떼거나 빼앗길 때까지 따라간다. 시스템이 손짓을 끊으면 이미 받아 간 채로 떨어진다 — 놓은 것이 아니라 그만둔 것이다. */
internal suspend fun AwaitPointerEventScope.carryOn(id: PointerId, end: () -> Unit, cancel: () -> Unit, move: (PointerInputChange, Offset) -> Unit) {
    var done = false
    try {
        while (!done) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == id } ?: break
            if (!change.changedToUpIgnoreConsumed()) move(change, change.positionChangeIgnoreConsumed())
            else if (change.isConsumed) break
            else { change.consume(); done = true; end() }
        }
    } finally { if (!done) cancel() }
}

/** 마우스로 누른 채 [PICK] 넘게 움직인 그때. 그 전에 떼거나 안쪽(글 고르기 등)이 가져가면 null — 누르기는 그대로 누르기로 남는다. */
private suspend fun AwaitPointerEventScope.awaitPick(down: PointerInputChange): PointerInputChange? {
    while (true) {
        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return null
        if (!c.pressed || c.isConsumed) return null
        if ((c.position - down.position).getDistance() > PICK.toPx()) return c
    }
}
