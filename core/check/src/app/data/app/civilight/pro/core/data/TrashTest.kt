package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.format.CvltArchive
import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.CanvasDoc
import app.civilight.pro.core.model.CanvasEdge
import app.civilight.pro.core.model.CanvasNode
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.MapSidecar
import app.civilight.pro.core.model.NodeInfo
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.NodeRole
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.Portrait
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.Relation
import app.civilight.pro.core.model.TrashItem
import app.civilight.pro.core.model.TrashKind
import app.civilight.pro.core.check.runBlocking
import app.civilight.pro.core.check.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import kotlin.random.Random
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertIs
import app.civilight.pro.core.check.assertNotEquals
import app.civilight.pro.core.check.assertNotNull
import app.civilight.pro.core.check.assertNull
import app.civilight.pro.core.check.assertTrue

/** 휴지통: 지우고 되살리면 지우기 전과 같고, 어디서 꺼져도 글은 원래 자리나 휴지통에 남는다. */
class TrashTest {
    private val device = Device().apply { project050() }
    private val base = "projects/prj_a"
    private val day = 24L * 60 * 60 * 1000
    private val chrome = WebEditor("Chrome · macOS")

    private fun start(): ProjectRepository = device.start()
    private fun ProjectRepository.store(id: String = "prj_a") = open(id).also { runBlocking { it.awaitLoaded() } }
    private fun ProjectStore.read(chapter: String) = blocks(chapter).also { device.idle() }.value
    private fun ProjectRepository.back(id: String?) = runBlocking { restore(id!!) }.also { device.idle() }
    private fun ProjectRepository.plan(id: String?) = runBlocking { restorePlan(id!!) }
    private fun lockWeb() { device.lock.begin(chrome); device.lock.settle(); device.idle() }
    private fun unlockWeb() { device.lock.end(); device.lock.settle(); device.idle() }
    private fun trashFiles(rel: String = base) = device.file("$rel/trash").list().orEmpty().toList()

    /** 디스크에 있는 것 전부(고친 때 · 연 때는 빼고). 파일 이름도 본다. */
    private fun disk(rel: String = base): List<Any?> {
        val f = ProjectFolder(device.file(rel), keepOriginals = false)
        val chapters = f.readChapters()
        return listOf(
            f.readProject().copy(updatedAt = 0, openedAt = 0), f.readPages().map { it.copy(updatedAt = 0) }.toSet(),
            chapters.map { it.copy(updatedAt = 0) }, chapters.associate { it.id to f.readBlocks(it) }, chapters.associate { it.id to f.lostLines(it.id) },
            f.listMapIds().map { f.readMap(it) }.toSet(), device.tree(rel).keys - "trashed.json",
        )
    }

    /** 화면이 보는 것 전부. */
    private fun ProjectStore.screen(): List<Any?> = listOf(
        meta.value!!.copy(updatedAt = 0, openedAt = 0), pages.value.map { it.copy(updatedAt = 0) }.toSet(), chapters.value.map { it.copy(updatedAt = 0) },
        chapters.value.associate { it.id to read(it.id) }, map.value, maps.value,
    )

    /** 지우고 → 휴지통에 하나 → 되살리면 처음과 같다. 앱을 다시 켠 뒤에도, 켜기 전에 되살려도. */
    private fun sameAfter(rel: String = base, id: String = "prj_a", delete: ProjectStore.() -> String?, check: (RestoreTarget) -> Unit = {}) {
        // 한 번씩 고쳐 써서 0.5의 파일을 지금 앱의 모양으로 맞춘다.
        start().store(id).also { s -> s.pages.value.forEach { s.updatePage(it.copy(favorite = !it.favorite)) }; s.chapters.value.forEach { c -> s.read(c.id); s.renameChapter(c.id, c.title) } }
        device.idle()
        for (restart in listOf(false, true)) {
            val r = start(); val s = r.store(id)
            val screen = s.screen(); val before = disk(rel)
            val tid = s.delete()
            assertTrue(!tid.isNullOrEmpty())
            assertEquals(listOf(tid), r.trash.value.map { it.id })
            assertNotEquals(screen, s.screen())
            if (restart) {
                device.idle()
                assertNotEquals(before, disk(rel))
                assertEquals(listOf("$tid.json"), trashFiles(rel))
            }
            val r2 = if (restart) start() else r
            assertEquals(r.trash.value, r2.trash.value, "다시 켜도 목록이 같다")
            check(assertNotNull(r2.back(tid)))
            assertEquals(screen, r2.store(id).screen())
            assertEquals(before, disk(rel))
            assertEquals(emptyList(), r2.trash.value)
            assertEquals(emptyList(), trashFiles(rel))
            assertEquals(SaveState.Saved, r2.store(id).saveState.value)
            assertNull(r2.back(tid), "두 번 눌러도 한 번만")
        }
    }

    // ── 되살리면 지우기 전과 같다 ────────────────────────────
    @Test
    fun blockComesBackInPlace() = sameAfter(delete = { read("ch_a"); deleteBlock("ch_a", "b_2") }) {
        assertEquals(RestoreTarget("prj_a", chapterId = "ch_a", blockId = "b_2"), it)
    }

