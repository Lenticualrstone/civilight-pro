package app.civilight.pro.core.data

import app.civilight.pro.core.model.BlockType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionStoreTest {
    private val device = Device()
    private fun open() = SessionStore(device.files, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    private fun SessionStore.save() = runBlocking { flush() }

    @Test
    fun everythingSurvivesRestart() {
        val s = open()
        assertNull(s.place); assertNull(s.draft("ch_a")); assertEquals(emptyList(), s.recent("prj_a"))
        val draft = Draft("쓰다 만\n글 ", BlockType.Scene, "pg_a", "b_2", "b_1", 3)
        s.place = """[["home"],["prj_a","ch_a"]]"""
        s.setDraft("ch_a", draft)
        s.setDraft("ch_a+new", Draft("", speaker = "pg_a"))
        s.setScroll("wiki:prj_a", ScrollMark("pg_f", -40))
        s.setMapView("prj_a", MapView(1.5f, -2f, .75f))
        s.setMapView("prj_a", MapView(Float.NaN, 0f, 1f))
        s.touchRecent("prj_a", "page", "pg_a"); s.touchRecent("prj_a", "chapter", "ch_a"); s.touchRecent("prj_a", "page", "pg_a")
        s.save()

        val t = open()
        assertEquals(s.place, t.place)
        assertEquals(draft, t.draft("ch_a"))
        assertEquals(Draft("", speaker = "pg_a"), t.draft("ch_a+new"), "글이 비어도 고른 화자는 남는다")
        assertEquals(ScrollMark("pg_f", -40), t.scroll("wiki:prj_a"))
        assertEquals(MapView(1.5f, -2f, .75f), t.mapView("prj_a"))
        assertEquals(listOf("page" to "pg_a", "chapter" to "ch_a"), t.recent("prj_a").map { it.kind to it.id })

        t.setDraft("ch_a", null); t.setScroll("wiki:prj_a", null); t.setMapView("prj_a", null); t.place = null
        t.save()
        val u = open()
        assertNull(u.draft("ch_a")); assertNull(u.scroll("wiki:prj_a")); assertNull(u.mapView("prj_a")); assertNull(u.place)
        assertEquals(Draft("", speaker = "pg_a"), u.draft("ch_a+new"))
    }

    /** 부르지 않아도 곧 저절로 쓰이고, 이어서 친 글자는 한 번에 모인다. */
    @Test
    fun savesByItselfSoon() = runBlocking {
        val s = open()
        repeat(50) { s.setDraft("notes", Draft("글".repeat(it + 1))) }
        assertFalse(device.file("session.json").exists())
        withTimeout(5_000) { while (open().draft("notes")?.text != "글".repeat(50)) delay(20) }
    }

    @Test
    fun recentsAndScrollsAreBounded() {
        val s = open()
        repeat(20) { s.touchRecent("prj_a", "page", "pg_$it") }
        assertEquals((19 downTo 8).map { "pg_$it" }, s.recent("prj_a").map { it.id })
        s.touchRecent("prj_b", "page", "pg_b")
        s.clearRecent("prj_b"); s.clearRecent("prj_없음")
        assertEquals(emptyList(), s.recent("prj_b"), "지운 뒤에는 비어 있다")
        assertEquals(12, s.recent("prj_a").size, "다른 프로젝트의 것은 그대로")
        repeat(500) { s.setScroll("ch_$it", ScrollMark("b")) }
        s.save()
        val t = open()
        assertEquals(emptyList(), t.recent("prj_b"))
        assertNull(t.scroll("ch_0")); assertEquals(ScrollMark("b"), t.scroll("ch_499"))
    }

    /** 하나가 깨져도 나머지는 산다. 통째로 깨졌으면 원본을 남긴다. */
    @Test
    fun brokenPartsDoNotTakeDraftsAway() {
        device.write("session.json", """{"place":3,"later":1,"drafts":{"ch_a":{"text":"산 글","type":"whisper","mood":1},"ch_b":[1]},"scrolls":7,"maps":{"prj_a":{"x":"?"}}}""")
        val s = open()
        assertEquals(Draft("산 글"), s.draft("ch_a"), "모르는 종류는 비운다")
        assertNull(s.draft("ch_b")); assertNull(s.mapView("prj_a"))

        val torn = """{"drafts":{"ch_a":{"text":"찢어진"""
        device.write("session.json", torn)
        val t = open()
        assertNull(t.draft("ch_a"))
        t.setDraft("ch_b", Draft("새 글")); t.save()
        assertEquals(torn, device.file("session.json.unread").readText())
        assertEquals("새 글", open().draft("ch_b")?.text)
    }

    @Test
    fun failedWriteIsTriedAgain() {
        // 같은 이름의 (비지 않은) 폴더가 있어 쓸 수 없다.
        device.write("session.json/x", "")
        val s = open()
        s.setDraft("ch_a", Draft("남을 글")); s.save()
        assertEquals("남을 글", s.draft("ch_a")?.text)
        device.file("session.json").deleteRecursively()
        s.save()
        assertEquals("남을 글", open().draft("ch_a")?.text)
    }

    @Test
    fun tidyDropsOnlyWhatIsGoneFromDevice() {
        device.project050()
        device.project050("prj_t")
        device.write("projects/prj_x/project.json", "{깨짐")
        device.write("projects/prj_x/scenarios/ch_x/blocks.jsonl", "")
        val r = device.start()
        val store = r.open("prj_a").also { s -> runBlocking { s.awaitLoaded() } }
        store.deleteChapter("ch_a"); store.deletePage("pg_a"); device.idle()
        runBlocking { r.delete("prj_t") }
        val kept = listOf("notes", "ch_a", "ch_a+new", "ch_b", "ch_x", "pg_a", "아무 열쇠", "my-ch_z")
        val s = open()
        (kept + listOf("ch_gone", "ch_gone+new", "pg_gone")).forEach { s.setDraft(it, Draft(it)) }
        listOf("wiki:prj_a", "wiki:prj_t", "wiki-sort:prj_a:character", "wiki-sort:prj_gone:character").forEach { s.setScroll(it, ScrollMark("a")) }
        listOf("prj_a", "prj_t", "prj_x", "prj_gone").forEach { s.setMapView(it, MapView(0f, 0f, 1f)); s.touchRecent(it, "page", "pg_a") }
        s.save()

        val t = open()
        t.setDraft("ch_new", Draft("막 만든 장"))
        t.setDraft("ch_gone+new", Draft("켠 뒤에 바뀐 것"))
        runBlocking { t.tidy(device.start()); t.flush() }
        for (now in listOf(t, open())) {
            assertEquals(kept, kept.filter { now.draft(it) != null })
            assertNull(now.draft("ch_gone")); assertNull(now.draft("pg_gone"))
            assertEquals("막 만든 장", now.draft("ch_new")?.text); assertEquals("켠 뒤에 바뀐 것", now.draft("ch_gone+new")?.text)
            assertTrue(listOf("wiki:prj_a", "wiki:prj_t", "wiki-sort:prj_a:character").all { now.scroll(it) != null })
            assertNull(now.scroll("wiki-sort:prj_gone:character"))
            assertEquals(listOf(true, true, true, false), listOf("prj_a", "prj_t", "prj_x", "prj_gone").map { now.mapView(it) != null && now.recent(it).isNotEmpty() })
        }
        // 영구 삭제한 뒤에는 치운다.
        runBlocking { r.purge("prj_t"); open().run { tidy(device.start()); flush() } }
        assertNull(open().mapView("prj_t")); assertTrue(open().mapView("prj_a") != null)
    }

    /** 휴지통 항목 하나라도 읽지 못하면(깨졌거나 더 새 형식) 그것이 어느 장인지 모른다 — 아무것도 치우지 않는다. */
    @Test
    fun unreadableTrashStopsTidying() {
        device.project050()
        val s = open()
        s.setDraft("ch_lost", Draft("휴지통에 있을지 모르는 장의 글")); s.setMapView("prj_gone", MapView(0f, 0f, 1f)); s.save()
        device.write("projects/prj_a/trash/tr_torn.json", """{"id":"tr_torn","kind":"chapter"""")
        fun after() = open().also { t -> runBlocking { t.tidy(device.start()); t.flush() } }
        assertTrue(after().run { draft("ch_lost") != null && mapView("prj_gone") != null })
        device.file("projects/prj_a/trash/tr_torn.json").delete()
        device.lock.begin(WebEditor("Chrome · macOS")); device.lock.settle(); device.idle()
        assertTrue(after().draft("ch_lost") != null, "웹에서 고치는 동안에는 치우지 않는다")
        device.lock.end(); device.lock.settle(); device.idle()
        assertTrue(after().run { draft("ch_lost") == null && mapView("prj_gone") == null })
    }

    /** 프로젝트 폴더가 통째로 안 보이면 지운 것인지 읽지 못한 것인지 알 수 없다 — 쓰던 글을 남긴다. */
    @Test
    fun missingProjectsFolderErasesNothing() {
        val r = device.start()
        val s = open()
        s.setDraft("ch_a", Draft("글")); s.save()
        device.file("projects").deleteRecursively()
        val t = open()
        runBlocking { t.tidy(r) }
        assertEquals("글", t.draft("ch_a")?.text)
    }
}
