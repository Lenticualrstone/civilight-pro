package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.format.CvltJson
import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Chapter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import app.civilight.pro.core.check.runBlocking
import app.civilight.pro.core.check.Test
import java.io.File
import kotlin.random.Random
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertIs
import app.civilight.pro.core.check.assertNotEquals
import app.civilight.pro.core.check.assertNotNull
import app.civilight.pro.core.check.assertTrue

/** 블록을 다른 장으로 옮기기: 어느 순간에 멈춰도 글은 두 장 가운데 한 곳에는 있고, 다시 켜면 한 곳에만 있다. */
class BlockMoveTest {
    private val device = Device().apply { project050() }
    private val base = "projects/prj_a/scenarios"

    private fun open(): ProjectStore = device.start().open("prj_a").also { runBlocking { it.awaitLoaded() } }
    private fun ProjectStore.texts(chapter: String): List<String> { blocks(chapter); device.idle(); return blocks(chapter).value.map { it.text } }
    private fun ProjectStore.place(id: String): List<String> = chapters.value.filter { c -> blocks(c.id).value.any { it.id == id } }.map { it.id }
    /** 파일에 적힌 글. */
    private fun disk(chapter: String): List<String> = ProjectFolder(device.file("projects/prj_a"), keepOriginals = false).let { f ->
        f.readChapters().firstOrNull { it.id == chapter }?.let(f::readBlocks).orEmpty().map { it.text }
    }
    /** 이 파일을 쓰지 못하게 막는다(읽기는 된다). */
    private fun jam(chapter: String, name: String = "blocks.jsonl") = device.write("$base/$chapter/.$name.new.tmp/막음", "")
    private fun unjam(chapter: String, name: String = "blocks.jsonl") = device.file("$base/$chapter/.$name.new.tmp").deleteRecursively()
    private fun ProjectStore.move(id: String, from: String, to: String, index: Int? = null) = assertIs<BlockMove.Moved>(moveBlockTo(from, id, to, index))
    /** 앱이 지은 id로 새 블록. */
    private fun ProjectStore.line(chapter: String, text: String, type: BlockType = BlockType.Direction): String = addBlock(chapter, type, text, "pg_a").id.also { device.idle() }

    // ── 옮기고 되돌리기 ───────────────────────────────────
    @Test
    fun movesToTheEndOfAnUnopenedChapterAndBack() {
        device.write("$base/ch_b/blocks.jsonl", """{"id":"b_9","type":"scene","text":"부두","ts":9}""" + "\n")
        device.write("$base/ch_b/scenario.json", """{"id":"ch_b","title":"2장","order":["b_9"],"speakers":["pg_f"],"archived":false,"updatedAt":70,"index":1}""")
        val s = open(); s.texts("ch_a")
        val last = s.meta.value!!.lastChapterId
        // 2장은 아직 읽은 적이 없다.
        val moved = s.move("b_2", "ch_a", "ch_b")
        assertEquals("b_2" to "ch_a", moved.blockId to moved.from)
        assertEquals(listOf("#1 밤", "파도 소리."), s.blocks("ch_a").value.map { it.text })
        device.idle()
        assertEquals(listOf("부두", "불을 켜 줘."), s.texts("ch_b"))
        assertEquals(listOf("b_9", "b_2"), s.chapter("ch_b")!!.order)
        assertEquals(listOf("pg_f", "pg_a"), s.chapter("ch_b")!!.speakers, "화자는 뒤에 더한다")
        assertEquals(last, s.meta.value!!.lastChapterId, "옮겼을 뿐 그 장을 쓴 것이 아니다")
        assertEquals(SaveState.Saved, s.saveState.value)
        open().let { assertEquals(listOf("부두", "불을 켜 줘.") to listOf("#1 밤", "파도 소리."), it.texts("ch_b") to it.texts("ch_a")) }

        // 옮긴 뒤 고친 글은 고친 대로, 자리는 처음 자리로.
        assertTrue(s.updateBlock("ch_b", s.blocks("ch_b").value.last().copy(text = "불을 켜 줘, 어서.")))
        assertIs<BlockMove.Moved>(s.moveBack(moved)); device.idle()
        assertEquals(listOf("#1 밤", "불을 켜 줘, 어서.", "파도 소리."), s.texts("ch_a"))
        assertEquals(listOf("pg_f"), s.chapter("ch_b")!!.speakers, "옮기며 들어온 화자는 함께 나간다")
        assertEquals(listOf("부두") to listOf("b_1", "b_2", "b_3"), disk("ch_b") to open().chapter("ch_a")!!.order)
    }

