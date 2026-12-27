package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.format.CvltJson
import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Relation
import app.civilight.pro.core.model.UnreadKind
import app.civilight.pro.core.model.UnreadPart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import app.civilight.pro.core.check.runBlocking
import kotlinx.coroutines.withTimeout
import app.civilight.pro.core.check.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertNotNull
import app.civilight.pro.core.check.assertNull
import app.civilight.pro.core.check.assertTrue

/** 쓴 글은 어떤 경우에도 화면이나 파일에 남는다. */
class ProjectStoreTest {
    private val device = Device().apply { project050() }

    private fun open(id: String = "prj_a"): ProjectStore = device.start().open(id).also { runBlocking { it.awaitLoaded() } }

    // ── 0.5.0.0 폴더 ─────────────────────────────────────
    @Test
    fun opens050FolderEditsAndReadsBack() {
        val s = open()
        assertEquals("유리등 항로", s.meta.value?.title)
        assertEquals(listOf("ch_a", "ch_b"), s.chapters.value.map { it.id })
        val blocks = s.blocks("ch_a"); device.idle()
        assertEquals(listOf("b_1", "b_2", "b_3"), blocks.value.map { it.id })
        s.addBlock("ch_a", BlockType.Dialogue, "켰어.", "pg_a", afterId = "b_2")
        assertTrue(s.updatePage(s.page("pg_f")!!.copy(subtitle = "등대지기들")))
        assertTrue(s.renameChapter("ch_b", "2장 · 젖은 발자국"))
        device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertNull(s.saveError.value)

        val again = open()
        assertEquals(s.meta.value, again.meta.value)
        assertEquals(s.pages.value.toSet(), again.pages.value.toSet())
        assertEquals(s.chapters.value, again.chapters.value)
        assertEquals(s.map.value, again.map.value)
        again.blocks("ch_a"); device.idle()
        assertEquals(listOf("#1 밤", "불을 켜 줘.", "켰어.", "파도 소리."), again.blocks("ch_a").value.map { it.text })
        assertEquals(emptyList(), again.unread.value)
        assertFalse(device.file("projects/prj_a/.unread").exists())
    }

    // ── 저장 실패 ─────────────────────────────────────────
    /** 바꾼 커버가 디스크에 적히지 못했으면 옛 문서가 아직 옛 그림을 가리킨다 — 다시 켰을 때 사라지지 않게 남긴다. */
    @Test
    fun oldPictureStaysWhileItsProjectIsUnsaved() {
        val s = open()
        val shot = "media/${"a".repeat(64)}.webp"
        device.write("projects/prj_a/$shot", "그림")
        runBlocking { s.updateMeta { it.copy(cover = app.civilight.pro.core.model.Portrait(image = shot)) } }; device.idle()
        val meta = device.file("projects/prj_a/project.json")
        val old = meta.readText()
        meta.delete(); device.write("projects/prj_a/project.json/막음", "")
        runBlocking { s.updateMeta { it.copy(cover = null) } }
        s.deleteImageIfUnused(shot); device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)
        assertTrue(device.file("projects/prj_a/$shot").isFile)

        meta.deleteRecursively(); meta.writeText(old)
        s.retrySave(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        s.deleteImageIfUnused(shot); device.idle()
        assertFalse(device.file("projects/prj_a/$shot").exists())
    }

    @Test
    fun failureStaysUntilThatFileIsWritten() {
        val s = open()
        // pages/place 자리를 막아 그 문서만 저장되지 않게 한다.
        device.write("projects/prj_a/pages/place", "막음")
        val lost = s.createPage("place", "등대섬")
        device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)
        assertEquals(SaveError.Other, s.saveError.value)
        val saves = s.saves.value

