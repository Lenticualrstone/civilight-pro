package app.civilight.pro.feature.mindmap.impl

import androidx.compose.ui.geometry.Offset
import app.civilight.pro.core.format.Layout
import app.civilight.pro.core.model.CanvasDoc
import app.civilight.pro.core.model.CanvasEdge
import app.civilight.pro.core.model.CanvasNode
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.MapSidecar
import app.civilight.pro.core.model.NodeInfo
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.NodeRole
import app.civilight.pro.core.model.WikiPage
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Compose 화면과 상관없는 노드 맵 규칙. 좌표 단위는 dp(= JSON Canvas 한 칸).
// 노드 크기는 역할마다 정해 두고 저장된 x · y · width · height를 그대로 믿는다.
// 그래서 선 끝점 · 맞추기 · 누름 판정 · 겹침 검사가 모두 이 파일의 순수 함수다.

/** 끌어 옮길 때 맞추는 격자(dp). */
internal const val Grid = 8

/**
 * 받침에 따라 조사를 붙인다: josa("무진", "은", "는") = "무진은".
 * [wordOnly] = false면 조사만 돌려준다. 한글이 아니면 받침 없음으로 본다.
 */
internal fun josa(word: String, withFinal: String, withoutFinal: String, wordOnly: Boolean = true): String {
    val c = word.trimEnd().lastOrNull()
    val hasFinal = c != null && c in '\uAC00'..'\uD7A3' && (c - '\uAC00') % 28 != 0
    val j = if (hasFinal) withFinal else withoutFinal
    return if (wordOnly) word + j else j
}

/** 확대 범위. */
internal const val MinScale = 0.4f
internal const val MaxScale = 2f

/** 관계 이름 추천 칩. */
internal val RelationChips = listOf("스승", "제자", "동료", "적", "가족", "소속", "원인", "결과")

internal fun blankMap() = NodeMap(Layout.MAIN_MAP, CanvasDoc(), MapSidecar())

internal fun snap(v: Float): Int = (v / Grid).roundToInt() * Grid

// ─────────────────────────── 역할 · 크기 ───────────────────────────

internal const val DocW = 168
internal const val DocH = 56

/** 역할별 노드 크기(dp). 메모만 글 길이에 따라 높이가 바뀐다. */
internal fun sizeFor(role: String, text: String = ""): Pair<Int, Int> = when (role) {
    NodeRole.Page, NodeRole.Chapter -> DocW to DocH
    NodeRole.Footnote -> 152 to 48
    NodeRole.Branch -> 152 to 80
    else -> 200 to noteHeight(text)
}

/** 메모 높이: 한 줄 약 13자(너비 200dp, 14sp), 최대 8줄. */
internal fun noteHeight(text: String): Int {
    val lines = text.split('\n').sumOf { max(1, ceil(it.length / 13.0).toInt()) }.coerceIn(1, 8)
    val h = 24 + lines * 21
    return max(56, ((h + Grid - 1) / Grid) * Grid)
}

/** 사이드카가 없으면(다른 도구에서 만든 캔버스) 파일 경로로 역할을 짐작한다. */
internal fun NodeMap.infoOf(n: CanvasNode): NodeInfo {
    val side = sidecar.nodes[n.id]
    if (side != null) {
        if (side.role == NodeRole.Page && side.pageId == null) guessInfo(n).let { if (it.role == NodeRole.Page) return it }
        if (side.role == NodeRole.Chapter && side.chapterId == null) guessInfo(n).let { if (it.role == NodeRole.Chapter) return it }
        return side
    }
    return guessInfo(n)
}

private fun guessInfo(n: CanvasNode): NodeInfo {
    val f = n.file
    if (n.type == "file" && f != null) {
        val parts = f.split('/')
        if (parts.size == 3 && parts[0] == Layout.PAGES) return NodeInfo(NodeRole.Page, pageId = parts[2].removeSuffix(".json"))
        if (parts.size == 3 && parts[0] == Layout.SCENARIOS) return NodeInfo(NodeRole.Chapter, chapterId = parts[1])
    }
    return NodeInfo(NodeRole.Note)
}

