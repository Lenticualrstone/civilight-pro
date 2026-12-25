package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Carrying
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvFlyer
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.ui.DropSeats
import app.civilight.pro.core.ui.LocalDropSeats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 장의 줄에 닿으면 든 것을 받는다. 사이드바에서는 손가락 오른쪽 아래에 매달려 장 이름을 가리지 않는다. */
private val CARD = 208.dp
private val PadX = 12.dp
private val PadY = 8.dp
private val HangX = 28.dp
private val HangY = 24.dp

/** 작은 카드가 되는가: 사이드바에 들었거나 왼쪽으로 64 넘게 왔을 때. 한 번 되면 40까지 돌아와야 풀린다(가장자리에서 떨지 않게). */
internal fun nearSide(was: Boolean, side: Boolean, goneX: Float): Boolean = side || goneX < if (was) -40f else -64f

/** 손가락 [at]이 가리키는 자리. 사이드바의 폭 안이면 줄의 높이만 본다. */
internal fun seatAt(at: Offset, seats: Map<Any, Rect>): Any? = seats.entries.firstOrNull { (_, r) -> at.x < r.right && at.y >= r.top && at.y < r.bottom }?.key

/** 놓을 때의 세기(테두리 빛). [speed] = 초당 dp. */
internal fun landPower(speed: Float): Float = (0.55f + speed / 2400f).coerceAtMost(1f)

/**
 * 블록을 사이드바의 다른 장으로 끌기(펼친 화면). 원고 안에서 비켜 주기는 [Reorder]가 하고, 여기는 왼쪽으로 가면 작은 카드가 되는 사본만 맡는다.
 * 사본의 자리 = 제자리(줄 또는 손)와 카드 자리 사이를 [q]만큼 + 아직 남은 어긋남([slip]). 가는 곳이 도중에 바뀌어도 보이던 데서 이어진다.
 */
@Stable
internal class Carry(private val seats: DropSeats, private val flights: Flights, private val scope: CoroutineScope) : Carrying {
    enum class Phase { Held, Home, Gone }

    /** 나르는 블록. [wide] = 온 블록의 폭(px). */
    inner class Load(val line: Line, val wide: Float, val row: Offset, q: Float = 0f, s: Float = 1f, ink: Float = 1f, /** 되돌아오는 동안 줄의 짙기. */ val ghost: Float = 0.4f) {
        val q = Animatable(q)
        val s = Animatable(s)
        val ink = Animatable(ink)
        val slip = Animatable(Offset.Zero, Offset.VectorConverter)
        /** 온 블록과 카드의 크기(안 여백 포함). */
        var full by mutableStateOf(IntSize.Zero)
        var card by mutableStateOf(IntSize.Zero)
        var phase by mutableStateOf(Phase.Held)
        var seat: Any? = null
        var jobs: Job? = null
        /** 닿으면 한 번 부를 것. 도중에 다른 것을 잡아도 빠뜨리지 않는다. */
        private var landing: (() -> Unit)? = null
        fun land() { landing?.let { landing = null; it() } }
        val id: String get() = line.block.id

        fun size(): Size = lerp(Size(full.width.toFloat(), full.height.toFloat()), Size(card.width.toFloat(), card.height.toFloat()), this.q.value.coerceIn(0f, 1.05f))

        /** 어긋남을 뺀 자리(왼쪽 위, 안 여백 포함). */
        private fun goal(): Offset = with(density) {
            val pad = Offset(PadX.toPx(), PadY.toPx())
            when (phase) {
                Phase.Held -> lerp(Offset(row.x, finger.y - grab.y) - pad, Offset(finger.x + HangX.toPx(), finger.y + HangY.toPx()) - pad, q.value)
                Phase.Home -> (flights.of(id)?.corner() ?: row) - pad
                Phase.Gone -> { val c = seat?.let(seats::rect)?.center ?: finger; size().let { Offset(c.x - it.width / 2, c.y - it.height / 2) } }
            }
        }
        fun at(): Offset = goal() + slip.value

        /** 보이던 자리에서 [next]로 이어 간다. */
        fun turn(next: Phase, velocity: Offset = Offset.Zero, then: () -> Unit = {}) {
            val was = at()
            jobs?.cancel()
            phase = next
            landing = then
            jobs = scope.launch {
                slip.snapTo(was - goal())
                launch { q.animateTo(if (next == Phase.Gone) 1f else 0f, spec(0.001f)) }
                launch { s.animateTo(if (next == Phase.Gone) SMALL else 1f, spec(0.001f)) }
                val way = launch { slip.animateTo(Offset.Zero, spec(Offset(0.5f, 0.5f)), velocity) }
                val near = with(density) { 14.dp.toPx() }
                while (way.isActive && (slip.value.getDistance() > near || next == Phase.Gone && q.value < 0.9f)) withFrameNanos { }
                if (next == Phase.Gone) { land(); if (!calm) ink.animateTo(0f, CvMotion.vanish()) } else { way.join(); while (q.isRunning) withFrameNanos { }; land() }
                way.cancel()
                clear(this@Load)
            }
        }
    }

