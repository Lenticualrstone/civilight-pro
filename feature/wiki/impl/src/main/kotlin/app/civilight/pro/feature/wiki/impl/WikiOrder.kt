package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.eventComparator
import app.civilight.pro.core.ui.eventYearLabel
import app.civilight.pro.core.ui.koreanCollator

// 위키 목록과 타임라인의 순서. 화면에서 떼어 두어 시험으로 확인한다.

internal enum class WikiSort(val label: String) { Name("이름순"), Recent("최근 편집순") }

/** 목록의 묶음 하나. [id] = 소속 페이지, null이면 「소속 없음」. */
internal class PageGroup(val id: String?, val title: String, val pages: List<WikiPage>)

/**
 * 소속으로 묶는다. 차례: 국가(와 그 나라의 세력 「북쪽 섬나라 › 등불조합」) → 나라 없는 세력 → 그 밖 → 「소속 없음」.
 * 정렬을 바꿔도 묶음의 차례는 그대로고 묶음 안의 줄만 바뀐다. 즐겨찾기는 순서에 넣지 않는다 — 별을 누르는 순간 줄이 달아나지 않게.
 */
internal fun groupPages(items: List<WikiPage>, all: List<WikiPage>, sort: WikiSort, names: Comparator<String> = koreanCollator()): List<PageGroup> {
    val byId = all.associateBy { it.id }
    val byName = Comparator<WikiPage> { a, b -> names.compare(a.title, b.title) }
    val rows = if (sort == WikiSort.Name) byName else compareByDescending<WikiPage> { it.updatedAt }.then(byName)

    class Place(val top: WikiPage?, val sub: WikiPage?)
    fun place(p: WikiPage): Place {
        val a = p.affiliation?.let(byId::get) ?: return Place(null, null)
        val up = a.takeIf { it.kind == Category.Faction }?.affiliation?.let(byId::get)?.takeIf { it.kind == Category.Nation }
        return if (up == null) Place(a, null) else Place(up, a)
    }
    fun rank(p: WikiPage?) = when (p?.kind) { null -> 3; Category.Nation -> 0; Category.Faction -> 1; else -> 2 }

    return items.map { it to place(it) }.groupBy { (it.second.sub ?: it.second.top)?.id }.values
        .sortedWith(
            compareBy<List<Pair<WikiPage, Place>>> { rank(it.first().second.top) }
                .thenBy(names) { it.first().second.top?.title.orEmpty() }
                .thenBy { it.first().second.top?.id.orEmpty() }
                .thenBy { it.first().second.sub != null }
                .thenBy(names) { it.first().second.sub?.title.orEmpty() },
        )
        .map { list ->
            val at = list.first().second
            PageGroup((at.sub ?: at.top)?.id, listOfNotNull(at.top?.title, at.sub?.title).joinToString(" › ").ifEmpty { "소속 없음" }, list.map { it.first }.sortedWith(rows))
        }
}

/**
 * 타임라인의 차례: 연도 → 같은 해에서 정해 둔 순서 → 이름, 「때 모름」은 맨 뒤.
 * 같은 해의 순서를 아직 손대지 않았으면 하위 사건을 그 상위 사건 바로 아래에 둔다.
 */
internal fun timelineOrder(events: List<WikiPage>, order: Comparator<WikiPage> = eventComparator()): List<WikiPage> =
    events.sortedWith(order).groupBy { it.time?.year }.values.flatMap { year ->
        if (year.any { it.order != null }) return@flatMap year
        val ids = year.mapTo(HashSet()) { it.id }
        val out = LinkedHashSet<WikiPage>()
        for (top in year.filter { it.affiliation == null || it.affiliation !in ids }) { out += top; out += year.filter { it.affiliation == top.id } }
        out + year
    }

/** 타임라인의 한 줄. [label] = 왼쪽 칸의 글(윗줄과 같으면 null), [under] = 바로 위에 상위 사건이 있어 그 이름을 또 적지 않아도 됨. */
internal class TimeRow(val page: WikiPage, val time: String, val label: String?, val parent: WikiPage?, val under: Boolean)

internal fun timelineRows(ordered: List<WikiPage>, all: List<WikiPage>, unknown: String): List<TimeRow> {
    val byId = all.associateBy { it.id }
    var last: String? = null
    var top: String? = null
    return ordered.map { e ->
        val t = e.time
        val time = t?.year?.let { eventYearLabel(it, t.approx) } ?: unknown
        val parent = e.affiliation?.let(byId::get)?.takeIf { it.kind == Category.Event }
        if (parent == null) top = e.id
        TimeRow(e, time, time.takeIf { it != last }, parent, parent != null && parent.id == top).also { last = time }
    }
}

/** [id]와 같은 해(또는 같은 「때 모름」)의 사건들, 지금 차례대로. */
internal fun sameYear(ordered: List<WikiPage>, id: String): List<String> {
    val me = ordered.firstOrNull { it.id == id } ?: return emptyList()
    return ordered.filter { it.time?.year == me.time?.year }.map { it.id }
}

/** [id]를 [to]의 자리로. 해가 다르거나 옮길 것이 없으면 null — 연도는 끌어서 바꾸지 않는다. */
internal fun moveInYear(ordered: List<WikiPage>, id: String, to: String): List<WikiPage>? {
    if (id == to || to !in sameYear(ordered, id)) return null
    val target = ordered.indexOfFirst { it.id == to }
    return ordered.toMutableList().apply { val from = indexOfFirst { it.id == id }; add(target, removeAt(from)) }
}

/** 같은 해 안에서 [by]칸(−1 위로, 1 아래로). 끝이면 null. */
internal fun stepInYear(ordered: List<WikiPage>, id: String, by: Int): List<WikiPage>? {
    val year = sameYear(ordered, id)
    return year.getOrNull(year.indexOf(id) + by)?.let { moveInYear(ordered, id, it) }
}
