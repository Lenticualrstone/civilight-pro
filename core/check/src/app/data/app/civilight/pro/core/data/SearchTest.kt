package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.data.ProjectStore.SearchHit.Kind
import app.civilight.pro.core.data.ProjectStore.SearchHit.Match
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.Footnote
import app.civilight.pro.core.model.InfoField
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.Relation
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.CancellationException
import app.civilight.pro.core.check.runBlocking
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFailsWith
import app.civilight.pro.core.check.assertNull
import app.civilight.pro.core.check.assertTrue

class SearchTest {
    private val device = Device().apply { project050() }
    private fun ProjectStore.find(q: String, limit: Int = 50) = runBlocking { search(q, limit) }
    private fun List<ProjectStore.SearchHit>.lines() = map { "${it.title} / ${it.reason}" }

    @Test
    fun findsLinkedTextAndTellsWhy() {
        val s = device.start().open("prj_a")
        val hits = s.find("등불 조합")
        assertEquals(listOf("등불조합 / 세력", "하늬 / 소속: 등불조합"), hits.lines())
        assertEquals(listOf(Match.Title, Match.Property), hits.map { it.matched })
        assertEquals(listOf(50L, 60L), hits.map { it.updatedAt })
        assertEquals("하늬", hits[1].page?.title)

        // 링크로 된 글자도 원고에서 찾고, 이름이 바뀌면 새 이름으로 찾는다.
        runBlocking { s.blocksLoaded("ch_a") }
        s.addBlock("ch_a", BlockType.Dialogue, "[[page:pg_f]]이 온다.", "pg_a")
        val block = s.find("등불조합이").single()
        assertEquals(listOf(Kind.Block, "1장 · 첫 번째 등", "1장 · 하늬", "하늬", "등불조합이 온다.", "ch_a"), listOf(block.kind, block.title, block.reason, block.speaker, block.snippet, block.chapterId))
        s.updatePage(s.page("pg_f")!!.copy(title = "은등회"))
        assertEquals(emptyList(), s.find("등불조합"))
        assertEquals(listOf("은등회", "하늬", "1장 · 첫 번째 등"), s.find("은 등 회").map { it.title })
    }

    @Test
    fun everyPlaceIsSearched() {
        val s = device.start().open("prj_a")
        fun one(q: String) = s.find(q).first().let { Triple(it.title, it.matched, it.reason) }
        assertEquals(Triple("하늬", Match.Tag, "태그: 등대"), one("등대"))
        assertEquals(Triple("하늬", Match.Property, "나이: 19"), one("19"))
        assertEquals(Triple("하늬", Match.Property, "나이: 19"), one("나이"))
        assertEquals(Triple("하늬", Match.Body, "항해사"), one("항해사"))
        assertEquals(Triple("하늬", Match.Body, "먹빛 남색"), one("남색"))
        assertEquals(Triple("하늬", Match.Footnote, "각주: 각주"), one("각주"))
        assertEquals(emptyList(), s.find("  "))
        assertEquals(emptyList(), s.find("page:pg_f"), "링크의 속 글자는 찾지 않는다")
    }

    /** 제목 그대로 → 앞부분 → 안 → 나머지. 장의 제목도 그 사이에 선다. */
    @Test
    fun titlesComeFirst() {
        val r = device.start(); val s = r.open("prj_a"); runBlocking { s.awaitLoaded() }
        fun page(title: String, text: String = "") = s.createPage(Category.Term, title).also { p -> if (text.isNotEmpty()) s.updatePage(p.copy(blocks = listOf(PageBlock("k_${p.id}", PageBlock.Paragraph, text)))) }
        page("그 밖", "멀리서 파도가"); page("큰 파도"); page("파도막이"); page("파 도")
        s.renameChapter("ch_b", "파도")
        val hits = s.find("파도")
        assertEquals(listOf("파 도", "2장 · 파도", "파도막이", "큰 파도", "그 밖", "1장 · 첫 번째 등"), hits.map { it.title })
        assertEquals(hits.map { it.rank }.sorted(), hits.map { it.rank })
        // 줄여도 제목이 맞은 것이 남는다. 번호로도 찾는다.
        assertEquals(listOf("파 도", "2장 · 파도"), s.find("파도", limit = 1).map { it.title })
        assertEquals(listOf("2장 · 파도"), s.find("2장").map { it.title })
    }

