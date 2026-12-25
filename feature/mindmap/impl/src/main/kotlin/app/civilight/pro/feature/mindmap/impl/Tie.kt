package app.civilight.pro.feature.mindmap.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min

/** 고른 카드의 한쪽 끝([side] = -1 왼쪽, 1 오른쪽)에 붙은 점. */
internal class Dot(val side: Int) {
    /** 나타난 정도 · 잡혀서 커진 정도(0–1). */
    var seen = 0f; var big = 0f
    /** 선의 끝이 되어 카드를 떠나 있음. 그때의 자리(dp). */
    var out = false; var x = 0f; var y = 0f
}

/** 잇는 중의 점선. 끝([x], [y])은 손가락이나 붙은 카드의 테두리. [quick] = 점을 잡아끈 것: 놓치면 잇기도 끝난다. */
internal class Pull(val from: CardNode, val quick: Boolean = false) {
    /** 선이 나온 끝(-1 · 1). 아직 끌지 않았으면 0. */
    var side = 0; private set
    var x = from.x; var y = from.y
    var to: CardNode? by mutableStateOf(null)
    /** 이미 이어진 카드 위에 있음. */
    var again = false
    /** 카드에서 풀려 나와 있음 · 되감겨 들어가는 중. */
    var out = false; var back = false
    val glue = Glue()
    val homeX get() = from.x + side * from.hw
    val homeY get() = from.y
    fun leave(side: Int) { this.side = side; x = homeX; y = homeY }
    fun rest() { x = homeX; y = homeY; out = false; back = false; side = 0 }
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
    val dots = listOf(Dot(-1), Dot(1))
    /** 점이 붙은 카드. 놓은 뒤에는 흐려지는 동안 남는다. */
    var owner: CardNode? = null; private set
    fun dotX(d: Dot) = if (d.out) d.x else owner?.let { it.x + d.side * it.hw } ?: 0f
    fun dotY(d: Dot) = if (d.out) d.y else owner?.y ?: 0f

    /** 점을 누르는 자리: 바깥으로 36, 안으로 12, 위아래 24(화면의 dp). 다른 카드와 겹치면 점을 바로 누른 것만. */
    fun dotAt(p: Offset): Dot? {
        val n = owner ?: return null
        // 아주 작게 보이는 카드에서는 안쪽을 줄인다. 그러지 않으면 카드를 잡을 곳이 남지 않는다.
        val inner = min(12f, n.hw * view.zoom / 3)
        var best: Dot? = null; var least = Float.MAX_VALUE
        for (d in dots) {
            if (d.seen < 0.5f) continue
            val dx = (p.x - view.screenX(dotX(d))) / s.density; val dy = (p.y - view.screenY(dotY(d))) / s.density
            if (dx * d.side !in -inner..36f || abs(dy) > 24f) continue
            val far = away(d, p)
            if (far < least) { least = far; best = d }
        }
        return best?.takeIf { least <= 12f || s.cardAt(p).let { it == null || it === n } }
    }
    /** 점의 가운데에서 떨어진 길이(화면의 dp). */
    fun away(d: Dot, p: Offset) = hypot(p.x - view.screenX(dotX(d)), p.y - view.screenY(dotY(d))) / s.density

    // ── 점선 ──
    private var fingerAt: Offset? = null
    private var rim: Rim? = null

    /** 버튼으로 잇기 시작: 선은 끌거나 겨눌 때 나온다. */
    fun start(id: String) { fingerAt = null; pull = s.nodes[id]?.let { Pull(it) }; s.wake() }
    /** 점을 잡았다: 바로 선이 나온다. 되감겨 가던 점이면 그 자리에서 이어 잡는다. */
    fun grab(d: Dot) {
        val n = owner ?: return
        val p = pull?.takeIf { it.quick && it.out && it.side == d.side && it.from === n } ?: Pull(n, quick = true).also { it.leave(d.side) }
        p.out = true; p.back = false; p.glue.start(p.x, p.y)
        fingerAt = null; pull = p; s.wake()
    }
    fun end() { fingerAt = null; pull = null; s.wake() }

