package app.civilight.pro.core.format

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.WikiPage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** 공통(웹) zip · 해시가 안드로이드(`java.util.zip`) 쪽과 서로 읽히는지. */
class CvltFormatCrossTest {
    private fun tmp(): File = Files.createTempDirectory("cvlt").toFile()

    private fun fill(f: ProjectFolder) {
        f.writeProject(ProjectMeta("prj_a", "유리등 항로", createdAt = 1, updatedAt = 2))
        f.writePage(WikiPage("pg_a", "character", "하늬"))
        f.writeChapter(Chapter("ch_a", "1장", order = listOf("b_2", "b_1")))
        f.writeBlocks("ch_a", listOf(
            Block("b_1", BlockType.Scene, text = "#1 밤 ".repeat(500), ts = 1),
            Block("b_2", BlockType.Dialogue, speaker = "pg_a", text = "안녕", ts = 2),
        ))
        f.fs.writeAtomic("media/a.webp", Random(7).nextBytes(40_000))
    }

    @Test
    fun crcAndShaMatchJvm() {
        val r = Random(1)
        for (n in listOf(0, 1, 55, 56, 63, 64, 65, 1000, 100_000)) {
            val b = r.nextBytes(n)
            assertEquals(CRC32().apply { update(b) }.value, Crc32.of(b), "crc $n")
            val md = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
            assertEquals(md, Sha256.hex(b), "sha $n")
        }
    }

    @Test
    fun inflateMatchesJvmDeflater() {
        val r = Random(2)
        val inputs = listOf(
            ByteArray(0),
            "가나다라마바사 ".repeat(3000).toByteArray(),
            r.nextBytes(70_000),
            ByteArray(200_000) { (it % 7).toByte() },
        )
        for (input in inputs) for (level in listOf(0, 1, 6, 9)) {
            val bos = ByteArrayOutputStream()
            DeflaterOutputStream(bos, Deflater(level, true)).use { it.write(input) }
            val z = bos.toByteArray()
            assertContentEquals(input, Inflate.inflate(z, 0, z.size, input.size), "level $level size ${input.size}")
        }
    }

    @Test
    fun webReadsAndroidPacked() {
        val src = ProjectFolder(tmp()).also(::fill)
        val bytes = ByteArrayOutputStream().also { CvltArchive.pack(src.root, it) }.toByteArray()
        val mem = MemoryVfs()
        val un = CvltFormat.unpack(bytes, mem)
        assertEquals(CvltFormat.FORMAT_VERSION, un.formatVersion)
        val dst = ProjectFolder(mem)
        assertEquals("유리등 항로", dst.readProject().title)
        assertEquals(listOf("b_2", "b_1"), dst.readBlocks(dst.readChapters().single()).map { it.id })
        assertContentEquals(src.fs.readBytes("media/a.webp"), mem.readBytes("media/a.webp"))
        assertTrue(!mem.isFile(Layout.MANIFEST))
    }

    @Test
    fun androidReadsWebPacked() {
        val mem = MemoryVfs()
        fill(ProjectFolder(mem))
        val bytes = CvltFormat.pack(mem)
        val dir = tmp().resolve("out")
        val un = CvltArchive.unpack(ByteArrayInputStream(bytes), dir)
        assertEquals(CvltFormat.FORMAT_VERSION, un.formatVersion)
        val dst = ProjectFolder(dir)
        assertEquals("하늬", dst.readPages().single().title)
        assertEquals(listOf("b_2", "b_1"), dst.readBlocks(dst.readChapters().single()).map { it.id })
        assertContentEquals(mem.readBytes("media/a.webp"), File(dir, "media/a.webp").readBytes())
    }

    @Test
    fun webRejectsBadArchives() {
        assertFailsWith<CvltIOException> { CvltFormat.unpack("not a zip".toByteArray(), MemoryVfs()) }
        val evil = MiniZip.write(listOf(
            MiniZip.Item(Layout.MIMETYPE, CvltFormat.MIME.toByteArray()),
            MiniZip.Item("../escape.json", "{}".toByteArray()),
        ))
        val mem = MemoryVfs()
        assertFailsWith<CvltIOException> { CvltFormat.unpack(evil, mem) }
        assertTrue(mem.walkFiles().isEmpty())
        val noProject = MiniZip.write(listOf(MiniZip.Item(Layout.MIMETYPE, CvltFormat.MIME.toByteArray()), MiniZip.Item("pages/x.json", "{}".toByteArray())))
        assertFailsWith<CvltIOException> { CvltFormat.unpack(noProject, mem) }
        assertTrue(mem.walkFiles().isEmpty())
    }
}
