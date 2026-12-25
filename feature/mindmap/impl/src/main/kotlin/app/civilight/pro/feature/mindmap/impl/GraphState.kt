package app.civilight.pro.feature.mindmap.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 관계도의 지금 모습. 저장소의 값은 [sync]로 들어와 [CardNode]와 [LineNode]가 되고, 카드 · 선의 모든 움직임은 [run]의 고리 하나가 그린다.
 * 움직일 것이 없으면 고리는 쉰다.
 */
@Stable
internal class GraphState(val density: Float, scope: CoroutineScope) {
    val view = ViewState(density, scope) { nodes.values.map { it.spot() } }
    var reduced = false

    /** 아래에서 위로 쌓인 순서. */
    var order by mutableStateOf(emptyList<CardNode>()); private set
    /** 뺀 카드: 흐려지는 동안만 남는다. */
    var fading by mutableStateOf(emptyList<CardNode>()); private set
    val nodes = HashMap<String, CardNode>()
    var lines by mutableStateOf(emptyList<LineNode>()); private set
    /** 끊긴 선: 가운데에서 갈라져 두 카드로 감겨 들어가는 동안만 남는다. */
    var leaving = emptyList<LineNode>(); private set
    /** 선 · 정렬선을 다시 그리라는 표시(그리기 단계에서 읽는다). */
    var frame by mutableIntStateOf(0); private set

    var hot: String? = null; private set
    var pull: Pull? by mutableStateOf(null); private set
    /** 관계 시트가 뜬 동안 미리 그어 둔 선. */
    var pending: LineNode? = null; private set
    var guides = emptyList<Guide>(); private set
    private var drag: Drag? = null
    /** [sync]가 불린 횟수. */
    var syncs = 0; private set
    private val wakes = Channel<Unit>(Channel.CONFLATED)

    fun wake() { frame++; wakes.trySend(Unit) }

    /** 저장소의 카드 · 선을 받아들인다. 자리가 달라진 카드는 [give]로 옮겨 가고, 처음이거나 [jump]면 바로 놓는다. */
    fun sync(cards: List<CardInfo>, size: (CardInfo) -> Tile, all: List<Line>, name: (text: String, strong: Boolean) -> TextLayoutResult, give: Give, jump: Boolean) {
        val first = nodes.isEmpty() || jump
        val ids = cards.mapTo(HashSet()) { it.id }
        val gone = nodes.values.filter { it.id !in ids }
        if (gone.isNotEmpty()) { fading = if (first) emptyList() else fading + gone; gone.forEach { nodes.remove(it.id) } }
        if (drag?.node?.id !in ids) { drag = null; guides = emptyList() }
        if (pull?.from?.id !in ids) pull = null
        order = cards.map { c ->
            val n = nodes.getOrPut(c.id) { CardNode(c).also { if (!first) it.seen = 0f } }
            n.info = c
            val s = size(c); n.hw = s.hw; n.hh = s.hh
            if (!n.held && (n.toX != c.x || n.toY != c.y)) {
                // 놓은 자리를 정수로 적으며 생긴 1 미만의 차이는 하던 움직임에 맡긴다.
                if (abs(n.toX - c.x) > 1f || abs(n.toY - c.y) > 1f) n.give = give
                n.toX = c.x; n.toY = c.y
                if (first) { n.x = c.x; n.y = c.y; n.vx = 0f; n.vy = 0f }
            }
            n
        }.sortedBy { it.z }
        val old = lines.associateBy { it.line.id }
        lines = all.mapNotNull { l ->
            val a = nodes[l.a] ?: return@mapNotNull null
            val b = nodes[l.b] ?: return@mapNotNull null
            val p = pending?.takeIf { it.joins(l.a, l.b) }
            val e = old[l.id]?.also { it.line = l; it.a = a; it.b = b } ?: LineNode(l, a, b).also {
                it.grow = if (first || p != null) 1f else 0f
                if (p != null) { it.hot = p.hot; it.headA = p.headA; it.headB = p.headB; pending = null }
                it.bend = Float.NaN
            }
            e.name = l.label.takeIf { it.isNotEmpty() }?.let { name(it, false) }
            e.strong = if (e.name == null) null else ({ name(l.label, true) })
            val w = e.name?.let { it.size.width / density + 16f } ?: 0f
            if (w != e.nameW || l.lane != e.lane) { e.nameW = w; e.lane = l.lane; e.fresh = true }
            e.nameH = e.name?.let { it.size.height / density + 4f } ?: (LABEL_HH * 2)
            e
        }
        val stay = lines.mapTo(HashSet()) { it.line.id }
        leaving = leaving.filter { it.line.id !in stay } + (if (first) emptyList() else old.values.filter { it.line.id !in stay })
        reroute()
        drag?.let(::prepare)
        syncs++
        wake()
    }