    /** 점선의 끝이 손가락을 따라온다. 24 안의 카드에는 붙는다. 붙은 카드가 새로 바뀌면 true. */
    fun follow(finger: Offset): Boolean {
        val p = pull ?: return false
        // 놓친 선은 손가락이 남아 있어도 다시 따라오지 않는다.
        if (p.quick && p.back) return false
        val x = view.worldX(finger.x); val y = view.worldY(finger.y)
        if (!p.out) p.leave(if (x < p.from.x) -1 else 1)
        if (!p.out || p.back) p.glue.start(p.x, p.y)
        p.out = true; p.back = false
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
    fun toward(n: CardNode) { val p = pull ?: return; if (n === p.from) rewind() else { follow(Offset(view.screenX(n.toX), view.screenY(n.toY))); fingerAt = null } }
    /** 빈 곳에서 떼면 점선이 나온 끝으로 감겨 돌아간다. */
    fun rewind() { fingerAt = null; pull?.let { it.to = null; it.again = false; it.back = true }; s.wake() }

    // ── 미리 그은 선 ──
    /** 두 카드 사이에 선을 미리 긋는다. 시트에서 정하면 진짜 선이 이어받고, 그만두면 [dropDraft]. */
    fun draft(from: String, to: String, drawn: Boolean) {
        val a = s.nodes[minOf(from, to)] ?: return; val b = s.nodes[maxOf(from, to)] ?: return
        pull = null; fingerAt = null
        pending = LineNode(Line("~", null, a.id, b.id, "", toB = false, toA = false), a, b).also { it.grow = if (drawn) 1f else 0f; it.hot = 1f; it.bend = Float.NaN; it.fromB = from != a.id }
        s.reroute(); s.wake()
    }
    fun aimDraft(way: Way, from: String) { pending?.let { p -> val out = way != Way.In; val back = way != Way.Out; if (way == Way.Both) p.line = p.line.copy(toA = false, toB = false) else p.line = p.line.copy(toB = if (from == p.a.id) out else back, toA = if (from == p.a.id) back else out); s.wake() } }
    fun dropDraft() { pending?.cutting = true; s.wake() }
    /** 저장된 선이 미리 그은 선을 이어받는다. */
    fun hand(l: Line): LineNode? = pending?.takeIf { it.joins(l.a, l.b) }?.also { pending = null }
    /** 카드가 사라지면 거기서 나온 선도 없다. */
    fun keep(ids: Set<String>) { val p = pull ?: return; if (p.from.id !in ids) pull = null else if (p.to?.let { it.id !in ids } == true) p.to = null }

    /** 한 장면. [host] = 점을 달 카드(고른 카드, 고칠 수 없으면 null). 아직 움직이는 중이면 true. */
    fun step(dt: Float, host: CardNode?): Boolean {
        var go = false; val still = s.reduced
        pull?.let { p ->
            val f = fingerAt
            if (p.back) {
                val k = if (still) 1f else 1 - exp(-14f * dt)
                p.x += (p.homeX - p.x) * k; p.y += (p.homeY - p.y) * k
                if (hypot(p.homeX - p.x, p.homeY - p.y) < 2f) { dots.forEach { if (it.side == p.side) it.out = false }; p.rest(); if (p.quick) pull = null }
                go = true
            } else if (p.out) {
                if (f != null && s.creep(f, rim, dt)) { follow(f); go = true }
                if (p.glue.step(if (still) 1f else 1 - exp(-28f * dt))) { p.x = p.glue.x; p.y = p.glue.y; go = true }
            }
        }
        pending?.let { go = it.step(dt, true, !it.cutting, still) || go; if (it.cutting && it.grow <= 0f) { pending = null; go = true } }
        return dot(dt, host, still) || go
    }

    /** 점은 고른 카드에 나타났다가, 잡으면 선의 끝을 따라가고, 되감기면 제자리에 붙는다. 이어지면 그 자리에서 사라졌다가 카드에 다시 나타난다. */
    private fun dot(dt: Float, host: CardNode?, still: Boolean): Boolean {
        if (host != null && host !== owner) { owner = host; dots.forEach { it.seen = 0f; it.big = 0f; it.out = false } }
        val p = pull?.takeIf { it.from === owner }
        var go = false
        for (d in dots) {
            val held = p != null && p.out && p.side == d.side
            if (held) { d.out = true; d.x = p!!.x; d.y = p.y }
            else if (d.out && (d.seen <= 0f || owner.let { it != null && hypot(it.x + d.side * it.hw - d.x, it.y - d.y) < 2f })) d.out = false
            val to = if (held || !d.out && host != null && p?.out != true) 1f else 0f
            val grip = if (held && !p!!.back) 1f else 0f
            if (d.seen != to || d.big != grip || d.out != held) go = true
            d.seen = ease(d.seen, to, 30f, dt, still, 0.01f); d.big = ease(d.big, grip, 30f, dt, still, 0.01f)
        }
        return go
    }
}
