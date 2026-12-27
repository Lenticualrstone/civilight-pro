package app.civilight.pro.core.format; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.CanvasDoc
import app.civilight.pro.core.model.CanvasNode
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.MapSidecar
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.UnreadKind
import app.civilight.pro.core.model.WikiPage
import java.io.File
import java.io.IOException
import java.nio.file.Files
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertContentEquals
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFailsWith
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertTrue

/** 읽지 못한 줄 · 문서 · 장 · 맵은 다음 저장에도 사라지지 않는다. */
class ProjectFolderUnreadTest {
    private val dir: File = Files.createTempDirectory("unread").toFile()
    private val folder = ProjectFolder(dir)
    private val chapter = Chapter("ch_a", "2장 · 젖은 발자국", order = listOf("b_1", "b_2", "b_3"))
    private val blocksFile = File(dir, "scenarios/ch_a/blocks.jsonl")

    private fun line(id: String, text: String, ts: Long = 1) = """{"id":"$id","type":"dialogue","speaker":"pg_a","text":"$text","ts":$ts}"""
    /** 앞으로 올 앱의 블록 종류(이 앱은 모름). */
    private val future = """{"id":"b_x","type":"choice","text":"문을 연다 / 돌아선다","ts":2,"options":[1,2]}"""

    private fun write(rel: String, text: String) = File(dir, rel).apply { parentFile.mkdirs() }.writeText(text)
    private fun lines() = blocksFile.readLines().filter { it.isNotBlank() }
    private fun kept(): List<String> = File(dir, ".unread").walkTopDown().filter { it.isFile }.map { it.relativeTo(File(dir, ".unread")).invariantSeparatorsPath }.sorted().toList()

    private fun setUpBlocks(vararg l: String) {
        folder.writeChapter(chapter)
        write("scenarios/ch_a/blocks.jsonl", l.joinToString("\n") + "\n")
    }

    @Test
    fun unknownLineStaysInPlaceAcrossSaves() {
        setUpBlocks(line("b_1", "하나"), future, line("b_2", "둘"), line("b_3", "셋"))
        val original = blocksFile.readBytes()
        val read = folder.readBlocks(chapter)
        assertEquals(listOf("b_1", "b_2", "b_3"), read.map { it.id })
        val part = folder.unread.single()
        assertEquals(UnreadKind.Block, part.kind)
        assertEquals("2장 · 젖은 발자국", part.title)
        assertEquals("블록 1개 · 2번째 자리", part.detail)

        // 끝에 하나 붙이고 저장 → 못 읽은 줄은 b_1 바로 뒤에 원문 그대로.
        folder.writeBlocks("ch_a", read + Block("b_4", BlockType.Scene, text = "#2"))
        assertEquals(future, lines()[1])
        assertEquals(5, lines().size)
        // 앞 블록을 지워도 남는다.
        folder.writeBlocks("ch_a", read.drop(1))
        assertTrue(future in lines(), lines().toString())
        // 모두 지워도 남는다.
        folder.writeBlocks("ch_a", emptyList())
        assertEquals(listOf(future), lines())
        // 새로 연 앱에서도 그대로 보인다.
        val again = ProjectFolder(dir)
        assertEquals(emptyList(), again.readBlocks(chapter))
        assertEquals("블록 1개 · 1번째 자리", again.unread.single().detail)

        // 원본은 한 번만 따로 둔다 — 파일이 여러 번 바뀌어도 같은 줄이면 더 만들지 않는다.
        assertEquals(listOf("scenarios/ch_a/blocks.jsonl"), kept())
        assertContentEquals(original, File(dir, ".unread/scenarios/ch_a/blocks.jsonl").readBytes())
    }

    @Test
    fun writingWithoutReadingFirstStillKeepsTheLine() {
        setUpBlocks(line("b_1", "하나"), future)
        ProjectFolder(dir).writeBlocks("ch_a", listOf(Block("b_1", BlockType.Dialogue, text = "고침")))
        assertEquals(future, lines()[1])
    }

    @Test
    fun orderKeepsIdOfUnknownLine() {
        write("scenarios/ch_a/scenario.json", """{"id":"ch_a","title":"1장","order":["b_1","b_x","b_2"]}""")
        write("scenarios/ch_a/blocks.jsonl", listOf(line("b_1", "하나"), future, line("b_2", "둘")).joinToString("\n"))
        val c = folder.readChapters().single()
        val blocks = folder.readBlocks(c)
        folder.writeBlocks("ch_a", blocks)
        folder.writeChapter(c.copy(order = blocks.map { it.id }))
        assertEquals(listOf("b_1", "b_x", "b_2"), ProjectFolder(dir).readChapters().single().order)
    }