    @Test
    fun chapterComesBackWithEverything() {
        // 읽지 못한 줄도, 「이어 쓰기」가 여는 장이었다는 것도 함께.
        device.file("$base/scenarios/ch_a/blocks.jsonl").appendText("""{"id":"b_x","type":"song","text":"노래"}""" + "\n")
        assertEquals("ch_a", start().store().meta.value?.lastChapterId)
        sameAfter(delete = { deleteChapter("ch_a") }) { assertEquals(RestoreTarget("prj_a", chapterId = "ch_a"), it) }
        assertTrue("\"song\"" in device.file("$base/scenarios/ch_a/blocks.jsonl").readText())
    }

    @Test
    fun pageComesBackWithEverythingThatPointedAtIt() {
        val s = start().store()
        s.updatePage(s.page("pg_f")!!.copy(relations = listOf(Relation("pg_a", "항해사"), Relation("pg_f", "자기"), Relation("pg_a", "벗"))))
        s.updateChapter(s.chapter("ch_b")!!.copy(speakers = listOf("pg_f", "pg_a")))
        device.idle()
        sameAfter(delete = { deletePage("pg_a") }) { assertEquals(RestoreTarget("prj_a", pageId = "pg_a"), it) }
        sameAfter(delete = { deletePage("pg_f") })
    }

    @Test
    fun projectComesBackWhole() {
        val r = start(); val s = r.store()
        s.read("ch_a")
        val tid = s.deleteBlock("ch_a", "b_1"); device.idle()
        val screen = s.screen(); val before = disk()
        val entry = r.trash.value.single()

        assertEquals("prj_a", runBlocking { r.delete("prj_a") })
        assertEquals(emptyList(), r.projects.value)
        val line = r.trash.value.single()
        assertEquals(listOf("prj_a", TrashKind.Project, "유리등 항로", "prj_a"), listOf(line.id, line.kind, line.title, line.projectId), "안에서 지운 것은 따로 보이지 않는다")
        assertEquals(before, disk())
        // 늦게 온 저장은 폴더에 남지만 목록에는 돌아오지 않는다.
        assertTrue(s.renameChapter("ch_b", "늦은 저장")); device.idle()
        assertEquals(emptyList(), r.projects.value)
        s.renameChapter("ch_b", "2장"); device.idle()

        val again = start()
        assertEquals(emptyList(), again.projects.value)
        assertEquals(r.trash.value, again.trash.value)
        assertEquals(RestorePlan.Original("프로젝트"), again.plan("prj_a"))
        for (repo in listOf(r, again)) {
            if (repo === again) device.write("$base/trashed.json", """{"at":5}""")
            assertEquals(RestoreTarget("prj_a"), repo.back("prj_a"))
            assertEquals(listOf("prj_a"), repo.projects.value.map { it.id })
            assertEquals(screen, repo.store().screen())
            assertEquals(before, disk())
            assertEquals(listOf(tid to entry.title), repo.trash.value.map { it.id to it.title })
        }
    }

    // ── 자리 ────────────────────────────────────────────
    @Test
    fun blocksDeletedOneByOneReturnToTheFirstOrder() {
        val r = start(); val s = r.store()
        s.read("ch_a")
        val more = (4..7).map { s.addBlock("ch_a", BlockType.Direction, "지문 $it").id }
        val all = listOf("b_1", "b_2", "b_3") + more
        val gone = listOf("b_2", "b_3", more[0], "b_1").map { s.deleteBlock("ch_a", it) }
        device.idle()
        val r2 = start()
        r2.store().read("ch_a")
        for (id in listOf(gone[1], gone[0], gone[3], gone[2])) assertIs<RestorePlan.Original>(r2.plan(id)).also { r2.back(id) }
        assertEquals(all, r2.store().read("ch_a").map { it.id })
        assertEquals(all, start().store().read("ch_a").map { it.id })
    }

    @Test
    fun blockWhosePlaceIsGoneGoesToTheEnd() {
        val r = start(); val s = r.store()
        s.read("ch_a")
        val mid = s.deleteBlock("ch_a", "b_2")
        val rest = listOf("b_1", "b_3").map { s.deleteBlock("ch_a", it)!! }
        val new = listOf("새 글 1", "새 글 2").map { s.addBlock("ch_a", BlockType.Direction, it).id }
        device.idle()
        assertEquals(RestorePlan.AppendTo("1장 · 첫 번째 등"), r.plan(mid))
        assertTrue(rest.all { runBlocking { r.purge(it) } })
        r.back(mid)
        assertEquals(new + "b_2", s.read("ch_a").map { it.id })
    }

