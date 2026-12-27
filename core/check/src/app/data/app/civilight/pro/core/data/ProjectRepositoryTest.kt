package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.format.CvltArchive
import app.civilight.pro.core.format.ImportException
import app.civilight.pro.core.format.ImportFail
import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.TrashItem
import app.civilight.pro.core.check.runBlocking
import app.civilight.pro.core.check.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipInputStream
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFailsWith
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertNotEquals
import app.civilight.pro.core.check.assertNull
import app.civilight.pro.core.check.assertTrue

class ProjectRepositoryTest {
    private val device = Device()
    private val chrome = WebEditor("Chrome · macOS")

    private fun lockWeb() { device.lock.begin(chrome); device.lock.settle(); device.idle() }
    private fun unlockWeb() { device.lock.end(); device.lock.settle(); device.idle() }

    private fun pack(rel: String, format: Int = CvltArchive.FORMAT_VERSION) = ByteArrayOutputStream().also { CvltArchive.pack(device.file(rel), it, formatVersion = format) }.toByteArray()
    private fun ProjectRepository.prepare(bytes: ByteArray) = runBlocking { prepareImport { ByteArrayInputStream(bytes) } }
    private fun ProjectRepository.failure(bytes: ByteArray) = assertFailsWith<ImportException> { prepare(bytes) }.reason
    private fun ProjectRepository.export(id: String) = ByteArrayOutputStream().also { out -> runBlocking { exportCvlt(id) { out } } }.toByteArray()
    private fun version(bytes: ByteArray) = CvltArchive.unpack(ByteArrayInputStream(bytes), Files.createTempDirectory("v").toFile().resolve("x")).formatVersion
    private fun staged() = device.file("staging").list().orEmpty().toList()

    // ── 만들기 · 깨진 프로젝트 ─────────────────────────────
    @Test
    fun createIsAllOrNothing() {
        val r = device.start()
        val m = runBlocking { r.create("새 이야기") }
        assertEquals(m, ProjectFolder(device.file("projects/${m.id}")).readProject())
        assertEquals(emptyList(), staged())
        device.file("staging").deleteRecursively()
        device.write("staging", "막음")
        assertFailsWith<Exception> { runBlocking { r.create("안 됨") } }
        assertEquals(listOf(m.id), device.file("projects").list()!!.toList())
        assertEquals(listOf(m), r.projects.value)
    }

    @Test
    fun damagedProjectIsListedAndReadablePartOpens() {
        device.project050("prj_a"); device.project050("prj_b"); device.project050("prj_c")
        device.file("projects/prj_a/project.json").let { it.writeText(it.readText().take(80)) }
        device.file("projects/prj_c/project.json").delete()
        device.file("projects/prj_gone/pages/character").mkdirs() // 웹에서 지워 빈 폴더만 남은 것
        val r = device.start()
        assertEquals(listOf("prj_b"), r.projects.value.map { it.id })
        assertEquals(mapOf("prj_a" to "유리등 항로", "prj_c" to null), r.damaged.value.associate { it.id to it.title })
        assertTrue(r.damaged.value.all { it.at > 0 })

        val before = device.tree("projects/prj_a")
        val rescued = mutableListOf<Pair<String, String>>()
        r.onRescued = { a, b -> rescued += a to b }
        val copy = runBlocking { r.openReadable("prj_a") }
        assertNotEquals("prj_a", copy.id)
        assertEquals(listOf("prj_a" to copy.id), rescued)
        assertEquals("유리등 항로 (사본)", copy.title)
        assertEquals(before, device.tree("projects/prj_a"))
        assertTrue(r.projects.value.any { it.id == copy.id })
        val s = r.open(copy.id); runBlocking { s.awaitLoaded() }
        assertFalse(s.broken)
        assertEquals(setOf("하늬", "등불조합"), s.pages.value.map { it.title }.toSet())
        s.blocks("ch_a"); device.idle()
        assertEquals(3, s.blocks("ch_a").value.size)

        // 원본 그대로 내보내기
        val out = ByteArrayOutputStream()
        runBlocking { r.exportRaw("prj_a") { out } }
        val names = ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z -> generateSequence { z.nextEntry?.name }.toList() }
        assertEquals(before.keys, names.toSet())