    var load by mutableStateOf<Load?>(null)
        private set
    internal var density = Density(1f)
    internal var calm = false
    internal var haptic: HapticFeedback? = null
    /** 놓을 수 있는 자리, 블록의 줄, 옮기기(놓은 자리의 열쇠; 옮기지 못했으면 false), 사이드바에 들어설 때. */
    internal var takes: (Any) -> Boolean = { false }
    internal var lineOf: (String) -> Line? = { null }
    internal var give: (String, Any) -> Boolean = { _, _ -> false }
    internal var leave: () -> Unit = {}

    private var finger by mutableStateOf(Offset.Zero)
    private var grab = Offset.Zero
    private var held: String? = null
    private var from = Offset.Zero
    private var near = false
    /** 다른 장으로 보낸 블록: 줄은 접혀 사라질 때까지 옅은 채로. */
    private var given by mutableStateOf<String?>(null)
    /** 되돌려 곧 돌아올 블록: 카드가 닿기 전에는 줄이 보이지 않는다. */
    private var awaited by mutableStateOf<String?>(null)
    /** 사이드바 위에 있다. */
    var side by mutableStateOf(false)
        private set

    private fun <T> spec(threshold: T): AnimationSpec<T> = if (calm) snap() else CvMotion.normal(threshold)

    /** 목록에 남은 줄의 짙기: 사본이 보이는 동안 숨고, 사이드바 위에 있거나 되돌아오는 동안에는 있던 자리에 옅게 남는다. */
    fun veil(id: String): Float {
        val l = load
        return when {
            id == given -> 0.4f
            id == awaited -> 0f
            // 사본의 크기를 재기 전 한 장면은 줄이 그대로 보인다.
            l == null || l.id != id || l.full.width == 0 -> 1f
            l.phase != Phase.Held -> l.ghost
            else -> if (side) 0.4f else 0f
        }
    }

    private fun clear(l: Load) { if (load === l) load = null }

    /** 나르던 것을 마친다: 가던 자리의 빛은 켜고 사본은 치운다. */
    private fun settle() { load?.let { it.jobs?.cancel(); it.land(); clear(it) } }

    override fun begin(key: Any, at: Offset) {
        val id = key as? String ?: return
        val spot = flights.of(id)?.corner() ?: return
        held = id; given = null
        finger = at; from = spot; grab = at - spot
        near = false; side = false
        val l = load
        // 제자리로 날아가던 것을 다시 잡으면 보이던 자리에서 이어진다.
        if (l != null && l.id == id) { near = l.q.value > 0.5f; shape(l) } else settle()
    }

    override fun follow(at: Offset, by: Offset): Boolean {
        val id = held ?: return false
        finger = at
        val open = seats.open(takes)
        val inside = open.isNotEmpty() && at.x < open.values.maxOf { it.right } + with(density) { 8.dp.toPx() }
        if (inside != side) { side = inside; if (inside) leave() }
        val want = open.isNotEmpty() && nearSide(near, inside, by.x / density.density)
        if (want != near) { near = want; seats.faint = if (want) open.keys else emptySet(); (load ?: made(id))?.let(::shape) }
        val over = if (inside) seatAt(at, open) else null
        if (over != seats.over) { seats.hover(over); if (over != null) haptic?.performHapticFeedback(HapticFeedbackType.SegmentTick) }
        return inside
    }

    private fun made(id: String): Load? {
        val line = lineOf(id) ?: return null
        val wide = flights.of(id)?.spot?.takeIf { it.isAttached }?.size?.width ?: return null
        return Load(line, wide.toFloat(), from).also { load = it }
    }

    /** 든 채로 온 폭 ↔ 카드. 온 폭으로 다 돌아오면 사본을 치우고 목록의 줄이 이어받는다. */
    private fun shape(l: Load) {
        val was = l.at()
        l.jobs?.cancel()
        l.phase = Phase.Held
        l.jobs = scope.launch {
            l.slip.snapTo(was - (l.at() - l.slip.value))
            launch { l.s.animateTo(1f, spec(0.001f)) }
            launch { l.ink.animateTo(1f, spec(0.01f)) }
            val a = launch { l.slip.animateTo(Offset.Zero, spec(Offset(0.5f, 0.5f))) }
            l.q.animateTo(if (near) 1f else 0f, spec(0.001f))
            if (!near) { a.join(); clear(l) }
        }
    }

    override fun release(velocity: Offset?): Boolean {
        val id = held ?: return false
        held = null
        val to = seats.over.takeIf { velocity != null }
        val out = side
        seats.hover(null); seats.faint = emptySet()
        near = false; side = false
        val l = load ?: return out
        val v = velocity ?: Offset.Zero
        val at = finger
        if (to != null && give(id, to)) {
            l.seat = to; given = id
            l.turn(Phase.Gone, v) { haptic?.performHapticFeedback(HapticFeedbackType.GestureEnd); seats.land(to, at, landPower(v.getDistance() / density.density)) }
        } else l.turn(Phase.Home, v)
        return out
    }