        // 다른 것이 저장되어도 「저장 안 됨」이 풀리지 않는다.
        s.renameChapter("ch_a", "1장")
        device.idle()
        assertEquals("1장", ProjectFolder(device.file("projects/prj_a")).readChapters().first().title)
        assertEquals(SaveState.Failed, s.saveState.value)
        assertTrue(s.saves.value > saves)
        s.retrySave(); device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)
        assertEquals("등대섬", s.page(lost.id)?.title, "화면에는 그대로")

        device.file("projects/prj_a/pages/place").delete()
        s.retrySave(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertNull(s.saveError.value)
        assertEquals("등대섬", open().page(lost.id)?.title)
    }

    @Test
    fun laterSuccessOnSameFileClearsFailure() {
        val s = open()
        device.write("projects/prj_a/pages/place", "막음")
        val p = s.createPage("place", "등대섬")
        device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)
        // 분류를 바꿔 다른 폴더에 저장되면 같은 문서의 앞 실패는 지워진다. 다시 저장해도 옛것으로 돌아가지 않는다.
        s.updatePage(p.copy(kind = "term", title = "등대섬 2"))
        device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        device.file("projects/prj_a/pages/place").delete()
        s.retrySave(); device.idle()
        assertEquals("term" to "등대섬 2", open().page(p.id)!!.let { it.kind to it.title })
    }

    @Test
    fun retryWritesNewestText() {
        val s = open()
        s.blocks("ch_a"); device.idle()
        val file = device.file("projects/prj_a/scenarios/ch_a/blocks.jsonl")
        val original = file.readText()
        file.delete(); device.write("projects/prj_a/scenarios/ch_a/blocks.jsonl/막음", "")
        s.addBlock("ch_a", BlockType.Direction, "하나")
        s.addBlock("ch_a", BlockType.Direction, "둘")
        device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)
        file.deleteRecursively(); file.writeText(original)
        s.retrySave(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        val again = open(); again.blocks("ch_a"); device.idle()
        assertEquals(listOf("하나", "둘"), again.blocks("ch_a").value.takeLast(2).map { it.text })
    }

    @Test
    fun deletingClearsFailuresBelow() {
        val s = open()
        s.blocks("ch_b"); device.idle()
        device.file("projects/prj_a/scenarios/ch_b/blocks.jsonl").delete()
        device.write("projects/prj_a/scenarios/ch_b/blocks.jsonl/막음", "")
        s.addBlock("ch_b", BlockType.Direction, "하나"); device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)
        assertNotNull(s.deleteChapter("ch_b")); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertFalse(device.file("projects/prj_a/scenarios/ch_b").exists())
    }

    // ── 블록 읽기 ─────────────────────────────────────────
    @Test
    fun missingBlockFileDoesNotBlockWriting() {
        device.file("projects/prj_a/scenarios/ch_a/blocks.jsonl").delete()
        val s = open()
        val ready = s.blocksLoaded("ch_a"); device.idle()
        assertTrue(ready.value)
        s.addBlock("ch_a", BlockType.Scene, "#1"); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        // 새로 만든 장도 바로 쓸 수 있다.
        val c = s.createChapter("3장")
        assertTrue(s.blocksLoaded(c.id).value)
    }

    /** 원고 파일을 읽지 못했으면 빈 목록으로 덮지 않는다. */
    @Test
    fun unreadableBlockFileIsNotReplacedByEmptyList() {
        val file = device.file("projects/prj_a/scenarios/ch_a/blocks.jsonl")
        // 순서를 옮겨 둔 장 — 순서도 잃지 않아야 한다.
        device.file("projects/prj_a/scenarios/ch_a/scenario.json").let { it.writeText(it.readText().replace("[\"b_1\",\"b_2\",\"b_3\"]", "[\"b_3\",\"b_1\",\"b_2\"]")) }
        assertTrue(file.setReadable(false))
        org.junit.Assume.assumeFalse("관리자 권한으로 돌면 막을 수 없다", file.canRead())
        val s = open()
        assertTrue(s.blocksLoaded("ch_a").also { device.idle() }.value)
        val b = s.addBlock("ch_a", BlockType.Direction, "새 줄")
        device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)
        assertEquals(listOf(b.id), s.blocks("ch_a").value.map { it.id })
        // 못 읽은 채로 앱이 꺼져도 순서가 디스크에 남아 있다.
        assertEquals(listOf("b_3", "b_1", "b_2", b.id), ProjectFolder(device.file("projects/prj_a")).readChapters().first().order)
        file.setReadable(true)
        s.retrySave(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertEquals(listOf("b_3", "b_1", "b_2", b.id), s.blocks("ch_a").value.map { it.id })
        val again = open(); again.blocks("ch_a"); device.idle()
        assertEquals(listOf("b_3", "b_1", "b_2", b.id), again.blocks("ch_a").value.map { it.id })
    }

    /** 첫 읽기와 글쓰기가 겹쳐도 어느 쪽도 사라지지 않는다. */
    @Test
    fun firstReadRacingWithEditsLosesNothing() {
        repeat(40) { round ->
            val s = device.start().open("prj_a")
            runBlocking { s.awaitLoaded() }
            val before = ProjectFolder(device.file("projects/prj_a")).let { f -> f.readBlocks(f.readChapters().first()).map { it.id } }
            s.blocks("ch_a")
            Thread.sleep(0, (round * 20_000) % 900_000)
            val b = s.addBlock("ch_a", BlockType.Direction, "겹침 $round")
            device.idle()
            assertEquals(before + b.id, s.blocks("ch_a").value.map { it.id })
            assertEquals(before + b.id, ProjectFolder(device.file("projects/prj_a")).let { f -> f.readBlocks(f.readChapters().first()).map { it.id } })
        }
    }

    @Test
    fun missingBlockIsNotPretendedToBeChanged() {
        val s = open()
        s.blocks("ch_a"); device.idle()
        assertFalse(s.updateBlock("ch_a", Block("b_none", BlockType.Scene, text = "#9")))
        assertNull(s.deleteBlock("ch_a", "b_none"))
        assertFalse(s.moveBlock("ch_a", "b_none", 0))
        assertTrue(s.moveBlock("ch_a", "b_3", 0))
        assertTrue(s.insertBlock("ch_a", Block("b_9", BlockType.Scene, text = "#9"), 1))
        assertEquals(listOf("b_3", "b_9", "b_1", "b_2"), s.blocks("ch_a").value.map { it.id })
    }

    /** 읽기 전에 붙인 블록과 디스크의 블록이 합쳐지고, 장의 순서도 맞는다. */
    @Test
    fun blockAddedBeforeReadingIsMerged() {
        val s = device.start().open("prj_a")
        runBlocking { s.awaitLoaded() }
        val b = s.addBlock("ch_a", BlockType.Direction, "먼저 쓴 줄")
        s.renameChapter("ch_a", "1장 · 고침")
        device.idle()
        val c = ProjectFolder(device.file("projects/prj_a")).readChapters().first()
        assertEquals("1장 · 고침", c.title)
        assertEquals(listOf("b_1", "b_2", "b_3", b.id), c.order)
    }

    // ── 읽지 못한 것 ─────────────────────────────────────
    @Test
    fun unreadListsEverythingAndExports() {
        val base = "projects/prj_a"
        val torn = """{"id":"b_9","type":"dialogue","text":"끊긴"""
        device.file("$base/scenarios/ch_a/blocks.jsonl").appendText(torn)
        device.write("$base/pages/character/pg_z.json", """{"id":"pg_z","kind":"character","title":"라온","tags":3}""")
        val s = open()
        // 처음 부르면 열지 않은 장까지 뒤에서 훑는다 — 다 찰 때까지 기다린다.
        runBlocking { withTimeout(20_000) { s.unread.first { it.size == 2 } } }
        assertEquals(listOf(UnreadKind.Block, UnreadKind.Page), s.unread.value.map { it.kind })
        assertEquals("1장 · 첫 번째 등" to "대사 1개 · 4번째 자리", s.unread.value[0].let { it.title to it.detail })
        assertEquals("라온", s.unread.value[1].title)

        // 저장해도 남는다.
        s.blocks("ch_a"); device.idle()
        assertNotNull(s.deleteBlock("ch_a", "b_1")); device.idle()
        assertTrue(torn in device.file("$base/scenarios/ch_a/blocks.jsonl").readText())
        assertEquals("대사 1개 · 3번째 자리", s.unread.value[0].detail)

        val out = ByteArrayOutputStream()
        runBlocking { s.exportUnread(out) }
        val names = ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z -> generateSequence { z.nextEntry?.name }.toList() }
        assertEquals(setOf("scenarios/ch_a/blocks.jsonl", "pages/character/pg_z.json"), names.toSet())
    }

    // ── 막힌 저장소 ───────────────────────────────────────
    @Test
    fun brokenStoreRefusesWrites() {
        val before = """{"id":"prj_a","title":"유리"""
        device.write("projects/prj_a/project.json", before)
        val tree = device.tree("projects/prj_a")
        val s = open()
        assertTrue(s.broken)
        assertTrue(s.readOnly)
        assertFalse(runBlocking { s.updateMeta { it.copy(title = "덮음") } })
        s.createPage("character", "새 인물"); s.createChapter("새 장")
        device.idle()
        assertEquals(tree, device.tree("projects/prj_a"))
        // 없는 프로젝트를 열어도 폴더가 생기지 않는다.
        val none = open("prj_none")
        assertTrue(none.broken)
        none.createChapter("1장"); device.idle()
        assertFalse(device.file("projects/prj_none").exists())
    }

    @Test
    fun purgedProjectIsNotRevivedByLateSave() {
        val r = device.start()
        val s = r.open("prj_a"); runBlocking { s.awaitLoaded(); r.delete("prj_a"); assertTrue(r.purge("prj_a")) }
        assertFalse(s.renameChapter("ch_a", "늦은 저장"))
        s.updatePage(s.page("pg_a")!!.copy(title = "늦은 저장"))
        device.idle()
        assertFalse(device.file("projects/prj_a").exists())
    }

    // ── 읽기 전용 · 고친 때 ───────────────────────────────
    @Test
    fun readOnlyChangesNothingAndSaysSo() {
        device.write("projects/prj_a/.readonly", "5")
        val r = device.start()
        val s = r.open("prj_a"); runBlocking { s.awaitLoaded() }
        s.blocks("ch_a"); device.idle()
        val meta = s.meta.value; val pages = s.pages.value; val chapters = s.chapters.value; val blocks = s.blocks("ch_a").value
        val tree = device.tree("projects/prj_a")
        assertTrue(s.readOnly)
        runBlocking {
            assertFalse(r.setArchived("prj_a", true))
            assertFalse(r.rename("prj_a", "다른 이름"))
            assertFalse(r.setFavorite("prj_a", false))
            assertFalse(s.updateMeta { it.copy(showAccent = false) })
        }
        assertFalse(s.setLogline("다른 이름", ""))
        assertFalse(s.updatePage(pages[0].copy(title = "다른 이름")))
        assertFalse(s.setPageArchived("pg_a", true))
        assertFalse(s.renameChapter("ch_a", "다른 이름"))
        assertNull(s.deleteBlock("ch_a", "b_1"))
        assertFalse(s.updateBlock("ch_a", blocks[0].copy(text = "다른 글")))
        assertNull(s.deleteChapter("ch_a"))
        assertNull(s.deletePage("pg_a"))
        assertFalse(s.updateMap(s.map.value!!))
        device.idle()
        assertEquals(meta, s.meta.value)
        assertEquals(listOf(meta), r.projects.value)
        assertEquals(pages, s.pages.value)
        assertEquals(chapters, s.chapters.value)
        assertEquals(blocks, s.blocks("ch_a").value)
        assertEquals(tree, device.tree("projects/prj_a"))
    }

    @Test
    fun foldLockFavoriteKeepUpdatedAt() {
        val s = open()
        val at = s.page("pg_a")!!.updatedAt
        val project = s.meta.value!!.updatedAt
        val p = s.page("pg_a")!!
        s.updatePage(p.copy(blocks = p.blocks.map { if (it.id == "k1") it.copy(folded = true) else it }))
        s.updatePage(s.page("pg_a")!!.copy(locked = true, favorite = true))
        assertEquals(at, s.page("pg_a")!!.updatedAt)
        assertEquals(project, s.meta.value!!.updatedAt)
        device.idle()
        val again = open().page("pg_a")!!
        assertTrue(again.locked && again.favorite && again.blocks[0].folded)
        assertEquals(at, again.updatedAt)
        // 글을 함께 고쳤으면 바뀐다.
        s.updatePage(s.page("pg_a")!!.copy(locked = false, subtitle = "선장"))
        assertTrue(s.page("pg_a")!!.updatedAt > at)
        assertTrue(s.meta.value!!.updatedAt > project)
    }

    @Test
    fun deletedPageLeavesNoLinksAndStaysDeleted() {
        val s = open()
        s.updatePage(s.page("pg_a")!!.copy(relations = listOf(Relation("pg_f", "소속"))))
        assertNotNull(s.deletePage("pg_f"))
        assertFalse(s.updatePage(s.pages.value[0].copy(id = "pg_f")))
        device.idle()
        val again = open()
        assertEquals(listOf("pg_a"), again.pages.value.map { it.id })
        assertNull(again.page("pg_a")!!.affiliation)
        assertEquals(emptyList(), again.page("pg_a")!!.relations)
    }

    // ── 웹 연결과 겹칠 때 ─────────────────────────────────
    /** 저장하지 못한 글은 웹이 고친 것을 다시 읽어도 화면에 남고, 웹이 쓴 것은 덮기 전에 따로 남긴다. */
    @Test
    fun unsavedTextSurvivesWebSession() {
        val s = open()
        val rel = "projects/prj_a/pages/character/pg_a.json"
        val old = device.file(rel).readText()
        device.file(rel).delete(); device.write("$rel/막음", "")
        s.updatePage(s.page("pg_a")!!.copy(title = "휴대폰에서 고침")); device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)

        device.lock.begin(WebEditor("Chrome")); device.lock.settle(); device.idle()
        assertEquals("휴대폰에서 고침", s.page("pg_a")?.title)
        device.file(rel).deleteRecursively(); device.write(rel, old.replace("하늬", "웹에서 고침"))
        device.write("projects/prj_a/pages/faction/pg_f.json", device.file("projects/prj_a/pages/faction/pg_f.json").readText().replace("등불조합", "등불연합"))
        device.lock.reread(); device.idle()
        assertEquals("휴대폰에서 고침", s.page("pg_a")?.title)
        assertEquals("등불연합", s.page("pg_f")?.title)
        assertTrue("웹에서 고침" in device.file(rel).readText(), "잠긴 동안에는 쓰지 않는다")

        device.lock.end(); device.lock.settle(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertTrue("휴대폰에서 고침" in device.file(rel).readText())
        assertTrue("웹에서 고침" in device.file("projects/prj_a/.unread/pages/character/pg_a.json").readText())
        // 밀려난 웹의 글이 있다는 것을 알린다. 다시 켜도 보이고, 날이 지나면 목록에서만 빠진다.
        val told = UnreadPart(UnreadKind.Page, "휴대폰에서 고침", "웹에서 고친 글 · 휴대폰 글로 바뀜", "pages/character/pg_a.json#web")
        assertEquals(listOf(told), s.unread.value)
        val again = open(); again.unread; device.idle()
        assertEquals(listOf(told), again.unread.value)
        val out = ByteArrayOutputStream(); runBlocking { again.exportUnread(out) }
        val texts = ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z -> generateSequence { z.nextEntry?.name }.associateWith { z.readBytes().decodeToString() } }
        assertEquals(listOf("pages/character/pg_a.json"), texts.keys.toList())
        assertTrue("웹에서 고침" in texts.values.single())
        val list = device.file("projects/prj_a/.unread/.replaced.json")
        list.writeText(list.readText().replace(Regex("\"at\":(\\d+)")) { "\"at\":${it.groupValues[1].toLong() - 31L * 24 * 60 * 60 * 1000}" })
        assertEquals(emptyList(), open().also { it.unread; device.idle() }.unread.value)
        assertTrue("웹에서 고침" in device.file("projects/prj_a/.unread/pages/character/pg_a.json").readText())
    }

    /** 저장이 실패한 장을 웹이 고쳤을 때: 원고와 장 정보가 함께 바뀌어도 한 줄로 알리고, 고친 때만 다른 프로젝트 정보는 알리지 않는다. */
    @Test
    fun replacedWebTextIsToldOncePerChapter() {
        val s = open()
        s.blocks("ch_a"); device.idle()
        val dir = "projects/prj_a/scenarios/ch_a"; val files = listOf("$dir/.blocks.jsonl.new.tmp", "$dir/.scenario.json.new.tmp", "projects/prj_a/.project.json.new.tmp")
        files.forEach { device.write("$it/막음", "") }
        s.addBlock("ch_a", BlockType.Direction, "휴대폰 글"); device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)
        // 실패한 채로 휴대폰에서 더 써도 웹이 고친 것으로 보지 않는다.
        s.addBlock("ch_a", BlockType.Direction, "또 휴대폰 글"); device.idle()
        assertEquals(emptyList(), s.unread.value)
        device.lock.begin(WebEditor("Chrome")); device.lock.settle(); device.idle()
        device.file("$dir/blocks.jsonl").let { it.writeText(it.readText().replace("#1 밤", "#1 새벽")) }
        device.file("$dir/scenario.json").let { it.writeText(it.readText().replace("\"updatedAt\":80", "\"updatedAt\":81")) }
        device.file("projects/prj_a/project.json").let { it.writeText(it.readText().replace("\"updatedAt\":100", "\"updatedAt\":101")) }
        files.forEach { device.file(it).deleteRecursively() }
        // 원본을 따로 둘 수 없으면 웹의 글을 덮지 않는다.
        device.write("projects/prj_a/.unread", "막음")
        device.lock.end(); device.lock.settle(); device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)
        assertTrue("#1 새벽" in device.file("$dir/blocks.jsonl").readText())
        assertTrue(s.blocks("ch_a").value.any { it.text == "휴대폰 글" })
        device.file("projects/prj_a/.unread").delete()
        s.retrySave(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertEquals(listOf("1장 · 첫 번째 등" to "scenarios/ch_a/blocks.jsonl#web"), s.unread.value.map { it.title to it.path })
        assertTrue("#1 새벽" in device.file("projects/prj_a/.unread/scenarios/ch_a/blocks.jsonl").readText())
        assertTrue(device.file("$dir/blocks.jsonl").readText().let { "휴대폰 글" in it && "#1 밤" in it })
    }

    /** 웹이 고치지 않았으면 실패했던 것을 다시 써도 아무것도 알리지 않는다. */
    @Test
    fun nothingIsToldWhenTheWebDidNotTouchIt() {
        val s = open()
        device.write("projects/prj_a/pages/character/.pg_a.json.new.tmp/막음", "")
        s.updatePage(s.page("pg_a")!!.copy(title = "휴대폰에서 고침")); device.idle()
        device.lock.begin(WebEditor("Chrome")); device.lock.settle(); device.idle()
        device.file("projects/prj_a/pages/character/.pg_a.json.new.tmp").deleteRecursively()
        device.lock.end(); device.lock.settle(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        s.unread; device.idle()
        assertEquals(emptyList(), s.unread.value)
        assertFalse(device.file("projects/prj_a/.unread").exists())
    }

    @Test
    fun webChangesShowAfterReread() {
        val s = open()
        s.blocks("ch_a"); device.idle()
        device.lock.begin(WebEditor("Chrome")); device.lock.settle(); device.idle()
        val file = device.file("projects/prj_a/scenarios/ch_a/blocks.jsonl")
        file.writeText(CvltJson.encodeToString(Block.serializer(), Block("b_1", BlockType.Scene, text = "#1 새벽")) + "\n")
        device.file("projects/prj_a/pages/faction/pg_f.json").delete()
        device.lock.reread(); device.idle()
        assertEquals(listOf("#1 새벽"), s.blocks("ch_a").value.map { it.text })
        assertNull(s.page("pg_f"))
        assertNotNull(s.page("pg_a"))
    }

    /** 잠금이 풀린 바로 뒤에 써도, 웹이 마지막으로 고친 글을 옛 화면 값으로 덮지 않는다. */
    @Test
    fun writingRightAfterUnlockKeepsWhatTheWebWrote() {
        val s = open()
        s.blocks("ch_a"); device.idle()
        device.lock.begin(WebEditor("Chrome")); device.lock.settle(); device.idle()
        // 웹의 마지막 저장은 아직 화면이 다시 읽지 않았다.
        val file = device.file("projects/prj_a/scenarios/ch_a/blocks.jsonl")
        file.writeText(file.readText().replace("#1 밤", "#1 새벽"))
        val meta = device.file("projects/prj_a/project.json")
        meta.writeText(meta.readText().replace("등대섬 이야기", "웹에서 고친 소개"))
        // 디스크 줄이 밀려 있는 동안 연결이 끊기고, 떠 있던 화면에서 바로 쓴다.
        val gate = java.util.concurrent.CountDownLatch(1)
        kotlinx.coroutines.CoroutineScope(Io).launch { gate.await() }
        device.lock.end(); device.lock.settle()
        s.addBlock("ch_a", BlockType.Direction, "바로 쓴 줄")
        s.renameChapter("ch_b", "바로 고친 이름")
        gate.countDown(); device.idle()
        assertFalse(device.lock.locked)
        assertEquals("#1 새벽", s.blocks("ch_a").value.first().text)
        assertTrue("#1 새벽" in file.readText())
        assertEquals("웹에서 고친 소개", s.meta.value?.logline)
        assertTrue("웹에서 고친 소개" in meta.readText())
        // 풀린 뒤에는 평소처럼 쓴다.
        val b = s.addBlock("ch_a", BlockType.Direction, "이어 쓴 줄"); device.idle()
        assertTrue(s.blocks("ch_a").value.any { it.id == b.id })
        assertTrue("이어 쓴 줄" in file.readText() && "#1 새벽" in file.readText())
        assertEquals(SaveState.Saved, s.saveState.value)
    }

    /** 저장 공간이 없어서인지 가려 알리고, 풀리면 함께 사라진다. */
    @Test
    fun noSpaceIsToldApart() {
        // 공간이 없을 때의 오류 글을 폴더 이름으로 흉내 낸다(오류 글에 경로가 들어간다).
        val full = Device(java.nio.file.Files.createTempDirectory("No space left on device").toFile()).apply { project050() }
        val s = full.start().open("prj_a"); runBlocking { s.awaitLoaded() }
        full.write("projects/prj_a/pages/place", "막음")
        s.createPage("place", "등대섬"); full.idle()
        assertEquals(SaveState.Failed to SaveError.NoSpace, s.saveState.value to s.saveError.value)
        full.file("projects/prj_a/pages/place").delete()
        s.retrySave(); full.idle()
        assertEquals(SaveState.Saved to null, s.saveState.value to s.saveError.value)
    }
}
