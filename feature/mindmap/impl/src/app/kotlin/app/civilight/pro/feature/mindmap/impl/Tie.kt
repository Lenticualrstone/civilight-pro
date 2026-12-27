package app.civilight.pro.feature.mindmap.impl; import app.civilight.pro.core.jvm.*

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min

/** 잇는 중의 점선. 끝([x], [y])은 손가락이나 붙은 카드의 테두리. [quick] = 점을 잡아끈 것: 놓치면 잇기도 끝난다. */
internal class Pull(val from: CardNode, val quick: Boolean = false) {
    /** 선이 나온 끝(-1 · 1). 아직 끌지 않았으면 0. */
    var side = 0; private set
    var x = from.x; var y = from.y
    var to: CardNode? by mutableStateOf(null)
    /** 이미 이어진 카드 위에 있음. */
    var again = false
    /** 카드에서 풀려 나와 있음. */
    var out = false
    val glue = Glue()
    val homeX get() = from.x + side * from.hw
    val homeY get() = from.y
    fun leave(side: Int) { this.side = side; x = homeX; y = homeY }
    fun rest() { x = homeX; y = homeY; out = false; side = 0 }
}

/** 두 카드를 잇는 손짓: 고른 카드 양 끝의 점 · 손가락을 따라오는 점선 · 관계 시트가 뜬 동안 미리 그은 선. */
@Stable
internal class Tie(private val s: GraphState) {
    private val view get() = s.view
    var pull: Pull? by mutableStateOf(null); private set
    /** 관계 시트가 뜬 동안 미리 그어 둔 선. */
    var pending: LineNode? = null; private set
    /** 잇고 있지 않음. */
    val idle get() = pull == null && pending == null

    // ── 점 ──
    /** 점이 달리는 끝: 왼쪽(-1) · 오른쪽(1). */
    val sides = intArrayOf(-1, 1)
    /** 점이 붙은 카드. */
    val owner: CardNode? get() = s.host
    /** 그 끝의 점을 잡아 끌고 있는 선. */
    fun held(side: Int): Pull? = pull?.takeIf { it.out && it.side == side && it.from === owner }
    /** 한쪽 점을 끄는 동안 다른 쪽 점은 숨는다. */
    fun shown(side: Int) = owner != null && pull.let { it == null || !it.out || it.from !== owner || it.side == side }
    fun dotX(side: Int) = held(side)?.x ?: owner?.let { it.x + side * it.hw } ?: 0f
    fun dotY(side: Int) = held(side)?.y ?: owner?.y ?: 0f

    /** 점을 누르는 자리: 바깥으로 36, 안으로 12, 위아래 24(화면의 dp). 다른 카드와 겹치면 점을 바로 누른 것만. */
    fun dotAt(p: Offset): Int? {
        val n = owner ?: return null
        // 아주 작게 보이는 카드에서는 안쪽을 줄인다. 그러지 않으면 카드를 잡을 곳이 남지 않는다.
        val inner = min(12f, n.hw * view.zoom / 3)
        var best: Int? = null; var least = Float.MAX_VALUE
        for (side in sides) {
            if (!shown(side)) continue
            val dx = (p.x - view.screenX(dotX(side))) / s.density; val dy = (p.y - view.screenY(dotY(side))) / s.density
            if (dx * side !in -inner..36f || abs(dy) > 24f) continue
            val far = away(side, p)
            if (far < least) { least = far; best = side }
        }
        return best?.takeIf { least <= 12f || s.cardAt(p).let { it == null || it === n } }
    }
    /** 점의 가운데에서 떨어진 길이(화면의 dp). */
    fun away(side: Int, p: Offset) = hypot(p.x - view.screenX(dotX(side)), p.y - view.screenY(dotY(side))) / s.density

    // ── 점선 ──
    private var fingerAt: Offset? = null
    private var rim: Rim? = null

