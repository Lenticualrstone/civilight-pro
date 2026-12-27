package app.civilight.pro.core.format

import app.civilight.pro.core.model.BlockSpot
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.CutCards
import app.civilight.pro.core.model.CutEdge
import app.civilight.pro.core.model.CutNode
import app.civilight.pro.core.model.CutRelation
import app.civilight.pro.core.model.CutSpeaker
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.Relation
import app.civilight.pro.core.model.TrashLinks
import app.civilight.pro.core.model.WikiPage

/** 휴지통에서 되살릴 때의 자리 셈: 블록과 장의 차례, 문서를 가리키던 것 떼기([cut]) · 다시 잇기([join]). 순수 함수. */
object TrashPlace {
    /** 자리를 되찾으려고 적어 두는 앞 · 뒤 블록 수. */
    private const val NEIGHBORS = 40

    // ── 블록의 자리 ───────────────────────────────────────
    /**
     * [ids] 가운데 [id]의 자리를 적는다. [trashed] = 같은 장에서 이미 지운 블록들(id → 자리, 나중에 지운 것부터) —
     * 이웃까지 차례로 지웠다가 어떤 순서로 되살려도 처음 차례가 되게, 그것들도 제자리에 있는 것으로 치고 센다.
     */
    fun spot(chapter: Chapter, ids: List<String>, id: String, trashed: List<Pair<String, BlockSpot>>): BlockSpot {
        val order = ids.toMutableList()
        for ((gone, at) in trashed) if (gone !in order) place(order, at)?.let { order.add(it, gone) }
        val i = order.indexOf(id)
        return BlockSpot(
            chapter.id, chapter.title,
            before = order.subList((i - NEIGHBORS).coerceAtLeast(0), i).asReversed().toList(),
            after = order.subList(i + 1, (i + 1 + NEIGHBORS).coerceAtMost(order.size)).toList(),
            index = ids.indexOf(id),
        )
    }

    /** [spot]의 블록이 지금 목록 [ids]의 몇 번째에 들어갈지. 기댈 이웃이 하나도 남지 않았으면 null(맨 끝에 둔다). */
    fun place(ids: List<String>, spot: BlockSpot): Int? {
        val at = HashMap<String, Int>(ids.size * 2)
        ids.forEachIndexed { i, id -> at[id] = i }
        spot.before.firstNotNullOfOrNull { at[it] }?.let { return it + 1 }
        spot.after.firstNotNullOfOrNull { at[it] }?.let { return it }
        return if (ids.isEmpty() || spot.before.isEmpty()) 0 else null
    }

    // ── 장의 차례 ─────────────────────────────────────────
    /** [chapter]를 제 번호([Chapter.index]) 자리에 넣는다. 그 사이 같은 번호를 받은 장이 있으면 그 뒤를 하나씩 민다. */
    fun insert(chapters: List<Chapter>, chapter: Chapter): List<Chapter> {
        val out = chapters.sortedBy { it.index }.toMutableList()
        val at = out.indexOfFirst { it.index >= chapter.index }.let { if (it < 0) out.size else it }
        out.add(at, chapter)
        for (i in at + 1 until out.size) {
            if (out[i].index > out[i - 1].index) break
            out[i] = out[i].copy(index = out[i - 1].index + 1)
        }
        return out
    }

    // ── 문서를 가리키던 것 ──────────────────────────────────
    // 뗀 것의 자리(at)는 「먼저 떼어 휴지통에 있는 것도 모두 제자리에 있다고 칠 때」의 번째다.
    // 그래서 같은 목록에서 여럿을 뗐다가 어떤 순서로 되살려도 처음 차례가 된다. others = 휴지통의 다른 문서들이 뗀 것.

    /** 지금 목록의 [i]번째가 이미 뗀 자리들([cut])까지 넣으면 몇 번째인지. */
    private fun full(i: Int, cut: List<Int>): Int = cut.sorted().fold(i) { at, c -> if (c <= at) at + 1 else at }

    /** 처음 자리 [at]이 아직 떼어져 있는 자리들([cut])을 빼면 몇 번째인지. */
    private fun live(at: Int, cut: List<Int>): Int = at - cut.count { it < at }

    private fun <T> MutableList<T>.put(at: Int, cut: List<Int>, item: T) = add(live(at, cut).coerceIn(0, size), item)

    private fun List<TrashLinks>.relationsOf(pageId: String) = flatMap { l -> l.relations.filter { it.from == pageId }.map { it.at } }
    private fun List<TrashLinks>.speakersOf(chapterId: String) = flatMap { l -> l.speakers.filter { it.chapterId == chapterId }.map { it.at } }
    private fun List<TrashLinks>.cardsOf(mapId: String) = flatMap { l -> l.cards.filter { it.mapId == mapId } }

    /** 떼어 낸 뒤의 것([rest])과 떼어 낸 것([links]). */
    class Cut<T>(val rest: T, val links: TrashLinks)

    /** [page]의 소속 · 관계에서 [gone]을 뗀다. 가리키지 않으면 null. */
    fun cut(page: WikiPage, gone: String, others: List<TrashLinks> = emptyList()): Cut<WikiPage>? {
        val member = page.affiliation == gone
        val before = others.relationsOf(page.id)
        val relations = page.relations.withIndex().filter { it.value.to == gone }.map { (i, r) -> CutRelation(page.id, full(i, before), r.label) }
        if (!member && relations.isEmpty()) return null
        return Cut(
            page.copy(affiliation = page.affiliation.takeIf { !member }, relations = page.relations.filter { it.to != gone }),
            TrashLinks(members = if (member) listOf(page.id) else emptyList(), relations = relations),
        )
    }