    fun node(id: String?): CardNode? { order; return id?.let { nodes[it] } }
    fun line(id: String?): LineNode? = lines.firstOrNull { it.line.id == id }
    /** 글을 쓰는 동안 카드가 글을 따라 자란다. */
    fun rewrite(n: CardNode, text: String, size: (CardInfo) -> Tile) { n.info = n.info.copy(title = text); val s = size(n.info); if (s.hw != n.hw || s.hh != n.hh) { n.hw = s.hw; n.hh = s.hh; reroute(); wake() } }
    fun light(id: String?) { if (hot != id) { hot = id; wake() } }
    private fun raise(n: CardNode) { if (order.lastOrNull() !== n) { n.z = order.maxOf { it.z } + 1; order = order.filter { it !== n } + n } }

    // ── 길 ──
    /** 마지막으로 길을 찾았을 때의 자리. 달라진 카드가 없으면(놓은 자리를 정수로 적은 차이뿐이면) 새 선의 길만 찾는다. */
    private var routed = HashMap<String, CardBox>()
    private fun same(a: CardBox, b: CardBox?) = b != null && abs(a.x - b.x) <= 1f && abs(a.y - b.y) <= 1f && a.hw == b.hw && a.hh == b.hh

    private fun reroute() {
        val spots = order.associateWith { it.spot() }
        val all = spots.values.toList()
        val still = spots.size == routed.size && spots.all { (n, b) -> same(b, routed[n.id]) }
        if (!still) routed = spots.entries.associateTo(HashMap()) { it.key.id to it.value }
        for (e in lines) if (!still || e.fresh) { e.fresh = false; aim(e, routeOf(spots.getValue(e.a), spots.getValue(e.b), e.line.lane, e.nameW, all, e.bend.orZero(), e.curve)) }
        pending?.let { p -> val a = spots[p.a]; val b = spots[p.b]; if (a != null && b != null) aim(p, routeOf(a, b, 0f, 0f, all, p.bend.orZero(), p.curve)) }
    }
    private fun aim(e: LineNode, r: Route) { e.route = r; if (e.bend.isNaN()) { e.bend = r.bend; e.at = r.at } }
    private fun Float.orZero() = if (isNaN()) 0f else this

    /** 끄는 카드에 붙은 선과, 그 카드에 걸리는 선만 다시 찾는다. */
    private fun reroute(d: Drag) {
        val me = d.node.now()
        val rest = d.rest
        val all = rest.values + me
        for (e in lines) {
            if (e.a === d.node || e.b === d.node) aim(e, routeOf(if (e.a === d.node) me else rest.getValue(e.a), if (e.b === d.node) me else rest.getValue(e.b), e.line.lane, e.nameW, all, e.bend, e.curve))
            else {
                val a = rest.getValue(e.a); val b = rest.getValue(e.b)
                val calm = d.calm[e.line.id] ?: continue
                // 끄는 카드에서 먼 선은 모양을 셈할 것도 없다.
                val pad = abs(calm.bend) * 2 + LINE_GAP + max(e.nameW / 2, LABEL_HH)
                if (me.right < min(a.x, b.x) - pad || me.left > max(a.x, b.x) + pad || me.bottom < min(a.y, b.y) - pad || me.top > max(a.y, b.y) + pad) { aim(e, calm); continue }
                val c = e.curve.apply { set(a, b, calm.bend) }
                val name = CardBox(c.x(calm.at), c.y(calm.at), e.nameW / 2, LABEL_HH)
                aim(e, if (c.open && (c.crosses(me) || e.nameW > 0f && name.overlaps(me, LABEL_GAP))) routeOf(a, b, e.line.lane, e.nameW, all, e.bend, e.curve) else calm)
            }
        }
    }

