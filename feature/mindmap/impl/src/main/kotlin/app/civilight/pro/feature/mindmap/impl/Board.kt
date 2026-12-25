package app.civilight.pro.feature.mindmap.impl

import app.civilight.pro.core.format.Layout
import app.civilight.pro.core.model.CanvasDoc
import app.civilight.pro.core.model.CanvasEdge
import app.civilight.pro.core.model.CanvasNode
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.MapSidecar
import app.civilight.pro.core.model.NodeInfo
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.NodeRole
import app.civilight.pro.core.model.Relation
import app.civilight.pro.core.model.WikiPage
import kotlin.math.roundToInt

/*
 * 관계도를 고치는 규칙. 모두 (지금 값) → (바뀐 값)인 순수 함수다(시험: BoardTest).
 * 프로젝트의 관계도에서 페이지 사이의 선은 그 페이지의 관계(WikiPage.relations)와 같은 것이므로
 * 둘을 [Board] 하나로 묶어 늘 함께 바꾼다. 하나만 바꾸면 [synced]가 옛 선을 되살린다.
 */

/** 관계도 한 장과 페이지들의 관계(페이지 id → 관계). [relations]가 null이면 메모 관계도: 선은 그냥 선이다. */
internal data class Board(val map: NodeMap, val relations: Map<String, List<Relation>>?)

internal fun blankMap(id: String = Layout.MAIN_MAP) = NodeMap(id, CanvasDoc(), MapSidecar())

// ── 카드 ──

/** 사이드카가 없으면(다른 도구에서 만든 캔버스) 파일 경로로 무엇인지 짐작한다. */
internal fun NodeMap.infoOf(n: CanvasNode): NodeInfo {
    val side = sidecar.nodes[n.id] ?: return guess(n)
    val lost = side.role == NodeRole.Page && side.pageId == null || side.role == NodeRole.Chapter && side.chapterId == null
    return if (lost) guess(n).takeIf { it.role == side.role } ?: side else side
}

private fun guess(n: CanvasNode): NodeInfo {
    val parts = n.file?.takeIf { n.type == "file" }?.split('/').orEmpty()
    return when {
        parts.size == 3 && parts[0] == Layout.PAGES -> NodeInfo(NodeRole.Page, pageId = parts[2].removeSuffix(".json"))
        parts.size == 3 && parts[0] == Layout.SCENARIOS -> NodeInfo(NodeRole.Chapter, chapterId = parts[1])
        else -> NodeInfo(NodeRole.Note)
    }
}

internal fun NodeMap.node(id: String): CanvasNode? = canvas.nodes.firstOrNull { it.id == id }
internal fun NodeMap.pageIdOf(nodeId: String): String? = node(nodeId)?.let { infoOf(it) }?.takeIf { it.role == NodeRole.Page }?.pageId
internal fun NodeMap.nodeOfPage(pageId: String): String? = canvas.nodes.firstOrNull { val i = infoOf(it); i.role == NodeRole.Page && i.pageId == pageId }?.id

/** 관계도에 놓을 것. */
internal sealed interface Item {
    data class Page(val page: WikiPage) : Item
    data class Ch(val chapter: Chapter) : Item
    /** 관계도 안에만 있는 글 카드. */
    data class Text(val text: String) : Item
}

/** 가운데가 ([x], [y])인 카드를 놓는다. 이미 놓인 선 · 관계와도 맞춘다. */
internal fun Board.put(item: Item, x: Float, y: Float, id: String = Ids.node()): Board {
    val left = (x - STORED_W / 2f).roundToInt(); val top = (y - STORED_H / 2f).roundToInt()
    val (node, info) = when (item) {
        is Item.Page -> CanvasNode(id, "file", left, top, STORED_W, STORED_H, file = Layout.page(item.page.kind, item.page.id)) to NodeInfo(NodeRole.Page, pageId = item.page.id)
        is Item.Ch -> CanvasNode(id, "file", left, top, STORED_W, STORED_H, file = Layout.chapter(item.chapter.id)) to NodeInfo(NodeRole.Chapter, chapterId = item.chapter.id)
        is Item.Text -> CanvasNode(id, "text", left, top, STORED_W, STORED_H, text = item.text) to NodeInfo(NodeRole.Note)
    }
    return copy(map = map.copy(canvas = map.canvas.copy(nodes = map.canvas.nodes + node), sidecar = map.sidecar.copy(nodes = map.sidecar.nodes + (id to info)))).synced()
}

