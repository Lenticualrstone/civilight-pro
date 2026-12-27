package app.civilight.pro.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvFlyer
import app.civilight.pro.core.designsystem.CvRow

/** 메모를 끌어 놓을 수 있는 사이드바의 줄. 사이드바가 [dropSeat]의 열쇠로 쓴다. */
enum class GivePlace { Manuscript, Wiki }

/**
 * 메모를 드는 손. 꾹 누르면 줄의 사본이 작은 종이로 떠 손가락을 따라다니고, 놓으면 바로 사라진다. 놓을 자리에 놓았으면 그 줄에 빛이 한 번 돈다.
 * 메모의 줄은 목록에 그대로 남는다.
 */
@Stable
class NoteHand internal constructor(private val seats: DropSeats) {
    /** 손가락에 매달린 종이 한 장. [row] = 떠나온 줄의 네모, [at] = 창에서 종이의 왼쪽 위. */
    internal class Paper(val id: String, val title: String, val desc: String, val row: Rect, at: Offset) {
        var at by mutableStateOf(at)
    }

    /** 손가락이 들고 있는 종이. 다른 손가락은 그동안 아무것도 들지 못한다. */
    internal var paper by mutableStateOf<Paper?>(null); private set
    private val rows = HashMap<String, LayoutCoordinates>()
    private var finger = Offset.Zero
    /** 지금 놓을 수 있다(자리가 밝다). */
    private var open = false

    internal var refusal: () -> String? = { null }
    internal var onRefuse: (String) -> Unit = {}
    internal var onGive: (String, GivePlace) -> Unit = { _, _ -> }
    internal var haptic: HapticFeedback? = null
    internal var density = Density(1f)
    /** 창에서 줄과 놓을 자리의 네모. 화면에 없으면 null. */
    internal var rowAt: (String) -> Rect? = { id -> rows[id]?.takeIf { it.isAttached }?.let { Rect(it.positionInWindow(), Size(it.size.width.toFloat(), it.size.height.toFloat())) } }
    internal var seatAt: (GivePlace) -> Rect? = { seats.rect(it) }

    /** 종이가 떠난 줄은 옅다. */
    internal fun paleness(id: String): Float = if (paper?.id == id) 0.4f else 1f
    internal fun place(id: String, at: LayoutCoordinates) { rows[id] = at }

    /** 창의 [p]에 있는 자리. 사이드바의 폭 안이면 줄의 높이만 본다. */
    private fun under(p: Offset): GivePlace? = GivePlace.entries.firstOrNull { k -> seatAt(k)?.let { p.x >= 0f && p.x < it.right && p.y >= it.top && p.y < it.bottom } == true }
    private fun light(on: Boolean) { open = on; seats.faint = if (on) GivePlace.entries.toSet() else emptySet(); if (!on) seats.hover(null) }
    /** 종이의 높이(px). 글자를 크게 하면 줄만큼 높아 글이 잘리지 않는다. */
    internal fun tall(row: Rect): Float = maxOf(row.height, with(density) { PaperH.toPx() })
    /** 손가락에 매달린 종이의 왼쪽 위. */
    private fun hang(at: Offset): Offset = with(density) { Offset(at.x + 16.dp.toPx(), at.y + 12.dp.toPx()) }

    /** 줄에서 종이를 든다. 들 수 없으면 null. */
    internal fun start(id: String, title: String, desc: String, at: Offset): Paper? {
        if (paper != null) return null
        val p = Paper(id, title, desc, rowAt(id) ?: return null, hang(at))
        paper = p
        light(refusal() == null)
        haptic?.performHapticFeedback(HapticFeedbackType.LongPress)
        drag(p, at)
        return p
    }