        runBlocking { r.delete("prj_a") }
        assertEquals(listOf("prj_c"), r.damaged.value.map { it.id })
        assertFailsWith<java.io.IOException> { runBlocking { r.openReadable("../notes") } }
    }

    // ── 읽기 전용 ─────────────────────────────────────────
    @Test
    fun readOnlyMarkFollowsFormatNumber() {
        device.project050("prj_a")
        fun readOnly(mark: String?): Boolean {
            val f = device.file("projects/prj_a/.readonly")
            if (mark == null) f.delete() else f.writeText(mark)
            return device.start().isReadOnly("prj_a")
        }
        assertFalse(readOnly(null))
        assertTrue(readOnly("${CvltArchive.FORMAT_VERSION + 1}"))
        assertFalse(readOnly("${CvltArchive.FORMAT_VERSION}"), "앱이 따라잡으면 풀린다")
        assertTrue(readOnly(""), "읽을 수 없으면 잠근 쪽")
    }

    // ── 가져오기 ─────────────────────────────────────────
    @Test
    fun importAsksThenAdds() {
        device.project050("prj_a")
        val bytes = pack("projects/prj_a")
        device.file("projects/prj_a").deleteRecursively()
        val r = device.start()
        val p = r.prepare(bytes)
        assertEquals("유리등 항로", p.title)
        assertEquals(listOf(2, 2, 0), listOf(p.chapters, p.pages, p.images))
        assertEquals(100, p.updatedAt)
        assertFalse(p.readOnly)
        assertNull(p.existing)
        assertEquals(emptyList(), r.projects.value)

        r.discardImport(p); device.idle()
        assertEquals(emptyList(), staged())
        assertFailsWith<ImportException> { runBlocking { r.commitImport(p) } }

        val m = runBlocking { r.commitImport(r.prepare(bytes)) }
        assertEquals("prj_a" to "유리등 항로", m.id to m.title)
        assertEquals(100, m.updatedAt)
        assertEquals(emptyList(), staged())
        assertEquals("하늬", r.open("prj_a").also { runBlocking { it.awaitLoaded() } }.page("pg_a")?.title)
    }

    @Test
    fun sameProjectComesInAsCopy() {
        device.project050("prj_a")
        val r = device.start()
        val bytes = r.export("prj_a")
        val before = device.tree("projects/prj_a")
        val p = r.prepare(bytes)
        assertEquals(ExistingProject("prj_a", "유리등 항로", 2, 2, 100), p.existing)
        val m = runBlocking { r.commitImport(p) }
        assertNotEquals("prj_a", m.id)
        assertEquals("유리등 항로 (가져옴)", m.title)
        assertEquals(before, device.tree("projects/prj_a"))
        assertEquals(2, r.projects.value.size)
    }

    /** 앱보다 새 형식: 읽기 전용으로 들어오고, 모르는 칸 · 형식 번호를 잃지 않은 채 다시 나간다. */
    @Test
    fun newerFormatRoundTripsUntouched() {
        device.project050("prj_a")
        device.file("projects/prj_a/project.json").let { it.writeText(it.readText().dropLast(1) + ""","weather":{"sky":"눈"}}""") }
        val bytes = pack("projects/prj_a", format = 9)
        device.file("projects/prj_a").deleteRecursively()
        val r = device.start()
        val p = r.prepare(bytes)
        assertTrue(p.readOnly)
        val m = runBlocking { r.commitImport(p) }
        assertTrue(r.isReadOnly(m.id))
        assertFalse(runBlocking { r.rename(m.id, "다른 이름") })
        assertTrue("\"weather\":{\"sky\":\"눈\"}" in device.file("projects/${m.id}/project.json").readText())
        val out = r.export(m.id)
        assertEquals(9, version(out))
        assertTrue(device.start().isReadOnly(m.id), "다시 켜도")
        assertTrue(r.prepare(out).readOnly)
    }

    @Test
    fun failuresLeaveNothingBehind() {
        device.project050("prj_a")
        val r = device.start()
        val bytes = r.export("prj_a")
        assertEquals(ImportFail.Truncated, r.failure(bytes.copyOf(bytes.size / 2)))
        assertEquals(ImportFail.NotCivilight, r.failure("글".toByteArray()))
        assertEquals(ImportFail.Broken, assertFailsWith<ImportException> { runBlocking { r.prepareImport { null } } }.reason)
        lockWeb()
        assertEquals(ImportFail.Locked, r.failure(bytes))
        unlockWeb()
        // 물어보는 사이에 웹과 이어졌으면 넣지 않고, 풀린 뒤 그대로 넣을 수 있다.
        val p = r.prepare(bytes)
        lockWeb()
        assertEquals(ImportFail.Locked, assertFailsWith<ImportException> { runBlocking { r.commitImport(p) } }.reason)
        unlockWeb()
        runBlocking { r.commitImport(p) }
        assertEquals(emptyList(), staged())
        assertEquals(2, r.projects.value.size)
    }

    @Test
    fun leftoverTempIsClearedOnStart() {
        device.write("staging/123/project.json", "{")
        device.start()
        assertFalse(device.file("staging").exists())
    }

    // ── 웹에서 고치는 동안의 새 메모 ─────────────────────────
    @Test
    fun noteMadeWhileLockedWaitsInInbox() {
        val r = device.start()
        val notes = r.notes; runBlocking { notes.awaitLoaded() }
        val old = notes.createNote("예전 메모"); device.idle()
        lockWeb()
        val tree = device.tree("notes")
        val n = notes.createNote("받은 글", listOf(PageBlock("k9", PageBlock.Link, "등대", target = "https://example.com")))
        device.idle()
        assertEquals(listOf(n.id), r.inbox.value.map { it.id })
        assertTrue(device.file("inbox/${n.id}.json").isFile)
        assertEquals(tree, device.tree("notes"), "잠긴 동안 메모 저장소는 그대로")
        assertEquals(setOf(old.id, n.id), notes.pages.value.map { it.id }.toSet())

        // 웹이 저장해 다시 읽어도 목록에 남고, 이 메모만은 고칠 수 있다.
        device.lock.reread(); device.idle()
        assertEquals("받은 글", notes.page(n.id)?.title)
        assertFalse(notes.pageReadOnly(n.id))
        assertTrue(notes.pageReadOnly(old.id))
        assertTrue(notes.updatePage(n.copy(blocks = n.blocks.map { if (it.id == "k9") it else it.copy(text = "이어 쓴 글") })))
        assertFalse(notes.updatePage(old.copy(blocks = emptyList())))
        val blank = notes.createNote()
        assertTrue(notes.isBlankNote(blank.id))
        assertEquals(TrashItem.NOTHING, notes.deletePage(blank.id))
        // 쓴 글은 휴지통에 적을 수 없는 동안 지우지 않는다.
        assertNull(notes.deletePage(n.id))
        device.idle()
        assertFalse(device.file("inbox/${blank.id}.json").exists())

        unlockWeb()
        assertEquals(emptyList(), r.inbox.value)
        assertEquals(emptyList(), device.file("inbox").list()!!.toList())
        assertEquals("이어 쓴 글", ProjectFolder(device.file("notes")).readPages().first { it.id == n.id }.title)
        assertEquals("이어 쓴 글", notes.page(n.id)?.title)
        assertTrue(notes.updatePage(notes.page(n.id)!!.copy(favorite = true)))
        device.idle()
        assertEquals(SaveState.Saved, notes.saveState.value)
    }

    @Test
    fun inboxSurvivesRestart() {
        val r = device.start()
        lockWeb()
        val n = r.notes.also { runBlocking { it.awaitLoaded() } }.createNote("꺼지기 전에 받은 글")
        device.idle()
        device.write("inbox/media/${"a".repeat(64)}.webp", "그림")
        // 앱이 꺼졌다 켜지면 연결도 끊겨 있다.
        val next = Device(device.files).start()
        assertEquals(emptyList(), next.inbox.value)
        assertEquals("꺼지기 전에 받은 글", next.notes.also { runBlocking { it.awaitLoaded() } }.page(n.id)?.title)
        assertTrue(device.file("notes/media/${"a".repeat(64)}.webp").isFile)
        assertFalse(device.file("inbox/media").exists())
    }

    /** 옮긴 뒤 지우기 전에 꺼졌으면 메모 저장소 쪽이 더 새것이다. */
    @Test
    fun alreadyMovedNoteIsNotRolledBack() {
        val r = device.start()
        val n = r.notes.also { runBlocking { it.awaitLoaded() } }.createNote("새 글"); device.idle()
        device.write("inbox/${n.id}.json", device.file("notes/pages/note/${n.id}.json").readText().replace("새 글", "옛 글"))
        val next = Device(device.files).start()
        assertEquals("새 글", next.notes.also { runBlocking { it.awaitLoaded() } }.page(n.id)?.title)
        assertFalse(device.file("inbox/${n.id}.json").exists())
    }

    /** 메모 저장소는 이름표(project.json)만 깨져도 메모가 모두 열린다. */
    @Test
    fun notesSurviveBrokenLabel() {
        val n = device.start().notes.also { runBlocking { it.awaitLoaded() } }.createNote("메모"); device.idle()
        device.write("notes/project.json", "{\"id\":")
        val notes = device.start().notes; runBlocking { notes.awaitLoaded() }
        assertFalse(notes.broken)
        assertEquals("메모", notes.page(n.id)?.title)
        assertEquals("{\"id\":", File(device.files, "notes/.unread/project.json").readText())
    }

    /** 「기다리는 자리」에 남은 글이 더 새것이면(옮기는 순간 고친 것) 메모 저장소의 옛 글로 돌아가지 않는다. */
    @Test
    fun newerNoteInInboxWins() {
        val r = device.start()
        val n = r.notes.also { runBlocking { it.awaitLoaded() } }.createNote("옛 글"); device.idle()
        val saved = device.file("notes/pages/note/${n.id}.json").readText()
        device.write("inbox/${n.id}.json", saved.replace("옛 글", "이어 쓴 글").replace(Regex("\"updatedAt\":\\d+"), "\"updatedAt\":${n.updatedAt + 5}"))
        val next = Device(device.files).start()
        assertEquals("이어 쓴 글", next.notes.also { runBlocking { it.awaitLoaded() } }.page(n.id)?.title)
        assertTrue("이어 쓴 글" in device.file("notes/pages/note/${n.id}.json").readText())
        assertFalse(device.file("inbox/${n.id}.json").exists())
    }

    /** 옮기는 순간에도 계속 쓴 메모: 받아들인 마지막 글이 메모 저장소에 남는다. */
    @Test
    fun editingWhileNotesMoveLosesNothing() {
        val r = device.start()
        val notes = r.notes; runBlocking { notes.awaitLoaded() }
        repeat(25) { round ->
            lockWeb()
            val n = notes.createNote("처음 $round"); device.idle()
            device.lock.end(); device.lock.settle()
            var last = "처음 $round"
            for (i in 1..150) {
                val now = notes.page(n.id)!!
                val text = "글 $round-$i"
                if (notes.updatePage(now.copy(blocks = listOf(now.blocks[0].copy(text = text))))) last = text
            }
            device.idle()
            assertEquals(last, notes.page(n.id)?.title)
            assertEquals(emptyList(), r.inbox.value)
            assertEquals(last, ProjectFolder(device.file("notes")).readPages().first { it.id == n.id }.title)
        }
    }

    /** 이미 있는 프로젝트의 사본이 생기면 원래 id를 알린다 — 숨긴 프로젝트의 사본도 숨기게. */
    @Test
    fun importedCopyTellsWhereItCameFrom() {
        device.project050("prj_a")
        val r = device.start()
        val bytes = r.export("prj_a")
        val seen = mutableListOf<Pair<String, String>>()
        r.onRescued = { a, b -> seen += a to b; assertTrue(r.projects.value.none { it.id == b }, "목록에 보이기 전에") }
        val copy = runBlocking { r.commitImport(r.prepare(bytes)) }
        assertEquals(listOf("prj_a" to copy.id), seen)
        // 원래 것이 휴지통에 있어도 숨긴 것일 수 있다.
        runBlocking { r.delete("prj_a") }
        val other = runBlocking { r.commitImport(r.prepare(bytes)) }
        assertEquals("prj_a" to other.id, seen.last())
        // 같은 id로 그대로 들어오면 사본이 아니다.
        runBlocking { r.purge("prj_a") }
        assertEquals("prj_a", runBlocking { r.commitImport(r.prepare(bytes)) }.id)
        assertEquals(2, seen.size)
    }

    /** 저장하지 못한 글이 남은 채 내보내면 다 담았다고 하지 않는다. 나머지는 담긴다. */
    @Test
    fun exportTellsWhenSomethingIsNotSaved() {
        device.project050("prj_a")
        val r = device.start()
        val s = r.open("prj_a"); runBlocking { s.awaitLoaded() }
        device.write("projects/prj_a/pages/place", "막음")
        s.createPage("place", "등대섬"); device.idle()
        for (all in listOf(false, true)) {
            val out = ByteArrayOutputStream()
            assertFailsWith<java.io.IOException> { runBlocking { if (all) r.exportAll(emptySet()) { out } else r.exportCvlt("prj_a") { out } } }
            val names = ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z -> generateSequence { z.nextEntry?.name }.toList() }
            assertTrue(names.any { if (all) it.endsWith(".cvlt") else "pg_a" in it }, "$names")
        }
        device.file("projects/prj_a/pages/place").delete()
        assertEquals(CvltArchive.FORMAT_VERSION, version(r.export("prj_a")), "다시 써지면 그대로 내보낸다")
        assertEquals(SaveState.Saved, s.saveState.value)
    }

    /** 웹에서 고치는 동안 받은 메모도 「모두 내보내기」에 담긴다. */
    @Test
    fun exportAllHasNotesStillWaiting() {
        val r = device.start()
        val notes = r.notes; runBlocking { notes.awaitLoaded() }
        lockWeb()
        val n = notes.createNote("받은 글"); device.idle()
        val out = ByteArrayOutputStream()
        runBlocking { r.exportAll(emptySet()) { out } }
        val memo = ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z -> generateSequence { z.nextEntry }.first { it.name == "메모.cvlt" }; z.readBytes() }
        val names = ZipInputStream(ByteArrayInputStream(memo)).use { z -> generateSequence { z.nextEntry?.name }.toList() }
        assertTrue("pages/note/${n.id}.json" in names, "$names")
    }

    /** 옮겨진 메모를 「기다리는 자리」에 되돌려 놓지 않는다. */
    @Test
    fun inboxReplacesOnlyWhatItHolds() {
        val inbox = Inbox(device.file("inbox"))
        val a = WikiPage("note_a", "note", "하나"); inbox.put(a)
        assertTrue(inbox.replace(a.copy(title = "둘")))
        assertEquals("둘", inbox.pages.value.single().title)
        inbox.drop("note_a")
        assertFalse(inbox.replace(a))
        assertEquals(emptyList(), inbox.pages.value)
    }

    /** 옮길 자리에 읽지 못하는 파일이 있으면 비켜 두고 옮긴다. 이미 옮긴 것은 다시 쓰지 않는다. */
    @Test
    fun notesMovePastUnreadableFile() {
        val r = device.start(); r.notes.also { runBlocking { it.awaitLoaded() } }
        lockWeb()
        val n = r.notes.createNote("새 메모"); device.idle()
        val rel = "notes/pages/note/${n.id}"
        device.write("$rel.json", "{깨진 메모")
        unlockWeb()
        assertEquals("새 메모", ProjectFolder(device.file("notes")).readPages().single { it.id == n.id }.title)
        assertEquals("{깨진 메모", device.file("$rel~unread1.json").readText())
        assertEquals(emptyList(), r.inbox.value)
        assertEquals(1, r.notes.unread.value.size)

        val moved = device.file("$rel.json").readText()
        device.write("inbox/${n.id}.json", moved.replace("새 메모", "같은 때의 다른 글"))
        device.start()
        assertEquals(moved, device.file("$rel.json").readText(), "고친 때가 같으면 이미 옮긴 것")
        assertFalse(device.file("inbox/${n.id}.json").exists())
    }
}
