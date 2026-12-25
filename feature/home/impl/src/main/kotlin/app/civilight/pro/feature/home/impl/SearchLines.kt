package app.civilight.pro.feature.home.impl

import app.civilight.pro.core.data.ProjectHits
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.data.ProjectStore.SearchHit
import app.civilight.pro.core.data.RecentRef
import app.civilight.pro.core.format.SearchText
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.WikiPage

/** 검색 결과의 묶음. [All]은 칩에만 쓰고, [Project]는 칩이 없다. */
internal enum class FindTab { All, Project, Page, Script, Memo }

/** 결과(이나 최근 것)의 한 줄. 프로젝트면 [project], 페이지 · 메모면 [page], 장 · 대사면 [chapterId]가 있다. */
internal class FindRow(
    val tab: FindTab, val projectId: String, val id: String, val title: String, val desc: String,
    val marks: List<IntRange> = emptyList(), val descMarks: List<IntRange> = emptyList(),
    val project: ProjectMeta? = null, val page: WikiPage? = null, val chapterId: String? = null, val blockId: String? = null,
    /** [page]가 인물이면 그 프로젝트에서 만든 차례(얼굴의 색). */
    val nth: Int = -1,
) {
    val key get() = "$tab:$projectId:${chapterId.orEmpty()}:$id"
}

/** 찾은 것 한 벌. [full] = 다 싣지 못한(더 있는) 묶음. */
internal class Found(val scope: String?, val query: String, val rows: List<FindRow>, val full: Set<FindTab> = emptySet()) {
    val groups: Map<FindTab, List<FindRow>> = rows.groupBy { it.tab }

    /** 보일 묶음의 차례. 프로젝트 안에서는 어디에 없는지도 말하고, 모든 프로젝트에서는 있는 묶음만 보인다. */
    fun sections(tab: FindTab): List<FindTab> =
        if (tab != FindTab.All) listOf(tab) else FindTab.entries.drop(1).filter { groups[it] != null || scope != null && it != FindTab.Project }

    /** 숨긴 프로젝트([hidden])의 줄을 뺀 것. 뺄 것이 없으면 그대로 이것. */
    fun without(hidden: Set<String>): Found {
        if (rows.none { it.projectId in hidden }) return this
        val left = rows.filter { it.projectId !in hidden }
        return Found(scope, query, left, full.filterTo(HashSet()) { t -> left.any { it.tab == t } })
    }

    /** 칩에 적을 수: 「12」, 다 싣지 못했으면 「200+」. */
    fun count(tab: FindTab): String = if (tab == FindTab.All) "${rows.size}" + if (full.isEmpty()) "" else "+" else "${groups[tab]?.size ?: 0}" + if (tab in full) "+" else ""
}

/**
 * 찾은 것을 화면의 줄로. 여러 프로젝트의 것은 제목이 잘 맞은 차례로 섞고([scope]가 null일 때) 줄마다 프로젝트 이름을 덧붙인다.
 * [projects] = 이름을 견줄 프로젝트, [limit] = 프로젝트마다 싣는 최대 수, [day] = 날짜를 적는 법.
 */
internal fun foundOf(
    scope: String?, query: String, hits: List<ProjectHits>, projects: List<ProjectMeta>, limit: Int, manuscript: String, day: (Long) -> String,
): Found {
    val key = SearchText.key(query)
    fun marks(text: String) = SearchText.ranges(text, query)
    val full = mutableSetOf<FindTab>()
    val all = hits.flatMap { h ->
        val memo = h.projectId == ProjectRepository.NOTES_ID
        val (pages, script) = h.hits.partition { it.kind == SearchHit.Kind.Page }
        if (pages.size >= limit) full += if (memo) FindTab.Memo else FindTab.Page
        if (script.size >= limit) full += FindTab.Script
        val name = h.projectTitle.takeIf { scope == null && !memo }.orEmpty()
        h.hits.map { it to foundRow(it, h.projectId, name, memo, manuscript, { t -> marks(t) }, day) }
    }.sortedBy { it.first.rank }.map { it.second }
    val named = projects.mapNotNull { m -> SearchText.rank(m.title, key)?.let { it to FindRow(FindTab.Project, m.id, m.id, m.title, "", marks(m.title), project = m) } }.sortedBy { it.first }.map { it.second }
    // 같은 id가 두 번 든 자료라도 줄의 열쇠는 하나씩.
    return Found(scope, query, (named + all).sortedBy { it.tab }.distinctBy { it.key }, full)
}

private fun foundRow(h: SearchHit, projectId: String, project: String, memo: Boolean, manuscript: String, marks: (String) -> List<IntRange>, day: (Long) -> String): FindRow {
    val titled = h.matched == SearchHit.Match.Title
    fun join(vararg s: String) = s.filter { it.isNotBlank() }.joinToString(" · ")
    if (h.kind == SearchHit.Kind.Page) {
        val why = if (memo && titled) day(h.updatedAt) else h.reason
        return FindRow(if (memo) FindTab.Memo else FindTab.Page, projectId, h.id, h.title, join(why, project), if (titled) marks(h.title) else emptyList(), if (titled) emptyList() else marks(why), page = h.page, nth = h.nth)
    }
    if (h.kind == SearchHit.Kind.Chapter) return FindRow(FindTab.Script, projectId, h.id, h.title, join(project, manuscript), marks(h.title), chapterId = h.id)
    val text = if (h.speaker != null) "「${h.snippet}」" else h.snippet
    return FindRow(FindTab.Script, projectId, h.id, text, join(project, h.reason), marks(text), chapterId = h.chapterId, blockId = h.id)
}

/** 여러 프로젝트에서 최근에 연 것을 한 줄로: 새것부터 (프로젝트, 연 것). */
internal fun recentRefs(all: Map<String, List<RecentRef>>): List<Pair<String, RecentRef>> =
    all.flatMap { (id, refs) -> refs.map { id to it } }.sortedByDescending { it.second.at }
