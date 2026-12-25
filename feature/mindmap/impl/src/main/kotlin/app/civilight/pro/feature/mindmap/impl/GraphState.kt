package app.civilight.pro.feature.mindmap.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.max

/** 선이 이보다 많으면 모두의 길을 한 장면 안에 찾지 못한다. */
private const val MANY_LINES = 60
/** 고른 카드와 이어지지 않은 것의 짙기. */
internal const val FAINT = 0.24f

/**
 * 관계도의 지금 모습. 저장소의 값은 [sync]로 들어와 [CardNode]와 [LineNode]가 되고, 카드 · 선의 모든 움직임은 [run]의 고리 하나가 그린다.
 * 움직일 것이 없으면 고리는 쉰다.
 */
@Stable
internal class GraphState(val density: Float, private val scope: CoroutineScope) {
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
    /** 끊겼던 선들. 되돌리면 갈라진 두 끝이 가운데에서 다시 만난다. */
    private val parted = HashSet<String>()
    /** 선 · 정렬선을 다시 그리라는 표시(그리기 단계에서 읽는다). */
    var frame by mutableIntStateOf(0); private set

    var hot: String? = null; private set
    /** 잇는 손짓. */
    val tie = Tie(this)
    /** 이름을 고치는 중인 선: 이름표 자리에 입력란이 앉아 있다. */
    var hushed: String? = null; private set
    var guides = emptyList<Guide>(); private set
    private var drag: Drag? = null
    /** [sync]가 불린 횟수. */
    var syncs = 0; private set
    private val wakes = Channel<Unit>(Channel.CONFLATED)

    fun wake() { frame++; wakes.trySend(Unit) }

    /** 저장소의 카드 · 선을 받아들인다. 자리가 달라진 카드는 [give]로 옮겨 가고, 처음이거나 [jump]면 바로 놓는다. */
    fun sync(cards: List<CardInfo>, size: (CardInfo) -> Tile, all: List<Line>, name: (text: String, strong: Boolean) -> Label, give: Give, jump: Boolean) {
        val first = nodes.isEmpty() || jump
        val ids = cards.mapTo(HashSet()) { it.id }
        val gone = nodes.values.filter { it.id !in ids }
        if (gone.isNotEmpty()) { fading = if (first) emptyList() else fading + gone; gone.forEach { nodes.remove(it.id) } }
        if (drag?.node?.id !in ids) { drag = null; guides = emptyList() }
        tie.keep(ids)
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
            val e = old[l.id]?.also { it.line = l; it.a = a; it.b = b } ?: LineNode(l, a, b).also {
                val p = tie.hand(l); val apart = parted.remove(l.id)
                it.grow = if (first || p != null || apart) 1f else 0f
                if (p != null) { it.hot = p.hot; it.headA = p.headA; it.headB = p.headB }
                else if (apart && !first) it.cut = leaving.firstOrNull { o -> o.line.id == l.id }?.cut ?: 1f
                it.bend = Float.NaN
            }
            val label = l.label.takeIf { it.isNotEmpty() }?.let { name(it, false) }
            e.name = label?.text
            e.strong = if (label == null) null else ({ name(l.label, true).text })
            val w = label?.let { it.w / density + 16f } ?: 0f
            if (w != e.nameW || l.lane != e.lane) { e.nameW = w; e.lane = l.lane; e.fresh = true }
            e.nameH = label?.let { it.h / density + 4f } ?: (LABEL_HH * 2)
            e
        }
        val stay = lines.mapTo(HashSet()) { it.line.id }
        val lost = if (first) emptyList() else old.values.filter { it.line.id !in stay }
        leaving = leaving.filter { it.line.id !in stay } + lost
        lost.forEach { parted += it.line.id }
        stale = true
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
    fun hush(id: String?) { if (hushed != id) { hushed = id; wake() } }