    @Test
    fun brokenBytesAreKeptByteForByte() {
        folder.writeChapter(chapter)
        val torn = """{"id":"b_2","type":"dialogue","text":"끊긴 글""".toByteArray().dropLast(1).toByteArray() + byteArrayOf(-1, -2)
        blocksFile.parentFile.mkdirs()
        blocksFile.writeBytes(line("b_1", "하나").toByteArray() + '\n'.code.toByte() + torn + '\n'.code.toByte() + line("b_3", "셋").toByteArray() + '\n'.code.toByte())
        val read = folder.readBlocks(chapter)
        assertEquals("대사 1개 · 2번째 자리", folder.unread.single().detail)
        folder.writeBlocks("ch_a", read)
        val bytes = blocksFile.readBytes()
        val from = line("b_1", "하나").toByteArray().size
        // 다시 쓴 b_1은 모든 칸이 적혀 길이가 다를 수 있으니 줄로 나눠 본다.
        val second = String(bytes, Charsets.ISO_8859_1).split('\n')[1].toByteArray(Charsets.ISO_8859_1)
        assertTrue(from > 0)
        assertContentEquals(torn, second)
    }

    @Test
    fun consecutiveLinesAreOnePartAndEmptyTailIsNotUnread() {
        val scene = """{"id":"s1","type":"scene"}"""
        setUpBlocks(line("b_1", "하나"), scene, scene.replace("s1", "s2"), line("b_2", "둘"), future)
        blocksFile.appendBytes(ByteArray(512)) // 전원이 꺼지며 0으로 채워진 꼬리
        folder.readBlocks(chapter)
        assertEquals(listOf("장면 2개 · 2번째 자리", "블록 1개 · 5번째 자리"), folder.unread.map { it.detail })
    }

    @Test
    fun missingOrEmptyBlockFileIsNotAProblem() {
        folder.writeChapter(chapter)
        assertEquals(emptyList(), folder.readBlocks(chapter))
        blocksFile.parentFile.mkdirs(); blocksFile.writeText("")
        assertEquals(emptyList(), folder.readBlocks(chapter))
        folder.writeBlocks("ch_a", listOf(Block("b_9", BlockType.Scene, text = "#1")))
        assertEquals(listOf("b_9"), folder.readBlocks(chapter).map { it.id })
        assertEquals(emptyList(), folder.unread)
    }

    /** 웹이 모르는 줄을 버리고 다시 썼으면 다음 저장에 되살린다. 웹이 그 블록을 고쳐 썼으면 옛것을 겹쳐 두지 않는다. */
    @Test
    fun lineDroppedByOtherWriterComesBack() {
        setUpBlocks(line("b_1", "하나"), future, line("b_2", "둘"))
        folder.readBlocks(chapter)
        blocksFile.writeText(line("b_1", "하나") + "\n" + line("b_2", "웹에서 고침") + "\n")
        val read = folder.readBlocks(chapter)
        assertEquals("웹에서 고침", read[1].text)
        folder.writeBlocks("ch_a", read)
        assertEquals(future, lines()[1])

        val changed = future.replace("돌아선다", "기다린다")
        blocksFile.writeText(line("b_1", "하나") + "\n" + changed + "\n")
        folder.writeBlocks("ch_a", folder.readBlocks(chapter))
        assertEquals(1, lines().count { "b_x" in it })
        assertTrue(changed in lines())
    }

    @Test
    fun unreadPageIsNeverOverwrittenOrDeleted() {
        val broken = """{"id":"pg_b","kind":"character","title":"하늬","blocks":[{"id":"k1","type":"paragr"""
        write("pages/character/pg_b.json", broken)
        folder.writePage(WikiPage("pg_a", "character", "무진"))
        assertEquals(listOf("무진"), folder.readPages().map { it.title })
        val part = folder.unread.single()
        assertEquals(UnreadKind.Page to "하늬", part.kind to part.title)
        assertEquals(listOf("pages/character/pg_b.json"), kept())

        // 같은 자리에 써야 하면 옛 파일을 비켜 두고 쓴다.
        folder.writePage(WikiPage("pg_b", "character", "새 하늬"))
        folder.deletePage(WikiPage("pg_b", "character", "새 하늬"))
        val texts = File(dir, "pages").walkTopDown().filter { it.isFile }.map { it.readText() }.toList()
        assertTrue(broken in texts)
        assertEquals("하늬", folder.unread.single().title)
        assertEquals(listOf("무진"), ProjectFolder(dir).readPages().map { it.title })

        // 다른 분류의 못 읽은 파일은 분류를 옮기며 지우지 않는다.
        write("pages/term/pg_a.json", "{")
        folder.readPages()
        folder.writePage(WikiPage("pg_a", "place", "무진"))
        assertTrue(File(dir, "pages/term/pg_a.json").exists())
        assertFalse(File(dir, "pages/character/pg_a.json").exists())
    }

