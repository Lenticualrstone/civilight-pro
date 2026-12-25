package app.civilight.pro.core.data

import app.civilight.pro.core.model.BlockType
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 웹이 고친 것을 넣을 때 휴대폰의 글 · 설정 · 그림이 지워지지 않는지. 옛 웹이 보내는 모양 그대로 흉내 낸다. */
class WebIntakeTest {
    private val device = Device().apply { project050() }
    private val repo = device.start()
    private var hidden = setOf<String>()
    private var full = false
    private var intake = make()

    private fun make() = WebIntake(device.files, File(device.files, "own"), repo, { hidden }) { p, b ->
        if (full) throw IOException("꽉 참")
        val f = device.file(p)
        if (b == null) f.delete() else { f.parentFile!!.mkdirs(); f.writeBytes(b) }
    }

    private val p = "projects/prj_a"
    private val info = "$p/project.json"
    private val blocks = "$p/scenarios/ch_a/blocks.jsonl"
    private val chapter = "$p/scenarios/ch_a/scenario.json"
    private val page = "$p/pages/character/pg_a.json"

    private fun text(rel: String) = device.file(rel).readText()
    private fun library(vault: Boolean = false) = intake.sent(
        device.file("projects").walkTopDown().onEnter { !it.name.startsWith(".") }.filter { it.isFile }.map { it.relativeTo(device.files).invariantSeparatorsPath }
            .filter { (it.split('/')[1] in hidden) == vault }.associateWith { device.file(it).readBytes() }, vault,
    )
    private fun put(s: Long, path: String, text: String?) = WebPut(s, path, text?.encodeToByteArray())
    private fun resend(vararg items: WebPut) = intake.resent(items.toList())
    private fun aside() = device.file("$p/.unread").walkTopDown().filter { it.isFile && !it.name.startsWith(".") }.map { it.relativeTo(device.file("$p/.unread")).invariantSeparatorsPath }.sorted().toList()
    private val done = listOf(WebTaken.Done)

    // ── 끊긴 뒤 휴대폰에서 쓴 글 ──────────────────────────────
    @Test fun phoneTextWrittenAfterTheCutStays() {
        val s = repo.open("prj_a").also { runBlocking { it.awaitLoaded() } }
        s.blocks("ch_a"); s.unread; device.idle()
        library()
        intake.write(blocks, text(blocks).replace("파도 소리", "바람 소리").encodeToByteArray(), 1)
        val late = text(blocks).replace("#1 밤", "#1 새벽")
        s.let { device.lock.reread(); device.idle() }
        s.addBlock("ch_a", BlockType.Direction, "휴대폰에서 이어 씀"); device.idle()
        val phone = text(blocks)
        // 앱이 꺼졌다 켜졌어도 견줄 수 있다.
        intake = make()
        assertEquals(done, resend(put(2, blocks, late)))
        assertEquals(phone, text(blocks))
        assertEquals(listOf("scenarios/ch_a/blocks.jsonl"), aside())
        assertEquals(late, text("$p/.unread/scenarios/ch_a/blocks.jsonl"))
        device.lock.reread(); device.idle()
        assertEquals(listOf("scenarios/ch_a/blocks.jsonl#web"), s.unread.value.map { it.path })
        assertEquals("웹에서 고친 글 · 휴대폰 글로 바뀜", s.unread.value.single().detail)
    }

    @Test fun chapterFilesStandTogether() {
        library()
        device.file(chapter).writeText(text(chapter).replace("첫 번째", "휴대폰"))
        val before = text(blocks)
        assertEquals(done, resend(put(1, blocks, "\n")))
        assertEquals(before, text(blocks))
        assertEquals(done, resend(put(2, blocks, null)))
        assertTrue(device.file(blocks).isFile, "지우라는 것도 듣지 않는다")
    }

    @Test fun untouchedFileTakesTheLateText() {
        library()
        intake.write(page, text(page).replace("하늬", "하나").encodeToByteArray(), 1)
        val late = text(page).replace("하나", "하늘")
        assertEquals(listOf(WebTaken.Done, WebTaken.Done), resend(put(2, page, "{}"), put(3, page, late)))
        assertEquals(late, text(page))
        assertEquals(emptyList(), aside())
    }

