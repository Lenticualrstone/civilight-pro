package app.civilight.pro.feature.home.impl

import app.civilight.pro.core.data.ProjectHits
import app.civilight.pro.core.data.ProjectRepository.Companion.NOTES_ID
import app.civilight.pro.core.data.ProjectStore.SearchHit
import app.civilight.pro.core.data.RecentRef
import app.civilight.pro.core.format.SearchText
import app.civilight.pro.core.model.ProjectMeta
import kotlin.test.assertEquals
import org.junit.Test

class SearchTest {
    private fun page(id: String, title: String, reason: String, rank: Int, at: Long = 0) =
        SearchHit(SearchHit.Kind.Page, id, title, "", matched = if (rank % SearchText.PART < SearchText.ELSEWHERE) SearchHit.Match.Title else SearchHit.Match.Property, reason = reason, rank = rank, updatedAt = at)
    private fun chapter(id: String, title: String, rank: Int) = SearchHit(SearchHit.Kind.Chapter, id, title, "", id, rank = rank)
    private fun line(id: String, text: String, reason: String, speaker: String? = null) = SearchHit(SearchHit.Kind.Block, id, "2장", text, "c2", SearchHit.Match.Body, reason, speaker)
    private fun find(scope: String?, q: String, hits: List<ProjectHits>, projects: List<ProjectMeta> = emptyList(), limit: Int = 9) = foundOf(scope, q, hits, projects, limit, "원고") { "${it}일" }
    private fun FindRow.cut() = marks.map { title.substring(it) } to descMarks.map { desc.substring(it) }

    @Test fun `프로젝트 안에서는 이름을 덧붙이지 않음`() {
        val f = find("a", "등불", listOf(ProjectHits("a", "유리등 항로", listOf(page("1", "등불조합", "세력", 1), page("2", "하늬", "소속: 등불조합", 3), line("b", "등불을 낮춰.", "2장 · 무진", "무진"))), ProjectHits(NOTES_ID, "", emptyList())))
        assertEquals(listOf("등불조합", "하늬", "「등불을 낮춰.」"), f.rows.map { it.title })
        assertEquals(listOf("세력", "소속: 등불조합", "2장 · 무진"), f.rows.map { it.desc })
        assertEquals(listOf("3", "2", "1", "0"), listOf(FindTab.All, FindTab.Page, FindTab.Script, FindTab.Memo).map(f::count))
        assertEquals("c2" to "b", f.rows[2].chapterId to f.rows[2].blockId)
        // 제목에서 맞았으면 제목만, 아니면 까닭에서 맞은 글자를 칠한다.
        assertEquals(listOf(listOf("등불") to emptyList(), emptyList<String>() to listOf("등불"), listOf("등불") to emptyList()), f.rows.map { it.cut() })
    }

    @Test fun `치는 중인 말로 제목에서 맞아도 제목을 칠함`() {
        val f = find("a", "등부", listOf(ProjectHits("a", "", listOf(page("1", "등불조합", "세력", SearchText.HEAD + SearchText.PART)))))
        assertEquals(listOf(listOf("등불") to emptyList<String>()), f.rows.map { it.cut() })
    }

    @Test fun `모든 프로젝트에서는 잘 맞은 것부터 섞음`() {
        val f = find(null, "유리등", listOf(
            ProjectHits("a", "유리등 항로", listOf(page("1", "하늬", "출신: 유리등", 3), chapter("c", "2장 · 유리등", 2))),
            ProjectHits("b", "겨울 우편국", listOf(page("2", "유리등", "용어", 0), line("l", "창가에 유리등이 있다.", "1장"))),
            ProjectHits(NOTES_ID, "메모", listOf(page("n", "유리등 생각", "메모", 1, 21), page("m", "자료", "낡은 유리등 사진", 3, 9))),
        ), listOf(ProjectMeta("b", "겨울 우편국", createdAt = 0, updatedAt = 0), ProjectMeta("a", "유리등 항로", createdAt = 0, updatedAt = 0)))
        assertEquals(listOf(FindTab.Project, FindTab.Page, FindTab.Page, FindTab.Script, FindTab.Script, FindTab.Memo, FindTab.Memo), f.rows.map { it.tab })
        assertEquals(listOf("유리등 항로", "유리등", "하늬", "2장 · 유리등", "창가에 유리등이 있다.", "유리등 생각", "자료"), f.rows.map { it.title })
        assertEquals(listOf("", "용어 · 겨울 우편국", "출신: 유리등 · 유리등 항로", "유리등 항로 · 원고", "겨울 우편국 · 1장", "21일", "낡은 유리등 사진"), f.rows.map { it.desc })
        // 덧붙인 프로젝트 이름은 칠하지 않는다.
        assertEquals(listOf("유리등"), f.rows[2].cut().second)
        assertEquals(f.rows.size, f.rows.map { it.key }.distinct().size)
    }

    @Test fun `다 싣지 못한 묶음에는 더하기`() {
        val f = find("a", "등", listOf(ProjectHits("a", "", listOf(page("1", "등", "", 0), page("2", "등대", "", 1), line("b", "등", "1장")))), limit = 2)
        assertEquals(listOf("3+", "2+", "1"), listOf(FindTab.All, FindTab.Page, FindTab.Script).map(f::count))
    }

    @Test fun `없는 묶음은 프로젝트 안에서만 보임`() {
        val hits = listOf(page("1", "등불조합", "세력", 1))
        val inside = find("a", "등불", listOf(ProjectHits("a", "", hits)))
        assertEquals(listOf(FindTab.Page, FindTab.Script, FindTab.Memo), inside.sections(FindTab.All))
        val everywhere = find(null, "등불", listOf(ProjectHits("a", "유리등 항로", hits)))
        assertEquals(listOf(FindTab.Page), everywhere.sections(FindTab.All))
        assertEquals(listOf(FindTab.Memo), everywhere.sections(FindTab.Memo))
    }

    @Test fun `숨긴 프로젝트의 줄과 수는 남은 결과에서 빠짐`() {
        val f = find(null, "등", listOf(ProjectHits("a", "유리등 항로", listOf(page("1", "등", "", 0), page("2", "등대", "", 1))), ProjectHits("b", "겨울 우편국", listOf(line("l", "등", "1장"))), ProjectHits(NOTES_ID, "", listOf(page("n", "등 생각", "", 1)))),
            listOf(ProjectMeta("a", "유리등 항로", createdAt = 0, updatedAt = 0)), limit = 2)
        val g = f.without(setOf("a"))
        assertEquals(listOf("b", NOTES_ID), g.rows.map { it.projectId })
        assertEquals(listOf("2", "0", "1", "1"), listOf(FindTab.All, FindTab.Page, FindTab.Script, FindTab.Memo).map(g::count))
        assertEquals(listOf(FindTab.Script, FindTab.Memo), g.sections(FindTab.All))
        assertEquals(true, f.without(setOf("z")) === f)
    }

    @Test fun `같은 id가 겹쳐도 줄은 하나`() {
        val twice = listOf(line("b", "등불", "1장"), line("b", "등불", "1장"))
        val f = find("a", "등불", listOf(ProjectHits("a", "", twice)))
        assertEquals(1, f.rows.size)
    }

    @Test fun `최근 것은 프로젝트를 가리지 않고 새것부터`() {
        val r = recentRefs(mapOf("a" to listOf(RecentRef("page", "1", 9), RecentRef("chapter", "c", 2)), "b" to listOf(RecentRef("page", "2", 5))))
        assertEquals(listOf("a" to "1", "b" to "2", "a" to "c"), r.map { it.first to it.second.id })
    }
}
