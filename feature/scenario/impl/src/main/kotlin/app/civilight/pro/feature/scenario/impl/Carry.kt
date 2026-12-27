package app.civilight.pro.feature.scenario.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Carrying
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvFlyer
import app.civilight.pro.core.ui.DropSeats
import app.civilight.pro.core.ui.LocalDropSeats

/** 카드에 담긴 블록의 폭과, 손가락에서 카드까지. 오른쪽 아래에 매달려 장 이름을 가리지 않는다. */
private val CARD = 208.dp
private val HANG = 16.dp

/** 작은 카드가 되는가: 사이드바에 들었거나 왼쪽으로 64 넘게 왔을 때. 한 번 되면 40까지 돌아와야 풀린다(가장자리에서 떨지 않게). */
internal fun nearSide(was: Boolean, side: Boolean, goneX: Float): Boolean = side || goneX < if (was) -40f else -64f

/** 손가락 [at]이 가리키는 자리. 사이드바의 폭 안이면 줄의 높이만 본다. */
internal fun seatAt(at: Offset, seats: Map<Any, Rect>): Any? = seats.entries.firstOrNull { (_, r) -> at.x < r.right && at.y >= r.top && at.y < r.bottom }?.key

/** 놓을 때의 세기(테두리 빛). [speed] = 초당 dp. */
internal fun landPower(speed: Float): Float = (0.55f + speed / 2400f).coerceAtMost(1f)

/** 블록을 사이드바의 다른 장으로 끌기(펼친 화면). 원고 안에서 비켜 주기는 `Reorder`가 하고, 여기는 왼쪽으로 가면 손가락을 따라다니는 작은 카드만 맡는다. 놓으면 바로 끝난다. */
@Stable
internal class Carry(private val seats: DropSeats) : Carrying {
    /** 카드로 떠 있는 블록. */
    var load by mutableStateOf<Line?>(null)
        private set
    internal var finger by mutableStateOf(Offset.Zero)
        private set
    /** 카드가 화면에 놓였다. 그 전에는 줄을 숨기지 않는다 — 한 장면이라도 비지 않게. */
    internal var placed by mutableStateOf(false)
    internal var density = Density(1f)
    internal var haptic: HapticFeedback? = null
    /** 놓을 수 있는 자리, 블록의 줄, 옮기기(놓은 자리의 열쇠; 옮기지 못했으면 false), 사이드바에 들어설 때. */
    internal var takes: (Any) -> Boolean = { false }
    internal var lineOf: (String) -> Line? = { null }
    internal var give: (String, Any) -> Boolean = { _, _ -> false }
    internal var leave: () -> Unit = {}

    private var held: String? = null
    private var near = false
    /** 사이드바 위에 있다. */
    private var side by mutableStateOf(false)

    /** 목록에 남은 줄의 짙기: 카드가 보이는 동안 숨고, 사이드바 위에 있는 동안에는 있던 자리에 옅게 남는다. */
    fun veil(id: String): Float = if (!placed || load?.block?.id != id) 1f else if (side) 0.4f else 0f

    private fun show(line: Line?) { if (line == null) placed = false; load = line }

    override fun begin(key: Any, at: Offset) {
        held = key as? String ?: return
        finger = at
        near = false; side = false
        show(null)
    }

    override fun follow(at: Offset, by: Offset): Boolean {
        val id = held ?: return false
        finger = at
        val open = seats.open(takes)
        val inside = open.isNotEmpty() && at.x < open.values.maxOf { it.right } + with(density) { 8.dp.toPx() }
        if (inside != side) { side = inside; if (inside) leave() }
        val want = open.isNotEmpty() && nearSide(near, inside, by.x / density.density)
        if (want != near) { near = want; seats.faint = if (want) open.keys else emptySet(); show(if (want) lineOf(id) else null) }
        val over = if (inside) seatAt(at, open) else null
        if (over != seats.over) { seats.hover(over); if (over != null) haptic?.performHapticFeedback(HapticFeedbackType.SegmentTick) }
        return inside
    }

    override fun release(velocity: Offset?): Boolean {
        val id = held ?: return false
        held = null
        val to = seats.over.takeIf { velocity != null }
        val out = side
        seats.hover(null); seats.faint = emptySet()
        near = false; side = false
        show(null)
        if (to != null && give(id, to)) {
            haptic?.performHapticFeedback(HapticFeedbackType.GestureEnd)
            seats.land(to, finger, landPower((velocity ?: Offset.Zero).getDistance() / density.density))
        }
        return out
    }
}

@Composable
internal fun rememberCarry(on: Boolean, takes: (Any) -> Boolean, lineOf: (String) -> Line?, give: (String, Any) -> Boolean, leave: () -> Unit): Carry {
    val seats = LocalDropSeats.current
    val carry = remember(seats) { Carry(seats) }
    carry.takes = takes; carry.lineOf = lineOf; carry.give = give; carry.leave = leave
    carry.density = LocalDensity.current
    carry.haptic = LocalHapticFeedback.current
    // 끄는 도중에 화면을 접었으면 놓은 것으로 친다(제자리로).
    LaunchedEffect(on) { if (!on) carry.release(null) }
    DisposableEffect(carry) { onDispose { carry.release(null) } }
    return carry
}

/** 손가락을 따라다니는 카드. 자리는 그리는 단계에서만 바뀐다. */
@Composable
internal fun Carried(carry: Carry, cast: Cast, links: Links) {
    val line = carry.load ?: return
    val who = cast.of(line.block.speaker)
    CvFlyer {
        Box(
            Modifier.onPlaced { if (carry.load != null) carry.placed = true }.graphicsLayer {
                translationX = carry.finger.x + HANG.toPx(); translationY = carry.finger.y + HANG.toPx()
                shadowElevation = 12.dp.toPx(); shape = RoundedCornerShape(16.dp); clip = true
            }.background(Cv.colors.menu).padding(horizontal = 12.dp, vertical = 8.dp),
        ) { BlockBody(line, who, links, Modifier.width(CARD), oneLine = true) }
    }
}
