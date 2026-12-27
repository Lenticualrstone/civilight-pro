package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.InfoField
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.Portrait
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import app.civilight.pro.core.check.runBlocking
import kotlinx.coroutines.withTimeout
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertNotEquals
import app.civilight.pro.core.check.assertNull
import app.civilight.pro.core.check.assertSame
import app.civilight.pro.core.check.assertTrue

class CountsTest {
    private val device = Device().apply { project050() }
    private val base = "projects/prj_a"
    private val seed = ProjectSummary(2, 2, 0, "ch_a", "1장 · 첫 번째 등", null, "파도 소리.")

    private fun <T> StateFlow<T>.until(ok: (T) -> Boolean): T = runBlocking { withTimeout(5_000) { first(ok) } }
    private fun ProjectRepository.store(id: String = "prj_a") = open(id).also { s -> runBlocking { s.awaitLoaded() } }
    private fun ProjectRepository.sum(id: String = "prj_a") = runBlocking { summary(id) }

    // ── 프로젝트 ─────────────────────────────────────────
    @Test
    fun summaryIsTheSameOpenedOrNot() {
        val r = device.start()
        assertEquals(seed, r.sum())
        r.store()
        assertEquals(seed, r.sum())
        assertNull(r.sum("prj_none")); assertNull(r.sum(ProjectRepository.NOTES_ID))
    }

    @Test
    fun summaryFollowsWriting() {
        val r = device.start()
        val all = r.summaries
        assertEquals(seed, all.until { "prj_a" in it }["prj_a"])
        val s = r.store()
        s.addBlock("ch_a", BlockType.Dialogue, "[[page:pg_f]]으로\n**가자**.", "pg_a")
        assertEquals("하늬" to "등불조합으로 가자.", all.until { it["prj_a"]?.lastSpeaker != null }["prj_a"]!!.let { it.lastSpeaker to it.lastLine })
        s.addBlock("ch_a", BlockType.Dialogue, " ", "pg_f")
        assertEquals("등불조합으로 가자.", r.sum()!!.lastLine, "빈 블록은 건너뛴다")

        s.updatePage(s.page("pg_a")!!.let { p -> p.copy(portrait = Portrait(image = "media/a.webp"), blocks = p.blocks + PageBlock("k9", PageBlock.Image, image = "media/a.webp") + PageBlock("k8", PageBlock.Image, image = "media/b.webp")) })
        assertEquals(2, r.sum()!!.images)
        s.setPageArchived("pg_a", true)
        assertEquals(1 to 0, r.sum()!!.let { it.pages to it.images })

        // 마지막 장을 보관하면 첫 장, 모두 보관하면 없음.
        s.setChapterArchived("ch_a", true)
        assertEquals(ProjectSummary(1, 1, 0, "ch_b", "1장", null, null), r.sum())
        s.setChapterArchived("ch_b", true)
        assertEquals(ProjectSummary(0, 1, 0, null, null, null, null), r.sum())
        device.idle()
        assertEquals(r.sum(), device.start().sum(), "다시 켜도 같다")
    }

    @Test
    fun summariesDropTrashedAndSurviveDamage() {
        device.project050("prj_b")
        device.write("projects/prj_b/pages/character/pg_a.json", "{깨짐")
        val r = device.start()
        val all = r.summaries
        assertEquals(1, all.until { it.size == 2 }["prj_b"]!!.pages)
        runBlocking { r.delete("prj_a") }
        all.until { it.keys == setOf("prj_b") }
        assertNull(r.sum("prj_a"))
        runBlocking { r.restore("prj_a") }
        all.until { it.size == 2 }
        // 세기만 하고 저장소를 열거나 파일을 고치지 않는다.
        assertEquals("{깨짐", device.file("projects/prj_b/pages/character/pg_a.json").readText())
    }

    @Test
    fun summariesAreCountedAgainAfterWebEdit() {
        val r = device.start()
        r.summaries.until { "prj_a" in it }
        val f = device.file("$base/scenarios/ch_a/blocks.jsonl")
        f.writeText(f.readText().replace("파도 소리", "바람 소리"))
        r.reread()
        r.summaries.until { it["prj_a"]?.lastLine == "바람 소리." }
    }

    // ── 장 ──────────────────────────────────────────────
    @Test
    fun chapterStatsCountEveryChapter() {
        val s = device.start().store()
        val all = s.chapterStats.until { it.size == 2 }
        assertEquals(ChapterStats("#1 밤불을 켜 줘.파도 소리.".length, 3, "파도 소리.", listOf("pg_a")), all["ch_a"])
        assertEquals(ChapterStats(0, 0, null, emptyList()), all["ch_b"])

        s.addBlock("ch_b", BlockType.Dialogue, "[[page:pg_f]] \uD83C\uDF19", "pg_f")
        s.addBlock("ch_b", BlockType.Direction, "끝", "pg_a")
        val now = s.chapterStats.until { it["ch_b"]?.blocks == 2 }
        assertEquals(ChapterStats("등불조합 달끝".length, 2, "끝", listOf("pg_f")), now["ch_b"])
        assertSame(all["ch_a"], now["ch_a"], "바뀌지 않은 장은 다시 세지 않는다")

        s.updatePage(s.page("pg_f")!!.copy(title = "은등회"))
        s.chapterStats.until { it["ch_b"]?.chars == "은등회 달끝".length }
        s.deleteChapter("ch_a")
        s.chapterStats.until { it.keys == setOf("ch_b") }
        val fresh = s.createChapter("새 장")
        s.chapterStats.until { it[fresh.id]?.blocks == 0 }
    }