    // ── 끌기 ──
    private class Drag(val node: CardNode, val homeX: Float, val homeY: Float) {
        /** 가만히 있는 카드들의 자리와, 끄는 카드가 없을 때의 길. */
        var rest: Map<CardNode, CardBox> = emptyMap(); var calm: Map<String, Route> = emptyMap()
        /** 손가락(px)과, 손가락에서 카드 가운데까지(dp). */
        var finger = Offset.Zero; var gripX = 0f; var gripY = 0f
        var left = false
        val glue = Glue()
        var key: Pair<Float?, Float?> = null to null
    }

    fun lift(n: CardNode, finger: Offset) {
        val d = Drag(n, n.toX, n.toY).also(::prepare)
        d.finger = finger; d.gripX = n.x - view.worldX(finger.x); d.gripY = n.y - view.worldY(finger.y)
        d.glue.start(n.x, n.y)
        n.held = true; n.pressed = false; n.vx = 0f; n.vy = 0f
        raise(n)
        drag = d
        wake()
    }

    private fun prepare(d: Drag) {
        d.rest = order.filter { it !== d.node }.associateWith { it.spot() }
        val others = d.rest.values.toList()
        val me = CardBox(d.homeX, d.homeY, d.node.hw, d.node.hh)
        d.calm = lines.filter { it.a !== d.node && it.b !== d.node }.associate { e ->
            // 이 카드를 피해 휘어 있던 선만 다시 찾는다. 나머지는 지금 길 그대로.
            val a = d.rest.getValue(e.a); val b = d.rest.getValue(e.b)
            val shy = (e.route.bend != e.line.lane || e.route.at != 0.5f) && e.curve.apply { set(a, b, e.line.lane) }.crosses(me, LINE_GAP + LABEL_HH)
            e.line.id to if (shy) routeOf(a, b, e.line.lane, e.nameW, others, e.bend.orZero(), e.curve) else e.route
        }
    }

    /** 손가락을 따라 옮긴다. 다른 카드와 새로 맞으면 true(가벼운 진동). */
    fun dragTo(finger: Offset): Boolean {
        val d = drag ?: return false
        d.finger = finger
        val n = d.node
        val x = view.worldX(finger.x) + d.gripX; val y = view.worldY(finger.y) + d.gripY
        if (!d.left && hypot(x - d.homeX, y - d.homeY) > 8f) d.left = true
        val area = view.seen(80f)
        val snap = if (d.left) snapTo(CardBox(x, y, n.hw, n.hh), d.rest.values.filter { it.overlaps(area, 0f) }, 8f / view.zoom) else Snap(0f, 0f, emptyList())
        val key = snap.guides.firstOrNull { it.vertical }?.at to snap.guides.firstOrNull { !it.vertical }?.at
        d.glue.aim(x + snap.dx, y + snap.dy, key)
        val hit = key != d.key && (key.first != null && key.first != d.key.first || key.second != null && key.second != d.key.second)
        d.key = key
        if (reduced) d.glue.drop()
        n.x = d.glue.x; n.y = d.glue.y
        guides = snap.guides
        reroute(d)
        wake()
        return hit
    }

    /** 놓는다. 던진 빠르기([vx], [vy], dp/s)로 앉고 테두리에 빛이 한 번 돈다. 앉을 자리를 돌려준다. */
    fun drop(vx: Float, vy: Float): Triple<String, Float, Float>? {
        val d = drag ?: return null
        val n = d.node
        val cap = 1400f / view.zoom; val v = hypot(vx, vy)
        val k = if (v > cap) cap / v else 1f
        n.toX = d.glue.let { g -> g.drop(); g.x }; n.toY = d.glue.y
        n.vx = vx * k; n.vy = vy * k; n.give = DROP
        n.landAt = Offset((view.worldX(d.finger.x) - n.x + n.hw) * density, (view.worldY(d.finger.y) - n.y + n.hh) * density)
        n.landPower = (0.55f + v / 2400f).coerceAtMost(1f)
        n.landed++
        settle(n)
        // 끄는 동안 길을 다 찾아 두었다.
        routed[n.id] = n.spot()
        return Triple(n.id, n.toX, n.toY)
    }