    @Test
    fun goesToTheAskedPlaceEvenBeforeReading() {
        val lines = (1..4).map { """{"id":"b_9$it","type":"direction","text":"$it","ts":$it}""" }
        device.write("$base/ch_b/blocks.jsonl", lines.joinToString("\n") + "\n")
        device.write("$base/ch_b/scenario.json", """{"id":"ch_b","title":"2장","order":["b_91","b_92","b_93","b_94"],"index":1}""")
        val s = open(); s.texts("ch_a")
        s.move("b_1", "ch_a", "ch_b", index = 2)
        assertEquals(listOf("1", "2", "#1 밤", "3", "4"), s.texts("ch_b"))
        s.move("b_3", "ch_a", "ch_b", index = 0)
        s.move("b_2", "ch_a", "ch_b", index = 99)
        assertEquals(listOf("파도 소리.", "1", "2", "#1 밤", "3", "4", "불을 켜 줘."), s.texts("ch_b"))
        assertEquals(s.texts("ch_b"), open().texts("ch_b"))
        assertEquals(emptyList(), disk("ch_a"))
    }

    /** 되돌릴 때 자리는 번호가 아니라 이웃으로 찾는다. 있던 장이 그 사이 없어졌으면 아무것도 바꾸지 않는다. */
    @Test
    fun undoFindsItsNeighbours() {
        val s = open(); s.texts("ch_a")
        val moved = s.move("b_2", "ch_a", "ch_b"); device.idle()
        repeat(3) { s.insertBlock("ch_a", Block("b_0$it", BlockType.Scene, null, "앞 $it"), 0) }
        assertNotNull(s.deleteBlock("ch_a", "b_1"))
        assertIs<BlockMove.Moved>(s.moveBack(moved))
        assertEquals(listOf("앞 2", "앞 1", "앞 0", "불을 켜 줘.", "파도 소리."), s.texts("ch_a"))

        val again = s.move("b_2", "ch_a", "ch_b"); device.idle()
        assertNotNull(s.deleteChapter("ch_a")); device.idle()
        assertEquals(BlockMove.Missing, s.moveBack(again))
        assertEquals(listOf("불을 켜 줘."), s.texts("ch_b"))
    }

    @Test
    fun refusesWithoutChangingAnything() {
        val s = open(); s.texts("ch_a"); s.texts("ch_b")
        val before = device.tree("projects")
        assertEquals(BlockMove.SameChapter, s.moveBlockTo("ch_a", "b_2", "ch_a"))
        assertEquals(BlockMove.Missing, s.moveBlockTo("ch_a", "b_2", "ch_none"))
        assertEquals(BlockMove.Missing, s.moveBlockTo("ch_none", "b_2", "ch_b"))
        assertEquals(BlockMove.Missing, s.moveBlockTo("ch_a", "b_none", "ch_b"))
        device.lock.begin(WebEditor("Chrome")); device.lock.settle(); device.idle()
        assertEquals(BlockMove.Locked, s.moveBlockTo("ch_a", "b_2", "ch_b"))
        device.lock.end(); device.lock.settle(); device.idle()
        device.write("projects/prj_a/.readonly", "9")
        val newer = open(); newer.texts("ch_a")
        assertEquals(BlockMove.Locked, newer.moveBlockTo("ch_a", "b_2", "ch_b"))
        device.idle()
        assertEquals(before, device.tree("projects"))
        assertEquals(3, newer.texts("ch_a").size)
    }

    // ── 이어 쓰기 자리 ────────────────────────────────────
    private fun session() = SessionStore(device.files, CoroutineScope(SupervisorJob() + Dispatchers.Default))

