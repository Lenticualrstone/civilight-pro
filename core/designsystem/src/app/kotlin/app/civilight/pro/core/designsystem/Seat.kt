package app.civilight.pro.core.designsystem

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequesterModifierNode
import androidx.compose.ui.focus.requestFocus
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import kotlin.math.abs

/**
 * 마지막으로 누른 자리. 떠 있던 것이 닫히면 키보드의 초점이 누른 자리로 돌아온다.
 * 앱의 뿌리([OverlayHost])가 하나 들고 있고, 누르는 것([tap])이 저마다 알린다.
 */
internal class PressSeats {
    internal val all = LinkedHashSet<SeatNode>()
    private var last: SeatNode? = null

    fun press(node: SeatNode?, inPanel: Boolean) {
        if (!inPanel && node != null) last = node
    }

    fun opener(): SeatNode? = last

    /** [node]가 사라졌을 때 대신 설 자리: 그 아래에서 가장 가까운 것, 없으면 가장 가까운 것. */
    fun beside(was: Rect): SeatNode? {
        val near = all.mapNotNull { n -> n.bounds()?.let { n to it } }.filter { (_, r) -> r.height > 0f && abs(r.left - was.left) < was.width }
        return (near.filter { (_, r) -> r.top >= was.top - 1f }.minByOrNull { (_, r) -> r.top - was.top } ?: near.minByOrNull { (_, r) -> abs(r.top - was.top) })?.first
    }
}

/** null = 뿌리 밖(미리 보기). [panel]이면 떠 있는 것 안이라 자리를 남기지 않는다. */
internal class Seating(val seats: PressSeats, val panel: Boolean)

internal val LocalSeating = staticCompositionLocalOf<Seating?> { null }

/** 누르는 것 하나의 자리: 그 네모와 초점. */
internal class SeatRef { var node: SeatNode? = null }

internal class SeatNode(var ref: SeatRef, var seats: PressSeats?) : Modifier.Node(), LayoutAwareModifierNode, FocusRequesterModifierNode {
    private var here: LayoutCoordinates? = null
    override fun onAttach() { ref.node = this; seats?.all?.add(this) }
    override fun onDetach() { if (ref.node === this) ref.node = null; seats?.all?.remove(this); here = null }
    override fun onPlaced(coordinates: LayoutCoordinates) { here = coordinates }
    fun bounds(): Rect? = here?.takeIf { it.isAttached }?.boundsInWindow()?.takeIf { it.width > 0f && it.height > 0f }
    fun focus(): Boolean = isAttached && requestFocus()
}

internal class SeatElement(private val ref: SeatRef, private val seats: PressSeats?) : ModifierNodeElement<SeatNode>() {
    override fun create() = SeatNode(ref, seats)
    override fun update(node: SeatNode) { node.ref = ref; ref.node = node; node.seats?.all?.remove(node); node.seats = seats; seats?.all?.add(node) }
    override fun hashCode() = ref.hashCode()
    override fun equals(other: Any?) = other is SeatElement && other.ref === ref && other.seats === seats
    override fun InspectorInfo.inspectableProperties() { name = "seat" }
}