/** 카드의 가운데를 옮긴다(카드 id → 새 가운데). */
internal fun Board.moved(to: Map<String, Pair<Float, Float>>): Board = copy(
    map = map.copy(canvas = map.canvas.copy(nodes = map.canvas.nodes.map { n ->
        val (x, y) = to[n.id] ?: return@map n
        n.copy(x = (x - n.width / 2f).roundToInt(), y = (y - n.height / 2f).roundToInt())
    })),
)

internal fun Board.written(id: String, text: String): Board =
    copy(map = map.copy(canvas = map.canvas.copy(nodes = map.canvas.nodes.map { if (it.id == id) it.copy(text = text) else it })))

/** 카드와 거기 붙은 선을 뺀다. 페이지와 위키의 관계는 그대로다 — 관계도는 보기일 뿐. */
internal fun Board.without(id: String): Board = copy(
    map = map.copy(
        canvas = map.canvas.copy(nodes = map.canvas.nodes.filter { it.id != id }, edges = map.canvas.edges.filter { it.fromNode != id && it.toNode != id }),
        sidecar = map.sidecar.copy(nodes = map.sidecar.nodes - id),
    ),
)

// ── 선 ──

/**
 * 화면의 선 하나. 저장은 늘 한쪽 방향이고, 이름이 같은 두 방향의 선은 화살촉 없는 「서로」 하나로 보인다.
 * [a] · [b]는 id 순서로 정해 두어 방향을 바꿔도 휘는 쪽이 뒤집히지 않는다.
 */
internal data class Line(
    val id: String, val twin: String?, val a: String, val b: String, val label: String,
    /** a → b, b → a. 둘 다면 「서로」. */
    val toB: Boolean, val toA: Boolean,
    /** 같은 두 카드 사이의 선이 여럿일 때 벌려 놓을 폭. */
    val lane: Float = 0f,
) {
    val mutual get() = toA && toB
    /** 이름을 적을 때의 앞 카드 · 뒤 카드. */
    val from get() = if (toB) a else b
    val to get() = if (toB) b else a
}

private const val LANE = 44f

internal fun linesOf(map: NodeMap): List<Line> {
    val alive = map.canvas.nodes.mapTo(HashSet()) { it.id }
    val used = HashSet<String>()
    val out = ArrayList<Line>()
    val back = map.canvas.edges.groupBy { Triple(it.fromNode, it.toNode, it.name) }
    for (e in map.canvas.edges) {
        if (e.id in used || e.fromNode == e.toNode || e.fromNode !in alive || e.toNode !in alive) continue
        used += e.id
        val twin = back[Triple(e.toNode, e.fromNode, e.name)]?.firstOrNull { it.id !in used }
        if (twin != null) used += twin.id
        val forward = e.fromNode < e.toNode
        out += Line(
            e.id, twin?.id, if (forward) e.fromNode else e.toNode, if (forward) e.toNode else e.fromNode, e.name,
            toB = forward || twin != null, toA = !forward || twin != null,
        )
    }
    val twins = out.groupBy { it.a to it.b }.filterValues { it.size > 1 }
    if (twins.isEmpty()) return out
    return out.map { l ->
        val g = twins[l.a to l.b] ?: return@map l
        l.copy(lane = (g.indexOf(l) - (g.size - 1) / 2f) * LANE)
    }
}

internal val CanvasEdge.name: String get() = label.orEmpty().trim()

/** 관계의 방향: 고른 카드 → 다른 카드, 그 반대, 서로. */
internal enum class Way { Out, In, Both }

/** [a]와 [b]를 잇는다. 페이지 사이면 관계도 함께 적는다. 이미 있는 것은 두 번 적지 않는다. */
internal fun Board.joined(a: String, b: String, label: String, way: Way, ids: () -> String = Ids::edge): Board {
    val name = label.trim()
    var next = this
    if (way != Way.In) next = next.arrow(a, b, name, ids())
    if (way != Way.Out) next = next.arrow(b, a, name, ids())
    return next
}