/** 화면에 그릴 노드 하나(저장 모델 + 문서 정보). */
internal data class MapNode(
    val id: String,
    val role: String,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    /** 문서 노드 = 문서 제목, 글 노드 = 글. */
    val title: String,
    /** 분류 이름 · 「원고」 등. */
    val sub: String,
    /** 분류 아이콘 키(문서 노드). */
    val iconKey: String?,
    /** 가리키는 문서 · 장이 없다(지워짐). */
    val missing: Boolean,
    val archived: Boolean,
    val pageId: String?,
    val chapterId: String?,
    /** 이름 앞 대표색 점(ARGB). 「인물 대표색 보이기」가 켜졌고 인물 · 국가 · 세력 문서에 대표색이 있을 때만. */
    val accent: Long? = null,
) {
    val isText get() = role == NodeRole.Note || role == NodeRole.Footnote || role == NodeRole.Branch
    val rect get() = Box(x, y, w, h)
}

internal fun roleName(role: String) = when (role) {
    NodeRole.Page -> "문서"
    NodeRole.Chapter -> "장"
    NodeRole.Footnote -> "각주"
    NodeRole.Branch -> "분기"
    else -> "메모"
}

/**
 * 저장 모델 → 그릴 노드. [manuscript] · [archive] · [memo]는 화면 이름(AppCopy) — 분류 이름 「메모」(조사 노트)는
 * 저장 값 그대로 두고 화면에서만 [memo]로 보인다.
 */
internal fun resolveNodes(
    map: NodeMap,
    pages: Map<String, WikiPage>,
    chapters: Map<String, Chapter>,
    categories: List<Category>,
    manuscript: String = "원고",
    archive: String = "보관",
    memo: String = "메모",
    /** 프로젝트 설정 「인물 대표색 보이기」(처음 꺼짐). */
    showAccent: Boolean = false,
): List<MapNode> {
    val cats = categories.associateBy { it.id }
    return map.canvas.nodes.map { n ->
        val info = map.infoOf(n)
        when (info.role) {
            NodeRole.Page -> {
                val p = info.pageId?.let { pages[it] }
                val c = p?.let { cats[it.kind] }
                val cname = c?.let { if (it.id == Category.Note) memo else it.name }
                MapNode(
                    n.id, NodeRole.Page, n.x, n.y, n.width, n.height,
                    title = p?.title ?: "없는 문서",
                    sub = when {
                        p == null -> "삭제된 문서"
                        p.archived -> "${cname ?: "문서"} · ${archive}됨"
                        else -> cname ?: "문서"
                    },
                    iconKey = c?.icon, missing = p == null, archived = p?.archived == true, pageId = info.pageId, chapterId = null,
                    accent = if (showAccent) p?.shownAccent else null,
                )
            }
            NodeRole.Chapter -> {
                val c = info.chapterId?.let { chapters[it] }
                MapNode(
                    n.id, NodeRole.Chapter, n.x, n.y, n.width, n.height,
                    title = c?.title ?: "없는 문서",
                    sub = when {
                        c == null -> "삭제된 장"
                        c.archived -> "$manuscript · ${archive}됨"
                        else -> manuscript
                    },
                    iconKey = null, missing = c == null, archived = c?.archived == true, pageId = null, chapterId = info.chapterId,
                )
            }
            else -> MapNode(
                n.id, info.role, n.x, n.y, n.width, n.height,
                title = n.text.orEmpty(), sub = roleName(info.role), iconKey = null,
                missing = false, archived = false, pageId = null, chapterId = null,
            )
        }
    }
}

// ─────────────────────────── 노드 만들기 ───────────────────────────

/** 캔버스에 넣을 문서. */
internal sealed interface Doc {
    data class Page(val page: WikiPage) : Doc
    data class Ch(val chapter: Chapter) : Doc
}