    @Test
    fun propertiesOfEveryKind() {
        val target = WikiPage("pg_t", Category.Character, "무진")
        fun reason(p: WikiPage, q: String) = searchIn(ProjectText(listOf(Category("term", "용어", "x")), listOf(target, p), emptyList()) { emptyList() }, app.civilight.pro.core.format.SearchText.key(q), 10).firstOrNull { it.id == p.id }?.reason
        assertEquals("스승: 무진", reason(WikiPage("pg_a", "character", "하늬", relations = listOf(Relation("pg_t", "스승"))), "무진"))
        assertEquals("관계: 무진", reason(WikiPage("pg_a", "character", "하늬", relations = listOf(Relation("pg_t", ""))), "무진"))
        assertEquals("상위 사건: 무진", reason(WikiPage("pg_a", Category.Event, "대정전", affiliation = "pg_t"), "무진"))
        assertEquals("속한 국가: 무진", reason(WikiPage("pg_a", Category.Faction, "조합", affiliation = "pg_t"), "무진"))
        assertEquals("때: 412년경", reason(WikiPage("pg_a", Category.Event, "대정전", time = EventTime(year = 412, approx = true)), "412년"))
        assertEquals("담당: 무진", reason(WikiPage("pg_a", "character", "하늬", infobox = listOf(InfoField("담당", "[[page:pg_t]]"))), "무진"))
        assertEquals("용어", reason(WikiPage("pg_a", "term", "무진의 등"), "무진"))
        assertEquals("각주: 무진 참고", reason(WikiPage("pg_a", "term", "등", footnotes = listOf(Footnote("1", "[[page:pg_t]] 참고"))), "무진"))
        assertNull(reason(WikiPage("pg_a", "term", "무진", archived = true), "무진"))
    }

    @Test
    fun archivedAndTrashedAreLeftOut() {
        val r = device.start(); val s = r.open("prj_a"); runBlocking { s.awaitLoaded() }
        assertEquals(1, s.find("파도 소리").size)
        s.setChapterArchived("ch_a", true)
        assertEquals(emptyList(), s.find("파도 소리"))
        s.setChapterArchived("ch_a", false)
        assertEquals(1, s.find("파도 소리").size)
        s.deleteChapter("ch_a")
        assertEquals(emptyList(), s.find("파도 소리"))
        s.deletePage("pg_a")
        assertEquals(emptyList(), s.find("하늬"))
    }

    // ── 모든 프로젝트 ───────────────────────────────────
    @Test
    fun allProjectsAndMemos() {
        listOf("prj_b", "prj_hidden", "prj_old", "prj_trash").forEach(device::project050)
        val r = device.start()
        val b = r.open("prj_b")
        runBlocking {
            b.awaitLoaded(); b.updateMeta { it.copy(title = "둘째") }
            r.setArchived("prj_old", true); r.delete("prj_trash"); r.notes.awaitLoaded()
        }
        r.notes.createNote("등불조합 메모"); device.idle()
        val all = runBlocking { r.searchAll("등불 조합", skip = setOf("prj_hidden")) }
        assertEquals(listOf("prj_b" to "둘째", "prj_a" to "유리등 항로", ProjectRepository.NOTES_ID to "메모"), all.map { it.projectId to it.projectTitle })
        assertEquals(listOf(2, 2, 1), all.map { it.hits.size })
        // 열지 않은 프로젝트도 연 프로젝트와 같은 것을 준다.
        assertEquals(all[0].hits, all[1].hits)
        assertEquals(all[1].hits, r.open("prj_a").find("등불 조합"))
        assertEquals(emptyList(), runBlocking { r.searchAll("등불조합", skip = setOf("prj_a", "prj_b", "prj_hidden", ProjectRepository.NOTES_ID)) })
        assertEquals(emptyList(), runBlocking { r.searchAll(" ") })
        assertTrue(runBlocking { r.searchAll("없는 말") }.isEmpty())
    }

    @Test
    fun webEditedFilesAreSearchedAnew() {
        val r = device.start()
        assertEquals(1, runBlocking { r.searchAll("파도 소리") }.size)
        val f = device.file("projects/prj_a/scenarios/ch_a/blocks.jsonl")
        f.writeText(f.readText().replace("파도 소리", "바람 소리"))
        r.reread(); device.idle()
        assertEquals(0, runBlocking { r.searchAll("파도 소리") }.size)
        assertEquals(1, runBlocking { r.searchAll("바람 소리") }.size)
    }

    @Test
    fun stopsWhenCancelled() {
        val blocks = List(3) { Block("b_$it", BlockType.Direction, text = "글", ts = 1) }
        val chapters = List(5) { app.civilight.pro.core.model.Chapter("ch_$it", "", index = it) }
        var asked = 0
        assertFailsWith<CancellationException> {
            searchIn(ProjectText(emptyList(), emptyList(), chapters) { blocks }, "글", 50) { if (++asked == 3) throw CancellationException() }
        }
        assertEquals(3, asked)
    }
}
