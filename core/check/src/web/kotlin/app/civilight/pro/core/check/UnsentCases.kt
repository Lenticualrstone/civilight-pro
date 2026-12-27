package app.civilight.pro.core.check

import app.civilight.pro.core.data.Draft
import app.civilight.pro.core.data.SessionStore
import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.jvm.MemoryDisk
import app.civilight.pro.core.jvm.readBytes
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.web.Drafts
import app.civilight.pro.web.Unsent
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.random.Random

/** 웹 앱의 「닿지 않은 글」 셈(`web/src/unsent`): 휴대폰과 끊긴 사이에 생기는 일들. */
internal val UnsentCases: List<Case> = listOf(
    Case("끊김: 휴대폰이 그대로면 웹의 것을 보낸다") {
        val l = Link("a", "b")
        l.webWrites("a", "b", "웹")
        l.cut(applied = 0, heard = 0)
        assertEquals(2, l.unsent.size)
        l.join()
        assertEquals(listOf("a", "b", "웹"), l.phoneText())
        assertEquals(0, l.unsent.size)
        assertEquals(emptyList(), l.copies)
    },
    Case("끊김: 휴대폰이 받았지만 답을 못 들은 것은 다시 보내지 않는다") {
        val l = Link("a")
        l.webWrites("a", "웹")
        l.cut(applied = 2, heard = 0)
        assertEquals(emptyMap(), l.join())
        assertEquals(listOf("a", "웹"), l.phoneText())
    },
    Case("끊김: 여러 번 고친 것 가운데 앞의 것만 닿았어도 휴대폰이 고친 것으로 보지 않는다") {
        val l = Link("a")
        l.webWrites("가")
        l.webWrites("가나")
        l.webWrites("가나다")
        l.cut(applied = 2, heard = 0)
        l.join()
        assertEquals(listOf("가나다"), l.phoneText())
        assertEquals(emptyList(), l.copies)
    },
    Case("끊김: 양쪽이 이어 쓴 글은 한 장에 모두 남는다") {
        val l = Link("a", "b")
        l.webWrites("a", "b", "웹")
        l.cut(0, 0)
        l.phoneWrites("a", "b", "휴대폰")
        l.join()
        assertEquals(listOf("a", "b", "웹", "휴대폰"), l.phoneText())
        assertEquals(emptyList(), l.copies)
    },
    Case("끊김: 같은 글을 양쪽이 고쳤으면 휴대폰의 것은 그대로, 웹의 것은 새 장으로") {
        val l = Link("a", "b")
        l.webEdits(0, "웹이 고침")
        l.cut(0, 0)
        l.phoneEdits(0, "휴대폰이 고침")
        l.join()
        assertEquals(listOf("휴대폰이 고침", "b"), l.phoneText())
        assertEquals(listOf("첫 장 (웹)"), l.copies)
        val folder = l.open()
        val copy = folder.readChapters().single { it.title == "첫 장 (웹)" }
        assertEquals(1, copy.index)
        assertEquals(listOf("웹이 고침", "b"), folder.readBlocks(copy).map { it.text })
        assertTrue(folder.readBlocks(copy).none { b -> folder.readBlocks(folder.readChapters().first { it.id == "ch_1" }).any { it.id == b.id } }, "블록 이름이 겹치지 않을 것")
        assertEquals(0, folder.unreadOriginals().size)
    },
    Case("끊김: 휴대폰에서 지운 장을 웹에서 고쳤으면 새 장으로 살린다") {
        val l = Link("a")
        l.webWrites("a", "웹")
        l.cut(0, 0)
        l.phone.keys.removeAll { "/scenarios/ch_1/" in it }
        l.join()
        assertEquals(listOf("a", "웹"), l.open().let { f -> f.readBlocks(f.readChapters().single()).map { it.text } })
    },
    Case("끊김: 웹에서 지운 장을 휴대폰에서 고쳤으면 지우지 않는다") {
        val l = Link("a")
        l.put(l.text, null); l.put(l.info, null)
        l.cut(0, 0)
        l.phoneWrites("a", "휴대폰")
        assertEquals(emptyMap(), l.join())
        assertEquals(listOf("a", "휴대폰"), l.phoneText())
    },
    Case("끊김: 양쪽이 그대로 둔 장을 웹에서 지운 것은 지워진다") {
        val l = Link("a")
        l.put(l.text, null); l.put(l.info, null)
        l.cut(0, 0)
        l.join()
        assertTrue(l.phone.keys.none { "/scenarios/" in it })
    },
    Case("끊김: 숨긴 프로젝트의 글은 보일 때까지 쥔다") {
        val l = Link("a")
        l.webWrites("a", "숨긴 글")
        l.cut(0, 0)
        val hidden = LinkedHashMap(l.phone)
        l.phone.clear()
        assertEquals(emptyMap(), l.join())
        assertEquals(2, l.unsent.size)
        // 다시 끊겼다 이어져도
        l.cut(0, 0); l.join()
        assertEquals(2, l.unsent.size)
        l.phone.putAll(hidden)
        l.join(whole = false)
        assertEquals(0, l.unsent.size)
        assertEquals(listOf("a", "숨긴 글"), l.phoneText())
    },
    Case("끊김: 잠겨서 거절된 것도 쥐었다가 보낸다. 그 뒤에 고친 것이 있으면 그것만") {
        val l = Link("a")
        l.webWrites("a", "하나")
        l.refuseAll()
        assertEquals(2, l.unsent.size)
        l.webWrites("a", "하나", "둘")
        assertEquals(0, l.unsent.size)
        l.refuseAll()
        l.join(whole = false)
        assertEquals(listOf("a", "하나", "둘"), l.phoneText())
    },
    Case("끊김: 숨긴 프로젝트를 잠근 뒤 휴대폰에서도 고쳤으면, 다시 열 때 합친다") {
        val l = Link("a")
        l.webWrites("a", "웹")
        l.unsent.close(listOf("prj_1"))
        l.refuseAll()
        l.unsent.close(listOf("prj_1"))
        l.phoneWrites("a", "휴대폰")
        l.join(whole = false)
        assertEquals(listOf("a", "웹", "휴대폰"), l.phoneText())
        assertEquals(emptyList(), l.copies)
    },
    Case("끊김: 숨긴 프로젝트만 더 받을 때 다른 것은 건드리지 않는다") {
        val l = Link("a")
        val note = "notes/pages/note/pg_n.json"
        l.phone[note] = "{\"id\":\"pg_n\",\"title\":\"메모\"}".encodeToByteArray()
        l.join()
        l.put(note, "{\"id\":\"pg_n\",\"title\":\"고친 메모\"}")
        l.refuseAll()
        val m = l.unsent.meet(mapOf("projects/prj_2/project.json" to "{}".encodeToByteArray()), whole = false)
        assertEquals(emptyList(), m.send)
        assertEquals(setOf(note), l.unsent.paths)
    },
    Case("끊김: 다른 휴대폰에는 남의 프로젝트를 보내지 않는다") {
        val l = Link("a")
        l.webWrites("a", "웹")
        l.cut(0, 0)
        l.phone.clear()
        l.phone["projects/prj_other/project.json"] = "{}".encodeToByteArray()
        assertEquals(emptyMap(), l.join())
        assertEquals(1, l.phone.size)
    },
    Case("끊김: 끊긴 사이 웹에서 만든 프로젝트는 통째로 간다") {
        val l = Link("a")
        l.put("projects/prj_new/project.json", "{\"id\":\"prj_new\"}")
        l.put("projects/prj_new/scenarios/ch_9/scenario.json", "{\"id\":\"ch_9\",\"title\":\"1장\"}")
        l.cut(0, 0)
        l.join()
        assertEquals(2, l.phone.keys.count { it.startsWith("projects/prj_new/") })
    },
    Case("끊김: 휴대폰에서 손댄 프로젝트를 웹에서 지운 것은 지우지 않는다") {
        val l = Link("a")
        l.phone.keys.toList().forEach { l.put(it, null) }
        l.cut(0, 0)
        l.phoneWrites("a", "휴대폰")
        assertEquals(emptyMap(), l.join())
        assertEquals(3, l.phone.size)
    },
    Case("끊김: 프로젝트 정보는 칸끼리 합친다") {
        val l = Link("a")
        l.put(l.meta, project("새 이름", 5, favorite = false, "인물", "웹 종류"))
        l.cut(0, 0)
        l.phone[l.meta] = project("유리등", 9, favorite = true, "인물", "휴대폰 종류").encodeToByteArray()
        l.join()
        val o = Json.parseToJsonElement(l.phone.getValue(l.meta).decodeToString()).jsonObject
        assertEquals("새 이름", o.getValue("title").jsonPrimitive.content)
        assertEquals("9", o.getValue("updatedAt").jsonPrimitive.content)
        assertEquals("true", o.getValue("favorite").jsonPrimitive.content)
        assertEquals(listOf("인물", "웹 종류", "휴대폰 종류"), (o.getValue("categories") as JsonArray).map { it.jsonObject.getValue("name").jsonPrimitive.content })
    },
    Case("끊김: 즐겨찾기의 차례와 이 앱이 모르는 칸은 웹에서 고치고 합쳐도 그대로다") {
        val l = Link("a")
        fun json(at: ByteArray) = Json.parseToJsonElement(at.decodeToString()).jsonObject
        val later = JsonObject(json(l.phone.getValue(l.meta)) + mapOf(
            "starOrder" to JsonArray(listOf("pg_2", "pg_1").map(::JsonPrimitive)),
            "later" to buildJsonObject { put("deep", "뒤의 앱이 더한 칸") },
        ))
        l.phone[l.meta] = later.toString().encodeToByteArray()
        l.join()
        // 웹의 앱이 읽고 이름만 바꿔 다시 적는다(앱의 저장 코드 그대로).
        val disk = MemoryDisk("meta", mapOf("project.json" to l.webFiles.getValue(l.meta)))
        val f = ProjectFolder(disk.root)
        val meta = f.readProject()
        assertEquals(listOf("pg_2", "pg_1"), meta.starOrder)
        f.writeProject(meta.copy(title = "웹의 이름"))
        val written = disk.snapshot().getValue("project.json")
        assertEquals(later["later"], json(written)["later"])
        assertEquals(later["starOrder"], json(written)["starOrder"])
        l.put(l.meta, written)
        l.cut(0, 0)
        // 끊긴 사이 휴대폰에서도 고쳤다: 합친 것에도 남는다.
        l.phone[l.meta] = JsonObject(later + ("favorite" to JsonPrimitive(true))).toString().encodeToByteArray()
        l.join()
        val merged = json(l.phone.getValue(l.meta))
        assertEquals("웹의 이름", merged.getValue("title").jsonPrimitive.content)
        assertEquals(JsonPrimitive(true), merged["favorite"])
        for (k in listOf("later", "starOrder")) assertEquals(later[k], merged[k], k)
        // 휴대폰만 차례를 바꿨으면 휴대폰의 차례.
        val l2 = Link("a")
        l2.phone[l2.meta] = later.toString().encodeToByteArray(); l2.join()
        l2.put(l2.meta, JsonObject(later + ("title" to JsonPrimitive("웹의 이름"))).toString())
        l2.cut(0, 0)
        l2.phone[l2.meta] = JsonObject(later + ("starOrder" to JsonArray(listOf("pg_1", "pg_2").map(::JsonPrimitive)))).toString().encodeToByteArray()
        l2.join()
        assertEquals(JsonArray(listOf("pg_1", "pg_2").map(::JsonPrimitive)), json(l2.phone.getValue(l2.meta))["starOrder"])
    },
    Case("끊김: 페이지는 칸끼리 합치고, 같은 글이 부딪치면 새 페이지로") {
        fun page(title: String, body: String, tag: String? = null) = buildJsonObject {
            put("id", "pg_1"); put("title", title)
            put("blocks", JsonArray(listOf(JsonObject(mapOf("id" to JsonPrimitive("k_1"), "text" to JsonPrimitive(body))))))
            put("tags", JsonArray(listOfNotNull(tag).map(::JsonPrimitive)))
        }.toString()
        for (clash in listOf(false, true)) {
            val l = Link("a")
            val path = "projects/prj_1/pages/character/pg_1.json"
            l.phone[path] = page("하늬", "처음").encodeToByteArray()
            l.join()
            l.put(path, page("하늬", "웹의 글"))
            l.cut(0, 0)
            l.phone[path] = page("하늬", if (clash) "휴대폰의 글" else "처음", "주인공").encodeToByteArray()
            l.join()
            val kept = l.phone.getValue(path).decodeToString()
            assertTrue("주인공" in kept)
            assertTrue((if (clash) "휴대폰의 글" else "웹의 글") in kept)
            assertEquals(if (clash) listOf("하늬 (웹)") else emptyList(), l.copies)
            assertEquals(if (clash) 1 else 0, l.phone.count { (p, b) -> p != path && "웹의 글" in b.decodeToString() })
        }
    },
    Case("끊김: 읽지 못하는 줄이 있는 장도 잃지 않는다") {
        val l = Link("a")
        l.put(l.text, l.webFiles.getValue(l.text).decodeToString() + "{깨진 줄\n")
        l.cut(0, 0)
        l.phoneWrites("a", "휴대폰")
        l.join()
        assertEquals(listOf("a", "휴대폰"), l.phoneText())
        assertEquals(1, l.phone.values.count { "{깨진 줄" in it.decodeToString() })
    },
    Case("쓰던 글: 앱이 적은 session.json에서 넣지 않은 새 글만 알아본다") {
        suspend fun seen(vararg drafts: Pair<String, Draft>) = Drafts().any(session(*drafts))
        assertTrue(seen("ch_1" to Draft("쓰다 만 글")))
        assertTrue(seen("ch_1" to Draft("고치던 것", editing = "b_1"), "ch_1+new" to Draft("새 글")))
        assertFalse(seen("ch_1" to Draft("고치던 것", editing = "b_1")))
        assertFalse(seen("ch_1" to Draft(" \n", speaker = "pg_1")))
        assertFalse(seen())
        assertFalse(Drafts().any(null))
    },
    Case("쓰던 글: 숨긴 장의 것은 창이 맡았다가 장이 다시 보일 때 돌려준다") {
        val open = setOf("projects/prj_1/scenarios/ch_1/scenario.json")
        val all = open + "projects/prj_h/scenarios/ch_h/scenario.json"
        val d = Drafts()
        val shut = d.carry(session("ch_1" to Draft("보이는 글"), "ch_h+new" to Draft("숨긴 글"), "notes" to Draft("메모"), "wiki:pg_h" to Draft("숨긴 페이지")), open)
        assertEquals("메모", store(shut).draft("notes")?.text)
        assertNull(store(shut).draft("wiki:pg_h"))
        assertEquals("보이는 글", store(shut).draft("ch_1")?.text)
        assertNull(store(shut).draft("ch_h+new"))
        assertTrue(d.any(null), "맡은 글도 있다고 할 것")
        val again = store(d.carry(shut, all))
        assertEquals("숨긴 글", again.draft("ch_h+new")?.text)
        assertEquals("보이는 글", again.draft("ch_1")?.text)
        assertNull(again.draft("wiki:pg_h"), "그 페이지는 아직 보이지 않는다")
        d.forget()
        assertFalse(d.any(null))
        // 앞의 앱이 남긴 것이 없어도(연결하는 중에 끊김) 맡은 것은 나온다.
        d.carry(session("ch_h" to Draft("숨긴 글")), open)
        assertEquals("숨긴 글", store(d.carry(null, all)).draft("ch_h")?.text)
        d.carry(session("ch_h" to Draft("숨긴 글")), open)
        d.forget()
        assertNull(d.carry(null, all))
    },
    Case("쓰던 글: 있던 글을 고치던 상태는 넘기지 않고, 옆에 둔 새 글은 제자리로") {
        val paths = setOf("projects/prj_1/scenarios/ch_1/scenario.json")
        val s = store(Drafts().carry(session("ch_1" to Draft("고치던 글", editing = "b_1"), "ch_1+new" to Draft("옆에 둔 글")), paths))
        assertEquals(Draft("옆에 둔 글"), s.draft("ch_1"))
        assertNull(s.draft("ch_1+new"))
        assertNull(store(Drafts().carry(session("ch_1" to Draft("고치던 글", editing = "b_1")), paths)).draft("ch_1"))
    },
    Case("끊김: 휴대폰이 받을 수 없는 것은 쥐지 않는다") {
        val u = Unsent()
        u.sent(1, "projects/.x", null)
        u.rejected(1)
        u.lost()
        assertEquals(0, u.size)
    },
    Case("옮긴 블록: 다시 보낼 때 받는 장이 앞 장보다 먼저 간다") {
        // 앞 장을 먼저 고치다가 옮긴 것 · 옮긴 뒤 받는 장을 다시 고친 것 · 장의 정보만 뒤늦게 바뀐 것.
        val ways: List<Link.() -> Unit> = listOf(
            { webChapter("ch_1", listOf("b_1", "b_2")); webMoves("b_2", "ch_1", "ch_2") },
            { webMoves("b_2", "ch_1", "ch_2"); webChapter("ch_2", idsIn(webFiles, "ch_2") + "b_new") },
            { webMoves("b_2", "ch_1", "ch_2"); put(infoOf("ch_2"), webFiles.getValue(infoOf("ch_2")).decodeToString() + " ") },
            { webMoves("b_2", "ch_1", "ch_2"); webMoves("b_2", "ch_2", "ch_3") },
        )
        for ((i, way) in ways.withIndex()) {
            val l = shelf()
            l.way(); l.cut(0, 0)
            val order = l.begin().map { it.first }
            val to = l.textOf(if (i == 3) "ch_3" else "ch_2")
            assertTrue(order.indexOf(to) in 0 until order.indexOf(l.textOf("ch_1")), "$i: $order")
        }
    },
    Case("옮긴 블록: 정리한 것을 보내다 어디에서 다시 끊겨도 휴대폰의 어느 장에든 있다") {
        val ways: List<Link.() -> Unit> = listOf(
            { webMoves("b_2", "ch_1", "ch_2") },
            // 두 장이 서로 주고받음 · 셋이 돌려 받음
            { webMoves("b_2", "ch_1", "ch_2"); webMoves("c_1", "ch_2", "ch_1") },
            { webMoves("b_2", "ch_1", "ch_2"); webMoves("c_1", "ch_2", "ch_3"); webMoves("d_1", "ch_3", "ch_1") },
            // 옮긴 뒤 앞 장을 지움
            { webMoves("b_1", "ch_1", "ch_2"); webMoves("b_2", "ch_1", "ch_2"); put(textOf("ch_1"), null); put(infoOf("ch_1"), null) },
        )
        val all = setOf("b_1", "b_2", "c_1", "c_2", "d_1")
        for ((i, way) in ways.withIndex()) for (phoneToo in listOf(false, true)) {
            var step = 0
            while (true) {
                val l = shelf()
                l.way(); l.cut(0, 0)
                // 끊긴 사이 휴대폰에서도 받는 장에 이어 썼다: 합쳐서 보내는 때.
                if (phoneToo) l.chapter(l.phone, "ch_2", listOf("c_1", "c_2", "p_1"))
                val want = if (phoneToo) all + "p_1" else all
                val steps = l.begin().size
                val wanted = listOf("ch_1", "ch_2", "ch_3").associateWith { l.idsIn(l.webFiles, it).toSet() }
                for (n in 0..step) { l.cutAfter(n); assertTrue(l.onPhone().containsAll(want), "$i · $n: ${want - l.onPhone()} 없음") }
                l.cut(step, if (step % 2 == 0) step else 0)
                assertTrue(l.onPhone().containsAll(want), "$i · $step 뒤 끊김")
                l.join()
                assertEquals(0, l.unsent.size)
                assertEquals(emptyList(), l.copies, "$i · $step")
                for ((ch, ids) in wanted) assertEquals(ids, l.idsIn(l.phone, ch).toSet(), "$i · $step · $ch")
                if (++step > steps) break
            }
        }
    },
    Case("옮긴 블록: 휴지통에 넣은 글은 원고에서 빠지기 전에, 휴지통에서 지우는 것은 맨 뒤에 간다") {
        val l = shelf()
        val a = "projects/prj_1/trash/tr_a.json"
        val b = "projects/prj_1/trash/tr_b.json"
        l.phone[b] = "{\"id\":\"tr_b\"}".encodeToByteArray(); l.join()
        l.webChapter("ch_1", listOf("b_1"))
        l.put(b, null)
        l.webChapter("ch_2", listOf("c_1", "c_2", "back"))
        l.put(a, "{\"id\":\"tr_a\"}")
        l.cut(0, 0)
        val order = l.begin().map { it.first }
        assertEquals(a, order.first()); assertEquals(b, order.last())
    },
    Case("옮긴 블록: 휴대폰이 적지 못한 것을 다시 보낼 때도 받는 장이 먼저") {
        val l = shelf()
        l.webMoves("b_2", "ch_1", "ch_2")
        l.webChapter("ch_2", l.idsIn(l.webFiles, "ch_2") + "b_new")
        l.refuseAll()
        val order = l.unsent.again(l.unsent.paths.toSet()).map { it.first }
        assertEquals(listOf(l.textOf("ch_2"), l.infoOf("ch_2"), l.textOf("ch_1"), l.infoOf("ch_1")), order)
    },
    Case("끊김: 아무 때나 끊기고 이어져도 어느 쪽의 새 글도 사라지지 않는다") {
        repeat(3_000) { seed -> storm(Random(seed), seed) }
    },
)

