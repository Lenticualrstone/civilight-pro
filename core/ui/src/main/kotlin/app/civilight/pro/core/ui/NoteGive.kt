package app.civilight.pro.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvFlyer
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.CvRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** 메모를 끌어 놓을 수 있는 사이드바의 줄. 사이드바가 [dropSeat]의 열쇠로 쓴다. */
enum class GivePlace { Manuscript, Wiki }

/**
 * 메모를 드는 손. 꾹 누르면 줄의 사본이 작은 종이로 떠올라 손가락을 따라다니고, 놓을 자리에 놓으면 그 줄로 빨려 들고, 밖에 놓으면 제 줄로 돌아간다.
 * 메모의 줄은 목록에 그대로 남는다. 메뉴로 보낼 때([send])와 되돌릴 때([back])도 같은 종이가 같은 길을 오간다.
 */
@Stable
class NoteHand internal constructor(private val seats: DropSeats, private val scope: CoroutineScope) {
    /** 날아다니는 종이 한 장. 보이는 자리 = 줄([from])과 갈 곳([end]) 사이를 [grow]만큼 + 아직 남은 어긋남([slip]). */
    internal class Paper(val id: String, val title: String, val desc: String, var from: Rect, grow: Float = 0f, small: Float = 0f, ink: Float = 1f) {
        /** 줄의 크기 0 → 작은 종이 1. */
        val grow = Animatable(grow)
        /** 제 크기 0 → 놓을 자리로 빨려 드는 크기 1. */
        val small = Animatable(small)
        val ink = Animatable(ink)
        var end by mutableStateOf(from.topLeft)
        /** 갈 곳이 도중에 바뀌었을 때 보이던 자리와의 차이. 풀리면서 새 길에 붙는다. */
        var slip by mutableStateOf(Animatable(Offset.Zero, Offset.VectorConverter)); private set
        var land: (() -> Unit)? = null
        fun at(): Offset = lerp(from.topLeft, end, grow.value) + slip.value

        /** 길을 바꾸되([change]) 보이던 자리는 그대로. */
        fun turn(change: () -> Unit) {
            val was = at()
            change()
            slip = Animatable(was - lerp(from.topLeft, end, grow.value), Offset.VectorConverter)
        }
    }

    internal var paper by mutableStateOf<Paper?>(null); private set
    /** 손가락이 들고 있는 종이. 다른 손가락은 그동안 아무것도 들지 못한다. */
    private var holding: Paper? = null
    /** 종이가 떠난 줄은 옅다. */
    private var pale by mutableStateOf<String?>(null)
    private val rows = HashMap<String, LayoutCoordinates>()
    private var job: Job? = null
    private var finger = Offset.Zero
    /** 지금 놓을 수 있다(자리가 밝다). */
    private var open = false

    internal var refusal: () -> String? = { null }
    internal var onRefuse: (String) -> Unit = {}
    internal var onGive: (String, GivePlace) -> Unit = { _, _ -> }
    internal var haptic: HapticFeedback? = null
    internal var reduced = false
    internal var density = Density(1f)
    /** 창에서 줄과 놓을 자리의 네모. 화면에 없으면 null. */
    internal var rowAt: (String) -> Rect? = { id -> rows[id]?.takeIf { it.isAttached }?.let { Rect(it.positionInWindow(), Size(it.size.width.toFloat(), it.size.height.toFloat())) } }
    internal var seatAt: (GivePlace) -> Rect? = { seats.rect(it) }

    internal fun paleness(id: String): Float = if (pale == id) 0.4f else 1f
    internal fun place(id: String, at: LayoutCoordinates) { rows[id] = at }

    /** 줄의 네모(고르거나 누른 면과 같은 크기: 좌우 12 밖까지). */
    private fun rowBox(id: String): Rect? = rowAt(id)?.let { r -> val out = with(density) { 12.dp.toPx() }; Rect(r.left - out, r.top, r.right + out, r.bottom) }
    /** 창의 [p]에 있는 자리. 사이드바의 폭 안이면 줄의 높이만 본다. */
    private fun under(p: Offset): GivePlace? = GivePlace.entries.firstOrNull { k -> seatAt(k)?.let { p.x >= 0f && p.x < it.right && p.y >= it.top && p.y < it.bottom } == true }
    private fun light(on: Boolean) { open = on; seats.faint = if (on) GivePlace.entries.toSet() else emptySet(); if (!on) seats.hover(null) }
    private fun door(place: GivePlace, p: Paper): Offset? = seatAt(place)?.center?.let { c -> with(density) { Offset(c.x - PaperW.toPx() * SMALL / 2, c.y - tall(p.from) * SMALL / 2) } }
    /** 작은 종이의 높이(px). 글자를 크게 하면 줄만큼 높아 글이 잘리지 않는다. */
    internal fun tall(row: Rect): Float = maxOf(row.height, with(density) { PaperH.toPx() })
    private fun <T> spec(threshold: T? = null): AnimationSpec<T> = if (reduced) snap() else CvMotion.normal(threshold)

