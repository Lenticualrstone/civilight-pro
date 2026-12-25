package app.civilight.pro.feature.home.impl

import app.civilight.pro.core.model.CanvasDoc
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.MapSidecar
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import org.junit.Test
import kotlin.test.assertEquals

class NoteTest {
    private val same: (String) -> String = { it }
    private var n = 0
    private fun p(text: String) = PageBlock("k${n++}", PageBlock.Paragraph, text)
    private fun link(to: String, text: String = "") = PageBlock("k${n++}", PageBlock.Link, text, target = to)
    private fun image() = PageBlock("k${n++}", PageBlock.Image, image = "media/a.webp")
    private fun note(id: String, vararg b: PageBlock, at: Long = 0, pin: Boolean = false) = WikiPage(id, Category.Note, b.firstOrNull()?.text.orEmpty(), blocks = b.toList(), updatedAt = at, favorite = pin)
    private fun map(id: String, title: String?, at: Long, pin: Boolean? = null) = NodeMap(id, CanvasDoc(), MapSidecar(title = title, pinned = pin, updatedAt = at))

    @Test fun `둘째 줄은 제목 다음의 첫 글`() {
        assertEquals("여름별, 겨울섬", noteDesc(note("a", p("왜 계절일까"), p(""), p("여름별, 겨울섬\n그다음")), same))
        assertEquals("같은 문단의 둘째 줄", noteDesc(note("a", p("제목\n\n같은 문단의 둘째 줄"), p("다음 문단")), same))
        assertEquals("", noteDesc(note("a", p("제목뿐")), same))
        assertEquals("", noteDesc(note("a"), same))
    }

    @Test fun `글이 없으면 링크와 이미지의 수`() {
        assertEquals("링크 2 · 이미지 1", noteDesc(note("a", p("안개 소리 자료"), link("https://a"), link("https://b", "이름"), image(), p("")), same))
        assertEquals("이미지 1", noteDesc(note("a", image()), same))
        // 제목이 된 링크는 다시 세지 않는다.
        assertEquals("", noteDesc(note("a", link("https://a")), same))
    }

    @Test fun `고정한 것이 먼저, 그다음 최근`() {
        val all = noteLines(listOf(note("a", p("가"), at = 5), note("b", p("나"), at = 1, pin = true), note("c", p("다"), at = 9).copy(archived = true)), listOf(map("m", " ", 7), map("q", "고정", 0, true)), same)
        assertEquals(listOf("b", "q", "m", "a"), all.map { it.id })
        assertEquals("제목 없는 관계도", all[2].title)
        assertEquals("카드 0", all[2].desc)
    }

    @Test fun `보는 동안 글을 고쳐도 차례는 그대로`() {
        val first = noteLines(listOf(note("a", p("가"), at = 5), note("b", p("나"), at = 3), note("c", p("다"), at = 1)), emptyList(), same)
        val edited = noteLines(listOf(note("a", p("가"), at = 5), note("b", p("나"), at = 3), note("c", p("다!"), at = 9)), emptyList(), same)
        assertEquals(listOf("a", "b", "c"), keepNotes(first, edited).map { it.id })
        // 지우면 빠지기만 하고, 고정하거나 새것이 오면 새 차례.
        assertEquals(listOf("a", "c"), keepNotes(first, edited.filter { it.id != "b" }).map { it.id })
        val pinned = noteLines(listOf(note("a", p("가"), at = 5), note("b", p("나"), at = 3, pin = true), note("c", p("다"), at = 1)), emptyList(), same)
        assertEquals(listOf("b", "a", "c"), keepNotes(first, pinned).map { it.id })
        val more = noteLines(listOf(note("a", p("가"), at = 5), note("n", p("새"), at = 10)), emptyList(), same)
        assertEquals(listOf("n", "a"), keepNotes(first, more).map { it.id })
    }

    @Test fun `입력란의 글을 제목 · 문단 · 링크로 가름`() {
        val (one, none) = splitNote("  겨울섬에는 누가 타고 있을까 \n")
        assertEquals("겨울섬에는 누가 타고 있을까", one)
        assertEquals(emptyList(), none)
        val (first, rest) = splitNote("제목\n첫 줄\n둘째 줄\n\n\n다음 문단\nhttps://example.com/a?b=1\n끝 https://example.com 뒤")
        assertEquals("제목", first)
        assertEquals(listOf("첫 줄\n둘째 줄", "다음 문단", "", "끝 https://example.com 뒤"), rest.map { it.text })
        assertEquals(listOf(null, null, "https://example.com/a?b=1", null), rest.map { it.target })
        assertEquals(PageBlock.Link, rest[2].type)
        assertEquals(4, rest.map { it.id }.distinct().size)
    }
}