private fun Board.arrow(from: String, to: String, name: String, id: String): Board {
    if (from == to || map.canvas.edges.any { it.fromNode == from && it.toNode == to && it.name == name }) return this
    val p = map.pageIdOf(from); val q = map.pageIdOf(to)
    if (relations != null && p != null && p == q) return this
    return copy(map = map.edges { it + CanvasEdge(id, from, to, label = name.ifEmpty { null }) }).related(p, q) { it + Relation(q!!, name) }
}

/** 이름을 바꾼다. 같은 방향 · 같은 이름의 선이 이미 있으면 하나로 합친다. */
internal fun Board.renamed(line: Line, label: String): Board {
    val name = label.trim()
    if (name == line.label) return this
    return line.edgeIds.fold(this) { b, id ->
        val e = b.map.canvas.edges.firstOrNull { it.id == id } ?: return@fold b
        if (b.map.canvas.edges.any { it.id != id && it.fromNode == e.fromNode && it.toNode == e.toNode && it.name == name }) return@fold b.dropped(id)
        val p = b.map.pageIdOf(e.fromNode); val q = b.map.pageIdOf(e.toNode)
        b.copy(map = b.map.edges { l -> l.map { if (it.id == id) it.copy(label = name.ifEmpty { null }) else it } })
            .related(p, q) { l -> val i = l.at(q!!, e.name); if (i < 0) l + Relation(q, name) else l.mapIndexed { j, r -> if (j == i) r.copy(label = name) else r } }
    }
}

/** 화살표를 반대로. 관계는 상대 페이지로 옮겨 적는다. 「서로」는 한쪽 방향이 된다(끊고 다시 잇지 않고도 방향을 정하게). */
internal fun Board.flipped(line: Line): Board {
    if (line.twin != null) return dropped(line.twin)
    val e = map.canvas.edges.firstOrNull { it.id == line.id } ?: return this
    val p = map.pageIdOf(e.fromNode); val q = map.pageIdOf(e.toNode)
    return copy(map = map.edges { l -> l.map { if (it.id == e.id) it.copy(fromNode = e.toNode, toNode = e.fromNode, fromSide = e.toSide, toSide = e.fromSide) else it } })
        .related(p, q) { l -> l.minusAt(l.at(q!!, e.name)) }
        .related(q, p) { it + Relation(p!!, e.name) }
}

/** 선을 끊는다. 관계도 함께 지운다. */
internal fun Board.cut(line: Line): Board = line.edgeIds.fold(this) { b, id -> b.dropped(id) }

private val Line.edgeIds get() = listOfNotNull(id, twin)

private fun Board.dropped(edgeId: String): Board {
    val e = map.canvas.edges.firstOrNull { it.id == edgeId } ?: return this
    val p = map.pageIdOf(e.fromNode); val q = map.pageIdOf(e.toNode)
    return copy(map = map.edges { l -> l.filter { it.id != edgeId } }).related(p, q) { l -> l.minusAt(l.at(q!!, e.name)) }
}

private inline fun NodeMap.edges(change: (List<CanvasEdge>) -> List<CanvasEdge>) = copy(canvas = canvas.copy(edges = change(canvas.edges)))
private fun List<Relation>.at(to: String, name: String) = indexOfFirst { it.to == to && it.label.trim() == name }
private fun List<Relation>.minusAt(i: Int) = if (i < 0) this else filterIndexed { j, _ -> j != i }

/** [p] 페이지의 관계를 바꾼다. 둘 다 있는 페이지일 때만. */
private inline fun Board.related(p: String?, q: String?, change: (List<Relation>) -> List<Relation>): Board {
    if (relations == null || p == null || q == null || q !in relations) return this
    val old = relations[p] ?: return this
    return copy(relations = relations + (p to change(old)))
}

/**
 * 페이지 사이의 선을 관계에 맞춘다: 관계는 있는데 선이 없으면 더하고, 선은 있는데 관계가 없으면 뺀다.
 * (보낸 페이지, 받는 페이지, 이름)의 개수로 맞추므로 여러 번 불러도 같다. 바뀔 것이 없으면 받은 것을 그대로 돌려준다.
 */