internal fun docNode(doc: Doc, x: Int, y: Int): Pair<CanvasNode, NodeInfo> {
    val id = Ids.node()
    return when (doc) {
        is Doc.Page -> CanvasNode(id, "file", x, y, DocW, DocH, file = Layout.page(doc.page.kind, doc.page.id)) to
            NodeInfo(NodeRole.Page, pageId = doc.page.id)
        is Doc.Ch -> CanvasNode(id, "file", x, y, DocW, DocH, file = Layout.chapter(doc.chapter.id)) to
            NodeInfo(NodeRole.Chapter, chapterId = doc.chapter.id)
    }
}

internal fun textNode(role: String, text: String, x: Int, y: Int): Pair<CanvasNode, NodeInfo> {
    val (w, h) = sizeFor(role, text)
    return CanvasNode(Ids.node(), "text", x, y, w, h, text = text) to NodeInfo(role)
}

internal fun NodeMap.withNode(node: CanvasNode, info: NodeInfo) = copy(
    canvas = canvas.copy(nodes = canvas.nodes + node),
    sidecar = sidecar.copy(nodes = sidecar.nodes + (node.id to info)),
)

internal fun NodeMap.withEdge(edge: CanvasEdge) = copy(canvas = canvas.copy(edges = canvas.edges + edge))

/** 노드와 그 노드에 붙은 선을 뺀다. */
internal fun NodeMap.withoutNodes(ids: Set<String>) = copy(
    canvas = canvas.copy(
        nodes = canvas.nodes.filter { it.id !in ids },
        edges = canvas.edges.filter { it.fromNode !in ids && it.toNode !in ids },
    ),
    sidecar = sidecar.copy(nodes = sidecar.nodes - ids),
)

internal fun NodeMap.mapNode(id: String, change: (CanvasNode) -> CanvasNode) =
    copy(canvas = canvas.copy(nodes = canvas.nodes.map { if (it.id == id) change(it) else it }))

internal fun NodeMap.mapEdge(id: String, change: (CanvasEdge) -> CanvasEdge) =
    copy(canvas = canvas.copy(edges = canvas.edges.map { if (it.id == id) change(it) else it }))

/** 문서 id → 그 문서의 (첫) 노드 id. */
internal fun NodeMap.nodeOfPage(pageId: String): String? =
    canvas.nodes.firstOrNull { val i = infoOf(it); i.role == NodeRole.Page && i.pageId == pageId }?.id

internal fun NodeMap.nodeOfChapter(chapterId: String): String? =
    canvas.nodes.firstOrNull { val i = infoOf(it); i.role == NodeRole.Chapter && i.chapterId == chapterId }?.id

/** 노드 id → 문서 id (문서 노드만). */
internal fun NodeMap.pageIdOf(nodeId: String): String? =
    canvas.nodes.firstOrNull { it.id == nodeId }?.let { infoOf(it) }?.takeIf { it.role == NodeRole.Page }?.pageId

// ─────────────────────────── 위키 관계와 맞추기 ───────────────────────────

/**
 * 문서 노드 사이 선 = 문서의 관계([WikiPage.relations]).
 * - 관계는 있는데 선이 없으면(둘 다 지도에 있을 때) 선을 더한다.
 * - 문서 노드 사이 선인데 관계가 없으면(위키에서 지웠거나 이름을 바꿈) 선을 뺀다.
 * (보낸 문서, 받는 문서, 이름) 묶음의 개수로 맞추므로 여러 번 불러도 결과가 같다.
 * 바뀐 것이 없으면 받은 [map]을 그대로 돌려준다.
 */