    @Test
    fun movingKindWritesNewFileBeforeRemovingOld() {
        folder.writePage(WikiPage("pg_a", "character", "무진"))
        // 새 자리에 쓸 수 없으면 옛 파일이 남는다.
        write("pages/term", "폴더 자리를 막은 파일")
        assertFailsWith<IOException> { folder.writePage(WikiPage("pg_a", "term", "무진")) }
        assertTrue(File(dir, "pages/character/pg_a.json").exists())
        // 옮기다 꺼져 두 곳에 남았으면 나중에 고친 것 하나만 읽는다.
        File(dir, "pages/term").delete()
        write("pages/term/pg_a.json", CvltJson.encodeToString(WikiPage.serializer(), WikiPage("pg_a", "term", "새 무진", updatedAt = 9)))
        assertEquals(listOf("새 무진"), folder.readPages().map { it.title })
    }

    @Test
    fun unreadChapterKeepsItsBlocks() {
        folder.writeChapter(Chapter("ch_ok", "1장"))
        write("scenarios/ch_bad/scenario.json", """{"id":"ch_bad","title":"3장 · 등대","ord""")
        write("scenarios/ch_bad/blocks.jsonl", line("b_1", "하나") + "\n" + line("b_2", "둘") + "\n")
        File(dir, "scenarios/ch_empty").mkdirs()
        assertEquals(listOf("ch_ok"), folder.readChapters().map { it.id })
        val part = folder.unread.single()
        assertEquals("3장 · 등대" to "장 전체 · 블록 2개", part.title to part.detail)
        assertEquals(setOf("scenarios/ch_bad/scenario.json", "scenarios/ch_bad/blocks.jsonl"), folder.unreadOriginals().keys)
    }

    @Test
    fun unreadMapIsCopiedBeforeItIsReplaced() {
        write("maps/main.canvas", """{"nodes":[{"id":"n1","type":"text","x":"왼쪽"}]}""")
        write("maps/main.cvlt.json", """{"nodes":{"n1":{"role":"page","pageId":"pg_a"}}}""")
        val map = folder.readMap()
        assertEquals(emptyList(), map.canvas.nodes)
        assertEquals("관계도" to "카드와 선", folder.unread.single().let { it.title to it.detail })
        assertEquals(listOf("maps/main.canvas", "maps/main.cvlt.json"), kept())
        folder.writeMap(NodeMap("main", CanvasDoc(listOf(CanvasNode("n2", "text", 0, 0, 1, 1))), MapSidecar()))
        // 새로 쓴 뒤에도 원본이 따로 있음을 계속 알린다.
        val again = ProjectFolder(dir)
        assertEquals(listOf("n2"), again.readMap().canvas.nodes.map { it.id })
        assertEquals(1, again.unread.size)
        assertTrue("왼쪽" in File(dir, ".unread/maps/main.canvas").readText())
    }

    /** 원본을 따로 두지 못했으면 덮지 않는다. */
    @Test
    fun mapIsNotReplacedWhenCopyFails() {
        write("maps/main.canvas", "{깨짐")
        write(".unread", "폴더 자리를 막은 파일")
        folder.readMap()
        assertFailsWith<IOException> { folder.writeMap(NodeMap("main", CanvasDoc(), MapSidecar())) }
        assertEquals("{깨짐", File(dir, "maps/main.canvas").readText())
        File(dir, ".unread").delete()
        folder.writeMap(NodeMap("main", CanvasDoc(), MapSidecar()))
        assertEquals("{깨짐", File(dir, ".unread/maps/main.canvas").readText())
    }

    @Test
    fun atomicWriteLeavesOriginalAndNoTempOnFailure() {
        val target = File(dir, "a.json")
        ProjectFolder.atomicWrite(target, "처음")
        ProjectFolder.atomicWrite(target, "다음")
        assertEquals("다음", target.readText())
        // 바꿔 넣을 수 없는 자리: 안이 찬 폴더.
        val blocked = File(dir, "b.json")
        File(blocked, "안").mkdirs()
        assertFailsWith<IOException> { ProjectFolder.atomicWrite(blocked, "새것") }
        assertTrue(File(blocked, "안").exists())
        assertEquals(listOf("a.json", "b.json"), dir.list()!!.sorted())
    }

    // ── 글자가 깨진 채 읽힌 것 ───────────────────────────────
    /** UTF-8이 아닌 바이트 하나가 끼었다 — 읽히기는 하지만 다시 쓰면 그 글자를 잃는다. */
    private fun torn(text: String) = text.substringBefore('@').toByteArray() + byteArrayOf(-1) + text.substringAfter('@').toByteArray()

    private fun writeTorn(rel: String, text: String) = torn(text).also { b -> File(dir, rel).apply { parentFile.mkdirs() }.writeBytes(b) }

