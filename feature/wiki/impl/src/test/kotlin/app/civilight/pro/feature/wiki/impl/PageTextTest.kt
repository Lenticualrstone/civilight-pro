package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.Footnote
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.Relation
import app.civilight.pro.core.model.WikiPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageTextTest {
    private fun b(id: String, text: String = "", type: String = PageBlock.Paragraph) = PageBlock(id, type, text)
    private fun seen(s: String) = WikiText.plain(s)

    @Test fun `기호 없는 글은 그 자리에서 나뉜다`() {
        assertEquals("안개 속" to "에서", splitText("안개 속에서", 4))
        assertEquals("" to "글", splitText("글", 0))
        assertEquals("글" to "", splitText("글", 1))
    }

    @Test fun `굵은 글 가운데를 나누면 양쪽 모두 굵다`() {
        val (a, z) = splitText("앞 **가나다라** 뒤", 6)
        assertEquals("앞 **가나**" to "**다라** 뒤", a to z)
    }

    @Test fun `서식의 끝에서 나누면 빈 기호가 남지 않는다`() {
        // 여는 기호 바로 뒤 = 앞에서, 닫는 기호 바로 앞 = 뒤에서.
        assertEquals("앞 " to "**가나**", splitText("앞 **가나**", 4))
        assertEquals("앞 **가나**" to " 뒤", splitText("앞 **가나** 뒤", 6))
        for (at in 0..9) splitText("**가**~~나~~", at).let { (a, z) -> assertEquals("가나", seen(a) + seen(z)); assertFalse('*' in seen(a) + seen(z)) }
    }

    @Test fun `겹친 서식도 양쪽에서 짝이 맞는다`() {
        val src = "||**가나** *다라*||"
        for (at in 0..src.length) {
            val (a, z) = splitText(src, at)
            assertEquals("가나 다라", seen(a) + seen(z))
        }
    }

    @Test fun `링크 안쪽에서 나누면 링크는 앞에 통째로`() =
        assertEquals("[[page:x|유리등]]" to "을 굽고", splitText("[[page:x|유리등]]을 굽고", 5))

    @Test fun `줄바꿈이 새로 들어온 것만 나눈다`() {
        assertNull(splitLines("가", "가나"))
        // 예전부터 있던 줄바꿈은 그대로 둔다.
        assertNull(splitLines("가\n나", "가\n나다"))
        assertEquals(listOf("가", "나"), splitLines("가나", "가\n나")!!.lines)
        assertEquals(listOf("가\n나", ""), splitLines("가\n나", "가\n나\n")!!.lines)
    }

    @Test fun `여러 줄을 붙여 넣으면 줄마다 한 블록, 빈 줄은 뺀다`() {
        val x = splitLines("앞뒤", "앞하나\r\n\r\n둘\n셋뒤")!!
        assertEquals(listOf("앞하나", "둘", "셋뒤"), x.lines)
        assertEquals(1, x.at)
    }

    @Test fun `나란한 링크 하나를 고르고 줄을 나누거나 여러 줄을 붙여도 이웃과 기호가 성하다`() {
        val a = "[[page:pg_a]]"; val b = "[[page:pg_b]]"; val c = "[[page:zz_c]]"
        fun over(from: Int, to: Int, typed: String) = splitLines(a + b, (a + b).replaceRange(from, to, typed), from, to, from + typed.length)!!
        assertEquals(listOf("", b), over(0, 13, "\n").lines); assertEquals(listOf(a, ""), over(13, 26, "\n").lines); assertEquals(listOf(a, b), over(13, 13, "\n").lines)
        assertEquals(listOf("${a}가", c), over(13, 26, "가\n$c").lines); assertEquals(listOf("가", c + b), over(0, 13, "가\n$c").lines)
        assertEquals(c.length, over(0, 13, "가\n$c").at)
    }

    @Test fun `저장소의 본문이 그대로면 내가 지우고 옮긴 것도 남는다`() {
        val base = WikiPage("p", "term", "유리등", blocks = listOf(b("1", "가"), b("2", "나"), b("3", "다")))
        val mine = base.copy(blocks = listOf(b("3", "다"), b("1", "가 고침")))
        val r = mergePage(base, mine, base.copy(subtitle = "다른 데서"))
        assertEquals(mine.blocks, r.blocks); assertEquals("다른 데서", r.subtitle)
        // 양쪽에서 더한 관계는 모두 남고, 한 줄짜리는 방금 고친 것이 이긴다.
        val here = base.copy(title = "내 이름", relations = listOf(Relation("a", "스승"))); val there = base.copy(title = "그쪽 이름", relations = listOf(Relation("b", "동료")))
        assertEquals("그쪽 이름", mergePage(base, here, there).title); assertEquals("내 이름", mergePage(base, here, there, latest = true).title)
        assertEquals(setOf("a", "b"), mergePage(base, here, there).relations.map { it.to }.toSet()); assertEquals(setOf("a", "b"), mergePage(base, here, there, latest = true).relations.map { it.to }.toSet())
    }

    @Test fun `맞닿은 같은 서식은 하나로 이어진다`() {
        assertEquals("**가나**" to 3, joinText("**가**", "**나**"))
        assertEquals("*가나*" to 2, joinText("*가*", "*나*"))
        assertEquals("가나" to 1, joinText("가", "나"))
        for ((a, z) in listOf("***가***" to "***나***", "**가**" to "*나*", "*가* " to "*나*")) {
            val (text, _) = joinText(a, z)
            assertEquals(seen(a) + seen(z), seen(text))
        }
    }

    @Test fun `나눈 글을 다시 합치면 처음과 같다`() {
        val src = "등대선 **「여름별」의 막내**. ||목소리||"
        for (at in 0..src.length) splitText(src, at).let { (a, z) -> assertEquals(seen(src), seen(joinText(a, z).first)) }
    }

    @Test fun `가운데 Enter는 아래에 새 텍스트 블록을 만든다`() {
        val r = cutBlock(listOf(b("1", "가나", PageBlock.Quote), b("2")), "1", splitLines("가나", "가\n나")!!)!!
        assertEquals(listOf("가", "나", ""), r.blocks.map { it.text })
        assertEquals(PageBlock.Quote, r.blocks[0].type)
        assertEquals(PageBlock.Paragraph, r.blocks[1].type)
        assertEquals(r.blocks[1].id to 0, r.focus to r.at)
    }

    @Test fun `제목 맨 앞의 Enter는 제목을 아래로 내린다`() {
        val r = cutBlock(listOf(b("1", "소개", PageBlock.Section)), "1", splitLines("소개", "\n소개")!!)!!
        assertEquals(listOf(PageBlock.Paragraph to "", PageBlock.Section to "소개"), r.blocks.map { it.type to it.text })
        assertEquals("1", r.focus)
    }

    @Test fun `제목 맨 앞에 붙여 넣거나 앞을 덮어써도 글이 남는다`() {
        val r = cutBlock(listOf(b("1", "소개", PageBlock.Section)), "1", splitLines("소개", "\n추가소개")!!)!!
        assertEquals(listOf(PageBlock.Paragraph to "", PageBlock.Section to "추가소개"), r.blocks.map { it.type to it.text })
        assertEquals("1" to 2, r.focus to r.at)
        // 앞 글자를 고르고 Enter: 고른 글자는 지워진다.
        assertEquals(listOf("", "개"), cutBlock(listOf(b("1", "소개", PageBlock.Section)), "1", splitLines("소개", "\n개")!!)!!.blocks.map { it.text })
    }

    @Test fun `두 곳에서 고친 글은 어느 쪽도 사라지지 않는다`() {
        val base = WikiPage("p", "term", "유리등", blocks = listOf(b("1", "가"), b("2", "나"), b("3", "다")), footnotes = listOf(Footnote("1", "주")))
        val mine = base.copy(blocks = listOf(b("1", "가 내 것"), b("2", "나 내 것"), b("n", "새 글"), b("3", "다")), footnotes = listOf(Footnote("1", "내 주")))
        val web = base.copy(title = "등", blocks = listOf(b("1", "가"), b("2", "나 웹"), b("3", "다 웹"), b("w", "웹 새 글")), footnotes = listOf(Footnote("1", "웹 주")))
        val r = mergePage(base, mine, web)
        assertEquals("등", r.title)
        assertEquals(listOf("가 내 것", "나 웹", "나 내 것", "새 글", "다 웹", "웹 새 글"), r.blocks.map { it.text })
        assertEquals(r.blocks.size, r.blocks.map { it.id }.toSet().size)
        assertEquals("웹 주\n내 주", r.footnotes.single().body)
        // 웹이 지운 블록이라도 내가 고쳤으면 남고, 손대지 않았으면 사라진 대로.
        assertEquals(listOf("가 내 것", "나 내 것", "새 글"), mergePage(base, mine, base.copy(blocks = emptyList())).blocks.map { it.text })
        assertEquals(web, mergePage(base, base, web)); assertEquals(mine, mergePage(base, mine, base).copy(blocks = mine.blocks))
    }

    @Test fun `빈 인용에서 Enter는 텍스트로 돌아간다`() {
        val r = cutBlock(listOf(b("1", "", PageBlock.Quote)), "1", splitLines("", "\n")!!)!!
        assertEquals(listOf(PageBlock.Paragraph), r.blocks.map { it.type })
    }

    @Test fun `맨 앞에서 지우면 앞 블록과 합친다`() {
        val r = joinUp(listOf(b("1", "가"), b("2", "나")), "2")!!
        assertEquals(listOf("가나"), r.blocks.map { it.text })
        assertEquals("1" to 1, r.focus to r.at)
        assertNull(joinUp(listOf(b("1", "가")), "1"))
    }

    @Test fun `앞이 이미지면 빈 블록만 사라지고 이미지는 남는다`() {
        val img = PageBlock("i", PageBlock.Image, image = "media/x.webp")
        val r = joinUp(listOf(b("1", "가"), img, b("2")), "2")!!
        assertEquals(listOf("1", "i"), r.blocks.map { it.id })
        assertEquals("1" to 1, r.focus to r.at)
        assertNull(joinUp(listOf(img, b("2", "글")), "2"))
        // 갈 곳이 없으면 그대로 둔다.
        assertNull(joinUp(listOf(img, b("2")), "2"))
    }

    @Test fun `되돌리면 커서는 바뀐 글을 따라간다`() {
        // 가운데 친 글을 되돌림: 친 자리로.
        assertEquals(3, followCursor("abcXYZ def", "abc def", 6))
        // 지운 글을 되돌림: 되살아난 글의 뒤로.
        assertEquals(6, followCursor("abc def", "abcXYZ def", 3))
        // 다른 데가 바뀌면 보던 글자에 그대로.
        assertEquals(1, followCursor("abc def", "abc deXf", 1))
        assertEquals(8, followCursor("abc def", "Xabc def", 7))
        assertEquals(0, followCursor("abc", "", 3))
    }

    @Test fun `나눈 것을 되돌려 블록이 사라지면 나눈 자리에 커서`() {
        val was = listOf(b("1", "가"), b("2", "나다"), b("n", "라"))
        assertEquals("2" to 2, afterUndo(was, listOf(b("1", "가"), b("2", "나다라")), "n"))
        // 바로 위도 함께 사라졌으면 그 위로, 위가 없으면 첫 글로.
        assertEquals("1" to 1, afterUndo(was, listOf(b("1", "가")), "n"))
        assertEquals("2" to 0, afterUndo(was, listOf(b("2", "나다")), "1"))
        assertNull(afterUndo(was, was, "n"))
        assertNull(afterUndo(was, emptyList(), "n"))
    }

    @Test fun `출처나 콜아웃 이름이 있으면 합치지 않는다`() =
        assertNull(joinUp(listOf(b("1", "가"), PageBlock("2", PageBlock.Quote, "나", source = "1장")), "2"))

    @Test fun `각주 번호는 글에 나오는 차례, 글에 없는 것에는 번호가 없다`() {
        val blocks = listOf(b("1", "가[^9] 나[^2]"), PageBlock("2", PageBlock.Quote, "다[^9]", source = "출처[^5]"))
        assertEquals(mapOf("9" to 1, "2" to 2, "5" to 3), noteNumbers(blocks))
        val p = WikiPage("p", "term", "t", blocks = blocks, footnotes = listOf(Footnote("1", "없음"), Footnote("5", "다섯"), Footnote("9", "아홉")))
        assertEquals(listOf("9", "5", "1"), notesInOrder(p, noteNumbers(blocks)).map { it.id })
        assertEquals("1", firstNoteField(blocks, "9")); assertEquals("2:source", firstNoteField(blocks, "5")); assertNull(firstNoteField(blocks, "1"))
        // 글에만 남은 번호와도 겹치지 않는 새 각주.
        assertEquals("10", nextFootnoteId(p.copy(footnotes = emptyList())))
    }

    @Test fun `번호는 빈칸을 건너뛰어 앞 글자에 붙는다`() {
        assertEquals(3, noteSpot("목소리 ", 4)); assertEquals(3, noteSpot("목소리  나", 5))
        assertEquals(3, noteSpot("목소리", 3))
        // 앞에 붙을 글자가 없으면 커서 자리 그대로.
        assertEquals(0, noteSpot("", 0)); assertEquals(2, noteSpot("  가", 2)); assertEquals(3, noteSpot("가\n ", 3))
    }

    @Test fun `번호를 지우면 빈 각주도 함께, 내용이 있으면 남는다`() {
        val was = WikiPage("p", "term", "t", blocks = listOf(b("1", "가[^1] 나[^2]")), footnotes = listOf(Footnote("1", " "), Footnote("2", "둘")))
        val now = was.copy(blocks = listOf(b("1", "가 나")))
        assertEquals(listOf("2"), followNotes(was, now).footnotes.map { it.id })
        // 새로 생긴 번호에는 빈 각주가 생긴다.
        assertEquals(listOf("1" to " ", "2" to "둘", "3" to ""), followNotes(was, was.copy(blocks = was.blocks + b("2", "[^3]"))).footnotes.map { it.id to it.body })
        // 글이 그대로면 손대지 않는다: 본문에 없는 빈 각주도 저절로 사라지지 않는다.
        val loose = was.copy(footnotes = was.footnotes + Footnote("9", ""))
        assertEquals(loose, followNotes(was, loose)); assertEquals(3, followNotes(loose, loose.copy(blocks = listOf(b("1", "가[^1] 나[^2] 다")))).footnotes.size)
    }

    @Test fun `고른 글에 링크를 걸면 보이는 글이 남는다`() {
        fun link(picked: String) = linkOver(picked, "x", "유리등") { if (it == "a") "라온" else null }
        assertEquals("[[page:x|낡은 등]]", link("낡은 등"))
        assertEquals("[[page:x|낡은 등]]", link("**낡은** ~~등~~"))
        assertEquals("[[page:x|낡은 등]]", link("[낡은 등]"))
        // 제목과 같으면 이름표 없이: 제목이 바뀌면 함께 바뀐다.
        assertEquals("[[page:x]]", link("유리등")); assertEquals("[[page:x]]", link("**유리등**"))
        assertEquals("[[page:x|낡은 등]][^2]", link("낡은[^2] 등"))
        assertEquals("[[page:x|라온의 등]]", link("[[page:a]]의 등"))
    }

    @Test fun `굵은 글의 일부만 떼어도 짝이 맞는다`() {
        assertEquals("**가나**", cutOut("**가나**", 0, 4))
        assertEquals("**나**", cutOut("**가나다**", 3, 4))
        assertEquals("**다** 뒤", cutOut("**가나다** 뒤", 4, 9))
        assertEquals("앞 ", cutOut("앞 **가**", 0, 2))
    }

    @Test fun `각주를 지우면 글 속의 번호도 사라진다`() {
        val p = WikiPage("p", "term", "유리등", blocks = listOf(b("1", "가[^1] 나[^2]")), footnotes = listOf(Footnote("1", "하나"), Footnote("2", "둘")))
        val r = dropNote(p, "1")
        assertEquals("가 나[^2]", r.blocks[0].text)
        assertEquals(listOf("2"), r.footnotes.map { it.id })
    }

    @Test fun `아무것도 적지 않은 페이지`() {
        assertTrue(isUnwritten(WikiPage("p", "term", "t", blocks = listOf(b("1")))))
        assertTrue(isUnwritten(WikiPage("p", "term", "t")))
        // 제목만 있어도 적은 것이다: 사람이 넣은 제목을 새 페이지의 안내로 덮지 않는다.
        assertFalse(isUnwritten(WikiPage("p", "term", "t", blocks = listOf(b("1", "소개", PageBlock.Section), b("2")))))
    }

    @Test fun `이름을 적는 중인지`() {
        assertEquals("등", askingAt("막내. [[등", 7)!!.query)
        assertEquals("", askingAt("[[", 2)!!.query)
        assertNull(askingAt("[[page:x]]", 10))
        assertNull(askingAt("[", 1))
        assertNull(askingAt("가 [[나", 1))
    }

    @Test fun `줄 머리의 기호는 빈칸을 친 그때만 바뀐다`() {
        assertEquals(PageBlock.Section to "", headMark("#", "# ", 2))
        assertEquals(PageBlock.Subsection to "항구", headMark("##항구", "## 항구", 3))
        assertEquals(PageBlock.Quote to "", headMark(">", "> ", 2))
        assertEquals(null, headMark("", "# 붙인 글", 6))
        assertEquals(null, headMark("# 가", "# 가나", 4))
        assertEquals(null, headMark("###", "### ", 4))
        assertEquals(null, headMark("가#", "가# ", 3))
    }
}
