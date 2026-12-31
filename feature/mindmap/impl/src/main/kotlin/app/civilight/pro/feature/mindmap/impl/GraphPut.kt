package app.civilight.pro.feature.mindmap.impl

import app.civilight.pro.core.model.Ids
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 페이지 · 장 · 글을 판에 놓는 일.

/** 고른 것들을 보이는 곳의 빈자리에. 하나면 고르고, 여럿이면 덩어리로 모아 놓는다. */
internal fun Graph.put(items: List<Item>, all: Boolean = false) {
    if (items.isEmpty()) return
    endText()
    val taken = state.order.map { it.spot() }
    val tiles = if (taken.isEmpty() && items.size > 1) items.map { sizer?.guess(it) ?: Tile(80f, CARD_H / 2) } else null
    val s = view.seen(); val aspect = if (view.h > 0f) view.w / view.h else 1f
    fun spots() = if (tiles != null) gather(items, tiles, aspect) else spread(items.size, taken, s.x, s.y)
    // 많으면 셈이 한 장면을 넘으므로 화면 밖에서.
    if (items.size <= 12) place(items, spots(), all) else scope.launch { place(items, withContext(Dispatchers.Default) { spots() }, all) }
}
private fun spread(n: Int, taken: List<CardBox>, x: Float, y: Float): List<Pair<Float, Float>> { val full = taken.toMutableList(); return List(n) { freeSpot(full, x, y, 88f, CARD_H / 2).also { (px, py) -> full += CardBox(px, py, 88f, CARD_H / 2) } } }
private fun Graph.place(items: List<Item>, spots: List<Pair<Float, Float>>, all: Boolean) {
    val ids = items.map { Ids.node() }
    val step = desk.edit { b -> items.foldIndexed(b) { i, acc, it -> acc.put(it, spots[i].first, spots[i].second, ids[i]) } } ?: return
    // 여럿을 잘못 놓으면 한 장씩 빼야 하므로 한 번에 물릴 길을 준다.
    if (items.size > 1) out.tell("카드 ${items.size}개 추가됨", "되돌리기") { revert(step) }
    scope.launch {
        awaitSync()
        if (all) view.fit() else {
            if (!linking) pick(ids.singleOrNull())
            val seen = view.seen(-24f)
            val nodes = ids.mapNotNull { state.node(it) }
            if (nodes.any { val b = it.spot(); b.left < seen.left || b.right > seen.right || b.top < seen.top || b.bottom > seen.bottom }) { if (nodes.size == 1) view.center(nodes[0].toX, nodes[0].toY) else view.fit() }
        }
    }
}

/** 빈 관계도에 한꺼번에 놓을 때: 이미 있는 관계대로 자동 정렬한 모양. */
private fun Graph.gather(items: List<Item>, tiles: List<Tile>, aspect: Float): List<Pair<Float, Float>> {
    val at = items.withIndex().mapNotNull { (i, it) -> (it as? Item.Page)?.page?.id?.let { id -> id to i } }.toMap()
    val links = items.withIndex().flatMap { (i, it) -> (it as? Item.Page)?.page?.relations.orEmpty().mapNotNull { r -> at[r.to]?.let { j -> i to j } } }.filter { it.first != it.second && !isNote }
    return arrange(tiles, links, aspect)
}