    @Test
    fun blockBringsItsChapterBack() {
        val r = start(); val s = r.store()
        s.read("ch_a")
        val block = s.deleteBlock("ch_a", "b_2")
        val chapter = s.deleteChapter("ch_a")
        device.idle()
        assertEquals(listOf(chapter, block), r.trash.value.map { it.id }, "새것부터")
        assertEquals(RestorePlan.WithParent("1장 · 첫 번째 등"), r.plan(block))
        val r2 = start()
        assertEquals(RestoreTarget("prj_a", chapterId = "ch_a", blockId = "b_2"), r2.back(block))
        assertEquals(listOf("b_1", "b_2", "b_3"), r2.store().read("ch_a").map { it.id })
        assertEquals(listOf("ch_a", "ch_b"), r2.store().chapters.value.map { it.id })
        assertEquals(emptyList(), r2.trash.value)
        assertEquals(emptyList(), trashFiles())
        assertEquals(listOf("b_1", "b_2", "b_3"), start().store().read("ch_a").map { it.id })
    }

    @Test
    fun blockWithoutChapterGetsANewOne() {
        val r = start(); val s = r.store()
        s.read("ch_a")
        val ids = listOf("b_1", "b_2").map { s.deleteBlock("ch_a", it) }
        val chapter = s.deleteChapter("ch_a")!!
        device.idle()
        assertTrue(runBlocking { r.purge(chapter) })
        assertEquals(RestorePlan.NewParent, r.plan(ids[1]))
        val at = r.back(ids[1])!!
        assertEquals("1장 · 첫 번째 등", s.chapter(at.chapterId!!)?.title)
        assertEquals(listOf("ch_b", at.chapterId), s.chapters.value.map { it.id })
        // 같은 장에서 지운 다른 블록은 이제 그 장의 제자리로.
        assertEquals(RestorePlan.Original("1장 · 첫 번째 등"), r.plan(ids[0]))
        r.back(ids[0])
        assertEquals(listOf("불을 켜 줘.", "#1 밤").reversed(), start().store().read(at.chapterId!!).map { it.text })
    }

    @Test
    fun chapterReturnsBetweenChaptersAddedMeanwhile() {
        val r = start(); val s = r.store()
        val id = s.deleteChapter("ch_b"); device.idle()
        assertEquals(TrashItem.NOTHING, id, "블록도 이름도 없는 장은 휴지통에 넣지 않는다")
        assertEquals(emptyList(), r.trash.value)
        val c = s.createChapter("둘째"); val d = s.createChapter("셋째")
        s.addBlock(c.id, BlockType.Scene, "#2")
        val gone = s.deleteChapter(c.id)
        s.reorderChapters(listOf(d.id, "ch_a"))
        device.idle()
        r.back(gone)
        assertEquals(listOf(d.id, c.id, "ch_a"), s.chapters.value.map { it.id })
        assertEquals(s.chapters.value.map { it.id to it.index }, start().store().chapters.value.map { it.id to it.index })
    }

    @Test
    fun sameIdAlreadyThereMakesNewId() {
        val r = start(); val s = r.store()
        val page = s.page("pg_a")!!
        val file = device.file("$base/pages/character/pg_a.json").readText()
        val tid = s.deletePage("pg_a"); device.idle()
        // 되살리다 꺼져 파일이 양쪽에 남은 경우.
        device.write("$base/pages/character/pg_a.json", file)
        val r2 = start()
        val at = r2.back(tid)!!
        assertNotEquals("pg_a", at.pageId)
        assertEquals(page.title, r2.store().page(at.pageId!!)?.title)
        assertEquals(2, r2.store().pages.value.count { it.title == page.title })
    }

    // ── 끊었던 것 ─────────────────────────────────────────
    /** 서로 이어진 두 문서를 지웠다가 어느 순서로 되살려도 관계가 모두 돌아온다. */
    @Test
    fun mutualRelationsSurviveDeletingBoth() {
        start().store().also { s -> s.updatePage(s.page("pg_f")!!.copy(relations = listOf(Relation("pg_a", "항해사")))) }; device.idle()
        for (order in listOf(listOf(0, 1), listOf(1, 0))) for (restart in listOf(false, true)) {
            val r = start(); val s = r.store()
            val screen = s.screen(); val before = disk()
            val ids = listOf("pg_a", "pg_f").map { s.deletePage(it) }
            assertEquals(emptyList(), s.pages.value)
            if (restart) device.idle()
            val r2 = if (restart) start() else r
            order.forEach { r2.back(ids[it]) }
            assertEquals(screen, r2.store().screen())
            assertEquals(before, disk())
            assertEquals(emptyList(), trashFiles())
        }
    }

