package app.civilight.pro.core.format

import app.civilight.pro.core.format.WikiText.Mark
import app.civilight.pro.core.format.WikiText.Ref
import app.civilight.pro.core.format.WikiText.Seg
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WikiTextTest {

    @Test
    fun marksAndAtoms() {
        val t = "가 **굵게** *기울* ~~취소~~ ||숨김|| [[page:pg_a|북쪽]] [^1]"
        val segs = WikiText.parse(t)
        // 원문 위치가 빈틈없이 이어진다.
        assertEquals(0, segs.first().srcStart)
        assertEquals(t.length, segs.last().srcEnd)
        segs.zipWithNext().forEach { (a, b) -> assertEquals(a.srcEnd, b.srcStart) }

        fun plainWith(m: Mark) = segs.filterIsInstance<Seg.Plain>().filter { m in it.marks }.joinToString("") { it.text }
        assertEquals("굵게", plainWith(Mark.Bold))
        assertEquals("기울", plainWith(Mark.Italic))
        assertEquals("취소", plainWith(Mark.Strike))
        assertEquals("숨김", plainWith(Mark.Spoiler))
        val link = segs.filterIsInstance<Seg.Link>().single()
        assertEquals(Ref.ById("pg_a"), link.ref)
        assertEquals("북쪽", link.label)
        assertEquals("1", segs.filterIsInstance<Seg.Note>().single().id)
        assertEquals("가 굵게 기울 취소 숨김 북쪽 ", WikiText.plain(t))
    }

    @Test
    fun unpairedMarksStayText() {
        val t = "5 * 3 = 15, a**b"
        assertEquals(t, WikiText.plain(t))
        assertTrue(WikiText.parse(t).all { it is Seg.Plain })
    }

    @Test
    fun linkWithoutLabelShowsCurrentTitle() {
        val t = "[[page:pg_b]]에서"
        assertEquals("북항2에서", WikiText.plain(t) { if (it == "pg_b") "북항2" else null })
    }

    @Test
    fun markInsideLinkLabel() {
        val t = "**[[북항]] 출신**"
        val link = WikiText.parse(t).filterIsInstance<Seg.Link>().single()
        assertEquals(setOf(Mark.Bold), link.marks)
        assertEquals(Ref.ByTitle("북항"), link.ref)
    }

    @Test
    fun toggleMarkWrapsAndUnwraps() {
        val t = "하늬는 견습 항해사"
        val (on, s1, e1) = WikiText.toggleMark(t, 4, 6, Mark.Bold)
        assertEquals("하늬는 **견습** 항해사", on)
        assertEquals("견습", on.substring(s1, e1))
        assertTrue(WikiText.hasMark(on, s1, e1, Mark.Bold))
        assertFalse(WikiText.hasMark(on, s1, e1, Mark.Italic))
        val (off, s2, e2) = WikiText.toggleMark(on, s1, e1, Mark.Bold)
        assertEquals(t, off)
        assertEquals("견습", off.substring(s2, e2))
        // 커서만(빈 선택) 켜기는 아무것도 하지 않는다.
        assertEquals(t, WikiText.toggleMark(t, 3, 3, Mark.Bold).first)
    }

    @Test
    fun toggleMarkTouchesOnlyThePicked() {
        fun turn(t: String, picked: String, m: Mark = Mark.Bold): String {
            val i = t.indexOf(picked)
            val (r, a, b) = WikiText.toggleMark(t, i, i + picked.length, m)
            // 다시 누를 수 있게 고른 글이 그대로 골라져 있다.
            val plain = { x: String -> WikiText.parse(x).filterIsInstance<Seg.Plain>().joinToString("") { it.text } }
            assertEquals(plain(picked), plain(r.substring(a, b)))
            return r
        }
        // 굵은 낱말이 섞인 글을 통째로 굵게.
        assertEquals("**가 나 다**", turn("가 **나** 다", "가 **나** 다"))
        // 굵은 글의 가운데만 풀기 · 앞만 풀기.
        assertEquals("**가**나**다**", turn("**가나다**", "나"))
        assertEquals("가**나다**", turn("**가나다**", "가"))
        // 반만 걸친 것은 넓어진다.
        val (wide, _, _) = WikiText.toggleMark("가**나다**라", 0, 4, Mark.Bold)
        assertEquals("**가나다**라", wide)
        // 다른 서식과 겹쳐도 저마다 남는다.
        for (m in Mark.entries) for (n in Mark.entries) if (m != n) {
            val t = "가${n.token}나다${n.token}라"
            val i = t.indexOf("다")
            val (r, a, b) = WikiText.toggleMark(t, i, t.length, m)
            assertTrue(WikiText.hasMark(r, a, b, m), "$m $n $r")
            assertTrue(WikiText.hasMark(r, r.indexOf("나"), r.indexOf("다") + 1, n), "$m $n $r")
            assertFalse(WikiText.hasMark(r, r.indexOf("라"), r.indexOf("라") + 1, n), "$m $n $r")
            assertEquals(t, WikiText.toggleMark(r, a, b, m).first)
        }
        // 링크는 한 덩어리.
        assertEquals("**가 [[북항]]** 나", turn("가 [[북항]] 나", "가 [[북항]]"))
        // 짝 잃은 별 하나가 있어 기울임이 엉키면 그대로 둔다.
        assertEquals("2*3 가나", WikiText.toggleMark("2*3 가나", 4, 6, Mark.Italic).first)
    }

    @Test
    fun linkToken() {
        assertEquals("[[page:pg_a]]", WikiText.linkToken("pg_a"))
        assertEquals("[[page:pg_a|등불]]", WikiText.linkToken("pg_a", "등불"))
    }

    @Test
    fun normalizeEditRemovesWholeAtomAndOrphans() {
        val link = "가[[page:pg_a]]나"
        // 링크 끝 `]` 하나를 지움 → 링크 통째로
        assertEquals("가나" to 1, WikiText.normalizeEdit(link, link.removeRange(13, 14)))
        // 서식 여는 기호와 글을 함께 지움 → 닫는 기호도
        val bold = "**ab**c"
        assertEquals("c" to 0, WikiText.normalizeEdit(bold, bold.removeRange(0, 4)))
        // 보통 글자 · 한글 조합은 손대지 않는다
        assertEquals(null, WikiText.normalizeEdit("**ab**", "**a**"))
        assertEquals(null, WikiText.normalizeEdit("하느", "하늬"))
        assertEquals(null, WikiText.normalizeEdit("[[page:pg_a]]", "[[page:pg_a]]가"))
    }

    /** [a]–[b]를 고르고 [typed]를 넣었다(고르지 않고 지우면 [a]–[b]가 지운 글자, [picked] = false). */
    private fun edit(old: String, a: Int, b: Int, typed: String = "", picked: Boolean = true): String {
        val new = old.replaceRange(a, b, typed)
        val r = if (picked) WikiText.normalizeEdit(old, new, a, b, a + typed.length) else WikiText.normalizeEdit(old, new, b, b, a + typed.length)
        return r?.let { (t, at) -> t.substring(0, at) + "|" + t.substring(at) } ?: (new.substring(0, a + typed.length) + "|" + new.substring(a + typed.length))
    }

    @Test
    fun neighbourLinksAndNotesSurvive() {
        val a = "[[page:pg_a]]"; val b = "[[page:pg_b]]"
        // 앞의 것 · 뒤의 것만 고르고 지우기, 뒤에서 한 글자 지우기.
        assertEquals("|$b", edit(a + b, 0, 13)); assertEquals("$a|", edit(a + b, 13, 26))
        assertEquals("|$b", edit(a + b, 12, 13, picked = false)); assertEquals("$a|", edit(a + b, 25, 26, picked = false))
        // 똑같은 링크가 나란해도 하나만.
        assertEquals("|$a", edit(a + a, 12, 13, picked = false)); assertEquals("$a|", edit(a + a, 13, 26))
        assertEquals("가|[^2]", edit("가[^1][^2]", 4, 5, picked = false)); assertEquals("가[^1]|", edit("가[^1][^2]", 8, 9, picked = false))
        assertEquals("가|[^2]", edit("가[^1][^2]", 1, 5)); assertEquals("가[^1]나|", edit("가[^1][^2]", 5, 9, "나"))
        // 앞에서 지우기(Delete): 커서는 지운 자리 앞.
        assertEquals("$a|", edit(a + b, 13, 14, picked = false))
    }

    @Test
    fun linkOverLink() {
        val b = "[[page:pg_b]]"; val c = "[[page:zz_c]]"
        assertEquals("가$c|나", edit("가${b}나", 1, 14, c))
        assertEquals("$c|$b", edit(b + b, 0, 13, c)); assertEquals("$b$c|", edit(b + b, 13, 26, c))
        assertEquals("가[^12]|나", edit("가[^1]나", 1, 5, "[^12]"))
    }

    @Test
    fun marksAroundEdits() {
        val a = "[[page:pg_a]]"; val b = "[[page:pg_b]]"
        // 가린 글 속.
        assertEquals("||$a|||", edit("||$a$b||", 27, 28, picked = false)); assertEquals("|||$b||", edit("||$a$b||", 2, 15))
        assertEquals("|", edit("||$a||", 14, 15, picked = false))
        // 기호 하나를 지우면 짝도.
        assertEquals("가|", edit("**가**", 4, 5, picked = false)); assertEquals("|가", edit("**가**", 0, 1, picked = false))
        // 짝 사이의 글을 모두 지우면 기호가 드러나지 않는다.
        assertEquals("앞 |뒤", edit("앞 **가**뒤", 4, 5, picked = false)); assertEquals("|", edit("||**가**||", 4, 5)); assertEquals("**가|**", edit("**가나**", 3, 4, picked = false))
        assertEquals("**나|**", edit("**가**", 2, 3, "나"))
    }

    // ── 옮기기 ──────────────────────────────────────────

    private val v1Haneul = """
        {"id":"pg_h","kind":"character","title":"하늬","subtitle":"견습 항해사",
         "sections":[
           {"heading":"개요","body":"등대선의 견습 항해사.","folded":false},
           {"heading":"이야기","body":"[[북항]]에서 자랐다.[^1]\n\n어머니가 [[안개해|안개 바다]]에서 사라졌다.\n  \n[[없는 문서]]도 있다.","folded":true}
         ],
         "footnotes":[{"id":"1","body":"열넷."}]}
    """.trimIndent()
    private val v1North = """{"id":"pg_n","kind":"place","title":"북항","sections":[{"heading":"개요","body":""}]}"""
    private val v1Fog = """{"id":"pg_f","kind":"place","title":"안개해"}"""

    private fun readV1(): List<WikiPage> {
        val root: File = Files.createTempDirectory("cvlt").toFile()
        File(root, "pages/character").mkdirs(); File(root, "pages/place").mkdirs()
        File(root, "pages/character/pg_h.json").writeText(v1Haneul)
        File(root, "pages/place/pg_n.json").writeText(v1North)
        File(root, "pages/place/pg_f.json").writeText(v1Fog)
        return ProjectFolder(root).readPages()
    }

    @Test
    fun migratesV1Sections() {
        val h = readV1().single { it.id == "pg_h" }
        assertTrue(h.sections.isEmpty())
        assertEquals(
            listOf(PageBlock.Section, PageBlock.Paragraph, PageBlock.Section, PageBlock.Paragraph, PageBlock.Paragraph, PageBlock.Paragraph),
            h.blocks.map { it.type },
        )
        assertEquals("개요", h.blocks[0].text)
        assertFalse(h.blocks[0].folded)
        assertTrue(h.blocks[2].folded) // 접힘은 섹션 제목에
        assertEquals("[[page:pg_n]]에서 자랐다.[^1]", h.blocks[3].text)
        assertEquals("어머니가 [[page:pg_f|안개 바다]]에서 사라졌다.", h.blocks[4].text)
        assertEquals("[[없는 문서]]도 있다.", h.blocks[5].text) // 없는 문서는 글 그대로
        assertEquals(h.blocks.map { it.id }.toSet().size, h.blocks.size)
        // 빈 본문 섹션은 제목 블록만
        assertEquals(listOf(PageBlock.Section), readV1().single { it.id == "pg_n" }.blocks.map { it.type })
    }

    @Test
    fun migrationIsIdempotent() {
        val once = readV1()
        assertEquals(once, PageMigration.migrate(once))
        // 저장했다 다시 읽어도 같다.
        val root = Files.createTempDirectory("cvlt").toFile()
        val f = ProjectFolder(root)
        once.forEach(f::writePage)
        assertEquals(once.sortedBy { it.id }, f.readPages().sortedBy { it.id })
    }

    @Test
    fun unknownBlockTypeKeepsPage() {
        val root = Files.createTempDirectory("cvlt").toFile()
        File(root, "pages/term").mkdirs()
        File(root, "pages/term/pg_t.json").writeText(
            """{"id":"pg_t","kind":"term","title":"유리등","blocks":[{"id":"k1","type":"table","text":"표"},{"id":"k2","text":"그냥"}]}""",
        )
        val p = ProjectFolder(root).readPages().single()
        assertEquals(listOf(PageBlock.Paragraph, PageBlock.Paragraph), p.blocks.map { it.shownType })
        assertEquals("table", p.blocks[0].type) // 원래 값은 남긴다
    }
}
