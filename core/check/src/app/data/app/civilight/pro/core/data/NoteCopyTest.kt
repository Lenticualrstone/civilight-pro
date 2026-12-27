package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Footnote
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.check.runBlocking
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertNotNull
import app.civilight.pro.core.check.assertNull
import app.civilight.pro.core.check.assertTrue

/** 메모를 프로젝트로 보낼 때: 사본에 빠지는 글이 없고, 받지 못하면 아무것도 남지 않는다. */
class NoteCopyTest {
    private fun p(text: String) = PageBlock("k${text.length}", PageBlock.Paragraph, text)
    private fun copy(vararg b: PageBlock, notes: List<Footnote> = emptyList()) =
        noteCopy(WikiPage(id = "n", kind = Category.Note, title = "", blocks = b.toList(), footnotes = notes)) { if (it == "m") "안개 소리" else null }

    @Test fun `첫 줄은 이름, 나머지는 본문`() {
        copy(p(" "), p("등대선은 왜\n여름별, 겨울섬"), p("끝")).let { c -> assertEquals("등대선은 왜" to listOf("여름별, 겨울섬", "끝"), c.title to c.blocks.map { it.text }) }
        copy(p("한 줄")).let { c -> assertEquals("한 줄" to emptyList(), c.title to c.blocks) }
        // 글이 없어도 그림은 간다.
        copy(PageBlock("i", PageBlock.Image, image = "media/a.webp")).let { c -> assertEquals(NOTE_UNTITLED to listOf<String?>("media/a.webp"), c.title to c.blocks.map { it.image }) }
    }

    @Test fun `이름에 다 담기지 않는 첫 줄은 본문에도 남는다`() {
        val long = "가".repeat(NOTE_TITLE_MAX + 5)
        copy(p("$long\n둘째 줄"), p("끝")).let { c ->
            assertEquals("가".repeat(NOTE_TITLE_MAX), c.title)
            assertEquals(listOf("$long\n둘째 줄", "끝"), c.blocks.map { it.text })
        }
        copy(p("가".repeat(NOTE_TITLE_MAX))).let { c -> assertTrue(c.blocks.isEmpty()) }
    }

    @Test fun `메모끼리의 링크는 어디에 있든 이름으로 풀린다`() {
        val c = copy(
            p("[[page:m]]와 등대"), p("[[page:m|그 소리]] · [[page:없음]]"), PageBlock("q", PageBlock.Quote, "인용", source = "[[page:m]]"),
            PageBlock("l", PageBlock.Link, "자료", target = "https://example.com"), notes = listOf(Footnote("1", "[[page:m]] 참고")),
        )
        assertEquals("안개 소리와 등대", c.title)
        assertEquals(listOf("그 소리 · ", "인용", "자료 https://example.com"), c.blocks.map { it.text })
        assertEquals("안개 소리", c.blocks[1].source)
        assertEquals(PageBlock.Paragraph, c.blocks[2].type)
        assertEquals("안개 소리 참고", c.footnotes.single().body)
    }

    @Test fun `받은 페이지는 한 번에 놓이고 잠겼으면 아무것도 남지 않는다`() {
        val device = Device().apply { project050() }
        val s = device.start().open("prj_a").also { runBlocking { it.awaitLoaded() } }
        val memo = copy(p("등대선은 왜"), p("여름별"), notes = listOf(Footnote("1", "자료")))
        val id = assertNotNull(s.receive(Category.Term, memo))
        s.page(id)!!.let { assertEquals(Triple("등대선은 왜", listOf("여름별"), listOf("자료")), Triple(it.title, it.blocks.map { b -> b.text }, it.footnotes.map { f -> f.body })) }

        val before = s.pages.value
        device.lock.begin(WebEditor("Chrome")); device.lock.settle(); device.idle()
        assertNull(s.receive(Category.Term, memo))
        assertEquals(before.map { it.id }, s.pages.value.map { it.id })
    }
}
