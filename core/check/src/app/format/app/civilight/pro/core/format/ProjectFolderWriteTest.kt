package app.civilight.pro.core.format; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.InfoField
import app.civilight.pro.core.model.WikiPage
import java.io.File
import java.nio.file.Files
import kotlin.random.Random
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertContentEquals
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertTrue

/** 원고 파일을 바뀐 줄만 새로 바꿔 쓰는 것과, 앱이 모르는 칸 지키기. */
class ProjectFolderWriteTest {
    private fun dir(): File = Files.createTempDirectory("write").toFile()
    private val a = Chapter("ch_a", "1장", order = listOf("b_1", "b_2", "b_3"))
    private val b = Chapter("ch_b", "2장")
    private fun File.blocks(id: String) = File(this, "scenarios/$id/blocks.jsonl")
    private fun File.fill(vararg lines: String) = blocks("ch_a").apply { parentFile.mkdirs() }.writeText(lines.joinToString("\n") + "\n")
    private fun line(id: String, text: String) = """{"id":"$id","type":"direction","text":"$text","ts":1}"""
    /** 이 앱이 모르는 종류의 블록 — 읽지 못해 원문 그대로 남는 줄. */
    private val future = """{"id":"b_x","type":"choice","text":"문을 연다","ts":2,"options":[1,2]}"""

    /** 앞에 쓴 바이트를 다시 쓰는 폴더와, 쓸 때마다 새로 여는 폴더의 파일이 늘 바이트까지 같다. */
    @Test
    fun reusedLinesGiveTheSameBytes() {
        for (strange in listOf(false, true)) {
            val start = listOf(line("b_1", "하나"), line("b_2", "둘"), line("b_3", "셋")).let { if (strange) listOf(it[0], future, it[1].dropLast(1) + ""","mood":"맑음"}""", it[2]) else it }
            val one = dir().apply { fill(*start.toTypedArray()) }; val two = dir().apply { fill(*start.toTypedArray()) }
            val kept = ProjectFolder(one)
            var list = kept.readBlocks(a)
            assertEquals(3, list.size)
            fun write(id: String, blocks: List<Block>) {
                kept.writeBlocks(id, blocks)
                ProjectFolder(two).run { readBlocks(if (id == "ch_a") a else b); writeBlocks(id, blocks) }
                assertContentEquals(two.blocks(id).readBytes(), one.blocks(id).readBytes())
            }
            val dice = Random(7)
            var n = 10
            repeat(200) {
                val i = if (list.isEmpty()) 0 else dice.nextInt(list.size)
                list = when (dice.nextInt(6)) {
                    0, 1 -> list + Block("b_${n++}", BlockType.Dialogue, "pg_a", "줄 $n \"따옴표\"\n둘째", n.toLong())
                    2 -> if (list.isEmpty()) list else list.toMutableList().apply { this[i] = this[i].copy(text = "고침 ${n++}") }
                    3 -> if (list.isEmpty()) list else list.toMutableList().apply { add(dice.nextInt(size), removeAt(i)) }
                    4 -> if (list.isEmpty()) list else list - list[i]
                    // 다른 장을 쓰고 돌아온다.
                    else -> { write("ch_b", listOf(Block("b_z", BlockType.Scene, null, "부두", 1))); list }
                }
                write("ch_a", list)
                if (strange) assertTrue(future in one.blocks("ch_a").readText())
            }
        }
    }

    /** 쓰지 못한 뒤에도, 웹이 고친 것을 다시 읽은 뒤에도 옛 바이트를 다시 쓰지 않는다. */
    @Test
    fun failedOrForeignWritesForgetTheBytes() {
        val root = dir().apply { fill(line("b_1", "하나"), line("b_2", "둘"), line("b_3", "셋")) }
        val f = ProjectFolder(root)
        val list = f.readBlocks(a)
        f.writeBlocks("ch_a", list)
        val jam = File(root.blocks("ch_a").parentFile, ".blocks.jsonl.new.tmp/막음").apply { parentFile.mkdirs(); writeText("") }
        assertTrue(runCatching { f.writeBlocks("ch_a", list.drop(1)) }.isFailure)
        jam.parentFile!!.deleteRecursively()
        f.writeBlocks("ch_a", list.drop(1))
        assertEquals(listOf("b_2", "b_3"), ProjectFolder(root).readBlocks(a).map { it.id })
        root.fill(line("b_2", "웹이 고침"), line("b_3", "셋"))
        val web = f.readBlocks(a)
        f.writeBlocks("ch_a", web)
        assertEquals(listOf("웹이 고침", "셋"), ProjectFolder(root).readBlocks(a).map { it.text })
    }