    /** 셈을 켜 둔 채로도 쓴 글은 그대로 저장된다. */
    @Test
    fun countingDoesNotDisturbSaving() {
        val r = device.start(); val s = r.store()
        s.addBlock("ch_a", BlockType.Direction, "읽기 전에 쓴 글")
        r.summaries; s.chapterStats
        val found = runBlocking { s.search("읽기 전에") }
        assertEquals(1, found.size)
        device.idle()
        val again = device.start().store()
        runBlocking { again.blocksLoaded("ch_a").first { it } }
        assertEquals(listOf("b_1", "b_2", "b_3", found.single().id), again.blocks("ch_a").value.map(Block::id))
    }

    // ── 백링크 ───────────────────────────────────────────
    @Test
    fun backlinksSeeEveryKindOfLink() {
        val s = device.start().store()
        val of = { id: String -> runBlocking { s.backlinks(id) } }
        assertEquals(listOf("하늬" to "관계 · 소속 · 본문"), of("pg_f").pages.map { it.page.title to it.where })
        assertEquals(emptyList(), of("pg_f").chapters)
        assertEquals(listOf(listOf("ch_a", 1, 0, "b_2", 0)), of("pg_a").chapters.map { listOf(it.chapter.id, it.dialogue, it.mentions, it.firstBlockId, it.index) })

        val term = s.createPage(Category.Term, "가늠자")
        s.updatePage(term.copy(infobox = listOf(InfoField("쓰는 곳", "", link = "pg_f"), InfoField("만든 이", "[[page:pg_a]]")), subtitle = "[[하늬]]의 것"))
        val event = s.createPage(Category.Event, "대정전")
        s.updatePage(event.copy(affiliation = "pg_f"))
        assertEquals(listOf("가늠자" to "속성", "대정전" to "상위 사건", "하늬" to "관계 · 소속 · 본문"), of("pg_f").pages.map { it.page.title to it.where })
        assertEquals(listOf("가늠자" to "속성 · 본문"), of("pg_a").pages.map { it.page.title to it.where }, "아직 제목으로 적힌 옛 링크도 본다")

        s.addBlock("ch_b", BlockType.Scene, "[[page:pg_a]] [[page:pg_a]]")
        s.addBlock("ch_b", BlockType.Dialogue, "나 [[page:pg_a|이 사람]]이야.", "pg_a")
        s.setChapterArchived("ch_a", true); s.setPageArchived(term.id, true)
        val now = of("pg_a")
        assertEquals(emptyList(), now.pages)
        assertEquals(listOf(listOf("ch_b", 1, 2, 0)), now.chapters.map { listOf(it.chapter.id, it.dialogue, it.mentions, it.index) })
        assertEquals(s.blocks("ch_b").value.first().id, now.chapters.single().firstBlockId)
        assertTrue(of("pg_none").run { pages.isEmpty() && chapters.isEmpty() })
    }

    /** 페이지를 만들거나 이름을 바꿔도 그 페이지를 부르지 않는 장은 다시 세지 않는다. */
    @Test
    fun onlyChaptersNamingThePageAreCountedAgain() {
        val s = device.start().store()
        s.addBlock("ch_b", BlockType.Dialogue, "[[page:pg_f]]", "pg_a")
        val before = s.chapterStats.until { it["ch_b"]?.blocks == 1 && "ch_a" in it }
        s.createPage(Category.Term, "가늠자")
        s.updatePage(s.page("pg_f")!!.copy(title = "은등회 본부"))
        val now = s.chapterStats.until { it["ch_b"]?.chars == "은등회 본부".length }
        assertSame(before["ch_a"], now["ch_a"])
        assertEquals("은등회 본부", now["ch_b"]!!.lastLine)
        // 없던 페이지가 생겨도 따라간다.
        s.addBlock("ch_b", BlockType.Scene, "[[page:pg_new]] 앞")
        s.chapterStats.until { it["ch_b"]?.blocks == 2 }
        s.deletePage("pg_f")
        val gone = s.plainText("[[page:pg_f]]").length + s.plainText("[[page:pg_new]] 앞").length
        assertNotEquals(now["ch_b"]!!.chars + s.plainText("[[page:pg_new]] 앞").length, gone)
        s.chapterStats.until { it["ch_b"]?.chars == gone }
    }
}