    /** 끌기를 그만둔다: 온 자리로. */
    fun cancelDrag() { val n = drag?.node ?: return; n.give = MOVE; settle(n); routed.clear(); reroute() }
    private fun settle(n: CardNode) { n.held = false; guides = emptyList(); drag = null; wake() }

    // ── 잇기 ──
    fun startPull(id: String) { pull = nodes[id]?.let(::Pull); wake() }
    fun endPull() { pull = null; wake() }

    /** 점선의 끝이 손가락을 따라온다. 24 안의 카드에는 붙는다. 붙은 카드가 새로 바뀌면 true. */
    fun pullTo(finger: Offset): Boolean {
        val p = pull ?: return false
        if (p.x == p.from.x && p.y == p.from.y) p.glue.start(p.x, p.y)
        p.back = false
        val x = view.worldX(finger.x); val y = view.worldY(finger.y)
        val t = order.filter { it !== p.from && !joined(p.from.id, it.id) }.map { it to gapTo(it.now(), x, y) }.filter { it.second <= 24f / view.zoom }.minByOrNull { it.second }?.first
        val changed = t != null && t !== p.to
        p.to = t
        fingerAt = finger
        if (t == null) p.glue.aim(x, y, null) else { val c = Curve().apply { set(p.from.now(), t.now(), 0f) }; p.glue.aim(c.x(c.t1), c.y(c.t1), t.id) }
        if (reduced) p.glue.drop()
        p.x = p.glue.x; p.y = p.glue.y
        wake()
        return changed
    }
    private var fingerAt: Offset? = null
    /** 키보드로 겨눈 카드까지 점선을 뻗는다. */
    fun pullToward(n: CardNode) { val p = pull ?: return; if (n === p.from) rewind() else pullTo(Offset(view.screenX(n.toX), view.screenY(n.toY))) }
    /** 빈 곳에서 떼면 점선이 카드로 감겨 돌아간다. */
    fun rewind() { fingerAt = null; pull?.let { it.to = null; it.back = true }; wake() }
    fun joined(p: String, q: String) = lines.any { it.joins(p, q) }

    /** 두 카드 사이에 선을 미리 긋는다. 시트에서 정하면 진짜 선이 이어받고, 그만두면 [dropPending]. */
    fun draft(from: String, to: String, drawn: Boolean) {
        val a = nodes[minOf(from, to)] ?: return; val b = nodes[maxOf(from, to)] ?: return
        pull = null; fingerAt = null
        pending = LineNode(Line("~", null, a.id, b.id, "", toB = false, toA = false), a, b).also { it.grow = if (drawn) 1f else 0f; it.hot = 1f; it.bend = Float.NaN; it.fromB = from != a.id }
        reroute(); wake()
    }
    fun aimPending(way: Way, from: String) { pending?.let { p -> val out = way != Way.In; val back = way != Way.Out; if (way == Way.Both) p.line = p.line.copy(toA = false, toB = false) else p.line = p.line.copy(toB = if (from == p.a.id) out else back, toA = if (from == p.a.id) back else out); wake() } }
    fun dropPending() { pending?.cutting = true; wake() }

    // ── 고리 ──
    suspend fun run() {
        while (true) {
            wakes.receive()
            var last = 0L
            do {
                val go = withFrameNanos { t -> val dt = if (last == 0L) 1 / 120f else ((t - last) / 1e9f).coerceIn(0.001f, 0.05f); last = t; step(dt) }
            } while (go)
        }
    }

