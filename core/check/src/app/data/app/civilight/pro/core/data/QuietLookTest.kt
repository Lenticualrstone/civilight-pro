package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.Portrait
import app.civilight.pro.core.check.runBlocking
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertNotNull
import app.civilight.pro.core.check.assertNull
import app.civilight.pro.core.check.assertTrue

/** 표지 하나, 최근 페이지 한 줄 때문에 프로젝트를 통째로 열지 않는다. */
class QuietLookTest {
    private val device = Device().apply { project050(); project050("prj_b") }
    private val png = "media/${"a".repeat(64)}.webp"
    private fun ProjectRepository.look(project: String, kind: String, id: String) = runBlocking { recentItem(project, RecentRef(kind, id, 1)) }

    @Test
    fun looksWithoutOpening() {
        device.write("projects/prj_a/$png", "그림")
        device.write("projects/prj_a/pages/character/pg_0.json", """{"id":"pg_0","kind":"character","title":"먼저 만든 사람"}""")
        device.write("projects/prj_a/pages/character/pg_z.json", """{"id":"pg_z","kind":"character","title":"보관","archived":true}""")
        device.write("projects/prj_a/pages/place/pg_x.json", """{"id":"pg_x","kind":"place","ti""")
        val before = device.tree("projects")
        val r = device.start()
        assertEquals("그림", r.imageFile("prj_a", png)!!.readText())
        assertNull(r.imageFile("prj_b", png)); assertNull(r.imageFile("prj_a", "media/../project.json")); assertNull(r.imageFile("..", png))
        val page = r.look("prj_a", "page", "pg_a")!!
        assertEquals(Triple("하늬", null, 1), Triple(page.page!!.title, page.chapter, page.nth))
        assertEquals(-1, r.look("prj_a", "page", "pg_f")!!.nth)
        val chapter = r.look("prj_a", "chapter", "ch_b")!!
        assertEquals(Triple("2장", null, 1), Triple(chapter.chapter!!.title, chapter.page, chapter.nth))
        // 없는 것 · 보관한 것 · 읽지 못하는 것은 줄에서 뺀다.
        for ((kind, id) in listOf("page" to "pg_z", "page" to "pg_x", "page" to "pg_none", "chapter" to "ch_none", "page" to "../x")) assertNull(r.look("prj_a", kind, id), id)
        assertNull(r.look("prj_none", "page", "pg_a"))
        device.idle()
        assertNull(r.opened("prj_a"), "저장소를 열지 않았다")
        assertEquals(before, device.tree("projects"))
        assertEquals(false, device.file("projects/prj_a/.unread").exists())
    }

    /** 이미 열었으면 화면 값이다: 막 고친 이름, 막 바꾼 표지, 막 지운 것. */
    @Test
    fun openStoreAnswersWithWhatIsShown() {
        val r = device.start()
        val s = r.open("prj_a"); runBlocking { s.awaitLoaded() }
        s.updatePage(s.page("pg_a")!!.copy(title = "하늬바람"))
        s.renameChapter("ch_b", "부두")
        assertEquals("하늬바람" to "부두", r.look("prj_a", "page", "pg_a")!!.page!!.title to r.look("prj_a", "chapter", "ch_b")!!.chapter!!.title)
        val path = runBlocking { s.saveImageBytes("새 표지".toByteArray()) }
        runBlocking { s.updateMeta { it.copy(cover = Portrait(image = path)) } }
        assertEquals("새 표지", r.imageFile("prj_a", r.projects.value.first { it.id == "prj_a" }.cover!!.image!!)!!.readText())
        assertNotNull(s.deletePage("pg_a"))
        assertNull(r.look("prj_a", "page", "pg_a"))
        s.setChapterArchived("ch_a", true)
        assertEquals(0, r.look("prj_a", "chapter", "ch_b")!!.nth, "보관한 장은 번호에서 뺀다")
    }

    /** 휴지통에 있거나 열 수 없는 프로젝트의 것은 이미 연 저장소가 있어도 줄에서 뺀다. 되살리면 다시 보인다. */
    @Test
    fun trashedAndBrokenProjectsAreNotShown() {
        device.write("projects/prj_b/project.json", "{깨짐")
        val r = device.start()
        assertNull(r.look("prj_b", "page", "pg_a"))
        runBlocking { r.open("prj_a").awaitLoaded() }
        assertNotNull(r.look("prj_a", "page", "pg_a"))
        runBlocking { r.delete("prj_a") }
        assertNull(r.look("prj_a", "page", "pg_a")); assertNull(r.look("prj_a", "chapter", "ch_a"))
        runBlocking { r.restore("prj_a") }
        assertNotNull(r.look("prj_a", "page", "pg_a"))
        // 서재를 다 읽기 전에 물어도 있는 것을 없다고 하지 않는다.
        assertNotNull(device.start(wait = false).look("prj_a", "page", "pg_a"))
    }

    /** 메모: 웹에서 고치는 동안 기기에만 둔 메모의 그림도. */
    @Test
    fun notesToo() {
        device.write("notes/$png", "메모 그림")
        val r = device.start()
        assertEquals("메모 그림", r.imageFile(ProjectRepository.NOTES_ID, png)!!.readText())
        runBlocking { r.notes.awaitLoaded() }
        device.lock.begin(WebEditor("Chrome")); device.lock.settle(); device.idle()
        val path = runBlocking { r.notes.saveImageBytes("임시".toByteArray()) }
        r.notes.createNote("새 메모", listOf(PageBlock("k", PageBlock.Image, image = path)))
        assertEquals("임시", r.imageFile(ProjectRepository.NOTES_ID, path)!!.readText())
    }

    /** 찾은 인물의 색 차례는 저장소를 열었을 때와 같다. */
    @Test
    fun searchTellsWhichPersonItIs() {
        device.write("projects/prj_a/pages/character/pg_0.json", """{"id":"pg_0","kind":"character","title":"먼저 만든 사람"}""")
        val r = device.start()
        fun nth(q: String) = runBlocking { r.searchAll(q, setOf("prj_b")) }.single().hits.map { it.id to it.nth }
        val closed = nth("하늬") + nth("등불조합") + nth("켜 줘")
        assertEquals(listOf("pg_a" to 1), nth("하늬").take(1))
        assertTrue(("pg_f" to -1) in closed && ("b_2" to 1) in closed, "$closed")
        runBlocking { r.open("prj_a").awaitLoaded() }
        assertEquals(closed, nth("하늬") + nth("등불조합") + nth("켜 줘"))
    }
}