    /** 휴대폰이 다 받았는데 답만 가지 못한 것: 그 뒤에 휴대폰에서 고쳤어도 남길 것이 없다. */
    @Test fun alreadyTakenIsNotTakenAgain() {
        library()
        val web = text(page).replace("하늬", "하나")
        intake.write(page, web.encodeToByteArray(), 5)
        device.file(page).writeText(web.replace("하나", "휴대폰"))
        assertEquals(done, resend(put(5, page, web)))
        library()
        assertEquals(done, resend(put(5, page, web)))
        assertTrue("휴대폰" in text(page))
        assertEquals(emptyList(), aside())
    }

    /** 다른 탭이 오래전에 쥔 글: 마지막 연결에서 웹이 알던 모습과 같아도 덮지 않는다. */
    @Test fun anotherTabDoesNotOverwrite() {
        library()
        intake.write(page, text(page).replace("하늬", "하나").encodeToByteArray(), 3)
        val now = text(page)
        assertEquals(done, resend(put(40, page, "{\"id\":\"pg_a\",\"title\":\"옛 탭\"}")))
        assertEquals(now, text(page))
        assertEquals(listOf("pages/character/pg_a.json"), aside())
    }

    /** 처음부터 기억이 없으면: 있는 파일은 지키고, 없는 파일은 새로 받는다. */
    @Test fun withoutMemoryPhoneStays() {
        val before = text(page)
        resend(put(1, page, "{\"id\":\"pg_a\",\"title\":\"웹\"}"), put(2, "$p/pages/note/pg_n.json", "{\"id\":\"pg_n\"}"))
        // 이어지는지 알 수 없어 앞 연결로 여겨도 알던 모습이 없으니 휴대폰 것이 남는다.
        assertEquals(before, text(page))
        assertTrue(device.file("$p/pages/note/pg_n.json").isFile)
    }

    @Test fun deletedOnPhoneIsNotBroughtBack() {
        library()
        device.file(page).delete()
        resend(put(1, page, "{\"id\":\"pg_a\",\"title\":\"웹\"}"))
        assertFalse(device.file(page).exists())
        assertEquals(listOf("pages/character/pg_a.json"), aside())
        device.file(p).deleteRecursively()
        assertEquals(done, resend(put(2, page, "{}")))
        assertFalse(device.file(p).exists(), "영구 삭제한 프로젝트")
    }

    @Test fun webDeletedProjectIsAllOrNothing() {
        library()
        val all = device.file(p).walkTopDown().filter { it.isFile }.map { it.relativeTo(device.files).invariantSeparatorsPath }.sorted().toList()
        device.file(page).appendText(" ")
        assertTrue(resend(*all.mapIndexed { i, f -> put(i + 1L, f, null) }.toTypedArray()).all { it == WebTaken.Done })
        assertEquals(all.size, all.count { device.file(it).isFile })
        library()
        resend(*all.mapIndexed { i, f -> put(i + 100L, f, null) }.toTypedArray())
        assertEquals(0, all.count { device.file(it).isFile })
    }

    /** 적지 못한 것은 받았다고 하지 않고, 다음에 오면 그대로 받는다. */
    @Test fun failedWriteIsTakenNextTime() {
        library()
        intake.write(info, device.file(info).readBytes(), 1)
        full = true
        val late = text(page).replace("하늬", "하늘")
        assertEquals(listOf(WebTaken.Failed), resend(put(2, page, late)))
        full = false
        library()
        intake.write(info, device.file(info).readBytes(), 9)
        assertEquals(done, resend(put(2, page, late)))
        assertEquals(late, text(page))
    }

    // ── 프로젝트 정보 ─────────────────────────────────────
    private fun phoneInfo() = text(info).dropLast(1) + ",\"personColor\":false,\"starOrder\":[\"pg_f\",\"pg_a\"]}"

    @Test fun webKeepsWhatItDoesNotKnow() {
        val old = text(info)
        device.file(info).writeText(phoneInfo())
        library()
        // 옛 웹: 두 칸을 버리고, 비운 표지는 칸째 빼고 보낸다.
        intake.write(info, old.replace("\"cover\":{\"icon\":\"book\",\"color\":\"violet\"},", "").replace("\"openedAt\":90", "\"openedAt\":95").encodeToByteArray(), 1)
        val s = repo.open("prj_a").also { runBlocking { it.awaitLoaded() } }.meta.value!!
        assertEquals(listOf("pg_f", "pg_a"), s.starOrder)
        assertFalse(s.personColor)
        assertEquals(null, s.cover)
        assertEquals(95, s.openedAt)
        assertEquals("깨짐", WebIntake.withPhoneKeys("깨짐".encodeToByteArray(), "{}".encodeToByteArray()).decodeToString())
        assertEquals("{ }", WebIntake.withPhoneKeys("{ }".encodeToByteArray(), "깨짐".encodeToByteArray()).decodeToString())
    }

