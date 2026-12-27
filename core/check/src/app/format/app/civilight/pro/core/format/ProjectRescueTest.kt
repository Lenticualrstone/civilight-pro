package app.civilight.pro.core.format; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.WikiPage
import java.io.File
import java.nio.file.Files
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertContentEquals
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertTrue

class ProjectRescueTest {
    private val from: File = Files.createTempDirectory("rescue").toFile()
    private val to: File = Files.createTempDirectory("rescued").toFile()

    private fun setUp(): ByteArray {
        val f = ProjectFolder(from)
        f.writeProject(ProjectMeta("prj_a", "겨울 우편국", createdAt = 1, updatedAt = 2, categories = Category.Defaults + Category("cat_x", "종족", "pets")))
        f.writeChapter(Chapter("ch_a", "1장", order = listOf("b_1"), index = 0))
        f.writeBlocks("ch_a", listOf(Block("b_1", BlockType.Scene, text = "#1 밤")))
        f.writeChapter(Chapter("ch_b", "2장", order = listOf("b_2"), index = 1))
        f.writeBlocks("ch_b", listOf(Block("b_2", BlockType.Dialogue, text = "안녕")))
        f.writePage(WikiPage("pg_a", "character", "하늬"))
        f.writePage(WikiPage("pg_x", "cat_x", "물갈퀴족"))
        File(from, "pages/character/pg_bad.json").writeText("{")
        File(from, "media").mkdirs()
        File(from, "media/a.webp").writeBytes(byteArrayOf(1, 2, 3))
        return File(from, "project.json").readBytes()
    }

    private fun tree(d: File) = d.walkTopDown().filter { it.isFile }.associate { it.relativeTo(d).invariantSeparatorsPath to it.readBytes().toList() }

    @Test
    fun rescuesEverythingReadableFromTruncatedInfo() {
        val meta = setUp()
        File(from, "project.json").writeBytes(meta.copyOf(60))
        File(from, "scenarios/ch_b/scenario.json").writeText("""{"id":"ch_b","title":"2장 · 눈","ord""")
        val before = tree(from)

        val made = ProjectRescue.copy(from, to, "prj_new", now = 50)
        assertEquals("겨울 우편국 (사본)", made.title)
        assertEquals("prj_new", made.id)
        val f = ProjectFolder(to)
        assertEquals(made, f.readProject())
        val chapters = f.readChapters()
        assertEquals(listOf("1장", "2장 · 눈"), chapters.map { it.title })
        assertEquals("안녕", f.readBlocks(chapters[1]).single().text)
        assertEquals(setOf("하늬", "물갈퀴족"), f.readPages().map { it.title }.toSet())
        // 이름을 잃은 사용자 분류도 만들어 그 문서가 보이게.
        assertTrue(made.categories.any { it.id == "cat_x" })
        assertEquals("ch_a", made.lastChapterId)
        assertContentEquals(byteArrayOf(1, 2, 3), File(to, "media/a.webp").readBytes())
        assertEquals(emptyList(), f.unread)

        // 원래 폴더는 한 바이트도 바뀌지 않는다.
        assertEquals(before, tree(from))
    }

    @Test
    fun oneBadFieldKeepsTheOthers() {
        setUp()
        val p = File(from, "project.json")
        p.writeText(p.readText().replace("\"createdAt\":1", "\"createdAt\":\"어제\""))
        val made = ProjectRescue.copy(from, to, "prj_new", now = 50)
        assertEquals(50, made.createdAt)
        assertEquals("종족", made.categories.first { it.id == "cat_x" }.name)
        assertFalse(made.archived)
    }

    @Test
    fun missingInfoStillOpens() {
        setUp()
        File(from, "project.json").delete()
        assertEquals("제목 없는 프로젝트 (사본)", ProjectRescue.copy(from, to, "prj_new", now = 50).title)
    }
}
