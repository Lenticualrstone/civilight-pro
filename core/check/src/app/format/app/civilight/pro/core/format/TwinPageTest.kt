package app.civilight.pro.core.format; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.check.Test
import java.io.File
import java.nio.file.Files
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertTrue

/** 같은 id가 둘일 때: 하나가 남고, 다른 하나가 그것에 섞이거나 소리 없이 사라지지 않는다. */
class TwinPageTest {
    private val root = Files.createTempDirectory("project").toFile()
    private fun page(kind: String) = File(root, Layout.page(kind, "pg_a"))
    private fun put(kind: String, more: String, at: Long) =
        page(kind).apply { parentFile.mkdirs() }.writeText("""{"id":"pg_a","kind":"$kind","title":"$kind","blocks":[{"id":"k1","type":"paragraph","text":"글"$more}]$more,"updatedAt":$at}""")

    /** 분류를 옮기다 꺼져 두 폴더에 남은 문서. 모르는 칸은 남는 쪽(나중에 고친 것)의 것. 폴더를 읽는 차례(이름순)와 상관없이. */
    @Test
    fun unknownKeysBelongToTheOneThatStays() {
        for ((newer, older) in listOf("character" to "place", "place" to "character")) {
            root.listFiles()!!.forEach(File::deleteRecursively)
            put(newer, ""","mood":"새것"""", 20)
            put(older, ""","mood":"옛것","gone":"옛것에만"""", 10)
            val f = ProjectFolder(root)
            val p = f.readPages().single()
            assertEquals(newer, p.title)
            f.writePage(p.copy(title = "고침"))
            val text = page(newer).readText()
            assertEquals(2, Regex("\"mood\":\"새것\"").findAll(text).count(), text)
            assertFalse("옛것" in text, text)
            assertTrue("고침" in text && !page(older).exists())
        }
    }

    /** 손으로 만든 원고에 같은 id의 줄이 둘: 뒤의 것이 보이고, 앞의 줄은 저장하기 앞에 원본 사본으로 남는다. */
    @Test
    fun earlierLineWithTheSameIdIsKeptAside() {
        val f = ProjectFolder(root)
        val chapter = Chapter("ch_a", "1장", order = listOf("b1"))
        f.writeChapter(chapter)
        val file = File(root, Layout.blocks("ch_a"))
        val old = """{"id":"b1","type":"scene","text":"앞의 글","ts":1}"""
        file.writeText(old + "\n" + """{"id":"b1","type":"scene","text":"뒤의 글","ts":2}""" + "\n")
        val read = ProjectFolder(root).let { g -> g.readBlocks(chapter).also { g.writeBlocks("ch_a", it) } }
        assertEquals(listOf("뒤의 글"), read.map { it.text })
        assertFalse("앞의 글" in file.readText())
        assertTrue(root.walkTopDown().any { it.isFile && it != file && old in it.readText() }, "앞의 줄이 어디에도 없다")
    }

    /** 웹 연결도 제 줄에서 같은 폴더에 쓴다. 남이 쓰는 중인 임시 파일에 섞어 쓰지 않는다. */
    @Test
    fun othersTemporaryFileIsLeftAlone() {
        val target = File(root, Layout.PROJECT)
        val theirs = File(root, ".${target.name}.tmp").apply { writeText("웹이 쓰는 중") }
        ProjectFolder.atomicWrite(target, "{}")
        assertEquals("웹이 쓰는 중", theirs.readText())
        assertEquals(setOf(target.name, theirs.name), root.list()!!.toSet())
    }
}
