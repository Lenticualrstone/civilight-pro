package app.civilight.pro.core.ui

import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Footnote
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import org.junit.Test
import kotlin.test.assertEquals

class NoteTextTest {
    private fun p(text: String) = PageBlock("p$text", PageBlock.Paragraph, text)
    private fun link(to: String, name: String = "") = PageBlock("l$to", PageBlock.Link, name, target = to)
    private fun note(vararg b: PageBlock, notes: List<Footnote> = emptyList()) = WikiPage(id = "n", kind = Category.Note, title = "첫 줄", blocks = b.toList(), footnotes = notes)
    private fun text(p: WikiPage) = noteText(p) { t -> WikiText.plain(t) { id -> if (id == "a") "라온" else null } }

    @Test fun `그림은 빠지고 링크는 이름과 주소로`() {
        val image = PageBlock("i", PageBlock.Image, image = "media/a.png")
        assertEquals("제목\n\n이름\nhttps://a\n\nhttps://b\n\n인용\n— 책", text(note(p("제목"), p("  "), link("https://a", "이름"), link("https://b"), image, PageBlock("q", PageBlock.Quote, "인용", source = "책"))))
        assertEquals("", text(note(image)))
    }

    @Test fun `각주는 글에 나온 차례대로 끝에`() {
        val notes = listOf(Footnote("x", "나중 것"), Footnote("y", "**먼저** 것"), Footnote("z", " "), Footnote("w", "글에서 사라진 것"))
        assertEquals("첫 **줄**".replace("**", "") + "¹\n\n라온에게²\n\n1. 먼저 것\n2. 나중 것\n– 글에서 사라진 것", text(note(p("첫 **줄**[^y]"), p("[[page:a]]에게[^x]"), notes = notes)))
    }
}