/** 장 셋이 휴대폰에 있고 웹도 그것을 받은 때. */
private fun shelf(): Link = Link("처음").apply {
    chapter(phone, "ch_1", listOf("b_1", "b_2")); chapter(phone, "ch_2", listOf("c_1", "c_2")); chapter(phone, "ch_3", listOf("d_1"))
    join()
}

/** 앱의 [SessionStore]가 적은 그대로의 `session.json`. */
private suspend fun session(vararg drafts: Pair<String, Draft>): ByteArray {
    val disk = MemoryDisk("session")
    val s = SessionStore(disk.root, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    drafts.forEach { (k, d) -> s.setDraft(k, d) }
    s.flush()
    return File(disk.root, "session.json").let { if (it.isFile) it.readBytes() else "{}".encodeToByteArray() }
}
private fun store(json: ByteArray?): SessionStore =
    SessionStore(MemoryDisk("session", listOfNotNull(json?.let { "session.json" to it }).toMap()).root, CoroutineScope(SupervisorJob() + Dispatchers.Default))

/** 셈과 가짜 휴대폰. 파일은 앱이 쓰는 그대로([ProjectFolder]) 만든다. */
private class Link(vararg first: String) {
    val meta = "projects/prj_1/project.json"
    val info = "projects/prj_1/scenarios/ch_1/scenario.json"
    val text = "projects/prj_1/scenarios/ch_1/blocks.jsonl"
    val unsent = Unsent()
    val phone = LinkedHashMap<String, ByteArray>()
    val webFiles = LinkedHashMap<String, ByteArray>()
    var copies: List<String> = emptyList()
    private val wire = ArrayList<Triple<Int, String, ByteArray?>>()
    private var seq = 0
    private var clock = 10L

    init {
        phone[meta] = project("유리등", 1, favorite = false, "인물").encodeToByteArray()
        write(phone, first.mapIndexed { i, t -> Line("b_$i", t) })
        join()
    }

    data class Line(val id: String, val text: String)

    fun lines(of: Map<String, ByteArray>): List<Line> = open(of).let { f -> f.readChapters().firstOrNull { it.id == "ch_1" }?.let(f::readBlocks).orEmpty().map { Line(it.id, it.text) } }
    fun phoneText(): List<String> = lines(phone).map { it.text }
    fun open(files: Map<String, ByteArray> = phone): ProjectFolder {
        val disk = MemoryDisk("unsent", files.filterKeys { it.startsWith("projects/prj_1/") }.mapKeys { it.key.removePrefix("projects/prj_1/") })
        return ProjectFolder(disk.root)
    }

    /** 앱이 저장하듯 장의 글과 정보를 쓴다. */
    fun write(to: MutableMap<String, ByteArray>, list: List<Line>, emit: (String, ByteArray) -> Unit = { p, b -> to[p] = b }) {
        val disk = MemoryDisk("draft")
        val f = ProjectFolder(disk.root)
        val title = to[info]?.let { Json.parseToJsonElement(it.decodeToString()).jsonObject.getValue("title").jsonPrimitive.content } ?: "첫 장"
        f.writeBlocks("ch_1", list.map { Block(it.id, BlockType.Direction, null, it.text, 1) })
        f.writeChapter(Chapter("ch_1", title, list.map { it.id }, updatedAt = clock++))
        for (p in listOf(text, info)) emit(p, disk.snapshot().getValue(p.removePrefix("projects/prj_1/")))
        disk.eject()
    }

    private fun grown(from: Map<String, ByteArray>, side: String, texts: List<String>): List<Line> {
        val old = lines(from)
        return texts.mapIndexed { i, t -> Line(old.getOrNull(i)?.id ?: "b_$side$i", t) }
    }
    fun webWrites(vararg texts: String) = webHas(grown(webFiles, "w", texts.toList()))
    fun phoneWrites(vararg texts: String) = write(phone, grown(phone, "p", texts.toList()))
    fun webEdits(at: Int, t: String) = webHas(lines(webFiles).mapIndexed { i, l -> if (i == at) l.copy(text = t) else l })
    fun phoneEdits(at: Int, t: String) = write(phone, lines(phone).mapIndexed { i, l -> if (i == at) l.copy(text = t) else l })
    fun webHas(list: List<Line>) = write(webFiles, list) { p, b -> put(p, b) }

    fun put(path: String, body: String) = put(path, body.encodeToByteArray())
    fun put(path: String, bytes: ByteArray?) {
        if (bytes == null) webFiles -= path else webFiles[path] = bytes
        wire += Triple(++seq, path, bytes)
        unsent.sent(seq, path, bytes)
    }

    private fun store(path: String, bytes: ByteArray?) { if (bytes == null) phone -= path else phone[path] = bytes }

    /** 앞의 [applied]개는 휴대폰에 적혔고, 그 가운데 [heard]개만 답이 왔다. 그리고 [cut]이면 끊긴다. */
    fun pass(applied: Int, heard: Int) {
        wire.take(applied).forEach { (_, p, b) -> store(p, b) }
        wire.take(heard).forEach { unsent.arrived(it.first) }
    }
    fun flow() { pass(wire.size, wire.size); wire.clear() }
    fun waiting(): Int = wire.size
    fun cut(applied: Int, heard: Int) { pass(applied, heard); wire.clear(); unsent.lost() }
    fun refuseAll() { wire.forEach { unsent.refused(it.first) }; wire.clear() }

    /** 휴대폰의 서재를 받고, 정리된 것을 보내 모두 닿게 한다. 보낸 것을 돌려준다. */
    fun join(whole: Boolean = true): Map<String, ByteArray?> {
        val m = unsent.meet(LinkedHashMap(phone), whole)
        copies = m.copies
        webFiles.clear(); webFiles.putAll(phone)
        m.send.forEach { (p, b) -> put(p, b) }
        flow()
        return m.send.toMap()
    }

    // ── 장이 여럿일 때 ──
    fun textOf(ch: String) = "projects/prj_1/scenarios/$ch/blocks.jsonl"
    fun infoOf(ch: String) = "projects/prj_1/scenarios/$ch/scenario.json"
    fun idsIn(of: Map<String, ByteArray>, ch: String): List<String> = open(of).let { f -> f.readChapters().firstOrNull { it.id == ch }?.let(f::readBlocks).orEmpty().map { it.id } }

    /** 앱이 저장하듯(글 먼저, 정보 다음) 장 하나를 쓴다. */
    fun chapter(to: MutableMap<String, ByteArray>, ch: String, ids: List<String>, emit: (String, ByteArray) -> Unit = { p, b -> to[p] = b }) {
        val disk = MemoryDisk("draft")
        val f = ProjectFolder(disk.root)
        f.writeBlocks(ch, ids.map { Block(it, BlockType.Direction, null, "글 $it", 1) })
        f.writeChapter(Chapter(ch, "장 $ch", ids, index = ch.last().digitToInt(), updatedAt = clock++))
        for (p in listOf(textOf(ch), infoOf(ch))) emit(p, disk.snapshot().getValue(p.removePrefix("projects/prj_1/")))
        disk.eject()
    }
    fun webChapter(ch: String, ids: List<String>) = chapter(webFiles, ch, ids) { p, b -> put(p, b) }

    /** 웹에서 블록을 [from]에서 [to]로 옮긴다: 받는 장이 먼저. */
    fun webMoves(id: String, from: String, to: String) {
        webChapter(to, idsIn(webFiles, to) + id)
        webChapter(from, idsIn(webFiles, from) - id)
    }
    /** 휴대폰의 원고 파일 어디에든 있는 블록. */
    fun onPhone(): Set<String> = phone.filterKeys { it.endsWith("blocks.jsonl") }.values.flatMap { b ->
        b.decodeToString().lines().filter { it.isNotBlank() }.map { Json.parseToJsonElement(it).jsonObject.getValue("id").jsonPrimitive.content }
    }.toSet()

    /** 앞의 [n]개까지 휴대폰에 적힌 모양으로만 만든다(웹은 아직 모름). */
    fun cutAfter(n: Int) = pass(n, 0)

    /** 휴대폰의 서재를 받고 정리된 것을 보내기 시작한다. 아직 하나도 닿지 않았다. */
    fun begin(): List<Pair<String, ByteArray?>> {
        val m = unsent.meet(LinkedHashMap(phone), true)
        copies = m.copies
        webFiles.clear(); webFiles.putAll(phone)
        m.send.forEach { (p, b) -> put(p, b) }
        return m.send
    }
}

private fun project(title: String, at: Long, favorite: Boolean, vararg kinds: String): String = buildJsonObject {
    put("id", "prj_1"); put("title", title); put("createdAt", 0); put("updatedAt", at); put("favorite", favorite)
    put("categories", JsonArray(kinds.map { JsonObject(mapOf("id" to JsonPrimitive("k-$it"), "name" to JsonPrimitive(it))) }))
}.toString()

/** 아무렇게나 쓰고 고치고 지우며, 아무 때나 끊고 잇는다. 이을 때마다 양쪽의 새 글이 모두 휴대폰에 있는지 본다. */
private fun storm(r: Random, seed: Int) {
    val l = Link("처음", "둘째")
    var n = 0
    fun change(list: List<Link.Line>, side: String): List<Link.Line> {
        val at = if (list.isEmpty()) 0 else r.nextInt(list.size)
        val t = "$side${n++}"
        return when {
            list.isEmpty() || r.nextInt(4) < 2 -> list + Link.Line("b_$t", t)
            r.nextInt(4) < 3 -> list.mapIndexed { i, x -> if (i == at) x.copy(text = t) else x }
            else -> list.filterIndexed { i, _ -> i != at }
        }
    }
    repeat(3) { round ->
        repeat(r.nextInt(1, 4)) {
            l.webHas(change(l.lines(l.webFiles), "웹"))
            if (r.nextInt(3) == 0) l.flow()
        }
        val web = l.lines(l.webFiles).toSet()
        val applied = r.nextInt(l.waiting() + 1)
        l.cut(applied, r.nextInt(applied + 1))
        // 갈라진 순간의 휴대폰. 그 뒤로 어느 쪽에서든 새로 쓴 것은 남아야 한다.
        val split = l.lines(l.phone).toSet()
        repeat(r.nextInt(3)) { l.write(l.phone, change(l.lines(l.phone), "폰")) }
        val phone = l.lines(l.phone).toSet()
        l.join()
        val all = l.phone.filterKeys { it.endsWith("blocks.jsonl") }.values.joinToString("\n") { it.decodeToString() }
        for (x in (web - split) + (phone - split)) assertTrue("\"${x.text}\"" in all, "씨앗 $seed · $round 번째에 「${x.text}」가 사라짐")
        assertEquals(0, l.unsent.size, "씨앗 $seed")
        val f = l.open()
        for (c in f.readChapters()) assertEquals(f.readBlocks(c).map { it.id }.toSet(), c.order.toSet(), "씨앗 $seed 순서")
    }
}