    /** [chapter]의 화자 목록에서 [gone]을 뗀다. 없으면 null. */
    fun cut(chapter: Chapter, gone: String, others: List<TrashLinks> = emptyList()): Cut<Chapter>? {
        val i = chapter.speakers.indexOf(gone)
        if (i < 0) return null
        return Cut(chapter.copy(speakers = chapter.speakers - gone), TrashLinks(speakers = listOf(CutSpeaker(chapter.id, full(i, others.speakersOf(chapter.id))))))
    }

    /** [map]에서 [gone]의 카드와 거기 이어진 선을 뗀다. 없으면 null. */
    fun cut(map: NodeMap, gone: String, others: List<TrashLinks> = emptyList()): Cut<NodeMap>? {
        val ids = map.sidecar.nodes.filterValues { it.pageId == gone }.keys
        if (ids.isEmpty()) return null
        val before = others.cardsOf(map.id)
        val nodesBefore = before.flatMap { c -> c.nodes.map { it.at } }
        val edgesBefore = before.flatMap { c -> c.edges.map { it.at } }
        val nodes = map.canvas.nodes.withIndex().filter { it.value.id in ids }.map { (i, n) -> CutNode(full(i, nodesBefore), n, map.sidecar.nodes.getValue(n.id)) }
        val edges = map.canvas.edges.withIndex().filter { it.value.fromNode in ids || it.value.toNode in ids }.map { (i, e) -> CutEdge(full(i, edgesBefore), e) }
        return Cut(
            map.copy(
                canvas = map.canvas.copy(nodes = map.canvas.nodes.filter { it.id !in ids }, edges = map.canvas.edges.filter { it.fromNode !in ids && it.toNode !in ids }),
                sidecar = map.sidecar.copy(nodes = map.sidecar.nodes - ids),
            ),
            TrashLinks(cards = listOf(CutCards(map.id, nodes, edges))),
        )
    }

    /** [page]에 [back]을 가리키던 소속 · 관계를 다시 잇는다. 그 사이 다른 소속을 정했으면 그대로 두고, 이미 있는 관계는 겹치지 않는다. */
    fun join(page: WikiPage, back: String, links: TrashLinks, others: List<TrashLinks> = emptyList()): WikiPage {
        val relations = page.relations.toMutableList()
        val still = others.relationsOf(page.id)
        val have = relations.filter { it.to == back }.groupingBy { it.label }.eachCount().toMutableMap()
        for (c in links.relations.filter { it.from == page.id }.sortedBy { it.at }) {
            val n = have[c.label] ?: 0
            if (n > 0) have[c.label] = n - 1 else relations.put(c.at, still, Relation(back, c.label))
        }
        val affiliation = page.affiliation ?: back.takeIf { page.id in links.members }
        return if (affiliation == page.affiliation && relations.size == page.relations.size) page else page.copy(affiliation = affiliation, relations = relations)
    }

    fun join(chapter: Chapter, back: String, links: TrashLinks, others: List<TrashLinks> = emptyList()): Chapter {
        val at = links.speakers.firstOrNull { it.chapterId == chapter.id }?.at ?: return chapter
        if (back in chapter.speakers) return chapter
        return chapter.copy(speakers = chapter.speakers.toMutableList().apply { put(at, others.speakersOf(chapter.id), back) })
    }

    /** 카드와 선을 되돌린 맵([rest])과, 다른 끝의 카드가 없어 아직 잇지 못한 선([homeless] — 그 카드도 휴지통에 있으면 그쪽에 맡긴다). */
    class Joined(val rest: NodeMap, val homeless: List<CutEdge>)

    fun join(map: NodeMap, links: TrashLinks, others: List<TrashLinks> = emptyList()): Joined {
        val cut = links.cards.filter { it.mapId == map.id }
        if (cut.isEmpty()) return Joined(map, emptyList())
        val still = others.cardsOf(map.id)
        val nodes = map.canvas.nodes.toMutableList()
        val infos = LinkedHashMap(map.sidecar.nodes)
        val nodesStill = still.flatMap { c -> c.nodes.map { it.at } }
        for (c in cut.flatMap { it.nodes }.sortedBy { it.at }) {
            if (nodes.any { it.id == c.node.id }) continue
            nodes.put(c.at, nodesStill, c.node)
            infos[c.node.id] = c.info
        }
        val edges = map.canvas.edges.toMutableList()
        val ids = nodes.mapTo(HashSet()) { it.id }
        val (ready, homeless) = cut.flatMap { it.edges }.filter { c -> edges.none { it.id == c.edge.id } }.sortedBy { it.at }
            .partition { it.edge.fromNode in ids && it.edge.toNode in ids }
        val edgesStill = still.flatMap { c -> c.edges.map { it.at } } + homeless.map { it.at }
        for (c in ready) edges.put(c.at, edgesStill, c.edge)
        return Joined(map.copy(canvas = map.canvas.copy(nodes = nodes, edges = edges), sidecar = map.sidecar.copy(nodes = infos)), homeless)
    }
}