    /** 「이 블록 아래에 끼우기」와 보던 자리가 옮긴 블록을 가리키면 이웃으로. 쓰던 글과 다른 장의 것은 그대로다. */
    @Test
    fun placesFollowToTheNeighbours() {
        val keep = session()
        val r = device.start().also { it.onBlockMoved = keep::blockMoved }
        val s = r.open("prj_a"); runBlocking { s.awaitLoaded() }; s.texts("ch_a"); s.texts("ch_b")
        keep.setDraft("ch_a", Draft("쓰던 글", after = "b_2"))
        // 화면이 장 id 뒤에 덧붙인 열쇠도 같은 장의 것, 앞부분만 같은 다른 장은 아니다.
        keep.setDraft("ch_a+", Draft("옆에 둔 글", after = "b_2"))
        keep.setDraft("ch_a2", Draft("다른 장", after = "b_2"))
        keep.setDraft("ch_b", Draft("받는 장의 글", after = "b_2"))
        keep.setScroll("ch_a", ScrollMark("b_2")); keep.setScroll("ch_b", ScrollMark("b_2"))
        val moved = s.move("b_2", "ch_a", "ch_b")
        assertEquals(listOf("쓰던 글" to "b_1", "옆에 둔 글" to "b_1", "다른 장" to "b_2", "받는 장의 글" to "b_2"), listOf("ch_a", "ch_a+", "ch_a2", "ch_b").map { k -> keep.draft(k)!!.let { it.text to it.after } })
        assertEquals("b_3" to "b_2", keep.scroll("ch_a")!!.itemId to keep.scroll("ch_b")!!.itemId)

        // 되돌리면 받는 장의 자리가 비켜난다(그 장에 남은 블록이 없으면 처음 · 맨 아래로).
        assertIs<BlockMove.Moved>(s.moveBack(moved)); device.idle()
        assertEquals("받는 장의 글" to null, keep.draft("ch_b")!!.let { it.text to it.after })
        assertEquals(null, keep.scroll("ch_b")?.itemId)
        assertEquals("b_1" to "b_3", keep.draft("ch_a")!!.after to keep.scroll("ch_a")!!.itemId)

        // 맨 끝의 블록이면 앞의 것으로, 맨 앞의 블록이면 끼울 자리는 없음(맨 끝에 쓰기)으로.
        keep.setScroll("ch_a", ScrollMark("b_3")); s.move("b_3", "ch_a", "ch_b")
        assertEquals("b_2", keep.scroll("ch_a")!!.itemId)
        s.move("b_1", "ch_a", "ch_b")
        assertEquals("쓰던 글" to null, keep.draft("ch_a")!!.let { it.text to it.after })
        runBlocking { keep.flush() }
        assertEquals(keep.draft("ch_a") to keep.scroll("ch_a"), session().let { it.draft("ch_a") to it.scroll("ch_a") })
    }

    // ── 저장하지 못할 때 ──────────────────────────────────
    @Test
    fun staysInTheOldFileUntilTheNewOneIsWritten() {
        val s = open(); s.texts("ch_a"); s.texts("ch_b")
        jam("ch_b")
        s.move("b_2", "ch_a", "ch_b"); device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)
        assertEquals(listOf("#1 밤", "파도 소리.") to listOf("불을 켜 줘."), s.texts("ch_a") to s.texts("ch_b"), "화면에서는 옮긴 채")
        // 앞 장에 이어 쓴 글은 적히고, 옮긴 블록도 그 파일의 있던 자리에 그대로 있다.
        s.addBlock("ch_a", BlockType.Scene, "새벽"); device.idle()
        assertEquals(listOf("#1 밤", "불을 켜 줘.", "파도 소리.", "새벽") to emptyList(), disk("ch_a") to disk("ch_b"))
        // 이때 꺼졌다 켜면 옮기기 전 그대로다.
        open().let { assertEquals(listOf("#1 밤", "불을 켜 줘.", "파도 소리.", "새벽") to emptyList(), it.texts("ch_a") to it.texts("ch_b")) }

        unjam("ch_b"); s.retrySave(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertEquals(listOf("#1 밤", "파도 소리.", "새벽") to listOf("불을 켜 줘."), disk("ch_a") to disk("ch_b"))
    }

