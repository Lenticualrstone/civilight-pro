package app.civilight.pro.feature.scenario.impl

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.data.SaveState
import app.civilight.pro.core.data.SessionStore
import app.civilight.pro.core.data.WebEditLock
import app.civilight.pro.core.data.WebEditor
import app.civilight.pro.core.model.BlockType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 쓰는 손을 진짜 저장소에 붙여 본다: 쓴 글과 고친 글이 어느 길로 떠나도 남는가. */
class WriterTest {
    private val files: File = Files.createTempDirectory("writer").toFile().apply {
        fun put(rel: String, text: String) = File(this, "projects/prj_a/$rel").apply { parentFile!!.mkdirs() }.writeText(text)
        put("project.json", """{"id":"prj_a","title":"유리등 항로","createdAt":1,"updatedAt":1}""")
        put("scenarios/ch_a/scenario.json", """{"id":"ch_a","title":"1장","order":["b_1","b_2","b_3"],"speakers":["pg_a","pg_b"],"updatedAt":1,"index":0}""")
        put(
            "scenarios/ch_a/blocks.jsonl",
            """{"id":"b_1","type":"scene","text":"밤","ts":1}""" + "\n" + """{"id":"b_2","type":"dialogue","speaker":"pg_a","text":"불을 켜 줘.","ts":2}""" + "\n" +
                """{"id":"b_3","type":"dialogue","speaker":"pg_b","text":"알아.","ts":3}""" + "\n",
        )
        put("scenarios/ch_b/scenario.json", """{"id":"ch_b","title":"2장","order":["b_9"],"speakers":[],"updatedAt":1,"index":1}""")
        put("scenarios/ch_b/blocks.jsonl", """{"id":"b_9","type":"scene","text":"낮","ts":1}""" + "\n")
        for ((id, name) in listOf("pg_a" to "하늬", "pg_b" to "무진")) put("pages/character/$id.json", """{"id":"$id","kind":"character","title":"$name"}""")
    }

    /** 앱을 (다시) 켠 것. 저장소의 문은 자료층 안에만 열려 있어 시험에서는 바깥에서 직접 만든다. */
    private inner class App {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val session: SessionStore = SessionStore::class.java.getDeclaredConstructor(File::class.java, CoroutineScope::class.java).newInstance(files, scope)
        private val lock: WebEditLock = WebEditLock::class.java.getDeclaredConstructor().newInstance()
        private val projects = ProjectRepository::class.java.declaredConstructors.firstOrNull { it.parameterCount == 9 }.let { checkNotNull(it) { "ProjectRepository의 생성자가 바뀜 · 여기의 인자도 맞출 것" } }.newInstance(
            files, scope, lock, null, { emptyList<String>() }, { _: Any? -> null }, { _: Any? -> null }, { _: Any? -> }, { System.currentTimeMillis() },
        ) as ProjectRepository
        val store: ProjectStore = projects.open("prj_a")
        val undo = ArrayList<Pair<String, () -> Unit>>()
        val told = ArrayList<String>()

        fun stop() = scope.cancel()
        /** 웹 편집이 걸리고 풀림. */
        fun web(on: Boolean) { if (on) lock.begin(WebEditor("Chrome")) else lock.end(); lock.settle() }

        init { apps += this; runBlocking { withTimeout(10_000) { store.loaded.first { it }; store.blocksLoaded("ch_a").first { it } } } }

        fun writer() = Writer(store, session, "ch_a", { told += it }) { text, back -> undo += text to back }.apply { restore() }
        fun text(id: String) = store.blocks("ch_a").value.firstOrNull { it.id == id }?.text
        fun texts() = store.blocks("ch_a").value.map { it.text }

        /** 앱이 뒤로 갔다: 화면이 쓰던 것을 넘기고 디스크까지 내려간다. */
        fun rest() = runBlocking { session.flush(); withTimeout(10_000) { store.saveState.first { it == SaveState.Saved } } }
    }

    private fun Writer.type(t: String) = pen.onInput(TextFieldValue(t, TextRange(t.length)))
    private fun Writer.edit(id: String, t: String) { begin(block(id)!!); type(t) }

    private val apps = ArrayList<App>()
    @After fun clean() { apps.forEach { it.stop() }; files.deleteRecursively() }

    @Test fun `완료를 누르지 않고 떠나도 고친 글로 저장되고 되돌릴 수 있다`() {
        val app = App(); val w = app.writer()
        w.type("쓰던 새 글"); w.edit("b_2", "불을 꺼 줘."); w.leaveEdit()
        assertEquals("불을 꺼 줘.", app.text("b_2"))
        assertEquals("쓰던 새 글", w.pen.input.text)
        assertEquals("고친 대사 저장됨", app.undo.single().first)
        app.undo.single().second()
        assertEquals("불을 켜 줘.", app.text("b_2"))
    }