internal fun Board.synced(ids: () -> String = Ids::edge): Board {
    val rel = relations ?: return this
    val pageOf = HashMap<String, String>()
    val nodeOf = LinkedHashMap<String, String>()
    for (n in map.canvas.nodes) {
        val p = map.infoOf(n).takeIf { it.role == NodeRole.Page }?.pageId ?: continue
        pageOf[n.id] = p
        if (p !in nodeOf) nodeOf[p] = n.id
    }
    val want = LinkedHashMap<Triple<String, String, String>, Int>()
    for (p in nodeOf.keys) for (r in rel[p].orEmpty()) {
        if (r.to == p || r.to !in nodeOf || r.to !in rel) continue
        val k = Triple(p, r.to, r.label.trim())
        want[k] = (want[k] ?: 0) + 1
    }
    var changed = false
    val kept = map.canvas.edges.filter { e ->
        val p = pageOf[e.fromNode]; val q = pageOf[e.toNode]
        // 페이지 사이가 아니거나 한쪽 페이지가 지워졌으면(「??」) 그대로 둔다. 되살리면 다시 맞는다.
        if (p == null || q == null || p !in rel || q !in rel) return@filter true
        val k = Triple(p, q, e.name)
        val left = want[k] ?: 0
        if (left > 0) { want[k] = left - 1; true } else { changed = true; false }
    }
    val added = want.flatMap { (k, n) -> List(n) { CanvasEdge(ids(), nodeOf.getValue(k.first), nodeOf.getValue(k.second), label = k.third.ifEmpty { null }) } }
    return if (!changed && added.isEmpty()) this else copy(map = map.edges { kept + added })
}

// ── 되돌리기 ──

/**
 * [before] → [after]로 바꾼 것 하나를 지금 값에서 물린다. 그 사이 다른 곳(위키 · 다른 카드)에서 바뀐 것은 건드리지 않는다.
 */
internal fun Board.reverted(before: Board, after: Board): Board {
    val old = before.map.canvas.nodes.associateBy { it.id }; val new = after.map.canvas.nodes.associateBy { it.id }
    val nodes = map.canvas.nodes.filter { it.id !in new || it.id in old }.map { n ->
        val o = old[n.id]; val w = new[n.id]
        if (o == null || w == null || o == w) n else n.copy(x = if (o.x != w.x) o.x else n.x, y = if (o.y != w.y) o.y else n.y, text = if (o.text != w.text) o.text else n.text)
    }.plusLost(before.map.canvas.nodes, new.keys) { it.id }
    val alive = nodes.mapTo(HashSet()) { it.id }
    val was = before.map.canvas.edges.associateBy { it.id }; val now = after.map.canvas.edges.associateBy { it.id }
    val edges = map.canvas.edges.filter { it.id !in now || it.id in was }.map { e -> was[e.id]?.takeIf { it != now[e.id] && e.id in now } ?: e }
        .plusLost(before.map.canvas.edges, now.keys) { it.id }.filter { it.fromNode in alive && it.toNode in alive }
    val info = map.sidecar.nodes.filterKeys { it in alive } + before.map.sidecar.nodes.filterKeys { it in alive && it !in map.sidecar.nodes }
    val rel = relations?.mapValues { (p, list) ->
        val o = before.relations?.get(p); val w = after.relations?.get(p)
        if (o == null || w == null || o == w) return@mapValues list
        val gone = w.toMutableList().apply { o.forEach { remove(it) } }
        val back = o.withIndex().toMutableList().apply { w.forEach { r -> indexOfFirst { it.value == r }.takeIf { it >= 0 }?.let(::removeAt) } }
        list.toMutableList().apply { gone.forEach { remove(it) }; back.forEach { (i, r) -> if (r.to in relations) add(i.coerceAtMost(size), r) } }
    }
    return Board(map.copy(canvas = CanvasDoc(nodes, edges), sidecar = map.sidecar.copy(nodes = info)), rel)
}

/** [old]에 있다가 빠진 것([stay]에 없는 것)을 제 순서에 되돌려 넣는다. */
private inline fun <T> List<T>.plusLost(old: List<T>, stay: Set<String>, id: (T) -> String): List<T> {
    val here = mapTo(HashSet()) { id(it) }
    val out = toMutableList()
    old.forEachIndexed { i, x -> if (id(x) !in stay && id(x) !in here) out.add(i.coerceAtMost(out.size), x) }
    return out
}