    // ── 또렷함 ──
    private var focus: String? = null; private var grips = false
    /** 지금 또렷한 카드들(null이면 모두)과, 그것을 셈한 까닭. */
    private var near: Set<String>? = null; private var clear: String? = null; private var stale = false
    /** 고른 카드와 이어진 것만 또렷하고 나머지는 옅어진다. 자리는 그대로. [grips]면 양 끝에 점이 달린다. */
    fun focusOn(id: String?, grips: Boolean) { if (focus != id || this.grips != grips) { focus = id; this.grips = grips; wake() } }
    /** 끌거나 잇는 동안에는 모두 또렷하다: 맞출 카드와 이을 카드를 봐야 한다. */
    private fun shade(dt: Float): Boolean {
        val on = focus?.takeIf { drag == null && tie.idle && it in nodes }
        if (on != clear || stale) {
            clear = on; stale = false
            near = on?.let { f -> lines.mapNotNullTo(hashSetOf(f)) { l -> if (l.line.a == f) l.line.b else if (l.line.b == f) l.line.a else null } }
        }
        val seen = near; var go = false
        for (n in order) { val to = if (seen == null || n.id in seen) 1f else FAINT; if (n.dim != to) { n.dim = ease(n.dim, to, 20f, dt, reduced); go = true } }
        for (e in lines) { val to = if (on == null || e.line.a == on || e.line.b == on) 1f else FAINT; if (e.dim != to) { e.dim = ease(e.dim, to, 20f, dt, reduced); go = true } }
        return go
    }
    private fun raise(n: CardNode) { if (order.lastOrNull() !== n) { n.z = order.maxOf { it.z } + 1; order = order.filter { it !== n } + n } }

    // ── 길 ──
    /** 마지막으로 길을 찾았을 때의 자리. 놓은 자리를 정수로 적은 차이는 달라진 것으로 치지 않는다. */
    private var routed = HashMap<String, CardBox>()
    private fun same(a: CardBox, b: CardBox?) = b != null && abs(a.x - b.x) <= 1f && abs(a.y - b.y) <= 1f && a.hw == b.hw && a.hh == b.hh

    private var routing: Job? = null

    internal fun reroute() {
        val spots = order.associateWith { it.spot() }
        val all = spots.values.toList()
        val moved = spots.filterTo(HashMap()) { (n, b) -> !same(b, routed[n.id]) }
        routed = spots.entries.associateTo(HashMap()) { it.key.id to it.value }
        tie.pending?.let { p -> val a = spots[p.a]; val b = spots[p.b]; if (a != null && b != null) aim(p, routeOf(a, b, 0f, 0f, all, p.bend.orZero(), p.curve)) }
        val busy = routing?.isActive == true
        if ((busy || moved.size > 4) && lines.size > MANY_LINES) return routeAll(spots, all)
        routing?.cancel()
        // 몇 장만 달라졌으면 거기 닿는 선과, 무엇인가를 비켜 가던 선만 다시 찾는다(글을 쓰는 동안 카드가 자랄 때).
        val whole = busy || moved.size > 4
        for (e in lines) if (whole || e.fresh || e.a in moved || e.b in moved || e.route.bend != e.line.lane || e.route.at != 0.5f || moved.values.any { hits(e, spots.getValue(e.a), spots.getValue(e.b), it) }) { e.fresh = false; aim(e, routeOf(spots.getValue(e.a), spots.getValue(e.b), e.line.lane, e.nameW, all, e.bend.orZero(), e.curve)) }
    }

