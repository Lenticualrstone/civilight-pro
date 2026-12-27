package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.check.runBlocking
import app.civilight.pro.core.check.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFailsWith
import app.civilight.pro.core.check.assertTrue

class ExportAllTest {
    private val device = Device().apply { listOf("prj_a", "prj_b", "prj_hidden", "prj_trash", "prj_torn").forEach(::project050) }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> = LinkedHashMap<String, ByteArray>().also { all ->
        ZipInputStream(ByteArrayInputStream(bytes)).use { z -> while (true) all[(z.nextEntry ?: break).name] = z.readBytes() }
    }

    private fun ProjectRepository.all(vararg skip: String) = ByteArrayOutputStream().also { out -> runBlocking { exportAll(skip.toSet()) { out } } }.toByteArray().let(::unzip)

    @Test
    fun everyProjectComesBackAlone() {
        device.write("projects/prj_torn/project.json", """{"id":"prj_torn","title":"찢어진 항로",""")
        val r = device.start()
        val a = r.open("prj_a")
        runBlocking { a.awaitLoaded(); r.setArchived("prj_b", true); r.delete("prj_trash"); r.notes.awaitLoaded() }
        r.notes.createNote("적어 둔 것")
        // 저장을 기다리지 않고 바로 내보내도 방금 쓴 것이 들어간다.
        a.addBlock("ch_a", BlockType.Direction, "방금 쓴 글")
        val files = r.all("prj_hidden")
        assertEquals(setOf("유리등 항로.cvlt", "유리등 항로 (2).cvlt", "찢어진 항로 원본.zip", "메모.cvlt"), files.keys)
        assertTrue(files.values.none { "session" in String(it, Charsets.ISO_8859_1) })
        assertEquals("""{"id":"prj_torn","title":"찢어진 항로",""", String(unzip(files.getValue("찢어진 항로 원본.zip")).getValue("project.json")))
        assertTrue(unzip(files.getValue("메모.cvlt")).any { (name, b) -> name.startsWith("pages/note/") && "적어 둔 것" in String(b) })

        // 새 기기에서 하나씩 가져온다.
        val other = Device().start()
        val back = files.filterKeys { it.startsWith("유리등") }.values.map { bytes -> runBlocking { other.commitImport(other.prepareImport { ByteArrayInputStream(bytes) }) } }
        assertEquals(setOf("prj_a", "prj_b"), back.map { it.id }.toSet())
        assertEquals(1, runBlocking { other.searchAll("방금 쓴 글") }.size)
        assertEquals("하늬", runBlocking { other.open("prj_b").also { it.awaitLoaded() } }.page("pg_a")?.title)
    }

    @Test
    fun emptyMemosAreLeftOutAndFailureIsTold() {
        val r = device.start()
        assertEquals(4, r.all("prj_hidden").size)
        assertFailsWith<IOException> { runBlocking { r.exportAll(emptySet()) { null } } }
        assertFailsWith<IOException> {
            runBlocking { r.exportAll(emptySet()) { object : java.io.OutputStream() { override fun write(b: Int) = throw IOException("가득 참") } } }
        }
    }
}