    /** 블록 · 장 · 문서를 아무 순서로 지우고, 중간에 앱을 다시 켜고, 아무 순서로 되살려도 처음과 같다. */
    @Test
    fun anythingInAnyOrderComesBack() {
        val s0 = start().store()
        val pages = listOf("pg_a", "pg_f") + (1..3).map { s0.createPage("character", "인물 $it").id }
        val r0 = Random(7)
        pages.forEach { id ->
            val to = pages.filter { it != id }.shuffled(r0).take(3)
            s0.updatePage(s0.page(id)!!.copy(affiliation = to[0], relations = (to + to[1]).mapIndexed { i, t -> Relation(t, "관계 $i") }))
        }
        val chapters = listOf("ch_a", "ch_b") + s0.createChapter("셋째 밤").id
        chapters.forEach { c -> s0.read(c); repeat(4) { i -> s0.addBlock(c, BlockType.Dialogue, "$c 대사 $i", pages[(i * 2) % 5]) } }
        device.idle()
        fun List<Any?>.apart() = map { if (it is ProjectMeta) it.copy(lastChapterId = null) else it }
        repeat(60) { seed ->
            val r = Random(seed)
            var repo = start(); var s = repo.store()
            val screen = s.screen().apart(); val before = disk().apart()
            val blocks = chapters.flatMap { c -> s.read(c).map { c to it.id } }
            val todo: List<ProjectStore.() -> String?> = blocks.shuffled(r).take(6).map<_, ProjectStore.() -> String?> { (c, b) -> { read(c); deleteBlock(c, b) } } +
                chapters.shuffled(r).take(r.nextInt(3)).map { c -> { deleteChapter(c) } } + pages.shuffled(r).take(r.nextInt(6)).map { p -> { deletePage(p) } }
            val gone = todo.shuffled(r).mapNotNull { delete ->
                if (r.nextInt(5) == 0) { device.idle(); repo = start(); s = repo.store() }
                s.delete()
            }
            for (id in gone.shuffled(r)) {
                if (r.nextInt(5) == 0) { device.idle(); repo = start(); s = repo.store() }
                if (repo.trash.value.any { it.id == id }) assertNotNull(repo.back(id), "seed $seed")
            }
            assertEquals(screen, s.screen().apart(), "seed $seed")
            assertEquals(before, disk().apart(), "seed $seed")
            assertEquals(emptyList(), trashFiles())
        }
    }

    @Test
    fun linksToThingsGoneMeanwhileAreSkipped() {
        val r = start(); val s = r.store()
        val f = s.deletePage("pg_f")
        val a = s.deletePage("pg_a")!!
        device.idle()
        assertTrue(runBlocking { r.purge(a) })
        assertEquals(RestoreTarget("prj_a", pageId = "pg_f"), r.back(f))
        assertEquals(listOf("pg_f"), s.pages.value.map { it.id })
        assertEquals(SaveState.Saved, s.saveState.value)
    }

    @Test
    fun removedCategoryComesBackWithItsPage() {
        val r = start(); val s = r.store()
        val c = s.addCategory("유물", "star")
        val p = s.createPage(c.id, "소금 나침반")
        val tid = s.deletePage(p.id)
        assertTrue(s.removeCategory(c.id)); device.idle()
        assertEquals(RestorePlan.Original("유물"), r.plan(tid))
        r.back(tid)
        assertTrue(c in s.meta.value!!.categories)
        assertTrue(c in ProjectFolder(device.file(base)).readProject().categories)
    }

    // ── 메모 · 노드 노트 ────────────────────────────────────
    private fun notes(): Triple<String, String, String> {
        val r = start(); val s = r.notes.also { runBlocking { it.awaitLoaded() } }
        val a = s.createNote("등대 고장 기록").id; val b = s.createNote("안개 일지").id
        val m = s.createMap("실마리").id
        fun n(id: String) = CanvasNode(id, "file", 0, 0, 100, 40)
        s.updateMap(
            NodeMap(
                m, CanvasDoc(listOf(n("n1"), n("n2")), listOf(CanvasEdge("e1", "n1", "n2", label = "단서"))),
                MapSidecar(mapOf("n1" to NodeInfo(NodeRole.Page, a), "n2" to NodeInfo(NodeRole.Page, b)), title = "실마리"),
            ),
        )
        device.idle()
        return Triple(a, b, m)
    }

    @Test
    fun noteAndNodeNoteComeBack() {
        val (a, _, m) = notes()
        val id = ProjectRepository.NOTES_ID
        sameAfter("notes", id, delete = { deletePage(a) }) { assertEquals(RestoreTarget(id, pageId = a), it) }
        sameAfter("notes", id, delete = { deleteMap(m) }) { assertEquals(RestoreTarget(id, mapId = m), it) }
        val r = start()
        r.notes.also { runBlocking { it.awaitLoaded() } }.deletePage(a)
        assertEquals(listOf(null, TrashKind.Note, "메모", "메모"), r.trash.value.single().let { listOf(it.projectId, it.kind, it.place, it.projectTitle) })
    }

    /** 이어진 두 메모와 노드 노트를 모두 지웠다가 어느 순서로 되살려도 카드와 선이 돌아온다. */
    @Test
    fun cardsAndEdgesSurviveDeletingAll() {
        val (a, b, m) = notes()
        val orders = listOf(listOf(0, 1, 2), listOf(0, 2, 1), listOf(1, 0, 2), listOf(1, 2, 0), listOf(2, 0, 1), listOf(2, 1, 0))
        for (del in orders) for (order in orders) {
            val r = start(); val s = r.notes.also { runBlocking { it.awaitLoaded() } }
            val before = s.maps.value
            val ids = arrayOfNulls<String>(3)
            for (i in del) ids[i] = when (i) { 0 -> s.deletePage(a); 1 -> s.deletePage(b); else -> s.deleteMap(m) }
            device.idle()
            order.forEach { assertNotNull(r.back(ids[it])) }
            assertEquals(before, s.maps.value, "$del $order")
            assertEquals(before, ProjectFolder(device.file("notes")).readMap(m).let { mapOf(m to it) })
        }
    }