    /** 메뉴로 보냈을 때: 블록에서 카드가 나와 장의 줄로 들어간다. 줄이나 자리가 화면에 없으면 날지 않는다. [move] = 옮기기. */
    fun send(line: Line, to: Any, move: () -> Boolean) {
        val m = flights.of(line.block.id)
        val top = m?.corner()
        val wide = m?.spot?.takeIf { it.isAttached }?.size?.width
        if (!move() || calm || top == null || wide == null || seats.rect(to) == null) return
        settle()
        given = line.block.id
        Load(line, wide.toFloat(), top).also { l -> load = l; l.seat = to; finger = top; grab = Offset.Zero; l.turn(Phase.Gone) { seats.land(to, power = 0.7f) } }
    }

    /** 되돌렸을 때: 장의 줄에서 카드가 나와 있던 자리로 돌아간다. */
    fun back(line: Line, from: Any, landed: () -> Unit) {
        given = null
        val seat = seats.rect(from)
        if (calm || seat == null) { landed(); return }
        settle()
        awaited = line.block.id
        scope.launch {
            // 목록에 다시 놓일 때까지 몇 장면.
            var m: BodyMotion? = null
            for (i in 0 until 8) { m = flights.of(line.block.id)?.takeIf { it.corner() != null }; if (m != null) break; withFrameNanos { } }
            val wide = m?.spot?.size?.width
            if (m == null || wide == null) { awaited = null; landed(); return@launch }
            val l = Load(line, wide.toFloat(), m.corner()!!, q = 1f, s = SMALL, ink = 0f, ghost = 0f)
            l.phase = Phase.Gone; l.seat = from; load = l
            // 카드의 크기를 잰 뒤에 떠난다.
            withFrameNanos { }; withFrameNanos { }
            launch { l.ink.animateTo(1f, CvMotion.quick()) }
            l.turn(Phase.Home, then = landed)
            awaited = null
        }
    }

    private companion object { const val SMALL = 0.4f }
}

@Composable
internal fun rememberCarry(on: Boolean, flights: Flights, takes: (Any) -> Boolean, lineOf: (String) -> Line?, give: (String, Any) -> Boolean, leave: () -> Unit): Carry {
    val seats = LocalDropSeats.current
    val scope = rememberCoroutineScope()
    val carry = remember(seats, scope) { Carry(seats, flights, scope) }
    carry.takes = takes; carry.lineOf = lineOf; carry.give = give; carry.leave = leave
    carry.density = LocalDensity.current
    carry.calm = Cv.reducedMotion
    carry.haptic = LocalHapticFeedback.current
    // 끄는 도중에 화면을 접었으면 놓은 것으로 친다(제자리로).
    LaunchedEffect(on) { if (!on) carry.release(null) }
    DisposableEffect(carry) { onDispose { carry.release(null) } }
    return carry
}

/** 떠다니는 사본. 온 블록과 작은 카드를 한 번씩만 재어 겹쳐 두고, 자리 · 크기 · 교대는 그리는 단계에서만 바뀐다. */
@Composable
internal fun Carried(carry: Carry, cast: Cast, links: Links) {
    val l = carry.load ?: return
    val who = cast.of(l.line.block.speaker)
    val face = Cv.colors.menu
    CvFlyer {
        val d = LocalDensity.current
        Box(
            Modifier.graphicsLayer {
                val at = l.at(); val z = l.size(); val s = l.s.value
                // 가운데를 붙잡고 작아진다.
                translationX = at.x + z.width * (1 - s) / 2; translationY = at.y + z.height * (1 - s) / 2
                scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0f, 0f)
                alpha = if (l.card.width == 0) 0f else l.ink.value.coerceIn(0f, 1f)
                shadowElevation = 12.dp.toPx()
                shape = CardFace(z, 16.dp.toPx()); clip = true
            }.background(face),
        ) {
            val pad = Modifier.padding(horizontal = PadX, vertical = PadY)
            Box(Modifier.onSizeChanged { l.full = it }.graphicsLayer { alpha = (1f - l.q.value / 0.6f).coerceIn(0f, 1f) }.then(pad)) {
                BlockBody(l.line, who, links, Modifier.width(with(d) { l.wide.toDp() }))
            }
            Box(Modifier.onSizeChanged { l.card = it }.graphicsLayer { alpha = ((l.q.value - 0.3f) / 0.5f).coerceIn(0f, 1f) }.then(pad)) {
                BlockBody(l.line, who, links, Modifier.width(CARD), oneLine = true)
            }
        }
    }
}

/** 놓인 크기와 상관없이 왼쪽 위에서부터 [z]만 한 둥근 네모. */
private data class CardFace(val z: Size, val r: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Rounded(RoundRect(0f, 0f, z.width, z.height, CornerRadius(r)))
}