internal fun syncRelations(map: NodeMap, pages: List<WikiPage>): NodeMap {
    val pageOfNode = HashMap<String, String>()
    val nodeOfPage = LinkedHashMap<String, String>()
    for (n in map.canvas.nodes) {
        val i = map.infoOf(n)
        if (i.role == NodeRole.Page && i.pageId != null) {
            pageOfNode[n.id] = i.pageId!!
            nodeOfPage.getOrPut(i.pageId!!) { n.id }
        }
    }
    if (nodeOfPage.isEmpty()) return map
    val byId = pages.associateBy { it.id }
    val wanted = HashMap<Triple<String, String, String>, Int>()
    for (p in pages) {
        if (p.id !in nodeOfPage) continue
        for (r in p.relations) {
            if (r.to == p.id || r.to !in nodeOfPage) continue
            val k = Triple(p.id, r.to, r.label.trim())
            wanted[k] = (wanted[k] ?: 0) + 1
        }
    }
    var changed = false
    val kept = ArrayList<CanvasEdge>(map.canvas.edges.size)
    for (e in map.canvas.edges) {
        val a = pageOfNode[e.fromNode]
        val b = pageOfNode[e.toNode]
        // 문서 노드 사이가 아니거나, 한쪽 문서가 지워졌으면(「없는 문서」) 그대로 둔다.
        if (a == null || b == null || a !in byId || b !in byId) { kept += e; continue }
        val k = Triple(a, b, e.label.orEmpty().trim())
        val c = wanted[k] ?: 0
        if (c > 0) { wanted[k] = c - 1; kept += e } else changed = true
    }
    val added = wanted.flatMap { (k, c) ->
        List(c) { CanvasEdge(Ids.edge(), nodeOfPage.getValue(k.first), nodeOfPage.getValue(k.second), label = k.third.ifEmpty { null }) }
    }
    if (!changed && added.isEmpty()) return map
    return map.copy(canvas = map.canvas.copy(edges = kept + added))
}

// ─────────────────────────── 자리 찾기 ───────────────────────────

/** 캔버스 위 사각형(dp). */
internal data class Box(val x: Int, val y: Int, val w: Int, val h: Int) {
    val cx get() = x + w / 2f
    val cy get() = y + h / 2f
    fun overlaps(o: Box, gap: Int): Boolean =
        x < o.x + o.w + gap && o.x < x + w + gap && y < o.y + o.h + gap && o.y < y + h + gap
}

/**
 * ([cx], [cy]) 가까이에서 다른 노드와 겹치지 않는 자리(왼쪽 위, 격자에 맞춤).
 * 가운데부터 고리 모양으로 넓혀 가며 찾는다.
 */
internal fun freeSpot(occupied: List<Box>, cx: Float, cy: Float, w: Int, h: Int, gap: Int = 24): Pair<Int, Int> {
    val step = 32
    for (r in 0..60) {
        var best: Pair<Int, Int>? = null
        var bestD = Int.MAX_VALUE
        for (i in -r..r) for (j in -r..r) {
            if (max(abs(i), abs(j)) != r) continue
            val x = snap(cx - w / 2f + i * step)
            val y = snap(cy - h / 2f + j * step)
            val b = Box(x, y, w, h)
            if (occupied.none { it.overlaps(b, gap) }) {
                val d = i * i + j * j
                if (d < bestD) { bestD = d; best = x to y }
            }
        }
        if (best != null) return best
    }
    return snap(cx - w / 2f) to snap(cy - h / 2f)
}

internal fun NodeMap.boxes() = canvas.nodes.map { Box(it.x, it.y, it.width, it.height) }

/** 모든 노드를 감싸는 사각형. 노드가 없으면 null. */
internal fun boundsOf(boxes: List<Box>): Box? {
    if (boxes.isEmpty()) return null
    val l = boxes.minOf { it.x }
    val t = boxes.minOf { it.y }
    val r = boxes.maxOf { it.x + it.w }
    val b = boxes.maxOf { it.y + it.h }
    return Box(l, t, r - l, b - t)
}

/**
 * 「문서로 시작」: 보관하지 않은 장(첫 열)과 문서(분류마다 한 열)를 늘어놓고,
 * 이미 있는 관계로 선을 잇는다.
 * [viewWidthDp]를 주면 열을 그 폭에 맞춰 여러 줄로 접는다(폰에서 「맞추기」가 글이 읽히는 배율로 다 보이게). 한 줄에 최소 2열.
 */
