package app.civilight.pro.core.ui

import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Footnote
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NoteSendingTest {
    private fun p(text: String) = PageBlock("p$text", PageBlock.Paragraph, text)
    private fun chapter(vararg b: PageBlock, notes: List<Footnote> = emptyList()) =
        noteChapter(WikiPage(id = "n", kind = Category.Note, title = "", blocks = b.toList(), footnotes = notes)) { t -> WikiText.plain(t) { id -> if (id == "a") "라온" else null } }

    @Test fun `첫 줄은 장의 이름, 나머지는 문단마다 하나`() {
        assertEquals("등대선은 왜" to listOf("여름별, 겨울섬", "2장에서 라온이 먼저 묻게 하기."), chapter(p("등대선은 왜\n여름별, 겨울섬"), p(" "), p("2장에서 [[page:a]]이 먼저 묻게 하기.")))
        assertEquals("한 줄" to emptyList(), chapter(p("한 줄")))
        assertEquals("제목" to listOf("앞\n뒤", "끝"), chapter(p("제목"), p("앞\n뒤\n\n끝")))
        assertEquals("가".repeat(120) to listOf("가".repeat(130), "끝"), chapter(p("가".repeat(130)), p("끝")))
    }

    @Test fun `기호도 각주도 원고로 가지 않는다`() {
        // 원고에는 각주가 없다: 번호만 남으면 뜻이 없고, 각주의 글은 메모에 그대로 있다.
        assertEquals("제목" to listOf("라온에게, 끝"), chapter(p("**제목**[^x]"), p("[[page:a]]에게[^x][^y], 끝"), notes = listOf(Footnote("x", "*자료*"), Footnote("y", "더"))))
        assertNull(chapter(p("[^x]"), notes = listOf(Footnote("x", "각주만"))))
    }

    @Test fun `첫 줄은 링크의 이름도 색 이름도 잃지 않는다`() {
        assertEquals("라온와 등대" to emptyList(), chapter(p("[[page:a]]와 등대")))
        assertEquals("먹빛 남색" to listOf("항해복", "끝"), chapter(PageBlock("s", PageBlock.Swatch, "항해복", title = "먹빛 남색"), p("끝")))
    }

    @Test fun `그림뿐이거나 빈 메모는 장이 되지 않는다`() {
        assertNull(chapter(PageBlock("i", PageBlock.Image, image = "media/a.png")))
        assertNull(chapter(p(" "), p("")))
    }

    @Test fun `보내지 못하는 까닭은 웹 편집이 먼저`() {
        assertNull(sendBar(hidden = false, archived = false, readOnly = false, web = false, project = "프로젝트"))
        assertEquals("웹에서 편집 중 · 연결을 끊은 뒤 가능", sendBar(hidden = true, archived = true, readOnly = true, web = true, project = "프로젝트"))
        assertEquals("숨긴 프로젝트 · 보내기 불가", sendBar(hidden = true, archived = false, readOnly = true, web = false, project = "프로젝트"))
        assertEquals("읽기 전용 프로젝트 · 보내기 불가", sendBar(hidden = false, archived = false, readOnly = true, web = false, project = "프로젝트"))
        assertEquals("보관된 프로젝트 · 보내기 불가", sendBar(hidden = false, archived = true, readOnly = false, web = false, project = "프로젝트"))
    }

    @Test fun `종류가 없는 프로젝트에는 용어, 그것도 없으면 첫 종류`() {
        val all = Category.Defaults
        assertEquals(Category.Character, sendKind(all, Category.Character))
        assertEquals(Category.Term, sendKind(all, "없는 종류"))
        assertEquals("other", sendKind(listOf(Category("other", "그 밖")), null))
        assertNull(sendKind(emptyList(), null))
    }
}