    /** 원본을 따로 두지 못했으면 덮지도 지우지도 않고, 둘 수 있게 되면 두고 나서 쓴다. */
    private fun keepsFirst(rel: String, bytes: ByteArray, write: ProjectFolder.() -> Unit) {
        val f = ProjectFolder(dir)
        File(dir, ".unread").deleteRecursively()
        write(".unread", "폴더 자리를 막은 파일")
        f.readProject(); f.readPages(); f.readChapters().forEach(f::readBlocks); f.listMapIds().forEach(f::readMap)
        assertFailsWith<IOException>(rel) { f.write() }
        assertContentEquals(bytes, File(dir, rel).readBytes(), rel)
        File(dir, ".unread").delete()
        f.write()
        assertContentEquals(bytes, File(dir, ".unread/$rel").readBytes(), rel)
        assertFalse(File(dir, rel).isFile && File(dir, rel).readBytes().contentEquals(bytes), rel)
        f.write()
    }

    @Test
    fun tornLettersAreKeptBeforeTheyAreReplaced() {
        val project = "project.json"; val page = "pages/character/pg_a.json"; val info = "scenarios/ch_a/scenario.json"; val blocks = "scenarios/ch_a/blocks.jsonl"
        fun reset(): Map<String, ByteArray> {
            dir.listFiles()!!.forEach { it.deleteRecursively() }
            return mapOf(
                project to """{"id":"prj_a","title":"유@리등","createdAt":1,"updatedAt":1}""", page to """{"id":"pg_a","kind":"character","title":"무@진"}""",
                info to """{"id":"ch_a","title":"1@장","order":["b_1"]}""", blocks to line("b_1", "하@나") + "\n", "maps/m_a.canvas" to """{"nodes":[{"id":"n1","type":"text","x":0,"y":0,"width":1,"height":1,"text":"하@늬"}]}""",
            ).mapValues { (rel, text) -> writeTorn(rel, text) }
        }
        fun check(rel: String, write: ProjectFolder.() -> Unit) = keepsFirst(rel, reset().getValue(rel), write)
        check(project) { writeProject(readProject().copy(logline = "새 소개")) }
        check(page) { writePage(WikiPage("pg_a", "character", "무진")) }
        check(page) { writePage(WikiPage("pg_a", "term", "무진")) }
        check(page) { deletePage(WikiPage("pg_a", "character", "무진")) }
        check(info) { writeChapter(Chapter("ch_a", "1장", order = listOf("b_1"))) }
        check(blocks) { writeBlocks("ch_a", listOf(Block("b_1", BlockType.Dialogue, text = "하나"))) }
        check(blocks) { deleteChapter("ch_a") }
        check("maps/m_a.canvas") { writeMap(NodeMap("m_a", CanvasDoc(), MapSidecar())) }
        check("maps/m_a.canvas") { deleteMap("m_a") }
    }

    /** 장 정보를 읽지 못한 장의 id로 새 장을 써도, 읽지 못한 원본은 따로 남는다. */
    @Test
    fun unreadChapterInfoIsKeptBeforeItIsReplaced() {
        write("project.json", """{"id":"prj_a","title":"유리등","createdAt":1,"updatedAt":1}""")
        val info = """{"id":"ch_bad","title":"3장 · 등대","ord"""
        write("scenarios/ch_bad/scenario.json", info)
        keepsFirst("scenarios/ch_bad/scenario.json", info.toByteArray()) { writeChapter(Chapter("ch_bad", "3장")) }
    }

    /** 읽지 못한 문서가 쓰는 그림은 원문에서 찾는다: `\/`로 적힌 것, 이름 가운데서 끊긴 것, 따로 둔 원본에만 남은 것. */
    @Test
    fun unreadPagesAreSearchedForImages() {
        val a = "media/${"a".repeat(64)}.webp"; val b = "media/${"b".repeat(64)}.webp"
        write("pages/character/pg_a.json", """{"id":"pg_a","blocks":[{"image":"${a.replace("/", "\\/")}"},""")
        folder.readPages()
        assertTrue(folder.unreadMentions(a)); assertFalse(folder.unreadMentions(b))
        write("pages/character/pg_a.json", """{"id":"pg_a","blocks":[{"image":"$a"},{"image":"${b.take(20)}""")
        folder.readPages()
        assertTrue(folder.unreadMentions(a)); assertTrue(folder.unreadMentions(b))
        // 제자리의 것이 고쳐져도 따로 둔 원본이 그 그림을 쓴다.
        write("pages/character/pg_a.json", """{"id":"pg_a","kind":"character","title":"하늬"}""")
        folder.readPages()
        assertTrue(folder.unreadMentions(a)); assertFalse(folder.unreadMentions("media/${"c".repeat(64)}.webp"))
    }
}
