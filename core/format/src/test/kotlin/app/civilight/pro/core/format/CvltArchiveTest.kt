package app.civilight.pro.core.format

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.WikiPage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CvltArchiveTest {
    private fun tmp(): File = Files.createTempDirectory("cvlt").toFile()

    private fun sample(): ProjectFolder {
        val f = ProjectFolder(tmp())
        f.writeProject(ProjectMeta("prj_a", "유리등 항로", createdAt = 1, updatedAt = 2))
        f.writePage(WikiPage("pg_a", "character", "하늬"))
        val ch = Chapter("ch_a", "1장", order = listOf("b_2", "b_1"))
        f.writeChapter(ch)
        f.writeBlocks("ch_a", listOf(
            Block("b_1", BlockType.Scene, text = "#1 밤", ts = 1),
            Block("b_2", BlockType.Dialogue, speaker = "pg_a", text = "안녕", ts = 2),
        ))
        return f
    }

    @Test
    fun roundTrip() {
        val src = sample()
        val bytes = ByteArrayOutputStream().also { CvltArchive.pack(src.root, it) }.toByteArray()

        // 첫 엔트리 = 무압축 mimetype
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            val e = z.nextEntry!!
            assertEquals("mimetype", e.name)
            assertEquals(ZipEntry.STORED, e.method)
        }

        val dest = tmp().resolve("out")
        val r = CvltArchive.unpack(ByteArrayInputStream(bytes), dest)
        assertEquals(CvltArchive.FORMAT_VERSION, r.formatVersion)
        assertFalse(r.readOnly)
        val back = ProjectFolder(dest)
        assertEquals("유리등 항로", back.readProject().title)
        assertEquals(listOf("하늬"), back.readPages().map { it.title })
        val ch = back.readChapters().single()
        assertEquals(listOf("b_2", "b_1"), back.readBlocks(ch).map { it.id })
    }

    @Test
    fun rejectsNonCvlt() {
        val bytes = ByteArrayOutputStream().also { bo ->
            ZipOutputStream(bo).use { z -> z.putNextEntry(ZipEntry("hello.txt")); z.write("x".toByteArray()); z.closeEntry() }
        }.toByteArray()
        val dest = tmp().resolve("bad")
        assertFailsWith<IOException> { CvltArchive.unpack(ByteArrayInputStream(bytes), dest) }
        assertFalse(dest.exists())
    }

    @Test
    fun rejectsZipSlip() {
        val bytes = ByteArrayOutputStream().also { bo ->
            ZipOutputStream(bo).use { z ->
                val mime = CvltArchive.MIME.toByteArray()
                z.putNextEntry(ZipEntry("mimetype")); z.write(mime); z.closeEntry()
                z.putNextEntry(ZipEntry("../evil.txt")); z.write("x".toByteArray()); z.closeEntry()
            }
        }.toByteArray()
        val dest = tmp().resolve("slip")
        assertFailsWith<IOException> { CvltArchive.unpack(ByteArrayInputStream(bytes), dest) }
        assertFalse(File(dest.parentFile, "evil.txt").exists())
    }

    @Test
    fun movedPageKindRemovesOldFile() {
        val f = sample()
        f.writePage(WikiPage("pg_a", "term", "하늬"))
        assertEquals(listOf("term"), f.readPages().map { it.kind })
        assertTrue(File(f.root, "pages/term/pg_a.json").exists())
    }
}
