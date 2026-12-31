package app.civilight.pro.core.ui

import app.civilight.pro.core.data.RecentRef
import app.civilight.pro.core.format.SearchText
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.WikiPage

// 「페이지와 장 찾기」가 보일 것을 고르는 일. 화면에서 떼어 두어 시험으로 확인한다.

/** 찾기의 한 줄: 페이지 하나이거나 장 하나. */
internal class FindItem(val kind: String, val id: String, val name: String, val page: WikiPage? = null, val chapter: Chapter? = null) { val key get() = "$kind:$id" }

/** 찾을 수 있는 것 모두: 보관하지 않은 페이지와 장. 장은 번호까지가 이름이다(「2장 · 젖은 발자국」). */
internal fun findable(pages: List<WikiPage>, chapters: List<Chapter>): List<FindItem> =
    pages.filter { !it.archived && it.title.isNotBlank() }.map { FindItem("page", it.id, it.title, page = it) } +
        chapters.filter { !it.archived }.sortedBy { it.index }.mapIndexed { i, c -> FindItem("chapter", c.id, chapterLabel(i, c.title), chapter = c) }

/** 최근에 연 것, 새것부터 [most]개. 지금 보는 것([now])과 그 사이 지우거나 보관한 것은 뺀다. */
internal fun recentItems(all: List<FindItem>, recent: List<RecentRef>, now: String?, most: Int = 5): List<FindItem> {
    val by = all.associateBy { it.key }
    return recent.mapNotNull { by["${it.kind}:${it.id}"] }.filter { it.id != now }.take(most)
}

/** 이름이 맞는 것: 그대로 맞은 것 → 앞부분 → 안쪽, 같으면 최근에 연 것 먼저, 그다음은 이름 차례. */
internal fun findNamed(all: List<FindItem>, query: String, recent: List<RecentRef>, names: Comparator<String>): List<FindItem> {
    val key = SearchText.key(query)
    if (key.isEmpty()) return emptyList()
    val lately = recent.withIndex().associate { (i, r) -> "${r.kind}:${r.id}" to i }
    return all.mapNotNull { x -> SearchText.rank(x.name, key)?.let { it to x } }
        .sortedWith(compareBy<Pair<Int, FindItem>> { it.first }.thenBy { lately[it.second.key] ?: Int.MAX_VALUE }.thenBy(names) { it.second.name })
        .map { it.second }
}

/** 적은 이름 그대로인 페이지가 이미 있는가(그러면 「만들기」를 권하지 않는다). */
internal fun hasPage(all: List<FindItem>, query: String): Boolean {
    val key = SearchText.key(query)
    return key.isNotEmpty() && all.any { it.page != null && SearchText.key(it.name) == key }
}