    /** 날던 것을 그 자리에서 마친다. 보내던 것은 닿은 것으로 친다. */
    private fun settle() { job?.cancel(); job = null; paper?.arrive(); paper = null; pale = null }
    private fun Paper.arrive() { land?.let { land = null; it() } }

    /** 줄에서 종이를 든다. 아직 날고 있던 그 메모의 종이면 보이던 자리에서 이어 든다. 들 수 없으면 null. */
    internal fun start(id: String, title: String, desc: String, at: Offset): Paper? {
        val box = rowBox(id) ?: return null
        if (holding != null) return null
        val p = paper?.takeIf { it.id == id }?.also { it.arrive() } ?: run { settle(); Paper(id, title, desc, box) }
        paper = p; pale = id; holding = p
        light(refusal() == null)
        haptic?.performHapticFeedback(HapticFeedbackType.LongPress)
        job?.cancel()
        p.turn { p.from = box; p.end = hang(at) }
        drag(p, at)
        job = scope.launch { shape(p, grow = 1f) }
        return p
    }

    /** 손가락에 매달린 종이의 왼쪽 위. */
    private fun hang(at: Offset): Offset = with(density) { Offset(at.x + 16.dp.toPx(), at.y + 12.dp.toPx()) }

    internal fun drag(p: Paper, at: Offset) {
        if (holding !== p) return
        finger = at
        p.end = hang(at)
        val now = if (open) under(at) else null
        if (now == seats.over) return
        seats.hover(now)
        if (now != null) haptic?.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    internal fun drop(p: Paper, velocity: Offset) {
        if (holding !== p) return
        holding = null
        val to = under(finger)
        val no = refusal()
        light(false)
        if (to == null || no != null) { home(p, velocity); if (to != null && no != null) onRefuse(no); return }
        val at = finger
        val power = (0.55f + velocity.getDistance() / density.density / 2400f).coerceAtMost(1f)
        fly(p, to, velocity) { seats.land(to, at, power) }
        onGive(p.id, to)
    }

    internal fun cancel(p: Paper? = holding) {
        if (p == null || holding !== p) return
        holding = null
        light(false)
        home(p, Offset.Zero)
    }

    /** 메뉴로 보냈을 때: 줄에서 종이가 떠올라 [place]로 들어간다. 줄이나 자리가 화면에 없으면 아무것도 날지 않는다. */
    fun send(id: String, title: String, desc: String, place: GivePlace) {
        val box = rowBox(id) ?: return
        val p = Paper(id, title, desc, box)
        p.end = door(place, p) ?: return
        if (reduced || holding != null) return
        settle()
        paper = p
        fly(p, place, Offset.Zero) {}
    }

    /** 되돌렸을 때: 보낸 사본이 [place]에서 메모의 줄로 돌아온다. 아직 가는 중이었으면 그 자리에서 돌아선다. */
    fun back(id: String, title: String, desc: String, place: GivePlace) {
        if (reduced || holding != null) return
        val going = paper?.takeIf { it.id == id }
        val p = going ?: Paper(id, title, desc, rowBox(id) ?: return, grow = 1f, small = 1f, ink = 0f).also { it.end = door(place, it) ?: return; settle() }
        p.land = null
        paper = p; pale = id
        home(p, Offset.Zero)
    }

    private fun fly(p: Paper, place: GivePlace, velocity: Offset, landed: () -> Unit) {
        val door = door(place, p) ?: p.end
        pale = null
        p.land = { haptic?.performHapticFeedback(HapticFeedbackType.GestureEnd); landed() }
        job?.cancel()
        job = scope.launch {
            val near = with(density) { 14.dp.toPx() }
            val end = Animatable(p.end, Offset.VectorConverter)
            val moves = launch {
                launch { shape(p, grow = 1f, small = 1f) }
                end.animateTo(door, spec(Offset(0.5f, 0.5f)), velocity) { p.end = value }
            }
            while (moves.isActive && (p.at() - door).getDistance() > near) withFrameNanos {}
            p.arrive()
            p.ink.animateTo(0f, CvMotion.vanish())
            moves.cancel()
            done(p)
        }
    }

    private fun home(p: Paper, velocity: Offset) {
        job?.cancel()
        // 그 사이 목록이 바뀌었으면 줄의 지금 자리로.
        p.turn { p.from = rowBox(p.id) ?: p.from }
        val way = p.end - p.from.topLeft
        val far = way.getDistanceSquared()
        job = scope.launch {
            shape(p, grow = 0f, speed = if (far < 1f || reduced) 0f else (velocity.x * way.x + velocity.y * way.y) / far)
            done(p)
        }
    }

    /** 종이의 모습을 한꺼번에. 어디서 이어받았든 짙어지고 어긋남이 풀린다. */
    private suspend fun shape(p: Paper, grow: Float, small: Float = 0f, speed: Float = 0f) = coroutineScope {
        launch { p.slip.animateTo(Offset.Zero, spec(Offset(0.5f, 0.5f))) }
        launch { p.small.animateTo(small, spec()) }
        launch { p.ink.animateTo(1f, CvMotion.quick()) }
        p.grow.animateTo(grow, spec(), speed)
    }

    private fun done(p: Paper) { if (paper === p) { paper = null; pale = null } }

    internal companion object {
        val PaperW = 208.dp
        val PaperH = 64.dp
        const val SMALL = 0.4f
    }
}

/**
 * [refusal] = 지금 놓을 수 없는 까닭(없으면 null). 있으면 자리가 밝아지지 않고, 놓으면 제 줄로 돌아가며 [onRefuse]로 까닭을 알린다.
 * [onGive] = 놓는 순간 한 번(메모 id, 자리). 종이가 닿기를 기다리지 않는다.
 */
@Composable
fun rememberNoteHand(refusal: () -> String?, onRefuse: (String) -> Unit, onGive: (String, GivePlace) -> Unit): NoteHand {
    val seats = LocalDropSeats.current
    val scope = rememberCoroutineScope()
    val no by rememberUpdatedState(refusal)
    val refuse by rememberUpdatedState(onRefuse)
    val go by rememberUpdatedState(onGive)
    val hand = remember(seats, scope) { NoteHand(seats, scope).also { h -> h.refusal = { no() }; h.onRefuse = { refuse(it) }; h.onGive = { id, to -> go(id, to) } } }
    hand.haptic = LocalHapticFeedback.current
    hand.density = LocalDensity.current
    hand.reduced = Cv.reducedMotion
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
                        // 시스템이 손짓을 끊으면 이미 받아 간 채로 떨어진다: 보내지 않고 온 자리로.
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

/** 떠다니는 종이. 글은 한 번만 재고, 자리 · 크기 · 그림자는 그리는 단계에서만 바뀐다. */
@Composable
private fun Flying(hand: NoteHand) {
    val p = hand.paper ?: return
    val c = Cv.colors
    CvFlyer {
        val d = LocalDensity.current
        val w = with(d) { p.from.width.toDp() }.coerceAtLeast(NoteHand.PaperW)
        val h = with(d) { hand.tall(p.from).toDp() }
        Box(
            Modifier.graphicsLayer {
                val g = p.grow.value
                val at = p.at()
                val s = 1f - (1f - NoteHand.SMALL) * p.small.value
                translationX = at.x; translationY = at.y
                scaleX = s; scaleY = s
                transformOrigin = TransformOrigin(0f, 0f)
                alpha = p.ink.value.coerceIn(0f, 1f)
                shadowElevation = 12.dp.toPx() * g.coerceIn(0f, 1f)
                shape = PaperShape(mix(p.from.width, NoteHand.PaperW.toPx(), g), mix(p.from.height, hand.tall(p.from), g), 16.dp.toPx())
                clip = true
            }.size(w, h).background(c.menu),
        ) { CvRow(p.title, Modifier.width(NoteHand.PaperW), desc = p.desc, bleed = false) }
    }
}

private fun mix(a: Float, b: Float, t: Float): Float = (a + (b - a) * t).coerceAtLeast(0f)

/** 놓인 크기와 상관없이 왼쪽 위에서부터 [w] × [h]인 둥근 네모. */
private data class PaperShape(val w: Float, val h: Float, val r: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Rounded(RoundRect(0f, 0f, w, h, CornerRadius(r)))
}
