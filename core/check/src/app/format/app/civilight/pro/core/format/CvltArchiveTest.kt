package app.civilight.pro.core.format; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.TrashItem
import app.civilight.pro.core.model.TrashKind
import app.civilight.pro.core.model.WikiPage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFailsWith
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertTrue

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

    /** 휴지통은 `.cvlt`에 들어가지 않고, 남이 만든 파일에 들어 있어도 버린다. */
    @Test
    fun trashStaysOnDevice() {
        val src = sample()
        src.writeTrash(TrashItem("tr_1", TrashKind.Page, "라온", deletedAt = 5, page = WikiPage("pg_z", "character", "라온")))
        src.setTrashedAt(7)
        assertEquals("라온", src.readTrash("tr_1")?.page?.title)
        assertEquals(7, src.trashedAt())
        fun names(b: ByteArray) = ZipInputStream(ByteArrayInputStream(b)).use { z -> generateSequence { z.nextEntry?.name }.toList() }
        val bytes = ByteArrayOutputStream().also { CvltArchive.pack(src.root, it) }.toByteArray()
        assertTrue(names(bytes).none { "trash" in it }, "${names(bytes)}")

        val foreign = ByteArrayOutputStream()
        ZipOutputStream(foreign).use { out ->
            ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
                while (true) { val e = z.nextEntry ?: break; out.putNextEntry(ZipEntry(e.name)); out.write(z.readBytes()) }
            }
            for (n in listOf("trash/tr_1.json", "trashed.json")) { out.putNextEntry(ZipEntry(n)); out.write("{}".toByteArray()) }
        }
        val dest = tmp().resolve("out")
        CvltArchive.unpack(ByteArrayInputStream(foreign.toByteArray()), dest)
        assertFalse(dest.resolve("trash").exists() || dest.resolve("trashed.json").exists())
        // 이름만 비슷한 것은 휴지통이 아니다.
        assertTrue(CvltArchive.isShared("pages/trash/pg_a.json") && CvltArchive.isShared("trashy.json"))
    }

    /** 읽지 못하거나 이 앱이 모르는 휴지통 항목은 건드리지 않고 넘어간다. */
    @Test
    fun unknownTrashIsLeftAlone() {
        val f = sample()
        f.root.resolve("trash").mkdirs()
        f.root.resolve("trash/tr_a.json").writeText("{\"id\":\"tr_a\"")
        f.root.resolve("trash/tr_b.json").writeText("""{"id":"tr_b","kind":"hologram","title":"새 종류","deletedAt":1}""")
        f.root.resolve("trash/tr_c.json").writeText("""{"id":"../x","kind":"page","title":"가","deletedAt":1,"page":{"id":"p","kind":"term","title":"가"}}""")
        assertEquals(listOf("tr_a", "tr_b", "tr_c"), f.listTrashIds())
        assertEquals(emptyList(), f.listTrashIds().mapNotNull(f::readTrash))
        f.root.resolve("trashed.json").writeText("깨짐")
        assertTrue(f.trashedAt()!! > 0, "표시를 읽지 못해도 휴지통에 있는 것이다")
        f.setTrashedAt(null)
        assertEquals(null, f.trashedAt())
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

    private fun packed(folder: File, format: Int = CvltArchive.FORMAT_VERSION) = ByteArrayOutputStream().also { CvltArchive.pack(folder, it, formatVersion = format) }.toByteArray()

    private fun fail(bytes: ByteArray): ImportFail {
        val dest = tmp().resolve("out")
        val e = assertFailsWith<ImportException> { CvltArchive.unpack(ByteArrayInputStream(bytes), dest) }
        assertFalse(dest.exists(), "실패하면 임시로 푼 것이 남지 않는다")
        return e.reason
    }

    /** 이름 → 내용을 그대로 담은 .cvlt(목록을 손으로 적을 수 있게). */
    private fun zip(vararg files: Pair<String, String>) = ByteArrayOutputStream().also { bo ->
        ZipOutputStream(bo).use { z ->
            (listOf("mimetype" to CvltArchive.MIME) + files).forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() }
        }
    }.toByteArray()

    private val project = """{"id":"prj_a","title":"유리등 항로","createdAt":1,"updatedAt":2}"""

    /** 어디에서 끊겨도(항목 사이 경계 포함) 온전한 척 들어오지 않는다. 뒤쪽 목차만 잘린 것은 내용이 온전하므로 받는다. */
    @Test
    fun truncatedAnywhereIsRejected() {
        val src = sample().root
        File(src, "media").mkdirs()
        File(src, "media/a.webp").writeBytes(ByteArray(3000) { (it * 7).toByte() })
        val bytes = packed(src)
        val end = (0..bytes.size - 4).first { bytes[it] == 0x50.toByte() && bytes[it + 1] == 0x4b.toByte() && bytes[it + 2] == 1.toByte() && bytes[it + 3] == 2.toByte() }
        for (cut in 0 until end) {
            val why = fail(bytes.copyOf(cut))
            assertTrue(why == ImportFail.Truncated || cut < 80 && why == ImportFail.NotCivilight, "$cut: $why")
        }
        CvltArchive.unpack(ByteArrayInputStream(bytes.copyOf(end + 10)), tmp().resolve("ok"))
    }

    @Test
    fun changedContentIsBroken() {
        val sha = "0".repeat(64)
        val list = """{"formatVersion":4,"entries":[{"path":"project.json","sha256":"$sha","size":${project.toByteArray().size}}]}"""
        assertEquals(ImportFail.Broken, fail(zip("manifest.json" to list, "project.json" to project)))
        // 끝까지 온 파일인데 목록에 있는 것이 없음
        val missing = """{"formatVersion":4,"entries":[{"path":"pages/a/b.json","sha256":"$sha","size":1}]}"""
        assertEquals(ImportFail.Broken, fail(zip("manifest.json" to missing, "project.json" to project)))
        assertEquals(ImportFail.Broken, fail(zip("manifest.json" to """{"formatVersion":4}""")))
        assertEquals(ImportFail.Broken, fail(zip("manifest.json" to "{", "project.json" to project)))
    }

    @Test
    fun oldFileWithoutListIsAccepted() {
        for (m in listOf("""{"formatVersion":1}""", """{"formatVersion":3,"generator":"Civilight Pro","entries":[]}""")) {
            val dest = tmp().resolve("out")
            CvltArchive.unpack(ByteArrayInputStream(zip("manifest.json" to m, "project.json" to project)), dest)
            assertEquals("유리등 항로", ProjectFolder(dest).readProject().title)
            // 목록이 없어도 끊긴 것은 안다.
            val bytes = zip("manifest.json" to m, "project.json" to project, "scenarios/ch_a/scenario.json" to "{}")
            assertEquals(ImportFail.Truncated, fail(bytes.copyOf(bytes.size / 2)))
        }
    }

    /** 내용의 한 바이트가 바뀐 온전한 길이의 파일은 「끊김」이 아니라 「손상」. */
    @Test
    fun flippedByteIsBrokenNotTruncated() {
        val bytes = packed(sample().root)
        val at = bytes.size / 3
        bytes[at] = (bytes[at].toInt() xor 0x55).toByte()
        assertEquals(ImportFail.Broken, fail(bytes))
    }

    @Test
    fun saysWhyItIsNotCivilight() {
        assertEquals(ImportFail.NotCivilight, fail(ByteArray(0)))
        assertEquals(ImportFail.NotCivilight, fail("그냥 글".toByteArray()))
        assertEquals("Civilight 파일(.cvlt)이 아님 · 다른 파일 선택", ImportException(ImportFail.NotCivilight).message)
    }

    /** 기기에만 두는 것(점으로 시작하는 파일 · 폴더)은 내보내지 않고, 남이 넣어 보내도 버린다. */
    @Test
    fun dotFilesStayOnDevice() {
        val src = sample().root
        File(src, ".readonly").writeText("9")
        File(src, ".unread/pages/character").mkdirs()
        File(src, ".unread/pages/character/pg_z.json").writeText("{")
        val names = ZipInputStream(ByteArrayInputStream(packed(src))).use { z -> generateSequence { z.nextEntry?.name }.toList() }
        assertTrue(names.none { "unread" in it || "readonly" in it }, names.toString())

        val dest = tmp().resolve("out")
        CvltArchive.unpack(ByteArrayInputStream(zip("manifest.json" to """{"formatVersion":4}""", ".readonly" to "9", ".unread/a.json" to "{", "project.json" to project)), dest)
        assertEquals(listOf("project.json"), dest.walkTopDown().filter { it.isFile }.map { it.name }.toList())
    }

    @Test
    fun keepsFormatNumberOfNewerFile() {
        val dest = tmp().resolve("out")
        val r = CvltArchive.unpack(ByteArrayInputStream(packed(sample().root, format = 7)), dest)
        assertEquals(7, r.formatVersion)
        assertTrue(r.readOnly)
    }

    /** 「모두 내보내기」: 안쪽 파일은 하나씩 꺼내 그대로 가져올 수 있고, 제목이 같거나 이름으로 못 쓰는 글자가 있어도 서로 덮지 않는다. */
    @Test
    fun bundleHoldsWholeArchives() {
        val out = ByteArrayOutputStream()
        CvltArchive.Bundle(out).use { b ->
            for (title in listOf("유리등 항로", "유리등 항로", "A/B: 끝?", "a b 끝", " .. ", "가".repeat(80))) b.add(title, "cvlt") { CvltArchive.pack(sample().root, it) }
            b.add("깨진 것 원본", "zip") { CvltArchive.zip(mapOf("project.json" to File(sample().root, "project.json")), it) }
        }
        val inside = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z -> while (true) inside[(z.nextEntry ?: break).name] = z.readBytes() }
        assertEquals(listOf("유리등 항로.cvlt", "유리등 항로 (2).cvlt", "A B 끝.cvlt", "a b 끝 (2).cvlt", "프로젝트.cvlt", "가".repeat(60) + ".cvlt", "깨진 것 원본.zip"), inside.keys.toList())
        for ((name, bytes) in inside) if (name.endsWith(".cvlt")) {
            val dest = tmp().resolve("out")
            CvltArchive.unpack(ByteArrayInputStream(bytes), dest)
            assertEquals("하늬", ProjectFolder(dest).readPages().single().title)
        }
    }

    @Test
    fun noSpaceIsRecognized() {
        assertTrue(isNoSpace(IOException("write failed", IOException("ENOSPC (No space left on device)")), 1L shl 40))
        assertTrue(isNoSpace(IOException("아무 오류"), 0))
        assertFalse(isNoSpace(IOException("Permission denied"), 1L shl 40))
    }

    /** 폴더 밖에 있던 글도 제자리에 담긴다. 자리가 같으면 그쪽을, 나누지 않는 자리의 것은 빼고. */
    @Test
    fun packsWaitingFilesTogether() {
        val src = sample()
        val away = File(tmp(), "x.json").apply { writeText("""{"id":"pg_a","kind":"character","title":"더 새 글"}""") }
        val bytes = ByteArrayOutputStream().also { CvltArchive.pack(src.root, it, more = mapOf("pages/character/pg_a.json" to away, "pages/note/note_b.json" to away, ".unread/x.json" to away)) }.toByteArray()
        val dest = tmp().resolve("out")
        CvltArchive.unpack(ByteArrayInputStream(bytes), dest)
        assertEquals("더 새 글", File(dest, "pages/character/pg_a.json").readText().let { t -> Regex("title\":\"([^\"]*)").find(t)!!.groupValues[1] })
        assertTrue(File(dest, "pages/note/note_b.json").isFile)
        assertFalse(File(dest, ".unread").exists())
    }
}