    @Test
    fun blankNoteIsNotKept() {
        val r = start(); val s = r.notes.also { runBlocking { it.awaitLoaded() } }
        val n = s.createNote()
        assertTrue(s.isBlankNote(n.id))
        assertEquals(TrashItem.NOTHING, s.deletePage(n.id)); device.idle()
        assertNull(s.page(n.id))
        assertEquals(emptyList(), r.trash.value)
        assertEquals(emptyList(), trashFiles("notes"))
        assertNull(r.back(TrashItem.NOTHING))
    }

    // ── 저장 실패 ─────────────────────────────────────────
    /** 휴지통에 적지 못하면 원본을 지우지 않는다. */
    @Test
    fun originalStaysUntilTrashIsWritten() {
        val before = device.tree(base)
        device.write("$base/trash", "막음")
        val r = start(); val s = r.store()
        s.read("ch_a")
        s.deleteBlock("ch_a", "b_2"); s.deletePage("pg_a"); s.deleteChapter("ch_a"); device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)
        assertEquals(3, r.trash.value.size)
        val now = device.tree(base)
        for (p in listOf("scenarios/ch_a/blocks.jsonl", "pages/character/pg_a.json")) assertEquals(before[p], now[p], p)
        // 앱이 그대로 꺼지면 모두 제자리에 있다.
        val s2 = start().store()
        assertEquals(listOf("b_1", "b_2", "b_3"), s2.read("ch_a").map { it.id })
        assertNotNull(s2.page("pg_a"))

        device.file("$base/trash").delete()
        s.retrySave(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertEquals(3, trashFiles().size)
        assertFalse(device.file("$base/scenarios/ch_a").exists())
        assertEquals(r.trash.value, start().trash.value)
    }