    // ── 모르는 칸 ─────────────────────────────────────────
    @Test
    fun unknownFieldsComeBackWhereTheyWere() {
        val root = dir()
        val file = File(root, "pages/character/pg_a.json").apply { parentFile.mkdirs() }
        file.writeText(
            """{"id":"pg_a","kind":"character","title":"하늬","mood":{"색":"파랑"},"infobox":[{"label":"나이","value":"19","unit":"살"},{"label":"키","value":"170"}],""" +
                """"blocks":[{"id":"k1","type":"paragraph","text":"하나","align":"center"},{"id":"k2","type":"paragraph","text":"둘","align":"right"}],"portrait":{"icon":"person","color":"violet","tilt":3}}""",
        )
        val f = ProjectFolder(root)
        fun page() = f.readPages().single()
        // 차례를 바꾸고 하나를 지우고 하나를 더해도 제 블록을 따라간다.
        val p = page()
        f.writePage(p.copy(title = "하늬바람", blocks = listOf(p.blocks[1].copy(text = "둘!"), p.blocks[0], p.blocks[0].copy(id = "k3"))))
        file.readText().let { t ->
            assertTrue(""""mood":{"색":"파랑"}""" in t && """"title":"하늬바람"""" in t && """"unit":"살"""" in t && """"tilt":3""" in t, t)
            assertTrue(t.indexOf("\"align\":\"right\"") in 0 until t.indexOf("\"align\":\"center\""), t)
            assertEquals(2, Regex("\"align\"").findAll(t).count(), "새 블록에는 붙지 않는다")
        }
        // 사용자가 비운 칸은 되살아나지 않고, 줄 수가 달라진 id 없는 목록에는 엉뚱하게 붙지 않는다.
        f.writePage(page().copy(portrait = null, infobox = listOf(InfoField("키", "170"))))
        file.readText().let { t -> assertFalse("portrait" in t || "unit" in t, t); assertTrue("mood" in t, t) }
    }

    /** 손으로 만든 파일은 장마다 같은 id일 수 있다: 모르는 칸이 옆 장으로 새거나 옆 장 때문에 없어지지 않는다. 앱이 지은 id면 장을 옮겨도 따라간다. */
    @Test
    fun unknownFieldsStayWithTheirChapter() {
        val made = "b_mfk2x0a1aaaa01"
        fun mood(id: String, text: String, mood: String) = """{"id":"$id","type":"direction","text":"$text","ts":1,"mood":"$mood"}"""
        val root = dir().apply { fill(mood("b_1", "하나", "맑음"), mood(made, "둘", "흐림")) }
        root.blocks("ch_b").apply { parentFile.mkdirs() }.writeText(line("b_1", "다른 하나") + "\n")
        val f = ProjectFolder(root)
        val one = f.readBlocks(a); val two = f.readBlocks(b)
        f.writeBlocks("ch_b", two + one.last()); f.writeBlocks("ch_a", one.dropLast(1))
        assertEquals(listOf(false, true), root.blocks("ch_b").readLines().map { "mood" in it })
        assertEquals(listOf(true), root.blocks("ch_a").readLines().map { "맑음" in it })
    }

    /** 모르는 칸이 없으면 지금까지와 바이트까지 같다. */
    @Test
    fun plainFilesAreWrittenAsBefore() {
        val root = dir(); val f = ProjectFolder(root)
        val p = WikiPage("pg_a", "character", "하늬", infobox = listOf(InfoField("나이", "19")), updatedAt = 3)
        f.writePage(p); f.readPages(); f.writePage(p)
        assertEquals(CvltJson.encodeToString(WikiPage.serializer(), p), File(root, "pages/character/pg_a.json").readText())
    }
}