    /** 휴대폰에서 열기만 한 것은 고친 것이 아니다. 이름을 고쳤으면 고친 것이다. */
    @Test fun openingIsNotEditing() {
        val old = text(info)
        library()
        device.file(info).writeText(phoneInfo().replace("\"openedAt\":90", "\"openedAt\":500"))
        resend(put(1, info, old.replace("유리등 항로", "웹 이름")))
        assertTrue("웹 이름" in text(info) && "starOrder" in text(info))
        device.file(info).writeText(text(info).replace("웹 이름", "휴대폰 이름"))
        resend(put(2, info, old.replace("유리등 항로", "늦은 이름")))
        assertTrue("휴대폰 이름" in text(info))
        assertTrue("project.json" in aside())
    }

    // ── 그림 ────────────────────────────────────────────
    @Test fun imageInTheTrashIsNotErased() {
        val (a, b) = "media/${"a".repeat(64)}.webp" to "media/${"b".repeat(64)}.webp"
        for (m in listOf(a, b)) device.write("$p/$m", "그림")
        device.file(page).writeText(text(page).replace("\"portrait\":{", "\"portrait\":{\"image\":\"$a\","))
        val r = Device(device.files).start()
        val s = r.open("prj_a").also { runBlocking { it.awaitLoaded() } }
        s.deletePage("pg_a"); device.idle()
        library()
        intake.write("$p/$a", null, 1)
        intake.write("$p/$b", null, 2)
        assertTrue(device.file("$p/$a").isFile)
        assertFalse(device.file("$p/$b").exists())
        // 웹이 프로젝트를 통째로 지우면 남긴 그림 때문에 「열 수 없음」이 되지 않는다.
        device.file(p).walkTopDown().filter { it.isFile }.map { it.relativeTo(device.files).invariantSeparatorsPath }.sorted().toList()
            .forEachIndexed { i, f -> intake.write(f, null, 3L + i) }
        assertEquals(0, device.file(p).walkTopDown().count { it.isFile })
    }

    @Test fun imageOfUnreadablePageIsNotErased() {
        val a = "media/${"a".repeat(64)}.webp"
        device.write("$p/$a", "그림")
        device.write("$p/pages/character/pg_z.json", "{\"id\":\"pg_z\",\"portrait\":{\"image\":\"$a\"")
        intake.write("$p/$a", null, 1)
        assertTrue(device.file("$p/$a").isFile)
    }

    // ── 숨긴 프로젝트 ─────────────────────────────────────
    @Test fun hiddenLateTextWaitsForTheLock() {
        hidden = setOf("prj_a")
        val late = text(page).replace("하늬", "하늘")
        library()
        assertEquals(listOf(WebTaken.Locked), resend(put(1, page, late)), "웹에 연 적이 없다")
        library(vault = true)
        assertEquals(done, resend(put(2, page, late)))
        assertFalse("하늘" in text(page))
        intake = make()
        library() // 서재를 다시 보내도 숨긴 프로젝트의 앞 모습은 잊지 않는다
        assertEquals(1, intake.held())
        assertEquals(0, intake.openHeld(all = false))
        assertEquals(1, intake.openHeld(all = true))
        assertEquals(late, text(page))
        assertEquals(0, intake.held())
    }

    @Test fun hiddenLateTextDoesNotOverwriteEither() {
        hidden = setOf("prj_a")
        library(vault = true)
        resend(put(1, page, text(page).replace("하늬", "하늘")))
        device.file(page).writeText(text(page).replace("하늬", "휴대폰"))
        assertEquals(1, intake.openHeld(all = true))
        assertTrue("휴대폰" in text(page))
        assertEquals(listOf("pages/character/pg_a.json"), aside())
        resend(put(2, page, "{}"))
        device.file(p).deleteRecursively()
        hidden = emptySet()
        intake.openHeld(all = false)
        assertEquals(0, intake.held())
        assertFalse(device.file(p).exists())
    }
}