    /** 휴지통에 적지 못한 채 되살려도 처음과 같고, 다시 저장이 되살린 것을 지우지 않는다. */
    @Test
    fun restoreBeforeTrashWasWritten() {
        device.write("$base/trash", "막음")
        val r = start(); val s = r.store()
        s.read("ch_a")
        val screen = s.screen()
        val ids = listOf(s.deleteBlock("ch_a", "b_2"), s.deletePage("pg_a"), s.deleteChapter("ch_a"))
        device.idle()
        ids.reversed().forEach { assertNotNull(r.back(it)) }
        assertEquals(screen, s.screen())
        device.file("$base/trash").delete()
        s.retrySave(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertEquals(screen, s.screen())
        assertEquals(screen, start().store().screen())
        assertEquals(emptyList(), trashFiles())
    }

    /** 휴지통에 적지 못한 글은 프로젝트를 통째로 지웠다 되살려도 잊지 않는다 — 다시 저장이 원고에서만 빼 버리지 않게. */
    @Test
    fun unwrittenTrashSurvivesProjectRoundTrip() {
        device.write("$base/trash", "막음")
        val r = start(); val s = r.store()
        s.read("ch_a")
        val tid = s.deleteBlock("ch_a", "b_2"); device.idle()
        assertEquals("prj_a", runBlocking { r.delete("prj_a") })
        assertNotNull(r.back("prj_a"))
        assertEquals(listOf(tid), r.trash.value.map { it.id })
        device.file("$base/trash").delete()
        s.retrySave(); device.idle()
        assertEquals(listOf("$tid.json"), trashFiles())
        assertNotNull(r.back(tid))
        assertEquals(listOf("b_1", "b_2", "b_3"), start().store().read("ch_a").map { it.id })
    }

    /** 되살린 글을 쓰지 못했으면 휴지통 파일을 남긴다. */
    @Test
    fun trashStaysUntilRestoredTextIsWritten() {
        val r = start(); val s = r.store()
        val tid = s.deletePage("pg_a"); device.idle()
        device.file("$base/pages/character").deleteRecursively(); device.write("$base/pages/character", "막음")
        r.back(tid)
        assertEquals("하늬", s.page("pg_a")?.title)
        assertEquals(SaveState.Failed, s.saveState.value)
        assertEquals(listOf("$tid.json"), trashFiles())
        assertEquals(listOf(tid), start().trash.value.map { it.id }, "이대로 꺼지면 휴지통에 있다")
        device.file("$base/pages/character").delete()
        s.retrySave(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertEquals(emptyList(), trashFiles())
        assertEquals("하늬", start().store().page("pg_a")?.title)
    }

    // ── 웹 · 읽기 전용 ──────────────────────────────────────
    @Test
    fun lockedAndReadOnlyRefuse() {
        val r = start(); val s = r.store()
        s.read("ch_a")
        val tid = s.deleteBlock("ch_a", "b_2")!!; device.idle()
        fun refused() {
            val tree = device.tree(base)
            assertNull(s.deleteBlock("ch_a", "b_1")); assertNull(s.deletePage("pg_a")); assertNull(s.deleteChapter("ch_a"))
            assertNull(r.back(tid)); assertNull(r.plan(tid)); assertFalse(runBlocking { r.purge(tid) })
            device.idle()
            assertEquals(tree, device.tree(base))
            assertEquals(listOf(tid), r.trash.value.map { it.id })
        }
        lockWeb()
        refused()
        assertNull(runBlocking { r.delete("prj_a") })
        assertEquals(listOf("prj_a"), r.projects.value.map { it.id })
        unlockWeb()
        device.write("$base/.readonly", "${CvltArchive.FORMAT_VERSION + 1}")
        r.reread(); device.idle()
        refused()
        // 읽기 전용이어도 통째로는 지우고 되살릴 수 있다 — 내용은 건드리지 않는다.
        assertEquals("prj_a", runBlocking { r.delete("prj_a") })
        assertNotNull(r.back("prj_a"))
        assertTrue(r.isReadOnly("prj_a"))
    }

    /** 웹이 휴지통을 모르고 다른 것을 고쳐도 휴지통은 그대로 있고, 웹에서 바꾼 것은 다시 읽어 맞춘다. */
    @Test
    fun trashSurvivesWebSession() {
        val r = start(); val s = r.store()
        s.read("ch_a")
        val a = s.deleteBlock("ch_a", "b_2")!!; val b = s.deletePage("pg_f")!!; device.idle()
        lockWeb()
        device.file("$base/project.json").let { it.writeText(it.readText().replace("유리등 항로", "유리등 항로 2")) }
        device.file("$base/trash/$b.json").delete()
        device.lock.reread(); device.idle()
        assertEquals(listOf(a to "유리등 항로 2"), r.trash.value.map { it.id to it.projectTitle })
        unlockWeb()
        assertNotNull(r.back(a))
        assertNull(r.back(b))
        assertEquals(listOf("b_1", "b_2", "b_3"), s.read("ch_a").map { it.id })
    }

    // ── 영구 삭제 ─────────────────────────────────────────
    private val shot = "media/${"a".repeat(64)}.webp"
    private val face = "media/${"b".repeat(64)}.webp"

    private fun ProjectStore.withImages(): String {
        for (p in listOf(shot, face)) device.write("$base/$p", "그림")
        val p = createPage("place", "등대섬")
        updatePage(p.copy(portrait = Portrait(image = face), blocks = p.blocks + PageBlock("k_i", PageBlock.Image, image = shot)))
        updatePage(page("pg_a")!!.copy(portrait = Portrait(image = face)))
        device.idle()
        return p.id
    }

    @Test
    fun imagesLiveAsLongAsTheTrashNeedsThem() {
        for (opened in listOf(true, false)) {
            val first = start().store()
            val id = first.withImages()
            val tid = first.deletePage(id)!!
            first.deleteImageIfUnused(shot); device.idle()
            assertTrue(device.file("$base/$shot").isFile, "휴지통에 있는 문서의 그림")
            val r = start()
            if (opened) r.store()
            assertTrue(runBlocking { r.purge(tid) }); device.idle()
            assertFalse(device.file("$base/$shot").exists())
            assertTrue(device.file("$base/$face").isFile, "다른 문서가 쓰는 그림")
            assertEquals(emptyList(), r.trash.value)
            assertEquals(emptyList(), trashFiles())
        }
    }

    @Test
    fun expiredThingsGoWhenTheAppStarts() {
        val r = start(); val s = r.store()
        val old = s.deletePage(s.withImages())!!; device.idle()
        runBlocking { r.create("지울 것") }.let { p -> runBlocking { r.delete(p.id) } }
        assertEquals(30, r.trash.value.last().daysLeft(r.trash.value.last().deletedAt))
        device.later = 2 * day
        val mid = start()
        assertEquals(listOf(28, 28), mid.trash.value.map { it.daysLeft(mid.now()) })
        val young = mid.store().deletePage("pg_f")!!; device.idle()
        device.later = 30 * day
        val end = start()
        assertEquals(listOf(young), end.trash.value.map { it.id })
        assertFalse(device.file("$base/trash/$old.json").exists() || device.file("$base/$shot").exists())
        assertEquals(listOf("prj_a"), device.file("projects").list()!!.toList())
        assertEquals(1, device.purged.size)
        assertEquals(2, end.trash.value.single().daysLeft(end.now()))
    }

    /** 읽기 전용이거나 웹에서 고치는 중이면 날이 지나도 저절로 지우지 않는다. */
    @Test
    fun expiryWaitsForReadOnlyAndLock() {
        val r = start()
        val item = r.store().deletePage("pg_a")!!; device.idle()
        device.later = 31 * day
        lockWeb()
        assertEquals(listOf(item), start().trash.value.map { it.id })
        unlockWeb()
        device.write("$base/.readonly", "${CvltArchive.FORMAT_VERSION + 1}")
        assertEquals(listOf(item), start().trash.value.map { it.id })
        device.later = 0
        assertEquals("prj_a", runBlocking { start().delete("prj_a") })
        device.later = 31 * day
        val end = start()
        assertEquals(listOf("prj_a" to 0), end.trash.value.map { it.id to it.daysLeft(end.now()) })
        assertTrue(device.file("$base/project.json").isFile)
        // 사람이 고른 영구 삭제는 된다.
        assertTrue(runBlocking { end.purge("prj_a") })
        assertFalse(device.file(base).exists())
    }

    /** 읽지 못하는 휴지통 파일은 보이지 않을 뿐 지우지 않고, 그것이 쓸지 모르는 그림도 남긴다. */
    @Test
    fun unreadableTrashIsNeverErased() {
        device.write("$base/trash/tr_torn.json", """{"id":"tr_torn","kind":"page"""")
        device.write("$base/$shot", "그림")
        device.later = 400 * day
        val r = start(); val s = r.store()
        assertEquals(emptyList(), r.trash.value)
        s.deleteImageIfUnused(shot); device.idle()
        assertTrue(device.file("$base/trash/tr_torn.json").isFile && device.file("$base/$shot").isFile)
    }

    @Test
    fun emptyTrashErasesOnlyWhatWasShown() {
        device.project050("prj_b")
        val r = start()
        val a = r.store("prj_a").deletePage("pg_a")!!
        val b = r.store("prj_b").deletePage("pg_a")!!
        device.idle()
        assertEquals(1, runBlocking { r.emptyTrash(listOf(a, "tr_none")) })
        assertEquals(listOf(b), r.trash.value.map { it.id })
        assertEquals(1, runBlocking { r.emptyTrash(r.trash.value.map { it.id }) })
        assertFalse(runBlocking { r.purge(b) })
    }

    // ── 내보내기 · 가져오기 · 깨진 프로젝트 ─────────────────────
    @Test
    fun exportHasNoTrashAndImportBesideTrashedIsFresh() {
        val r = start(); val s = r.store()
        s.deletePage("pg_a"); device.idle()
        val out = ByteArrayOutputStream()
        runBlocking { r.exportCvlt("prj_a") { out } }
        val names = ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z -> generateSequence { z.nextEntry?.name }.toList() }
        assertTrue(names.none { it.startsWith("trash") } && names.any { "pg_f" in it }, "$names")

        runBlocking { r.delete("prj_a") }
        val p = runBlocking { r.prepareImport { ByteArrayInputStream(out.toByteArray()) } }
        assertNull(p.existing, "휴지통에 있는 것은 기기에 있는 것으로 치지 않는다")
        val m = runBlocking { r.commitImport(p) }
        assertNotEquals("prj_a", m.id)
        assertEquals("유리등 항로", m.title)
        assertEquals(listOf("prj_a"), r.trash.value.map { it.id })
    }

    @Test
    fun damagedProjectGoesToTrashAndBack() {
        device.file("$base/project.json").let { it.writeText(it.readText().take(80)) }
        val r = start()
        assertEquals("prj_a", runBlocking { r.delete("prj_a") })
        assertEquals(emptyList(), r.damaged.value)
        assertEquals("유리등 항로", start().trash.value.single().title)
        assertEquals(RestoreTarget("prj_a"), r.back("prj_a"))
        assertEquals(listOf("prj_a"), r.damaged.value.map { it.id })
        assertNull(runBlocking { r.delete("prj_none") })
    }

    @Test
    fun entryTellsWhatItWas() {
        val r = start(); val s = r.store()
        s.read("ch_a")
        s.updateBlock("ch_a", s.read("ch_a")[1].copy(text = "[[page:pg_f]]의\n**등**을 켜."))
        s.deleteBlock("ch_a", "b_2")
        val e = r.trash.value.single()
        assertEquals(listOf("등불조합의 등을 켜.", "1장 · 첫 번째 등", BlockType.Dialogue, "prj_a", "유리등 항로"), listOf(e.title, e.place, e.blockType, e.projectId, e.projectTitle))
        s.setLogline("새 이름", "")
        assertEquals("새 이름", r.trash.value.single().projectTitle)
        s.deletePage("pg_a")
        assertEquals("인물", r.trash.value.first { it.kind == TrashKind.Page }.place)
        assertEquals(Category.Character, s.meta.value!!.categories.first().id)
    }

    // ── 장 정보를 읽지 못한 장 ──────────────────────────────
    /** 장 정보만 깨져 목록에 없는 장의 블록을 되살려도, 디스크에 남은 그 장의 원고를 덮지 않는다. */
    @Test
    fun blockOfUnreadableChapterLeavesItsFilesAlone() {
        val r = start(); val s = r.store()
        s.read("ch_a")
        val ids = listOf("b_1", "b_2").map { s.deleteBlock("ch_a", it) }; device.idle()
        device.file("$base/scenarios/ch_a/scenario.json").let { it.writeText(it.readText().take(40)) }
        val left = device.tree("$base/scenarios/ch_a")

        val r2 = start(); val s2 = r2.store()
        assertEquals(listOf("ch_b"), s2.chapters.value.map { it.id })
        assertEquals(RestorePlan.NewParent, r2.plan(ids[1]))
        val at = r2.back(ids[1])!!
        assertEquals(left, device.tree("$base/scenarios/ch_a"))
        assertEquals("1장 · 첫 번째 등", s2.chapter(at.chapterId!!)?.title)
        // 같은 장에서 지운 다른 블록도 방금 만든 장으로 — 하나마다 새 장이 생기지 않게.
        assertEquals(RestorePlan.Original("1장 · 첫 번째 등"), r2.plan(ids[0]))
        assertEquals(at.chapterId, r2.back(ids[0])?.chapterId)
        val s3 = start().store()
        assertEquals(listOf("b_1", "b_2"), s3.read(at.chapterId!!).map { it.id })
        assertEquals(left, device.tree("$base/scenarios/ch_a"))
        assertEquals(emptyList(), trashFiles())
    }

    /** 휴지통에 있는 장과 같은 id의 폴더가 읽지 못한 채 남아 있으면 그 위에 되살리지 않는다. */
    @Test
    fun chapterIsNotRestoredOverUnreadableOne() {
        val r = start(); val s = r.store()
        s.read("ch_a")
        val block = s.deleteBlock("ch_a", "b_2"); val chapter = s.deleteChapter("ch_a"); device.idle()
        device.write("$base/scenarios/ch_a/blocks.jsonl", """{"id":"b_w","type":"scene","text":"다른 곳에서 쓴 글","ts":9}""" + "\n")
        val left = device.tree("$base/scenarios/ch_a")
        val r2 = start()
        val at = r2.back(chapter)!!
        assertNotEquals("ch_a", at.chapterId)
        assertEquals(at.chapterId, r2.back(block)?.chapterId)
        assertEquals(listOf("b_1", "b_2", "b_3"), start().store().read(at.chapterId!!).map { it.id })
        assertEquals(left, device.tree("$base/scenarios/ch_a"))
    }

    /** 되살린 블록의 글은 적혔어도 장의 순서를 적지 못했으면 휴지통 파일을 남긴다. */
    @Test
    fun trashStaysUntilChapterOrderIsWritten() {
        val r = start(); val s = r.store()
        s.read("ch_a")
        val tid = s.deleteBlock("ch_a", "b_2"); device.idle()
        device.write("$base/scenarios/ch_a/.scenario.json.new.tmp/막음", "")
        r.back(tid)
        assertEquals(SaveState.Failed, s.saveState.value)
        assertEquals(listOf("$tid.json"), trashFiles())
        device.file("$base/scenarios/ch_a/.scenario.json.new.tmp").deleteRecursively()
        s.retrySave(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertEquals(emptyList(), trashFiles())
        assertEquals(listOf("b_1", "b_2", "b_3"), start().store().read("ch_a").map { it.id })
    }

    // ── 휴지통에 있는 동안 다른 곳에서 고침 ──────────────────────
    private fun touchedAt(at: Long) = device.file("$base/project.json").let { it.writeText(it.readText().replace(Regex("\"updatedAt\":\\d+"), "\"updatedAt\":$at")) }

    /** 표시를 모르는 옛 웹에서 지운 뒤에도 고쳤으면, 날이 지나도 저절로 지우지 않는다. */
    @Test
    fun projectWrittenAfterTrashingIsNotErasedByItself() {
        val r = start()
        runBlocking { r.delete("prj_a") }
        val at = r.trash.value.single().deletedAt
        touchedAt(at + 3 * day)
        device.later = 40 * day
        val end = start()
        assertEquals(listOf("prj_a" to 0), end.trash.value.map { it.id to it.daysLeft(end.now()) })
        assertTrue(device.file("$base/project.json").isFile)
        assertEquals(emptyList(), device.purged)
        assertTrue(runBlocking { end.purge("prj_a") }, "사람이 고른 영구 삭제는 된다")
    }

    /** 지우는 순간 뒤늦게 온 휴대폰의 저장은 고친 것으로 치지 않는다. */
    @Test
    fun lateSaveDoesNotKeepTrashedProjectForever() {
        val r = start()
        runBlocking { r.delete("prj_a") }
        touchedAt(r.trash.value.single().deletedAt + 900)
        device.later = 40 * day
        assertEquals(emptyList(), start().trash.value)
        assertEquals(listOf("prj_a"), device.purged)
    }

    // ── 읽지 못한 문서와 그림 ─────────────────────────────────
    /** 읽지 못한 문서가 있어도, 그 문서에 적혀 있지 않은 그림은 정리한다. */
    @Test
    fun unreadPageKeepsOnlyImagesItMentions() {
        for (opened in listOf(true, false)) {
            val first = start().store()
            val keep = first.createPage("place", "등대섬").let { p -> first.updatePage(p.copy(blocks = p.blocks + PageBlock("k_i", PageBlock.Image, image = shot) + PageBlock("k_j", PageBlock.Image, image = face))); p.id }
            for (p in listOf(shot, face)) device.write("$base/$p", "그림")
            val tid = first.deletePage(keep)!!; device.idle()
            device.write("$base/pages/character/pg_z.json", """{"id":"pg_z","kind":"character","title":"라온","blocks":[{"id":"k","type":"image","image":"$face"},""")
            val r = start()
            if (opened) r.store()
            assertTrue(runBlocking { r.purge(tid) }); device.idle()
            assertFalse(device.file("$base/$shot").exists(), "열었는지: $opened")
            assertTrue(device.file("$base/$face").isFile, "읽지 못한 문서가 쓰는 그림")
        }
    }
}
