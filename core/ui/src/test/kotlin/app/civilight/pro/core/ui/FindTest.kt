package app.civilight.pro.core.ui

import app.civilight.pro.core.data.RecentRef
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.WikiPage
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FindTest {
    private fun p(id: String, title: String, archived: Boolean = false) = WikiPage(id, Category.Term, title, archived = archived)
    private val pages = listOf(p("a", "대등불"), p("b", "등불 신호"), p("c", "등불"), p("d", "등불조합"), p("e", "옛 등불", archived = true), p("f", " "))
    private val chapters = listOf(Chapter("y", "젖은 발자국", index = 1), Chapter("x", "첫 번째 등불", index = 0), Chapter("z", "보관한 장", index = 2, archived = true))
    private val all = findable(pages, chapters)
    private fun find(q: String, recent: List<RecentRef> = emptyList()) = findNamed(all, q, recent, naturalOrder()).map { it.id }

    @Test fun `보관한 것과 이름 없는 것은 찾지 않고 장은 번호까지 이름이다`() {
        assertEquals(listOf("a", "b", "c", "d", "x", "y"), all.map { it.id })
        assertEquals(chapterLabel(1, "젖은 발자국"), all.last().name)
        assertEquals(listOf("y"), find("2장"))
    }

    @Test fun `그대로 · 앞부분 · 안쪽의 차례`() = assertEquals(listOf("c", "b", "d", "x", "a"), find("등불"))

    @Test fun `같은 정도로 맞으면 최근에 연 것이 먼저`() = assertEquals(listOf("c", "d", "b", "x", "a"), find("등불", listOf(RecentRef("page", "d", 2))))

    @Test fun `띄어쓰기와 치는 중인 글자`() {
        assertEquals(listOf("d"), find("등불 조"))
        assertTrue("b" in find("등부"))
        assertEquals(emptyList(), find("  "))
    }

    @Test fun `최근에서 지금 보는 것과 사라진 것은 뺀다`() {
        val recent = listOf(RecentRef("chapter", "x", 5), RecentRef("page", "없음", 4), RecentRef("page", "e", 3), RecentRef("page", "b", 2), RecentRef("chapter", "y", 1))
        assertEquals(listOf("b", "y"), recentItems(all, recent, now = "x").map { it.id })
        assertEquals(listOf("x"), recentItems(all, recent, now = null, most = 1).map { it.id })
    }

    @Test fun `이미 있는 이름이면 만들기를 권하지 않는다`() {
        assertTrue(hasPage(all, "등불 조합"))
        assertFalse(hasPage(all, "등"))
        assertFalse(hasPage(all, "2장 · 젖은 발자국"), "장의 이름은 페이지가 아니다")
    }
}