    internal fun drag(p: Paper, at: Offset) {
        if (paper !== p) return
        finger = at
        p.at = hang(at)
        val now = if (open) under(at) else null
        if (now == seats.over) return
        seats.hover(now)
        if (now != null) haptic?.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    /** [velocity] = 놓을 때의 속도(px/초). 세게 놓을수록 줄의 빛이 밝다. */
    internal fun drop(p: Paper, velocity: Offset) {
        if (paper !== p) return
        paper = null
        val to = under(finger)
        val no = refusal()
        light(false)
        if (to == null) return
        if (no != null) { onRefuse(no); return }
        haptic?.performHapticFeedback(HapticFeedbackType.GestureEnd)
        seats.land(to, finger, (0.55f + velocity.getDistance() / density.density / 2400f).coerceAtMost(1f))
        onGive(p.id, to)
    }

    internal fun cancel(p: Paper? = paper) {
        if (p == null || paper !== p) return
        paper = null
        light(false)
    }

    internal companion object {
        val PaperW = 208.dp
        val PaperH = 64.dp
    }
}

/**
 * [refusal] = 지금 놓을 수 없는 까닭(없으면 null). 있으면 자리가 밝아지지 않고, 놓으면 [onRefuse]로 까닭을 알린다.
 * [onGive] = 놓는 순간 한 번(메모 id, 자리).
 */
@Composable
fun rememberNoteHand(refusal: () -> String?, onRefuse: (String) -> Unit, onGive: (String, GivePlace) -> Unit): NoteHand {
    val seats = LocalDropSeats.current
    val no by rememberUpdatedState(refusal)
    val refuse by rememberUpdatedState(onRefuse)
    val go by rememberUpdatedState(onGive)
    val hand = remember(seats) { NoteHand(seats).also { h -> h.refusal = { no() }; h.onRefuse = { refuse(it) }; h.onGive = { id, to -> go(id, to) } } }
    hand.haptic = LocalHapticFeedback.current
    hand.density = LocalDensity.current
    DisposableEffect(hand) { onDispose { hand.cancel() } }
    Flying(hand)
    return hand
}

/** 메모의 줄: 꾹 눌러 끌면(마우스는 누른 채 움직이면) 종이가 떠오르고, 움직이지 않고 떼면 [onHold](메뉴). [CvRow]의 modifier에 단다. */
fun Modifier.giveRow(hand: NoteHand, id: String, title: String, desc: String, onHold: () -> Unit): Modifier = composed {
    val hold by rememberUpdatedState(onHold)
    val name by rememberUpdatedState(title)
    val under by rememberUpdatedState(desc)
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    onPlaced { at[0] = it; hand.place(id, it) }
        .graphicsLayer { alpha = hand.paleness(id) }
        .semantics { onLongClick("메뉴") { hold(); true } }
        .pointerInput(hand, id) {
            val speed = VelocityTracker()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val grab = awaitGrab(down) ?: return@awaitEachGesture
                val me = at[0]?.takeIf { it.isAttached } ?: return@awaitEachGesture
                val from = me.localToWindow(down.position)
                val slop = if (down.type == PointerType.Mouse) PICK.toPx() else viewConfiguration.touchSlop
                var far = down.type == PointerType.Mouse && (grab.position - down.position).getDistance() > slop
                speed.resetTracking()
                val paper = hand.start(id, name, under, me.localToWindow(grab.position)) ?: return@awaitEachGesture
                var done = false
                try {
                    // 잡은 뒤부터는 이 손가락을 먼저 보는 차례에서 혼자 쓴다 — 손을 뗄 때 줄이 함께 눌리지 않게.
                    while (!done) {
                        val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == grab.id } ?: break
                        // 시스템이 손짓을 끊으면 이미 받아 간 채로 떨어진다: 보내지 않는다.
                        if (c.isConsumed && c.changedToUpIgnoreConsumed()) break
                        c.consume()
                        if (!me.isAttached) break
                        val p = me.localToWindow(c.position)
                        if (c.changedToUpIgnoreConsumed()) {
                            done = true
                            if (far) hand.drop(paper, speed.calculateVelocity().let { Offset(it.x, it.y) }) else { hand.cancel(paper); hold() }
                        } else {
                            if ((p - from).getDistance() > slop) far = true
                            speed.addPosition(c.uptimeMillis, p)
                            hand.drag(paper, p)
                        }
                    }
                } finally { if (!done) hand.cancel(paper) }
            }
        }
}

/** 손가락은 꾹 눌러야 든다. 마우스는 누른 채 [PICK] 움직이면 바로 들고, 가만히 누르고 있으면 손가락처럼 꾹 누른 것. */
private suspend fun AwaitPointerEventScope.awaitGrab(down: PointerInputChange): PointerInputChange? {
    if (down.type != PointerType.Mouse) return awaitLongPressOrCancellation(down.id)
    if (!currentEvent.buttons.isPrimaryPressed) return null
    var last: PointerInputChange? = down
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        do {
            last = awaitPointerEvent().changes.firstOrNull { it.id == down.id && it.pressed && !it.isConsumed }
        } while (last?.let { (it.position - down.position).getDistance() <= PICK.toPx() } == true)
    }
    return last
}

private val PICK = 4.dp

/** 손가락을 따라다니는 종이. 글은 한 번만 재고, 자리는 그리는 단계에서만 바뀐다. */
@Composable
private fun Flying(hand: NoteHand) {
    val p = hand.paper ?: return
    val c = Cv.colors
    CvFlyer {
        val h = with(LocalDensity.current) { hand.tall(p.row).toDp() }
        Box(
            Modifier.graphicsLayer {
                translationX = p.at.x; translationY = p.at.y
                shadowElevation = 12.dp.toPx()
                shape = RoundedCornerShape(16.dp)
                clip = true
            }.size(NoteHand.PaperW, h).background(c.menu),
        ) { CvRow(p.title, Modifier.width(NoteHand.PaperW), desc = p.desc, bleed = false) }
    }
}