    /** 「다시 저장」이 아니라 받는 장에 쓴 다른 글로 풀려도 앞 장에서 빠진다. */
    @Test
    fun anyLaterWriteOfTheNewChapterSettlesIt() {
        val s = open(); s.texts("ch_a"); s.texts("ch_b")
        jam("ch_b")
        s.move("b_2", "ch_a", "ch_b"); device.idle()
        s.renameChapter("ch_a", "1장 · 등불"); s.addBlock("ch_a", BlockType.Scene, "새벽"); device.idle()
        unjam("ch_b")
        s.addBlock("ch_b", BlockType.Scene, "부두"); device.idle()
        assertEquals(listOf("#1 밤", "파도 소리.", "새벽") to listOf("불을 켜 줘.", "부두"), disk("ch_a") to disk("ch_b"))
        s.retrySave(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertEquals(s.texts("ch_a") to s.texts("ch_b"), disk("ch_a") to disk("ch_b"))
    }

    /** 장 정보가 먼저, 원고가 나중에 실패했어도 「다시 저장」 한 번이면 모두 적힌다. */
    @Test
    fun oneRetryIsEnough() {
        val s = open(); s.texts("ch_a"); s.texts("ch_b")
        jam("ch_b")
        s.move("b_2", "ch_a", "ch_b"); s.addBlock("ch_a", BlockType.Scene, "새벽"); device.idle()
        jam("ch_a"); jam("ch_a", "scenario.json")
        s.renameChapter("ch_a", "1장 · 등불"); device.idle()
        unjam("ch_b")
        s.addBlock("ch_b", BlockType.Scene, "부두"); device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)
        unjam("ch_a"); unjam("ch_a", "scenario.json")
        s.retrySave(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertEquals(listOf("#1 밤", "파도 소리.", "새벽") to listOf("불을 켜 줘.", "부두"), disk("ch_a") to disk("ch_b"))
        assertEquals("1장 · 등불", open().chapter("ch_a")!!.title)
    }

    @Test
    fun deletingEitherChapterWhileUnsavedLosesNothing() {
        // 받는 장을 지움: 휴지통에 적힌 뒤에야 앞 장에서 빠진다.
        val s = open(); s.texts("ch_a"); s.texts("ch_b")
        jam("ch_b")
        s.move("b_2", "ch_a", "ch_b"); device.idle()
        s.addBlock("ch_a", BlockType.Scene, "새벽"); device.idle()
        unjam("ch_b")
        val gone = assertNotNull(s.deleteChapter("ch_b")); device.idle()
        assertEquals(listOf("#1 밤", "파도 소리.", "새벽"), disk("ch_a"))
        assertTrue("불을 켜 줘." in device.file("projects/prj_a/trash/$gone.json").readText())
        assertEquals(SaveState.Saved, s.saveState.value)

        // 앞 장을 지움: 받는 장에 적힐 때까지 폴더가 남는다.
        val t = open(); t.texts("ch_a")
        val c = t.createChapter("3장"); device.idle()
        jam(c.id)
        t.move("b_1", "ch_a", c.id); assertNotNull(t.deleteChapter("ch_a")); device.idle()
        assertEquals(SaveState.Failed, t.saveState.value)
        assertTrue("#1 밤" in device.file("$base/ch_a/blocks.jsonl").readText())
        unjam(c.id); t.retrySave(); device.idle()
        assertEquals(SaveState.Saved, t.saveState.value)
        assertFalse(device.file("$base/ch_a").exists())
        assertEquals(listOf("#1 밤"), disk(c.id))
    }

    @Test
    fun quickSecondThoughts() {
        val s = open(); s.texts("ch_a"); s.texts("ch_b")
        // 옮기자마자 되돌리기, 옮기자마자 지우기, 서로 바꾸기, 두 번 옮기기 — 앞의 저장이 끝나기 전에.
        val moved = s.move("b_2", "ch_a", "ch_b"); s.moveBack(moved)
        assertEquals(listOf("#1 밤", "불을 켜 줘.", "파도 소리."), s.texts("ch_a"))
        assertEquals(listOf("#1 밤", "불을 켜 줘.", "파도 소리.") to emptyList(), disk("ch_a") to disk("ch_b"))

        s.move("b_2", "ch_a", "ch_b")
        val trash = assertNotNull(s.deleteBlock("ch_b", "b_2")); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertEquals(listOf("#1 밤", "파도 소리.") to emptyList(), disk("ch_a") to disk("ch_b"))
        assertTrue(device.file("projects/prj_a/trash/$trash.json").isFile)

        val y = s.line("ch_b", "부두")
        s.move("b_1", "ch_a", "ch_b"); s.move(y, "ch_b", "ch_a", index = 0); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertEquals(listOf("부두", "파도 소리.") to listOf("#1 밤"), disk("ch_a") to disk("ch_b"))

        val c = s.createChapter("3장").id
        s.move("b_3", "ch_a", "ch_b"); s.move("b_3", "ch_b", c); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertEquals(listOf(listOf("부두"), listOf("#1 밤"), listOf("파도 소리.")), listOf("ch_a", "ch_b", c).map(::disk))
    }

    /** 휴지통에서 되살리면 지웠을 때의 장으로 간다. */
    @Test
    fun restoresToTheChapterItWasDeletedFrom() {
        val r = device.start(); val s = r.open("prj_a"); runBlocking { s.awaitLoaded() }; s.texts("ch_a")
        s.move("b_2", "ch_a", "ch_b")
        val id = assertNotNull(s.deleteBlock("ch_b", "b_2")); device.idle()
        assertEquals("ch_b", runBlocking { r.restore(id) }?.chapterId); device.idle()
        assertEquals(listOf("#1 밤", "파도 소리.") to listOf("불을 켜 줘."), disk("ch_a") to disk("ch_b"))
    }

    // ── 도중에 꺼짐 ───────────────────────────────────────
    /** 네 파일(받는 장의 원고 · 차례, 앞 장의 원고 · 차례) 가운데 하나를 쓰지 못한 채 꺼진 모든 경우. 어느 장부터 열어도 한 곳에만 있다. */
    @Test
    fun startingAgainLeavesItInOneChapter() {
        for (stuck in listOf("ch_b" to "blocks.jsonl", "ch_b" to "scenario.json", "ch_a" to "blocks.jsonl", "ch_a" to "scenario.json"))
            for (first in listOf("ch_a", "ch_b")) for (both in listOf(false, true)) {
                val what = "$stuck · $first 먼저 · 둘 다 $both"
                device.file("projects").deleteRecursively(); device.project050()
                val s = open(); s.texts("ch_a"); s.texts("ch_b")
                val x = s.line("ch_a", "옮긴 글")
                jam(stuck.first, stuck.second)
                // 앞 장은 아예 쓰지 못한 채 꺼진 경우까지.
                if (both) { jam("ch_a"); jam("ch_a", "scenario.json") }
                s.move(x, "ch_a", "ch_b"); device.idle()
                unjam("ch_a"); unjam("ch_a", "scenario.json"); unjam("ch_b"); unjam("ch_b", "scenario.json")

                val again = open()
                again.texts(first); again.texts(if (first == "ch_a") "ch_b" else "ch_a"); device.idle()
                assertEquals(1, again.place(x).size, what)
                if (stuck != "ch_b" to "blocks.jsonl") assertEquals(listOf("ch_b"), again.place(x), what)
                assertEquals(SaveState.Saved, again.saveState.value, what)
                assertEquals(again.texts("ch_a") to again.texts("ch_b"), disk("ch_a") to disk("ch_b"), what)
                assertEquals(4, disk("ch_a").size + disk("ch_b").size, what)
            }
    }

    /** 앞 장의 원고를 쓰지 못하는 동안 이름을 바꿔도 이름은 적히고, 차례는 파일의 원고에 맞춰 남는다. */
    @Test
    fun orderWaitsForTheManuscript() {
        val s = open(); s.texts("ch_a")
        jam("ch_a")
        assertNotNull(s.deleteBlock("ch_a", "b_1"))
        s.renameChapter("ch_a", "1장 · 등불"); device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)
        ProjectFolder(device.file("projects/prj_a")).readChapters().first().let { assertEquals("1장 · 등불" to listOf("b_1", "b_2", "b_3"), it.title to it.order) }
        unjam("ch_a"); s.retrySave(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertEquals("1장 · 등불" to listOf("b_2", "b_3"), open().chapter("ch_a")!!.let { it.title to it.order })
    }

    /** 받는 장에만 적힌 채 꺼졌는데 앞 장의 것을 고쳤으면 두 글을 다 남긴다. */
    @Test
    fun editedTwinIsKept() {
        val s = open(); s.texts("ch_a"); s.texts("ch_b")
        val x = s.line("ch_a", "옮긴 글")
        jam("ch_a"); jam("ch_b", "scenario.json")
        s.move(x, "ch_a", "ch_b"); device.idle()
        unjam("ch_a"); unjam("ch_b", "scenario.json")
        val again = open(); again.texts("ch_a")
        assertTrue(again.updateBlock("ch_a", again.blocks("ch_a").value.last().copy(text = "고친 글"))); device.idle()
        assertEquals("옮긴 글", again.texts("ch_b").single())
        assertEquals("고친 글", again.texts("ch_a").last())
        assertEquals(1, again.place(x).size, "한쪽은 새 id를 받는다")
        assertEquals(listOf("옮긴 글") to "고친 글", disk("ch_b") to disk("ch_a").last())
    }

    /** 앱이 짓지 않은 id는 장마다 되풀이될 수 있다 — 건드리지 않는다. 그런 장으로 옮기면 새 id를 받는다. */
    @Test
    fun handMadeIdsAreNotTwins() {
        val line = """{"id":"b_1","type":"scene","text":"#1 밤","ts":1}"""
        device.write("$base/ch_b/blocks.jsonl", line + "\n")
        device.write("$base/ch_b/scenario.json", """{"id":"ch_b","title":"2장","order":["b_1"],"index":1}""")
        val before = device.tree("projects")
        val s = open(); s.texts("ch_b"); s.texts("ch_a")
        assertEquals(before, device.tree("projects"))
        val moved = s.move("b_1", "ch_a", "ch_b"); device.idle()
        assertNotEquals("b_1", moved.blockId)
        assertEquals(listOf("#1 밤", "#1 밤") to 2, s.texts("ch_b") to s.blocks("ch_b").value.map { it.id }.distinct().size)
        assertIs<BlockMove.Moved>(s.moveBack(moved))
        assertEquals(listOf("#1 밤", "불을 켜 줘.", "파도 소리."), s.texts("ch_a"))
    }

    /** 열지 않은 프로젝트를 찾을 때도 두 번 나오지 않고, 고칠 수 없는 프로젝트는 화면에서만 맞춘다. */
    @Test
    fun leftoversAreHiddenWithoutWriting() {
        val x = Block("b_${"m".repeat(14)}", BlockType.Direction, null, "옮긴 글", 5)
        val row = CvltJson.encodeToString(Block.serializer(), x) + "\n"
        device.file("$base/ch_a/blocks.jsonl").appendText(row)
        device.write("$base/ch_a/scenario.json", CvltJson.encodeToString(Chapter.serializer(), Chapter("ch_a", "1장", listOf("b_1", "b_2", "b_3", x.id), updatedAt = 80, index = 0)))
        device.write("$base/ch_b/blocks.jsonl", row)
        device.write("projects/prj_a/.readonly", "9")
        val before = device.tree("projects")
        val r = device.start()
        assertEquals(listOf("ch_b"), runBlocking { r.searchAll("옮긴 글") }.single().hits.map { it.chapterId })
        val s = r.open("prj_a"); runBlocking { s.awaitLoaded() }
        s.texts("ch_a"); s.texts("ch_b")
        assertEquals(listOf("ch_b"), s.place(x.id))
        assertEquals(before, device.tree("projects"))
    }

    // ── 웹 ───────────────────────────────────────────────
    /** 옮긴 것을 저장하지 못한 사이 웹이 앞 장을 고쳤다: 웹의 글도 옮긴 글도 남는다. */
    @Test
    fun webEditOfTheOldChapterSurvives() {
        val s = open(); s.texts("ch_a"); s.texts("ch_b")
        jam("ch_b")
        s.move("b_2", "ch_a", "ch_b"); device.idle()
        device.lock.begin(WebEditor("Chrome")); device.lock.settle(); device.idle()
        val file = device.file("$base/ch_a/blocks.jsonl")
        file.writeText(file.readText().replace("파도 소리.", "웹이 고친 파도.") + """{"id":"b_w","type":"scene","text":"웹의 새 글","ts":8}""" + "\n")
        device.lock.reread(); device.idle()
        assertEquals(listOf("#1 밤", "웹이 고친 파도.", "웹의 새 글") to listOf("불을 켜 줘."), s.texts("ch_a") to s.texts("ch_b"))
        unjam("ch_b")
        device.lock.end(); device.lock.settle(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertEquals(listOf("#1 밤", "웹이 고친 파도.", "웹의 새 글") to listOf("불을 켜 줘."), disk("ch_a") to disk("ch_b"))
        assertEquals(disk("ch_a") to disk("ch_b"), s.texts("ch_a") to s.texts("ch_b"))
    }

    /** 웹이 같은 차례(받는 장 → 앞 장)로 보내다 끊겼다: 휴대폰은 한 곳에만 보이고, 풀린 뒤 고치면 파일도 맞는다. */
    @Test
    fun webMoveCutHalfway() {
        val s = open(); s.texts("ch_a"); s.texts("ch_b")
        val x = s.line("ch_a", "옮긴 글")
        device.lock.begin(WebEditor("Chrome")); device.lock.settle(); device.idle()
        device.write("$base/ch_b/blocks.jsonl", device.file("$base/ch_a/blocks.jsonl").readLines().last() + "\n")
        device.lock.reread(); device.idle()
        assertEquals(listOf("ch_b"), s.place(x))
        device.lock.end(); device.lock.settle(); device.idle()
        assertEquals(listOf("ch_b"), s.place(x))
        s.addBlock("ch_a", BlockType.Scene, "새벽"); device.idle()
        assertEquals(listOf("#1 밤", "불을 켜 줘.", "파도 소리.", "새벽") to listOf("옮긴 글"), disk("ch_a") to disk("ch_b"))
    }

    // ── 뒤섞어서 ──────────────────────────────────────────
    /** 옮기기 · 쓰기 · 지우기 · 되돌리기와 저장 실패를 마구 섞는다. 쉴 때마다 모든 글이 파일 어딘가에 있고, 끝에는 화면과 파일이 같다. */
    @Test
    fun nothingIsLostWhateverTheOrder() {
        for (seed in 1..60) {
            val dice = Random(seed)
            device.file("projects").deleteRecursively(); device.project050()
            var s = open()
            val chapters = (listOf("ch_a", "ch_b") + List(2) { s.createChapter("새 장").id }).toMutableList()
            chapters.forEach { s.texts(it) }
            /** 한 번이라도 파일에 적힌 글. */
            val written = HashSet<String>()
            val undo = ArrayList<BlockMove.Moved>()
            fun everywhere(): List<String> = device.file("projects/prj_a").walkTopDown().filter { it.isFile && (it.name == "blocks.jsonl" || it.parentFile?.name == "trash") }
                .flatMap { f -> Regex("\"text\":\"([^\"]*)\"").findAll(f.readText()).map { it.groupValues[1] } }.toList()
            repeat(40) { step ->
                val from = chapters.random(dice)
                val here = s.blocks(from).value
                when (dice.nextInt(10)) {
                    0, 1 -> s.addBlock(from, BlockType.Direction, "글 $seed-$step")
                    2, 3, 4, 5 -> here.randomOrNull(dice)?.let { b -> (s.moveBlockTo(from, b.id, chapters.random(dice), listOf(null, 0, 1, 5).random(dice)) as? BlockMove.Moved)?.let(undo::add) }
                    6 -> undo.removeLastOrNull()?.let(s::moveBack)
                    7 -> here.randomOrNull(dice)?.let { s.deleteBlock(from, it.id) }
                    8 -> { device.idle(); if (dice.nextBoolean()) jam(from, listOf("blocks.jsonl", "scenario.json").random(dice)) else { chapters.forEach { unjam(it); unjam(it, "scenario.json") }; s.retrySave() } }
                    9 -> if (chapters.size > 2 && dice.nextInt(4) == 0) { s.deleteChapter(from); chapters -= from }
                }
                if (dice.nextInt(3) == 0) {
                    device.idle()
                    val all = everywhere()
                    assertEquals(emptySet(), written - all.toSet(), "씨앗 $seed · $step")
                    written += all
                }
                // 저장하지 못한 채 꺼졌다 켜기.
                if (dice.nextInt(25) == 0) {
                    device.idle(); written.clear(); written += everywhere(); undo.clear()
                    chapters.forEach { unjam(it); unjam(it, "scenario.json") }
                    s = open(); chapters.clear(); chapters += s.chapters.value.map { it.id }
                    chapters.shuffled(dice).forEach { s.texts(it) }
                    val ids = chapters.flatMap { c -> s.blocks(c).value.map { it.id } }
                    assertEquals(ids.distinct(), ids, "씨앗 $seed · $step: 한 곳에만")
                }
            }
            device.idle()
            device.file("$base").listFiles()!!.forEach { d -> d.listFiles()!!.filter { it.name.endsWith(".tmp") }.forEach(File::deleteRecursively) }
            s.retrySave(); device.idle()
            assertEquals(SaveState.Saved, s.saveState.value, "씨앗 $seed")
            assertEquals(chapters.associateWith { s.texts(it) }, chapters.associateWith(::disk), "씨앗 $seed")
            assertEquals(emptySet(), written - everywhere().toSet(), "씨앗 $seed")
            val again = open()
            assertEquals(chapters.associateWith { s.texts(it) }, chapters.associateWith { again.texts(it) }, "씨앗 $seed")
        }
    }
}
