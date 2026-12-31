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

/** 타임라인의 한 줄. [time] = 왼쪽 칸의 글(같은 해가 이어져도 줄마다 적는다), [under] = 바로 위에 상위 사건이 있어 그 이름을 또 적지 않아도 됨. */
internal class TimeRow(val page: WikiPage, val time: String, val parent: WikiPage?, val under: Boolean)

/** 왼쪽 칸의 글: 「312년」 · 「318년경」 · 「때 모름」. */
internal fun yearText(year: Int?, approx: Boolean, unknown: String): String = year?.let { eventYearLabel(it, approx) } ?: unknown

internal fun timelineRows(ordered: List<WikiPage>, all: List<WikiPage>, unknown: String): List<TimeRow> {
    val byId = all.associateBy { it.id }
    var top: String? = null
    return ordered.map { e ->
        val parent = e.affiliation?.let(byId::get)?.takeIf { it.kind == Category.Event }
        if (parent == null) top = e.id
        TimeRow(e, yearText(e.time?.year, e.time?.approx == true, unknown), parent, parent != null && parent.id == top)
    }
}

/** 이 목록에 달린 태그와 그 수. 이름순. 한 페이지에 같은 태그가 두 번 있어도 하나로 센다. */
internal fun tagCounts(items: List<WikiPage>, names: Comparator<String> = koreanCollator()): List<Pair<String, Int>> =
    items.flatMap { p -> p.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct() }.groupingBy { it }.eachCount().toList().sortedWith(compareBy(names) { it.first })

/** [tag]가 달린 것만. null이면 모두. */
internal fun withTag(items: List<WikiPage>, tag: String?): List<WikiPage> = if (tag == null) items else items.filter { p -> p.tags.any { it.trim() == tag } }