    /** 선이 많을 때 한꺼번에(열 때 · 자동 정렬): 한 장면을 넘으므로 화면 밖에서 찾고, 다 찾으면 휘어 간다. */
    private fun routeAll(spots: Map<CardNode, CardBox>, all: List<CardBox>) {
        class Ask(val e: LineNode, val a: CardBox, val b: CardBox, val lane: Float, val w: Float, val bend: Float)
        val asks = lines.map { e -> e.fresh = false; Ask(e, spots.getValue(e.a), spots.getValue(e.b), e.line.lane, e.nameW, e.bend.orZero()) }
        routing?.cancel()
        routing = scope.launch {
            val found = withContext(Dispatchers.Default) { val c = Curve(); asks.map { routeOf(it.a, it.b, it.lane, it.w, all, it.bend, c) } }
            asks.forEachIndexed { i, k -> aim(k.e, found[i]) }
            drag?.let(::prepare)
            wake()
        }
    }
    /** 휘지 않은 선이나 그 이름이 [o]에 걸리는지. */
    private fun hits(e: LineNode, a: CardBox, b: CardBox, o: CardBox): Boolean {
        val c = e.curve.apply { set(a, b, e.line.lane) }
        return c.open && (c.crosses(o) || e.nameW > 0f && CardBox(c.x(0.5f), c.y(0.5f), e.nameW / 2, LABEL_HH).overlaps(o, LABEL_GAP))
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
        var rim: Rim? = null
    }

    fun lift(n: CardNode, finger: Offset) {
        val d = Drag(n, n.toX, n.toY).also(::prepare)
        d.finger = finger; d.gripX = n.x - view.worldX(finger.x); d.gripY = n.y - view.worldY(finger.y)
        d.glue.start(n.x, n.y); d.rim = Rim(finger)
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

    /** 저장된 자리([x], [y])로. 놓았지만 적지 못했을 때. */
    fun home(id: String, x: Float, y: Float) { val n = nodes[id] ?: return; n.toX = x; n.toY = y; n.vx = 0f; n.vy = 0f; n.give = MOVE; reroute(); wake() }

    /** 끌기를 그만둔다: 온 자리로. */
    fun cancelDrag() { val n = drag?.node ?: return; n.give = MOVE; settle(n); routed.clear(); reroute() }
    private fun settle(n: CardNode) { n.held = false; guides = emptyList(); drag = null; wake() }

    fun joined(p: String, q: String) = lines.any { it.joins(p, q) }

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

    /** 한 장면(시험에서 고리 없이 부른다). */
    internal fun tick(dt: Float = 1 / 120f) = step(dt)

    private fun step(dt: Float): Boolean {
        var go = false
        for (n in order) {
            if (!n.held && (n.x != n.toX || n.y != n.toY || n.vx != 0f || n.vy != 0f)) go = n.spring(dt, reduced) || go
            val lift = if (n.held) 1f else 0f
            if (n.up != lift) { n.up = ease(n.up, lift, 26f, dt, reduced); go = true }
            if (n.seen < 1f) { n.seen = straight(n.seen, 1f, dt / 0.15f, reduced); go = true }
        }
        if (fading.isNotEmpty()) { fading.forEach { it.seen = straight(it.seen, 0f, dt / 0.1f, reduced) }; if (fading.any { it.seen <= 0f }) fading = fading.filter { it.seen > 0f }; go = true }
        drag?.let { d ->
            if (creep(d.finger, d.rim, dt)) { dragTo(d.finger); go = true }
            if (d.glue.step(if (reduced) 1f else 1 - exp(-28f * dt))) { d.node.x = d.glue.x; d.node.y = d.glue.y; go = true }
        }
        go = tie.step(dt, if (grips) focus?.let(nodes::get) else null) || go
        go = shade(dt) || go
        for (e in lines) go = e.step(dt, e.line.id == hot, null, reduced) || go
        if (leaving.isNotEmpty()) { leaving = leaving.onEach { it.cut = straight(it.cut, 1f, dt / 0.26f, reduced) }.filter { it.cut < 1f }; go = true }
        frame++
        return go
    }

    /** 끄는 손가락이 판의 끝에 가까우면 판이 그쪽으로 흐른다. */
    internal fun creep(f: Offset, rim: Rim?, dt: Float): Boolean {
        val (dx, dy) = rim?.pace(f, view.w, view.h, density) ?: return false
        val far = 560f * density * dt
        return (dx != 0f || dy != 0f) && view.shift(dx * far, dy * far)
    }
}