internal fun startLayout(
    base: NodeMap,
    pages: List<WikiPage>,
    chapters: List<Chapter>,
    categories: List<Category>,
    viewWidthDp: Float? = null,
): NodeMap {
    val colW = DocW + 96
    val rowH = DocH + 24
    val columns = mutableListOf<List<Doc>>()
    val liveChapters = chapters.filter { !it.archived }.sortedBy { it.index }
    if (liveChapters.isNotEmpty()) columns += liveChapters.map { Doc.Ch(it) }
    val live = pages.filter { !it.archived }
    val known = categories.map { it.id }.toSet()
    for (c in categories) {
        val col = live.filter { it.kind == c.id }.sortedBy { it.title }
        if (col.isNotEmpty()) columns += col.map { Doc.Page(it) }
    }
    val other = live.filter { it.kind !in known }.sortedBy { it.title }
    if (other.isNotEmpty()) columns += other.map { Doc.Page(it) }
    val perBand = if (viewWidthDp == null) columns.size.coerceAtLeast(1)
    else max(2, ((viewWidthDp - 64f) / colW).toInt())
    var m = base
    var bandTop = 0
    columns.chunked(perBand).forEach { band ->
        band.forEachIndexed { ci, col ->
            col.forEachIndexed { ri, d ->
                val (n, i) = docNode(d, ci * colW, bandTop + ri * rowH)
                m = m.withNode(n, i)
            }
        }
        bandTop += band.maxOf { it.size } * rowH + 72
    }
    return syncRelations(m, pages)
}

// ─────────────────────────── 선 모양 ───────────────────────────

/** 3차 베지어 곡선(dp). */
internal class Curve(val p0: Offset, val p1: Offset, val p2: Offset, val p3: Offset) {
    /** t = 0.5 지점(이름표 자리). */
    val mid: Offset get() = (p0 + p1 * 3f + p2 * 3f + p3) / 8f
}

private fun Box.anchor(side: String): Offset = when (side) {
    "left" -> Offset(x.toFloat(), cy)
    "right" -> Offset((x + w).toFloat(), cy)
    "top" -> Offset(cx, y.toFloat())
    else -> Offset(cx, (y + h).toFloat())
}

private fun normal(side: String): Offset = when (side) {
    "left" -> Offset(-1f, 0f)
    "right" -> Offset(1f, 0f)
    "top" -> Offset(0f, -1f)
    else -> Offset(0f, 1f)
}

private val Sides = setOf("left", "right", "top", "bottom")

/** 같은 두 노드 사이 선이 여럿일 때(서로 가리키는 관계 · 이름이 다른 선) 한 칸 휘는 정도(dp). */
private const val BendStep = 48f

/**
 * 선마다 휘는 정도(dp, 자기 방향의 왼쪽이 +). 같은 두 노드 사이 선이 하나면 0.
 * 여럿이면 기준 방향(id가 작은 노드 → 큰 노드)에서 칸을 나눠 주고, 거꾸로 가는 선은 부호를 뒤집는다.
 * 그래서 A→B와 B→A는 서로 반대쪽으로 휘어 이름표가 겹치지 않는다.
 */
internal fun edgeBends(edges: List<CanvasEdge>): Map<String, Float> {
    val out = HashMap<String, Float>()
    edges.groupBy { if (it.fromNode <= it.toNode) it.fromNode + "\u0000" + it.toNode else it.toNode + "\u0000" + it.fromNode }
        .values.forEach { group ->
            if (group.size == 1) { out[group[0].id] = 0f; return@forEach }
            val sorted = group.sortedWith(compareBy<CanvasEdge>({ it.fromNode > it.toNode }, { it.id }))
            val n = sorted.size
            sorted.forEachIndexed { i, e ->
                val slot = (i - (n - 1) / 2f) * BendStep
                out[e.id] = if (e.fromNode <= e.toNode) slot else -slot
            }
        }
    return out
}