    private fun step(dt: Float): Boolean {
        var go = false
        for (n in order) {
            if (!n.held && (n.x != n.toX || n.y != n.toY || n.vx != 0f || n.vy != 0f)) go = spring(n, dt) || go
            val lift = if (n.held) 1f else 0f
            if (n.up != lift) { n.up = ease(n.up, lift, 26f, dt); go = true }
            if (n.seen < 1f) { n.seen = straight(n.seen, 1f, dt / 0.15f); go = true }
        }
        if (fading.isNotEmpty()) { fading.forEach { it.seen = straight(it.seen, 0f, dt / 0.1f) }; if (fading.any { it.seen <= 0f }) fading = fading.filter { it.seen > 0f }; go = true }
        drag?.let { d ->
            if (creep(d.finger, dt)) { dragTo(d.finger); go = true }
            if (d.glue.step(if (reduced) 1f else 1 - exp(-28f * dt))) { d.node.x = d.glue.x; d.node.y = d.glue.y; go = true }
        }
        pull?.let { p ->
            val f = fingerAt
            if (p.back) {
                val k = if (reduced) 1f else 1 - exp(-14f * dt)
                p.x += (p.from.x - p.x) * k; p.y += (p.from.y - p.y) * k
                if (hypot(p.from.x - p.x, p.from.y - p.y) < 2f) { p.x = p.from.x; p.y = p.from.y; p.back = false } else go = true
            } else if (f != null) {
                if (creep(f, dt)) { pullTo(f); go = true }
                if (p.glue.step(if (reduced) 1f else 1 - exp(-28f * dt))) { p.x = p.glue.x; p.y = p.glue.y; go = true }
            }
        }
        for (e in lines) go = step(e, dt) || go
        if (leaving.isNotEmpty()) { leaving = leaving.onEach { it.cut = straight(it.cut, 1f, dt / 0.26f) }.filter { it.cut < 1f }; go = true }
        pending?.let { go = step(it, dt) || go; if (it.cutting && it.grow <= 0f) { pending = null; go = true } }
        frame++
        return go
    }

    private fun step(e: LineNode, dt: Float): Boolean {
        val was = e.bend + e.at * 7 + e.hot + e.cut + e.grow * 3 + e.headA + e.headB
        val draft = e === pending
        e.bend = ease(e.bend, e.route.bend, 14f, dt, 0.2f); e.at = ease(e.at, e.route.at, 14f, dt)
        e.hot = ease(e.hot, if (draft || e.line.id == hot) 1f else 0f, 24f, dt)
        if (draft) e.grow = straight(e.grow, if (e.cutting) 0f else 1f, dt / 0.16f)
        else e.grow = straight(e.grow, 1f, dt / 0.16f)
        e.headA = ease(e.headA, if (e.line.toA && !e.line.mutual) 1f else 0f, 20f, dt); e.headB = ease(e.headB, if (e.line.toB && !e.line.mutual) 1f else 0f, 20f, dt)
        return was != e.bend + e.at * 7 + e.hot + e.cut + e.grow * 3 + e.headA + e.headB
    }

    private fun ease(now: Float, to: Float, rate: Float, dt: Float, near: Float = 0.004f): Float =
        if (reduced || abs(to - now) < near) to else now + (to - now) * (1 - exp(-rate * dt))
    private fun straight(now: Float, to: Float, by: Float): Float = if (reduced) to else if (now < to) (now + by).coerceAtMost(to) else (now - by).coerceAtLeast(to)

    private fun spring(n: CardNode, dt: Float): Boolean {
        if (reduced) { n.x = n.toX; n.y = n.toY; n.vx = 0f; n.vy = 0f; return false }
        val w = sqrt(n.give.stiff); val c = 2 * n.give.damp * w
        var left = dt; var x = n.x; var y = n.y
        while (left > 0f) {
            val h = minOf(left, 0.004f)
            n.vx += ((n.toX - x) * n.give.stiff - n.vx * c) * h; n.vy += ((n.toY - y) * n.give.stiff - n.vy * c) * h
            x += n.vx * h; y += n.vy * h; left -= h
        }
        val rest = abs(n.toX - x) + abs(n.toY - y) < 0.1f && abs(n.vx) + abs(n.vy) < 6f
        n.x = if (rest) n.toX else x; n.y = if (rest) n.toY else y
        if (rest) { n.vx = 0f; n.vy = 0f; n.give = MOVE }
        return !rest
    }

    /** 끄는 손가락이 판의 끝에 가까우면 판이 그쪽으로 흐른다. */
    private fun creep(f: Offset, dt: Float): Boolean {
        val zone = 40f * density
        fun pace(at: Float, size: Float) = when { at < zone -> (zone - at) / zone; at > size - zone -> (size - zone - at) / zone; else -> 0f }.coerceIn(-1f, 1f) * 560f * density * dt
        val dx = pace(f.x, view.w); val dy = pace(f.y, view.h)
        if (dx == 0f && dy == 0f) return false
        return view.shift(dx, dy)
    }
}