    /** 버튼으로 잇기 시작: 선은 끌거나 겨눌 때 나온다. */
    fun start(id: String) { fingerAt = null; pull = s.nodes[id]?.let { Pull(it) }; s.wake() }
    /** 점을 잡았다: 바로 선이 나온다. */
    fun grab(side: Int) {
        val n = owner ?: return
        fingerAt = null
        pull = Pull(n, quick = true).also { it.leave(side); it.out = true; it.glue.start(it.x, it.y) }
        s.wake()
    }
    fun end() { fingerAt = null; pull = null; s.wake() }

    /** 점선의 끝이 손가락을 따라온다. 24 안의 카드에는 붙는다. 붙은 카드가 새로 바뀌면 true. */
    fun follow(finger: Offset): Boolean {
        val p = pull ?: return false
        val x = view.worldX(finger.x); val y = view.worldY(finger.y)
        if (!p.out) { p.leave(if (x < p.from.x) -1 else 1); p.glue.start(p.x, p.y); p.out = true }
        val near = s.order.filter { it !== p.from }.map { it to gapTo(it.now(), x, y) }.filter { it.second <= 24f / view.zoom }
        val t = near.filter { !s.joined(p.from.id, it.first.id) }.minByOrNull { it.second }?.first
        p.again = t == null && near.isNotEmpty()
        val changed = t != null && t !== p.to
        p.to = t
        if (fingerAt == null) rim = Rim(finger)
        fingerAt = finger
        if (t == null) p.glue.aim(x, y, null) else { val c = Curve().apply { set(p.from.now(), t.now(), 0f) }; p.glue.aim(c.x(c.t1), c.y(c.t1), t.id) }
        if (s.reduced) p.glue.drop()
        p.x = p.glue.x; p.y = p.glue.y
        s.wake()
        return changed
    }
    /** 키보드로 겨눈 카드까지 점선을 뻗는다. 손가락이 아니므로 판이 끝에서 흐르지 않는다. */
    fun toward(n: CardNode) { val p = pull ?: return; if (n === p.from) rewind() else { follow(Offset(view.screenX(n.toX), view.screenY(n.toY))); fingerAt = null; p.glue.drop(); p.x = p.glue.x; p.y = p.glue.y } }
    /** 빈 곳에서 떼면 점선을 거둔다. 점에서 나온 선이면 잇기도 끝난다. */
    fun rewind() { fingerAt = null; pull?.let { if (it.quick) pull = null else { it.to = null; it.again = false; it.rest() } }; s.wake() }

    // ── 미리 그은 선 ──
    /** 두 카드 사이에 선을 미리 긋는다. 시트에서 정하면 진짜 선이 이어받고, 그만두면 [dropDraft]. */
    fun draft(from: String, to: String) {
        val a = s.nodes[minOf(from, to)] ?: return; val b = s.nodes[maxOf(from, to)] ?: return
        pull = null; fingerAt = null
        pending = LineNode(Line("~", null, a.id, b.id, "", toB = false, toA = false), a, b)
        s.reroute(); s.wake()
    }
    fun aimDraft(way: Way, from: String) { pending?.let { p -> val out = way != Way.In; val back = way != Way.Out; if (way == Way.Both) p.line = p.line.copy(toA = false, toB = false) else p.line = p.line.copy(toB = if (from == p.a.id) out else back, toA = if (from == p.a.id) back else out); s.wake() } }
    fun dropDraft() { pending = null; s.wake() }
    /** 저장된 선이 미리 그은 선을 이어받는다. */
    fun hand(l: Line) { if (pending?.joins(l.a, l.b) == true) pending = null }
    /** 카드가 사라지면 거기서 나온 선도 없다. */
    fun keep(ids: Set<String>) { val p = pull ?: return; if (p.from.id !in ids) pull = null else if (p.to?.let { it.id !in ids } == true) p.to = null }

    /** 한 장면. 손가락이 끄는 선만 움직인다. 아직 움직이는 중이면 true. */
    fun step(dt: Float): Boolean {
        val p = pull?.takeIf { it.out } ?: return false
        var go = false
        fingerAt?.let { if (s.creep(it, rim, dt)) { follow(it); go = true } }
        if (p.glue.step(if (s.reduced) 1f else 1 - exp(-28f * dt))) { p.x = p.glue.x; p.y = p.glue.y; go = true }
        return go
    }
}
