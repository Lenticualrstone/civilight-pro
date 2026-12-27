package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import kotlinx.coroutines.launch
import app.civilight.pro.core.check.runBlocking
import app.civilight.pro.core.check.Test
import java.io.File
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertTrue

/** 저장이 끝났다는 말을 믿어도 되는지: 웹에 보내기 앞의 기다림과 「다시 저장」. */
class WaitingWritesTest {
    private val device = Device().apply { project050(); project050("prj_b") }
    private val page = "projects/prj_a/pages/character/pg_a.json"
    private val jam = "projects/prj_a/pages/character/.pg_a.json.new.tmp"

    /** 못 쓴 것이 하나 있어도, 그 뒤에 맡긴 글까지 디스크에 닿은 다음에 돌아온다 — 안 그러면 웹이 마지막 글을 못 받는다. */
    @Test
    fun settledWaitsBehindAFailedWrite() = runBlocking {
        val r = device.start()
        val s = r.open("prj_a").apply { awaitLoaded(); blocks("ch_a") }; device.idle()
        device.write("$jam/막음", "")
        s.updatePage(s.page("pg_a")!!.copy(subtitle = "못 쓴 글")); device.idle()
        assertEquals(SaveState.Failed, s.saveState.value)

        // 디스크 줄을 잠깐 붙잡아 둔 사이에 맡긴다.
        launch(Io) { Thread.sleep(300) }
        s.updateBlock("ch_a", s.blocks("ch_a").value[1].copy(text = "마지막 글"))
        r.settled()
        assertTrue("마지막 글" in device.file("projects/prj_a/scenarios/ch_a/blocks.jsonl").readText())
        assertEquals(SaveState.Failed, s.saveState.value)
        // 맡긴 것이 없으면 바로.
        r.settled()
    }

    /** 「다시 저장」이 돌려준 것이 끝나면 다 해 본 것이다: 됐으면 `Saved`, 또 안 됐으면 `Failed`. */
    @Test
    fun retryTellsWhenItIsOver() = runBlocking {
        val s = device.start().open("prj_a").apply { awaitLoaded() }
        device.write("$jam/막음", "")
        s.updatePage(s.page("pg_a")!!.copy(subtitle = "고친 글")); device.idle()
        s.retrySave().join()
        assertEquals(SaveState.Failed, s.saveState.value)
        device.file(jam).deleteRecursively()
        s.retrySave().join()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertTrue("고친 글" in device.file(page).readText())
    }

    /**
     * 앱이 뒤에 있는 동안 웹이 이어져 고치고 끊겼다(화면이 없어 잠금이 한 번도 걸리지 않음).
     * 돌아온 휴대폰이 옛 글을 들고 있다가 다른 칸을 고치며 웹의 글을 덮지 않는다.
     */
    @Test
    fun webEditsWhileTheAppIsAwayAreNotOverwritten() = runBlocking {
        val r = device.start()
        val s = r.open("prj_a").apply { awaitLoaded(); blocks("ch_a") }; device.idle()
        fun web(rel: String, from: String, to: String) = device.file(rel).let { f: File -> f.writeText(f.readText().also { assertTrue(from in it) }.replace(from, to)) }
        device.lock.begin(WebEditor("Chrome"))
        web(page, "항해사", "웹에서 쓴 소개")
        web("projects/prj_a/scenarios/ch_a/blocks.jsonl", "불을 켜 줘.", "웹에서 쓴 대사")
        web("projects/prj_a/project.json", "등대섬 이야기", "웹에서 쓴 줄거리")
        device.lock.reread()
        device.lock.end(); device.lock.settle(); device.idle()
        assertFalse(s.readOnly)
        s.updatePage(s.page("pg_a")!!.copy(title = "하늬바람"))
        s.addBlock("ch_a", app.civilight.pro.core.model.BlockType.Scene, "새 줄"); device.idle()
        assertTrue("웹에서 쓴 소개" in device.file(page).readText())
        assertTrue("웹에서 쓴 대사" in device.file("projects/prj_a/scenarios/ch_a/blocks.jsonl").readText())
        assertTrue("웹에서 쓴 줄거리" in device.file("projects/prj_a/project.json").readText())
    }

    /** 다시 읽기가 불리기도 전에(웹의 마지막 저장 바로 뒤) 끊겨도 마찬가지. */
    @Test
    fun webEditJustBeforeTheLinkEndsIsRead() {
        val s = device.start().open("prj_a").apply { runBlocking { awaitLoaded() } }; device.idle()
        device.lock.begin(WebEditor("Chrome"))
        device.file(page).let { it.writeText(it.readText().replace("항해사", "웹에서 쓴 소개")) }
        device.lock.end(); device.idle()
        assertEquals("웹에서 쓴 소개", s.page("pg_a")!!.subtitle)
    }

    /** 웹이 붙어 있는 동안에는 잠기지 않았어도 못 쓴 글을 디스크에 밀어 넣지 않는다. 끊긴 뒤에 쓰고, 그사이 웹이 고친 것은 사본으로 남긴다. */
    @Test
    fun unsavedWritingWaitsForTheWebToLeave() {
        val s = device.start().open("prj_a").apply { runBlocking { awaitLoaded() } }
        device.write("$jam/막음", "")
        s.updatePage(s.page("pg_a")!!.copy(subtitle = "휴대폰 글")); device.idle()
        device.lock.begin(WebEditor("Chrome"))
        device.file(jam).deleteRecursively()
        device.file(page).let { it.writeText(it.readText().replace("항해사", "웹의 글")) }
        device.lock.reread(); device.idle()
        assertTrue("웹의 글" in device.file(page).readText(), "웹이 고치는 중인 파일을 바꾸지 않는다")
        assertEquals("휴대폰 글", s.page("pg_a")!!.subtitle)
        device.lock.end(); device.idle()
        assertEquals(SaveState.Saved, s.saveState.value)
        assertTrue("휴대폰 글" in device.file(page).readText())
        assertTrue("웹의 글" in device.file("projects/prj_a/.unread/pages/character/pg_a.json").readText())
    }
}