    @Test fun `저장됨의 되돌리기가 그 뒤에 고친 글이나 바꾼 종류를 덮지 않는다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "첫 고침"); w.leaveEdit()
        w.edit("b_2", "둘째 고침"); w.finish()
        app.undo.single().second()
        assertEquals("둘째 고침", app.text("b_2")); assertEquals("되돌리지 못함 · 그 뒤에 바뀐 블록", app.told.single())
        w.edit("b_3", "고친 말"); w.turn(w.block("b_3")!!, BlockType.Direction)
        app.undo.last().second()
        assertEquals(BlockType.Direction to "알아.", w.block("b_3")!!.let { it.type to it.text })
    }

    @Test fun `비워서 끝내면 원래 글이 남고 알리지 않는다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "  "); w.leaveEdit()
        assertEquals("불을 켜 줘.", app.text("b_2"))
        w.edit("b_2", ""); w.finish()
        assertEquals("불을 켜 줘.", app.text("b_2"))
        assertNull(w.pen.editing)
        assertTrue(app.undo.isEmpty())
    }

    @Test fun `고치다가 다른 블록을 고치면 앞의 것이 저장된다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "첫째"); w.edit("b_3", "둘째"); w.finish()
        assertEquals(listOf("밤", "첫째", "둘째"), app.texts())
    }

    @Test fun `앱이 뒤로 갈 때 저장해도 취소하면 원래 글로 돌아간다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "불을 꺼 줘."); w.saveEdit(); w.remember()
        assertEquals("불을 꺼 줘.", app.text("b_2"))
        w.cancel()
        assertEquals("불을 켜 줘.", app.text("b_2"))
    }

    @Test fun `뒤로 간 사이 앱이 꺼졌어도 이어 고치고 취소하면 원래 글로 돌아간다`() {
        App().run { val w = writer(); w.type("쓰던 새 글"); w.edit("b_2", "불을 꺼 줘."); w.pen.speak("pg_b"); w.saveEdit(); w.remember(); rest() }
        val app = App(); val w = app.writer()
        assertEquals("b_2", w.pen.editing?.id)
        assertEquals("불을 꺼 줘.", w.pen.input.text)
        w.cancel()
        assertEquals("불을 켜 줘.", app.text("b_2"))
        assertEquals("pg_a", w.block("b_2")?.speaker)
        assertEquals("쓰던 새 글", w.pen.input.text)
    }

    @Test fun `저장하기 전에 앱이 죽어도 고치던 글이 돌아온다`() {
        App().run { val w = writer(); w.edit("b_2", "불을 꺼 줘."); w.remember(); rest() }
        val app = App(); val w = app.writer()
        assertEquals("불을 켜 줘.", app.text("b_2"))
        assertEquals("불을 꺼 줘.", w.pen.input.text)
        w.finish()
        assertEquals("불을 꺼 줘.", app.text("b_2"))
    }

    @Test fun `꺼진 사이 원고가 바뀌었으면 취소가 바뀐 글을 옛 글로 덮지 않는다`() {
        App().run { val w = writer(); w.edit("b_2", "불을 꺼 줘."); w.saveEdit(); w.remember(); store.updateBlock("ch_a", w.block("b_2")!!.copy(text = "웹에서 고친 글")); rest() }
        val app = App(); val w = app.writer()
        w.cancel()
        assertEquals("웹에서 고친 글", app.text("b_2"))
    }

    @Test fun `고치는 중에 종류를 바꾸면 고친 글이 먼저 저장되고 종류가 되돌아가지 않는다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "불을 꺼 줘."); w.turn(w.block("b_2")!!, BlockType.Direction); w.finish()
        assertEquals(BlockType.Direction to "불을 꺼 줘.", w.block("b_2")!!.let { it.type to it.text })
        w.turn(w.block("b_2")!!, BlockType.Dialogue)
        assertEquals("pg_a", w.block("b_2")?.speaker)
    }

    @Test fun `고치는 중에 화자를 바꾸면 고친 글과 함께 저장된다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "불을 꺼 줘."); w.voice(w.block("b_2")!!, "pg_b"); w.finish()
        assertEquals("pg_b" to "불을 꺼 줘.", w.block("b_2")!!.let { it.speaker to it.text })
    }

    @Test fun `아래에 추가는 한 번 들어가고 다음 글은 맨 끝으로 간다`() {
        val app = App(); val w = app.writer()
        w.pen.turn(BlockType.Dialogue); w.pen.speak("pg_b"); w.pen.insertAfter("b_1")
        w.type("하나"); w.send(); w.type("둘"); w.send()
        assertEquals(listOf("밤", "하나", "불을 켜 줘.", "알아.", "둘"), app.texts())
        assertEquals("pg_b", w.pen.speaker)
        assertEquals("", w.pen.input.text)
        app.rest()
        assertEquals(listOf("밤", "하나", "불을 켜 줘.", "알아.", "둘"), App().texts())
    }

    @Test fun `고치던 글을 다 지우고 보내면 아무 일도 없다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", " "); w.send()
        assertEquals("b_2", w.pen.editing?.id)
        w.type("불을 꺼 줘."); w.send()
        assertNull(w.pen.editing)
        assertEquals("불을 꺼 줘.", app.text("b_2"))
    }

    @Test fun `완료나 보내기를 잇달아 두 번 눌러도 한 번만 들어간다`() {
        val app = App(); val w = app.writer()
        w.type("쓰던 새 글"); w.edit("b_2", "불을 꺼 줘."); w.send(); w.send()
        assertEquals(listOf("밤", "불을 꺼 줘.", "알아."), app.texts()); assertEquals("쓰던 새 글", w.pen.input.text)
        w.type("쓰던 새 글."); w.send(); w.send() // 이어 쓰면 기다리지 않고 보낸다
        assertEquals(listOf("밤", "불을 꺼 줘.", "알아.", "쓰던 새 글."), app.texts())
    }

    @Test fun `보내기와 편집 완료에는 빛이 없다`() {
        val app = App(); val w = app.writer()
        w.pen.turn(BlockType.Direction); w.type("등불이 깜빡인다."); w.send()
        assertEquals(false, w.sent?.light)
        w.edit("b_2", "불을 꺼 줘."); w.send()
        assertTrue(w.lights.isEmpty())
    }

    @Test fun `저장소가 받지 않으면 쓴 글을 비우지 않는다`() {
        val app = App(); val w = app.writer()
        app.store.deleteChapter("ch_a")
        w.type("잃으면 안 되는 글"); w.send()
        assertEquals("잃으면 안 되는 글", w.pen.input.text)
    }

    @Test fun `옮긴 블록은 되돌리면 제자리로 온다`() {
        val app = App(); val w = app.writer()
        assertTrue(w.move("b_1", 2))
        assertEquals(listOf("불을 켜 줘.", "알아.", "밤"), app.texts())
        app.undo.single().second()
        assertEquals(listOf("밤", "불을 켜 줘.", "알아."), app.texts())
    }

    @Test fun `끝을 넘겨 옮기려 하면 옮겼다고 말하지 않는다`() {
        val app = App(); val w = app.writer()
        assertTrue(!w.move("b_1", -1)); assertTrue(!w.move("b_3", 3)); assertTrue(!w.move("b_없음", 0))
        assertTrue(app.undo.isEmpty()); assertEquals(listOf("밤", "불을 켜 줘.", "알아."), app.texts())
    }

    @Test fun `저장하지 못한 고친 글은 놓지 않고 풀린 뒤에 저장된다`() {
        val app = App(); val w = app.writer()
        w.type("쓰던 새 글"); w.edit("b_2", "불을 꺼 줘.")
        app.web(true)
        w.lock(); w.leaveEdit(); w.finish(); w.turn(w.block("b_2")!!, BlockType.Scene)
        assertEquals("b_2", w.pen.editing?.id); assertEquals("불을 꺼 줘.", w.pen.input.text); assertEquals("불을 켜 줘.", app.text("b_2"))
        app.web(false)
        w.finish()
        assertEquals("불을 꺼 줘.", app.text("b_2")); assertEquals("쓰던 새 글", w.pen.input.text)
    }

    @Test fun `잠기기 전에 저장된 편집은 잠길 때 끝난다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "불을 꺼 줘."); w.saveEdit()
        app.web(true); w.lock()
        assertNull(w.pen.editing); assertEquals("불을 꺼 줘.", app.text("b_2"))
    }

    @Test fun `되돌리지 못하면 까닭을 말하고 편집을 끝내지 않는다`() {
        val app = App(); val w = app.writer()
        w.move("b_1", 2); w.edit("b_2", "불을 꺼 줘."); w.saveEdit()
        app.web(true)
        w.cancel(); assertEquals("b_2", w.pen.editing?.id)
        app.undo.single().second()
        assertEquals(listOf("취소하지 못함 · 읽기 전용이거나 웹에서 편집 중", "되돌리지 못함 · 읽기 전용이거나 웹에서 편집 중"), app.told)
        app.web(false)
        w.cancel(); assertEquals("불을 켜 줘.", app.text("b_2"))
    }

    @Test fun `취소는 내가 넣어 둔 글만 걷고 다른 데서 고친 글은 덮지 않는다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "불을 꺼 줘."); w.saveEdit()
        app.store.updateBlock("ch_a", w.block("b_2")!!.copy(text = "다른 데서 고친 글"))
        w.cancel()
        assertEquals("다른 데서 고친 글", app.text("b_2")); assertNull(w.pen.editing)
    }

    // ── 다른 곳(웹 · 다른 화면)에서 바뀐 글 ──
    private val clash = "다른 곳에서 고친 글 유지 · 쓰던 글은 아래에 추가됨"
    private val gone = "다른 곳에서 삭제된 블록 · 쓰던 글은 새 블록으로 추가됨"
    private fun App.elsewhere(id: String, text: String) = store.updateBlock("ch_a", store.blocks("ch_a").value.first { it.id == id }.copy(text = text))

    @Test fun `둘 다 고쳤으면 다른 곳의 글은 두고 쓰던 글은 아래에 넣는다`() {
        val app = App(); val w = app.writer()
        w.type("쓰던 새 글"); w.edit("b_2", "내 글"); app.elsewhere("b_2", "웹의 글"); w.tidy()
        assertEquals("내 글", w.pen.input.text)
        w.saveEdit(); w.leaveEdit(); w.finish() // 떠날 때 잇달아 불려도 한 번만
        assertEquals(listOf("밤", "웹의 글", "내 글", "알아."), app.texts())
        assertEquals(BlockType.Dialogue to "pg_a", app.store.blocks("ch_a").value[2].let { it.type to it.speaker })
        assertEquals(listOf(clash), app.told); assertTrue(app.undo.isEmpty())
        assertNull(w.pen.editing); assertEquals("쓰던 새 글", w.pen.input.text)
    }

    @Test fun `고치지 않았으면 조용히 새 글을 따르고 이어 고친 글이 저장된다`() {
        val app = App(); val w = app.writer()
        w.begin(w.block("b_2")!!); app.elsewhere("b_2", "웹의 글"); w.tidy()
        assertEquals("웹의 글", w.pen.input.text)
        w.saveEdit(); w.saveEdit(); assertEquals("웹의 글", app.text("b_2"))
        w.type("웹의 글에 덧댐"); w.leaveEdit()
        assertEquals("웹의 글에 덧댐", app.text("b_2")); assertTrue(app.told.isEmpty())
        app.undo.single().second(); assertEquals("웹의 글", app.text("b_2"))
    }

    @Test fun `목록을 맞추기 전에 끝내도 고치지 않은 글이 새 글을 덮지 않는다`() {
        val app = App(); val w = app.writer()
        w.begin(w.block("b_2")!!); app.elsewhere("b_2", "웹의 글"); w.saveEdit()
        assertEquals("웹의 글", w.pen.input.text); w.saveEdit(); w.leaveEdit()
        w.edit("b_3", " "); app.elsewhere("b_3", "또 웹의 글"); w.finish() // 비운 것도 고친 것이 아니다
        assertEquals(listOf("밤", "웹의 글", "또 웹의 글"), app.texts())
        assertTrue(app.told.isEmpty()); assertTrue(app.undo.isEmpty())
    }

    @Test fun `내가 저장해 둔 글은 다른 곳의 글로 보지 않는다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "첫째"); w.saveEdit(); w.tidy(); w.type("둘째"); w.saveEdit(); w.tidy(); w.type("셋째"); w.leaveEdit()
        assertEquals(listOf("밤", "셋째", "알아."), app.texts()); assertTrue(app.told.isEmpty())
        app.undo.single().second(); assertEquals("불을 켜 줘.", app.text("b_2"))
        // 저장한 뒤 웹이 고쳤고 그 뒤로 쓴 것이 없으면 웹의 글을, 더 썼으면 둘 다.
        w.edit("b_2", "넷째"); w.saveEdit(); app.elsewhere("b_2", "웹의 글"); w.finish()
        assertEquals(listOf("밤", "웹의 글", "알아."), app.texts())
        w.edit("b_2", "다섯째"); w.saveEdit(); app.elsewhere("b_2", "웹의 새 글"); w.type("여섯째"); w.finish()
        assertEquals(listOf("밤", "웹의 새 글", "여섯째", "알아."), app.texts())
    }

    @Test fun `저장한 뒤 더 쓰다 꺼졌어도 내 글을 다른 곳의 글로 보지 않는다`() {
        App().run { val w = writer(); w.edit("b_2", "첫째"); w.saveEdit(); w.type("둘째"); w.remember(); rest() }
        val app = App(); val w = app.writer(); w.tidy()
        assertEquals("둘째", w.pen.input.text); w.finish()
        assertEquals(listOf("밤", "둘째", "알아."), app.texts()); assertTrue(app.told.isEmpty())
    }

    @Test fun `둘째 저장이 디스크에 닿지 못한 채 꺼졌어도 둘째 글을 잃지 않는다`() {
        App().run {
            val w = writer(); w.edit("b_2", "첫째"); w.saveEdit(); w.remember(); rest()
            val disk = File(files, "projects/prj_a/scenarios/ch_a/blocks.jsonl"); val first = disk.readText()
            assertTrue("첫째" in first)
            w.type("둘째"); w.saveEdit(); w.remember(); rest(); stop(); disk.writeText(first)
        }
        val app = App(); val w = app.writer(); w.tidy()
        assertEquals("둘째", w.pen.input.text); w.finish()
        assertEquals(listOf("밤", "첫째", "둘째", "알아."), app.texts()); assertEquals(listOf(clash), app.told)
    }

    @Test fun `저장해 둔 채 꺼진 사이 지워졌어도 고친 글이 남는다`() {
        App().run { val w = writer(); w.edit("b_2", "내 글"); w.saveEdit(); w.remember(); store.deleteBlock("ch_a", "b_2"); rest() }
        val app = App(); val w = app.writer(); w.tidy()
        assertEquals(listOf("밤", "내 글", "알아."), app.texts()); assertEquals(listOf(gone), app.told)
    }

    @Test fun `꺼진 사이 다른 곳에서 고쳤으면 쓰던 글은 아래에 넣는다`() {
        App().run { val w = writer(); w.edit("b_2", "내 글"); w.remember(); elsewhere("b_2", "웹의 글"); rest() }
        val app = App(); val w = app.writer(); w.tidy(); w.finish()
        assertEquals(listOf("밤", "웹의 글", "내 글", "알아."), app.texts()); assertEquals(listOf(clash), app.told)
    }

    @Test fun `다른 곳에서 종류나 화자만 바꿨으면 그대로 두고 내 글만 쓴다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "내 글"); app.store.updateBlock("ch_a", w.block("b_2")!!.copy(speaker = "pg_b")); w.finish()
        assertEquals("pg_b" to "내 글", w.block("b_2")!!.let { it.speaker to it.text })
        w.edit("b_3", "내 말"); app.store.updateBlock("ch_a", w.block("b_3")!!.copy(type = BlockType.Direction)); w.saveEdit(); w.type("내 말 더"); w.leaveEdit()
        assertEquals(BlockType.Direction to "내 말 더", w.block("b_3")!!.let { it.type to it.text })
        assertEquals(3, app.texts().size); assertTrue(app.told.isEmpty())
        app.undo.single().second()
        assertEquals(BlockType.Direction to "알아.", w.block("b_3")!!.let { it.type to it.text })
    }

    @Test fun `내가 화자만 바꿨으면 다른 곳에서 고친 글에 화자만 얹는다`() {
        val app = App(); val w = app.writer()
        w.begin(w.block("b_2")!!); w.pen.speak("pg_b"); app.elsewhere("b_2", "웹의 글"); w.tidy(); w.leaveEdit()
        assertEquals("pg_b" to "웹의 글", w.block("b_2")!!.let { it.speaker to it.text })
        app.undo.single().second()
        assertEquals("pg_a" to "웹의 글", w.block("b_2")!!.let { it.speaker to it.text })
    }

    @Test fun `화자를 양쪽에서 바꿨으면 다른 곳의 화자가 남고 다시 저장해도 덮지 않는다`() {
        val app = App(); val w = app.writer()
        w.edit("b_1", "밤."); w.finish()
        w.edit("b_2", "내 글"); w.pen.speak("pg_b"); app.store.updateBlock("ch_a", w.block("b_2")!!.copy(speaker = null))
        w.saveEdit(); w.saveEdit(); w.finish()
        assertEquals(null to "내 글", w.block("b_2")!!.let { it.speaker to it.text })
    }

    @Test fun `취소는 다른 곳에서 바꾼 화자를 되돌리지 않는다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "내 글"); w.saveEdit(); app.store.updateBlock("ch_a", w.block("b_2")!!.copy(speaker = "pg_b")); w.cancel()
        assertEquals("pg_b" to "불을 켜 줘.", w.block("b_2")!!.let { it.speaker to it.text })
    }

    @Test fun `고치던 블록이 지워졌으면 고친 글을 그 자리에 살린다`() {
        val app = App(); val w = app.writer()
        w.type("쓰던 새 글"); w.edit("b_2", "내 글"); app.store.deleteBlock("ch_a", "b_2"); w.tidy(); w.tidy()
        assertEquals(listOf("밤", "내 글", "알아."), app.texts()); assertEquals(listOf(gone), app.told)
        assertNull(w.pen.editing); assertEquals("쓰던 새 글", w.pen.input.text)
        w.edit("b_1", "첫 줄"); app.store.deleteBlock("ch_a", "b_1"); w.leaveEdit()
        assertEquals(listOf("첫 줄", "내 글", "알아."), app.texts()); assertTrue(app.undo.isEmpty())
    }

    @Test fun `저장된 그대로인 블록을 지우면 되살리지 않는다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "내 글"); w.saveEdit(); app.store.deleteBlock("ch_a", "b_2"); w.tidy() // 메뉴의 「삭제」
        assertEquals(listOf("밤", "알아."), app.texts()); assertNull(w.pen.editing); assertTrue(app.told.isEmpty())
    }

    @Test fun `꺼진 사이 지워졌어도 고친 글과 쓰던 새 글이 모두 남는다`() {
        App().run { val w = writer(); w.type("쓰던 새 글"); w.edit("b_2", "내 글"); w.remember(); store.deleteBlock("ch_a", "b_2"); rest() }
        val app = App(); val w = app.writer(); w.tidy()
        assertEquals(listOf("밤", "내 글", "알아."), app.texts()); assertEquals("쓰던 새 글", w.pen.input.text)
        assertEquals("pg_a", app.store.blocks("ch_a").value[1].speaker)
    }

    @Test fun `잠긴 동안 바뀌거나 지워진 글은 풀린 뒤에 한 번만 살린다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "내 글"); app.elsewhere("b_2", "웹의 글"); app.web(true)
        w.lock(); w.tidy(); w.leaveEdit(); w.finish()
        assertEquals("b_2", w.pen.editing?.id); assertEquals(3, app.texts().size); assertTrue(app.told.isEmpty())
        app.web(false); w.tidy(); w.finish(); w.finish()
        assertEquals(listOf("밤", "웹의 글", "내 글", "알아."), app.texts()); assertEquals(listOf(clash), app.told)
        w.edit("b_3", "내 말"); app.store.deleteBlock("ch_a", "b_3"); app.web(true)
        w.lock(); w.tidy(); w.leaveEdit()
        assertEquals("내 말", w.pen.input.text); assertEquals("b_3", w.pen.editing?.id)
        app.web(false); w.tidy(); w.tidy()
        assertEquals(listOf("밤", "웹의 글", "내 글", "내 말"), app.texts()); assertEquals(listOf(clash, gone), app.told)
    }

    @Test fun `다른 곳에서 고친 블록을 옮기려 하면 쓰던 글을 살리고 옮기지 않는다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "내 글"); app.elsewhere("b_2", "웹의 글")
        assertTrue(!w.sendTo("b_2", "ch_b", "2장"))
        assertEquals(listOf("밤", "웹의 글", "내 글", "알아."), app.texts()); assertEquals(listOf(clash), app.told)
    }

    private val memory get() = File(files, "session.json")

    @Test fun `살린 글이 디스크에 닿은 뒤 세션이 적히기 전에 꺼졌어도 두 벌이 되지 않는다`() {
        for (gone in listOf(false, true)) {
            val id = if (gone) "b_3" else "b_2"
            App().run {
                val w = writer(); w.edit(id, "내 글"); w.remember(); rest(); val before = memory.readText()
                if (gone) store.deleteBlock("ch_a", id) else elsewhere(id, "웹의 글")
                w.finish(); rest(); stop(); memory.writeText(before)
            }
            val app = App(); val w = app.writer(); w.tidy(); w.finish()
            assertEquals(1, app.texts().count { it == "내 글" }, "${app.texts()}"); assertNull(w.pen.editing)
            app.store.blocks("ch_a").value.first { it.text == "내 글" }.let { app.store.deleteBlock("ch_a", it.id) }; app.rest(); app.stop()
        }
    }

    @Test fun `같은 장의 화면이 잠깐 둘이어도 한 번만 살린다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "내 글"); w.remember(); app.elsewhere("b_2", "웹의 글")
        val next = app.writer(); w.leaveEdit(); next.tidy(); next.finish()
        assertEquals(listOf("밤", "웹의 글", "내 글", "알아."), app.texts())
        w.edit("b_3", "내 말"); w.remember(); val third = app.writer(); app.store.deleteBlock("ch_a", "b_3"); w.tidy(); third.tidy()
        assertEquals(listOf("밤", "웹의 글", "내 글", "내 말"), app.texts())
    }

    @Test fun `이웃과 글이 같아도 화자가 다르면 살린다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "알아."); app.elsewhere("b_2", "웹의 글"); w.finish()
        assertEquals(listOf("밤", "웹의 글", "알아.", "알아."), app.texts())
    }

    @Test fun `고치며 고른 화자가 지워지면 원래 화자를 잃지 않는다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "내 글"); w.pen.speak("pg_b"); app.store.deletePage("pg_b"); w.pen.forget(w::live); w.finish()
        assertEquals("pg_a" to "내 글", w.block("b_2")!!.let { it.speaker to it.text })
    }

    @Test fun `화자만 바꾼 저장이 디스크에 닿지 못한 채 꺼졌어도 고른 화자가 남는다`() {
        App().run {
            val w = writer(); rest(); val disk = File(files, "projects/prj_a/scenarios/ch_a/blocks.jsonl"); val first = disk.readText()
            w.begin(w.block("b_2")!!); w.pen.speak("pg_b"); w.saveEdit(); w.remember(); rest(); stop(); disk.writeText(first)
        }
        val app = App(); val w = app.writer(); w.tidy(); w.finish()
        assertEquals("pg_b" to "불을 켜 줘.", w.block("b_2")!!.let { it.speaker to it.text })
    }

    @Test fun `다른 곳에서 앞뒤 빈칸만 달라진 글은 부딪힌 것으로 보지 않는다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "내 글"); app.elsewhere("b_2", "불을 켜 줘.\n"); w.finish()
        assertEquals(listOf("밤", "내 글", "알아."), app.texts()); assertTrue(app.told.isEmpty())
    }

    @Test fun `고치기 전의 글을 읽지 못하고 블록도 없으면 고치던 글과 새 글이 모두 남는다`() {
        App().run { val w = writer(); w.type("쓰던 새 글"); w.edit("b_2", "내 글"); w.remember(); session.setDraft("ch_a+old", null); store.deleteBlock("ch_a", "b_2"); rest() }
        val app = App(); val w = app.writer(); w.tidy()
        assertTrue("내 글" in app.texts()); assertEquals("쓰던 새 글", w.pen.input.text)
    }

    /** 고치기 · 저장 · 다른 곳의 고침과 삭제 · 잠금 · 화면 다시 열기를 마구 섞는다. 글마다 하나뿐인 표를 붙여 어디로 갔는지 본다. */
    @Test fun `어떤 차례로 섞여도 글을 잃거나 두 벌이 되지 않는다`() {
        val app = App()
        for (seed in 0 until 400) {
            val r = kotlin.random.Random(seed); val log = ArrayList<String>(); var n = 0
            app.store.blocks("ch_a").value.forEach { app.store.deleteBlock("ch_a", it.id) }
            repeat(3) { app.store.addBlock("ch_a", BlockType.Dialogue, "<s$seed.$it>", "pg_a") }
            var w = app.writer(); var locked = false
            /** 아직 어디엔가 있어야 하는 표. */
            val mine = HashSet<String>(); val theirs = HashSet<String>()
            fun tags(t: String) = Regex("<[^>]+>").findAll(t).map { it.value }.toSet()
            fun pick() = app.store.blocks("ch_a").value.randomOrNull(r)
            // 다른 곳에서 덮거나 지운 글의 표. 쥔 편집이 그 뒤로 고친 것이면 그대로 살아야 한다.
            fun lost(text: String) { val t = tags(text); theirs -= t; mine -= t }
            repeat(30) {
                when (r.nextInt(11)) {
                    0, 1 -> pick()?.let { log += "고치기 ${it.id}"; w.begin(it) }
                    2, 3, 4 -> if (w.pen.editing != null && !locked) { val t = "<m${n++}>"; mine += t; log += "쓰기 $t"; w.type(w.pen.input.text + t) }
                    5 -> { log += "저장"; w.saveEdit(); w.remember() }
                    6 -> pick()?.takeIf { !locked }?.let { val t = "<w${n++}>"; log += "웹 고침 ${it.text} → $t"; lost(it.text); theirs += t; app.store.updateBlock("ch_a", it.copy(text = t)) }
                    7 -> pick()?.takeIf { !locked }?.let { log += "웹 삭제 ${it.text}"; lost(it.text); app.store.deleteBlock("ch_a", it.id) }
                    8 -> { log += "맞춤"; w.tidy() }
                    9 -> { locked = !locked; log += "잠금 $locked"; app.web(locked); if (locked) w.lock(); w.tidy() }
                    10 -> { log += "다시 열기"; val old = w; if (r.nextBoolean()) { old.leaveEdit(); old.remember(); w = app.writer() } else { old.remember(); w = app.writer(); old.leaveEdit(); old.remember() }; w.tidy() }
                }
            }
            if (locked) { app.web(false); w.tidy() }
            w.leaveEdit()
            val all = app.texts()
            val why = "$seed\n${log.joinToString("\n")}\n→ $all"
            assertNull(w.pen.editing, why)
            for (t in mine + theirs) assertEquals(1, all.count { t in it }, "$t · $why")
            assertEquals(all.size, all.distinct().size, why)
        }
    }

    private fun App.other(): List<String> = runBlocking { withTimeout(10_000) { store.blocksLoaded("ch_b").first { it } } }.let { store.blocks("ch_b").value.map { it.text } }

    @Test fun `다른 장으로 보내면 그 장의 끝에 놓이고 되돌리면 있던 자리로 온다`() {
        val app = App(); val w = app.writer()
        app.other()
        assertTrue(w.sendTo("b_2", "ch_b", "2장"))
        assertEquals(listOf("밤", "알아."), app.texts()); assertEquals(listOf("낮", "불을 켜 줘."), app.other())
        assertEquals("2장으로 이동됨", app.undo.single().first)
        app.undo.single().second()
        assertEquals(listOf("밤", "불을 켜 줘.", "알아."), app.texts()); assertEquals(listOf("낮"), app.other())
        assertTrue(app.told.isEmpty())
    }

    @Test fun `고치던 블록을 보내면 고친 글이 가고 쓰던 새 글은 남는다`() {
        val app = App(); val w = app.writer()
        app.other()
        w.type("쓰던 새 글"); w.edit("b_2", "불을 꺼 줘.")
        assertTrue(w.sendTo("b_2", "ch_b", "2장"))
        assertEquals("불을 꺼 줘.", app.other().last())
        assertNull(w.pen.editing); assertEquals("쓰던 새 글", w.pen.input.text)
    }

    @Test fun `추가할 자리로 삼은 블록을 보내면 그 앞 블록 아래로 옮긴다`() {
        val app = App(); val w = app.writer()
        w.pen.insertAfter("b_2"); w.sendTo("b_2", "ch_b", "2장")
        assertEquals("b_1", w.pen.after)
    }

    @Test fun `없는 장이나 블록이면 까닭을 알리고 그대로 둔다`() {
        val app = App(); val w = app.writer()
        assertTrue(!w.sendTo("b_2", "ch_없음", "2장")); assertTrue(!w.sendTo("b_없음", "ch_b", "2장")); assertTrue(!w.sendTo("b_2", "ch_a", "1장"))
        assertEquals(3, app.texts().size); assertEquals(2, app.told.size); assertTrue(app.undo.isEmpty())
    }

    @Test fun `그 사이 장이 없어졌으면 되돌리지 못한다고 알린다`() {
        val app = App(); val w = app.writer()
        app.other()
        w.sendTo("b_2", "ch_b", "2장")
        runBlocking { app.store.deleteBlock("ch_b", "b_2") }
        app.undo.single().second()
        assertEquals("되돌리지 못함 · 있던 장이나 블록이 없음", app.told.single())
    }

    // ── 되돌리기 버튼 ──

    @Test fun `보낸 것을 되돌리면 글이 입력란으로 돌아오고 휴지통에는 남지 않는다`() {
        val app = App(); val w = app.writer()
        w.pen.turn(BlockType.Direction); w.type("문이 열린다"); w.pen.insertAfter("b_1"); w.send()
        assertEquals(listOf("밤", "문이 열린다", "불을 켜 줘.", "알아."), app.texts())
        w.undo()
        assertEquals(listOf("밤", "불을 켜 줘.", "알아."), app.texts())
        assertEquals("문이 열린다", w.pen.input.text); assertEquals(BlockType.Direction, w.pen.mode); assertEquals("b_1", w.pen.after)
        assertTrue(!w.canUndo); assertTrue(app.told.isEmpty())
    }

    @Test fun `쓰던 글이 있으면 보낸 것을 되돌려도 쓰던 글을 덮지 않는다`() {
        val app = App(); val w = app.writer()
        w.type("첫 줄"); w.send(); w.type("쓰던 줄"); w.undo()
        assertEquals("쓰던 줄", w.pen.input.text)
        assertTrue("첫 줄" !in app.texts()); assertTrue(app.told.single().contains("휴지통"))
    }

    @Test fun `여러 일을 한 차례의 거꾸로 되돌린다`() {
        val app = App(); val w = app.writer()
        val first = w.block("b_1") to app.texts()
        w.edit("b_2", "불을 꺼 줘."); w.finish()
        w.voice(w.block("b_3")!!, "pg_a")
        w.turn(w.block("b_2")!!, BlockType.Scene)
        w.move("b_1", 2)
        assertEquals(listOf("불을 꺼 줘.", "알아.", "밤"), app.texts())
        w.undo(); assertEquals(listOf("밤", "불을 꺼 줘.", "알아."), app.texts())
        w.undo(); assertEquals(BlockType.Dialogue to "pg_a", w.block("b_2")!!.let { it.type to it.speaker })
        w.undo(); assertEquals("pg_b", w.block("b_3")!!.speaker)
        w.undo(); assertEquals(first.second, app.texts())
        assertTrue(!w.canUndo); assertTrue(app.told.isEmpty())
    }

    @Test fun `알림에서 되돌린 것은 버튼이 또 되돌리지 않고 그 거꾸로도 같다`() {
        val app = App(); val w = app.writer()
        w.move("b_1", 2); app.undo.single().second()
        assertEquals(listOf("밤", "불을 켜 줘.", "알아."), app.texts()); assertTrue(!w.canUndo)
        w.move("b_1", 1); w.undo(); app.undo.last().second()
        assertEquals(listOf("밤", "불을 켜 줘.", "알아."), app.texts())
    }

    @Test fun `그 사이 다른 곳에서 바뀐 글은 되돌리기가 덮지 않는다`() {
        val app = App(); val w = app.writer()
        w.edit("b_2", "불을 꺼 줘."); w.finish()
        app.store.updateBlock("ch_a", w.block("b_2")!!.copy(text = "웹에서 고침"))
        w.undo()
        assertEquals("웹에서 고침", app.text("b_2")); assertEquals("되돌리지 못함 · 그 뒤에 바뀐 블록", app.told.single())
    }

    @Test fun `옮긴 뒤 앞에 줄이 늘어도 있던 블록의 아래로 돌아간다`() {
        val app = App(); val w = app.writer()
        w.move("b_2", 2)
        app.store.addBlock("ch_a", BlockType.Scene, "웹의 줄", null, "b_1").let { app.store.moveBlock("ch_a", it.id, 0) }
        w.undo()
        assertEquals(listOf("웹의 줄", "밤", "불을 켜 줘.", "알아."), app.texts())
    }

    @Test fun `고치는 동안과 읽기 전용일 때는 되돌리지 않는다`() {
        val app = App(); val w = app.writer()
        w.move("b_1", 2); w.begin(w.block("b_2")!!)
        assertTrue(!w.canUndo); w.undo()
        w.cancel(); app.web(true); w.undo()
        assertEquals(listOf("불을 켜 줘.", "알아.", "밤"), app.texts())
        app.web(false); w.undo()
        assertEquals(listOf("밤", "불을 켜 줘.", "알아."), app.texts())
    }

    @Test fun `바뀐 것이 없는 편집은 되돌릴 일로 남지 않는다`() {
        val app = App(); val w = app.writer()
        w.begin(w.block("b_2")!!); w.finish(); w.begin(w.block("b_2")!!); w.leaveEdit()
        assertTrue(!w.canUndo); assertTrue(app.undo.isEmpty())
    }

    // ── 톡 눌러 고치기 ──

    @Test fun `누른 글자에 커서가 서고 같은 줄을 또 누르면 커서만 옮긴다`() {
        val app = App(); val w = app.writer()
        w.begin(w.block("b_2")!!, 3)
        assertEquals(TextRange(3), w.pen.input.selection)
        w.begin(w.block("b_2")!!, 1); assertEquals(TextRange(1), w.pen.input.selection)
        w.type("불을 꺼"); w.begin(w.block("b_2")!!, 0)
        assertEquals("불을 꺼", w.pen.input.text); assertEquals(TextRange(4), w.pen.input.selection)
    }

    @Test fun `지운 블록이 휴지통에서 돌아오는 동안에는 그 앞의 일을 되돌리지 않는다`() {
        val app = App(); val w = app.writer()
        w.move("b_1", 2)
        var asked = 0
        val gone = w.deleted("b_1") { asked++ }
        w.undo(); assertEquals(1, asked)
        gone(true); assertTrue(!w.canUndo); w.undo()
        assertEquals(listOf("불을 켜 줘.", "알아.", "밤"), app.texts())
        gone(false); assertTrue(w.canUndo); w.undo()
        assertEquals(listOf("밤", "불을 켜 줘.", "알아."), app.texts()); assertTrue(!w.canUndo)
    }

    @Test fun `알림에서 되돌린 삭제는 기록에서도 빠진다`() {
        val app = App(); val w = app.writer()
        var asked = 0
        val gone = w.deleted("b_1") { asked++ }
        gone(true); gone(false)
        assertTrue(!w.canUndo); w.undo(); assertEquals(0, asked)
    }

    @Test fun `고친 글을 취소하면 알리고 되돌리면 고치던 글로 돌아간다`() {
        val app = App(); val w = app.writer()
        w.type("쓰던 새 글"); w.begin(w.block("b_2")!!); w.cancel()
        assertTrue(app.undo.isEmpty())
        w.edit("b_2", "불을 꺼 줘."); w.pen.speak("pg_b"); w.cancel()
        assertEquals("불을 켜 줘.", app.text("b_2")); assertEquals("쓰던 새 글", w.pen.input.text)
        assertEquals("고친 글 버림", app.undo.single().first)
        app.undo.single().second()
        assertEquals(listOf("b_2", "불을 꺼 줘.", "pg_b"), listOf(w.pen.editing?.id, w.pen.input.text, w.pen.speaker))
        w.finish()
        assertEquals("pg_b" to "불을 꺼 줘.", w.block("b_2")!!.let { it.speaker to it.text })
        assertEquals("쓰던 새 글", w.pen.input.text)
    }

    @Test fun `위를 읽으며 맨 아래로 보냈을 때만 알린다`() {
        val app = App(); val w = app.writer(); val said = ArrayList<String>()
        w.below = { said += it }
        w.pen.turn(BlockType.Dialogue)
        w.type("하나"); w.send(); assertTrue(said.isEmpty())
        w.atEnd = { false }
        w.pen.insertAfter("b_1"); w.type("둘"); w.send(); assertTrue(said.isEmpty())
        w.type("셋"); w.send(); assertEquals(listOf("대사 추가됨"), said)
    }

    @Test fun `거두어 온 글은 손대기 전까지만 그대로인 것으로 본다`() {
        val app = App(); val w = app.writer()
        w.type("첫 줄"); w.send(); assertTrue(!w.pen.untouched)
        w.undo(); assertTrue(w.pen.untouched)
        w.type("첫 줄에 더함"); assertTrue(!w.pen.untouched)
    }
}