/**
 * 두 노드를 잇는 곡선. JSON Canvas의 fromSide/toSide가 있으면 따르고,
 * 없으면 두 노드의 위치로 마주 보는 변을 고른다(옮기면 따라 바뀐다).
 * [bend] = 자기 방향의 왼쪽으로 휘는 정도(dp, [edgeBends]).
 */
internal fun curveBetween(a: Box, b: Box, fromSide: String? = null, toSide: String? = null, bend: Float = 0f): Curve {
    val dx = b.cx - a.cx
    val dy = b.cy - a.cy
    val horizontal = abs(dx) / max(1f, (a.w + b.w) / 2f) >= abs(dy) / max(1f, (a.h + b.h) / 2f)
    val sa = fromSide?.takeIf { it in Sides } ?: if (horizontal) (if (dx >= 0) "right" else "left") else (if (dy >= 0) "bottom" else "top")
    val sb = toSide?.takeIf { it in Sides } ?: if (horizontal) (if (dx >= 0) "left" else "right") else (if (dy >= 0) "top" else "bottom")
    val p0 = a.anchor(sa)
    val p3 = b.anchor(sb)
    val dist = (p3 - p0).getDistance()
    val k = (dist * 0.4f).coerceIn(24f, 160f)
    // 휨: 끝점을 잇는 방향의 왼쪽 수직으로 두 조절점을 민다(가운데는 휨의 3/4만큼 옮겨진다).
    val side = if (bend != 0f && dist > 0.01f) Offset((p3.y - p0.y) / dist, -(p3.x - p0.x) / dist) * bend else Offset.Zero
    return Curve(p0, p0 + normal(sa) * k + side, p3 + normal(sb) * k + side, p3)
}

/** 이름표 크기 짐작(dp): 누름 판정용. */
internal fun labelSize(label: String): Pair<Float, Float> = (label.length * 12f + 20f) to 24f

// ─────────────────────────── 누름 판정 ───────────────────────────

/** 캔버스 좌표 ([wx], [wy])에 있는 맨 위 노드. 작은 노드도 화면에서 48dp는 되게 넓혀 본다. */
internal fun hitNode(nodes: List<MapNode>, pos: (MapNode) -> Box, wx: Float, wy: Float, scale: Float): MapNode? {
    val minHit = 48f / scale
    for (i in nodes.indices.reversed()) {
        val n = nodes[i]
        val b = pos(n)
        val ex = max(0f, (minHit - b.w) / 2f)
        val ey = max(0f, (minHit - b.h) / 2f)
        if (wx >= b.x - ex && wx <= b.x + b.w + ex && wy >= b.y - ey && wy <= b.y + b.h + ey) return n
    }
    return null
}

/** 선 가운데(이름표 또는 이름 없는 선의 가운데)를 눌렀는지. 화면에서 48dp 이상. */
internal fun hitEdgeMid(mid: Offset, label: String?, wx: Float, wy: Float, scale: Float): Boolean {
    val minHit = 48f / scale
    val (lw, lh) = if (label.isNullOrBlank()) 0f to 0f else labelSize(label)
    val hw = max(lw, minHit) / 2f
    val hh = max(lh, minHit) / 2f
    return abs(wx - mid.x) <= hw && abs(wy - mid.y) <= hh
}

/** 모든 노드가 화면에 들어오는 배율과 이동(px). 배율은 1을 넘기지 않는다. */
internal fun fitTransform(bounds: Box, viewW: Float, viewH: Float, density: Float, margin: Float = 32f): Triple<Float, Float, Float> {
    val bw = (bounds.w + margin * 2) * density
    val bh = (bounds.h + margin * 2) * density
    val s = min(min(viewW / bw, viewH / bh), 1f).coerceIn(MinScale, MaxScale)
    val tx = viewW / 2f - bounds.cx * density * s
    val ty = viewH / 2f - bounds.cy * density * s
    return Triple(s, tx, ty)
}
