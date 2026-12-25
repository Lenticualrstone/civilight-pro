package app.civilight.pro.feature.home.impl

import app.civilight.pro.core.data.ChapterStats
import app.civilight.pro.core.data.DamagedProject
import app.civilight.pro.core.data.ProjectSummary
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.UnreadKind
import app.civilight.pro.core.model.UnreadPart
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.fileName
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShelfTest {
    private fun project(id: String, at: Long, star: Boolean = false, archived: Boolean = false) =
        ProjectMeta(id, "작품 $id", createdAt = 1, updatedAt = at, favorite = star, archived = archived)

    private fun sum(chapter: String?, speaker: String? = "하늬", line: String? = "제 발자국이 아니에요.", chapters: Int = 3, pages: Int = 14) =
        ProjectSummary(chapters, pages, 0, chapter, chapter?.let { "1장 · 첫 번째 등" }, speaker, line)

    @Test fun `숨긴 프로젝트는 어디에도 없다`() {
        val all = listOf(project("a", 5), project("secret", 9, star = true), project("old", 1, archived = true), project("secretOld", 2, archived = true))
        val broken = listOf(DamagedProject("b", "깨진 것", 3), DamagedProject("secretBroken", "비밀", 4))
        val hidden = listOf("secret", "secretOld", "secretBroken")
        val s = shelfOf(all, broken, hidden)
        assertEquals(listOf("a"), s.live.map { it.id })
        assertEquals(listOf("old"), s.archived.map { it.id })
        assertEquals(listOf("b"), s.damaged.map { it.id })
        // 차례에 숨긴 id가 남아 있어도, 이어 쓰기의 셈이 있어도 나오지 않는다.
        assertEquals(listOf("a"), homeOrder(s.live, listOf("secret", "a")).map { it.id })
        val r = resumeOf(s.live, mapOf("secret" to sum("c9"), "a" to sum("c1")))
        assertEquals("a", assertIs<Resume.Here>(r).project.id)
    }

    @Test fun `숨긴 것만 있으면 처음 화면과 같다`() {
        assertTrue(shelfOf(listOf(project("s", 1)), listOf(DamagedProject("t", null, 1)), listOf("s", "t")).empty)
        assertFalse(shelfOf(emptyList(), listOf(DamagedProject("t", null, 1)), emptyList()).empty)
    }

    @Test fun `즐겨찾기가 앞이고 정해 둔 차례를 지킨다`() {
        val live = shelfOf(listOf(project("a", 1, star = true), project("b", 9), project("c", 5, star = true), project("d", 7, star = true)), emptyList(), emptyList()).live
        assertEquals(listOf("a", "d", "c", "b"), homeOrder(live, listOf("a")).map { it.id })
    }

    @Test fun `즐겨찾기를 앞뒤로 옮기면 그 차례로 보인다`() {
        val live = shelfOf(listOf(project("a", 1, star = true), project("b", 9), project("c", 5, star = true), project("d", 7, star = true)), emptyList(), emptyList()).live
        // 정한 적 없음 · 옛 버전이 남긴 것(지운 것, 즐겨찾기가 아닌 것, 숨긴 것이 섞임).
        for (old in listOf(emptyList(), listOf("gone", "c", "b", "a", "secret"))) {
            val stars = homeOrder(live, old).filter { it.favorite }.map { it.id }
            for (i in stars.indices) for (by in listOf(-1, 1)) {
                val next = movedTo(stars, stars[i], i + by) ?: continue
                val saved = keptOrder(next, old)
                assertEquals(next + "b", homeOrder(live, saved).map { it.id })
                assertTrue(saved.containsAll(old))
            }
        }
    }

    @Test fun `이어 쓰기 - 세지 않았으면 기다리고 쓴 장이 없으면 다음 프로젝트`() {
        val live = listOf(project("a", 9), project("b", 5))
        assertEquals(Resume.Counting, resumeOf(live, emptyMap()))
        assertEquals(Resume.Counting, resumeOf(live, mapOf("a" to sum(null))))
        val here = assertIs<Resume.Here>(resumeOf(live, mapOf("a" to sum(null), "b" to sum("c1"))))
        assertEquals("작품 b · 하늬의 대사까지", here.line)
        assertEquals(Resume.None, resumeOf(live, mapOf("a" to sum(null), "b" to sum(null))))
        assertEquals(Resume.None, resumeOf(emptyList(), emptyMap()))
        assertEquals("작품 b · 「안개. 끝.」", assertIs<Resume.Here>(resumeOf(live.drop(1), mapOf("b" to sum("c1", null, "안개.\n끝.")))).line)
    }

    @Test fun `개수 줄은 0을 적지 않는다`() {
        val copy = AppCopy()
        assertEquals("", countsLine(null, copy))
        assertEquals("비어 있음", countsLine(sum(null, chapters = 0, pages = 0), copy))
        assertEquals("페이지 2", countsLine(sum(null, chapters = 0, pages = 2), copy))
        assertEquals("원고 3장 · 페이지 14 · 이미지 6", countsOf("원고", 3, 14, 6))
    }

    @Test fun `보고 있는 동안 차례는 그대로`() {
        val id: (String) -> String = { it }
        assertEquals(listOf("a", "b", "c"), keepOrder(listOf("a", "b", "c"), listOf("c", "a", "b"), id))
        assertEquals(listOf("a", "c"), keepOrder(listOf("a", "b", "c"), listOf("c", "a"), id))
        assertEquals(listOf("x", "a"), keepOrder(listOf("a", "b"), listOf("x", "a"), id))
    }

    @Test fun `파일 이름`() {
        assertEquals("유리등 항로 2부", fileName("유리등/항로: 2부"))
        assertEquals("프로젝트", fileName(" ../ "))
        assertEquals(60, fileName("가".repeat(200)).length)
    }

    @Test fun `장이 많으면 마지막에 쓴 장이 든 열 개`() {
        assertEquals(0 until 12, chapterWindow(12, 3))
        assertEquals(0 until 10, chapterWindow(40, -1))
        assertTrue(20 in chapterWindow(40, 20))
        assertEquals(30 until 40, chapterWindow(40, 39))
        assertEquals(0 until 0, chapterWindow(0, -1))
    }

    @Test fun `장 줄의 끝`() {
        val now = 1_766_600_000_000
        val c = Chapter("c", "북항의 밤", updatedAt = now)
        assertEquals("비어 있음", chapterEnd(c, ChapterStats(0, 0, null, emptyList()), now))
        assertEquals("오늘", chapterEnd(c, null, now))
        assertEquals("유리등 항로 · 하늬 「제 발자국이 아니에요.」", lastWords("유리등 항로", sum("c")))
        assertEquals("유리등 항로 · 아직 비어 있음", lastWords("유리등 항로", sum("c", null, null)))
    }

    @Test fun `위키 묶음은 페이지가 있는 종류와 직접 만든 종류`() {
        val mine = Category("cat_x", "종족")
        val pages = listOf(WikiPage("p1", Category.Character, "하늬"), WikiPage("p2", Category.Term, "잔향", archived = true))
        assertEquals(listOf(Category.Character to 1, "cat_x" to 0), shownKinds(Category.Defaults + mine, pages).map { (c, n) -> c.id to n })
    }

    @Test fun `종류를 지우면 남은 페이지의 자리가 생기고 되돌리면 있던 자리로`() {
        val term = Category.Defaults.first { it.id == Category.Term }
        val at = Category.Defaults.indexOf(term)
        val cut = withoutKind(Category.Defaults, Category.Term, moved = true)
        assertEquals(NO_KIND, cut.last().id)
        assertEquals(cut, withoutKind(cut, "없는 것", moved = true))
        assertTrue(withoutKind(Category.Defaults, Category.Term, moved = false).none { it.id == NO_KIND })
        assertEquals(at, withKindBack(cut, term, at).indexOf(term))
        assertEquals(Category.Defaults, withKindBack(Category.Defaults, term, 0))
        assertFalse(canRemove(Category.Defaults.first { it.id == Category.Character }, 0))
        assertFalse(canRemove(Category(NO_KIND, "종류 없음"), 2))
        assertTrue(canRemove(Category(NO_KIND, "종류 없음"), 0))
    }

    @Test fun `가져오기 글`() {
        assertEquals("파일이 중간에서 끊김 · 기기의 프로젝트는 그대로", failLine("파일이 중간에서 끊김 · 파일을 다시 받은 뒤 가져오기"))
        assertEquals("파일을 읽지 못함 · 기기의 프로젝트는 그대로", failLine(null))
        assertEquals("기기 쪽이 더 최근", newerLine(2, 1))
        assertEquals("마지막 편집이 같음", newerLine(1, 1))
    }

    @Test fun `읽지 못한 부분의 자리`() {
        val c = Chapter("scn_1", "젖은 발자국")
        val p = WikiPage("pg_1", Category.Character, "하늬")
        fun part(path: String) = UnreadPart(UnreadKind.Block, "", "", path)
        assertEquals(c, placeOf(part("scenarios/scn_1/blocks/b1.json"), listOf(c), listOf(p)).chapter)
        assertEquals(p, placeOf(part("pages/character/pg_1.json"), listOf(c), listOf(p)).page)
        assertNull(placeOf(part("pages/character/pg_10.json"), listOf(c), listOf(p)).page)
    }
}
