package app.civilight.pro.core.link

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 7절 3번 「파일 연결」: 경로 규칙 · 저장 폴더 · 나누기/잇기. */
class LinkFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun safePaths() {
        assertTrue(LinkPaths.isSafe("projects/p1/project.json"))
        assertTrue(LinkPaths.isSafe("notes/a b.json")) // 이름 속 띄어쓰기는 괜찮다
        listOf(
            "", "/etc/passwd", "projects/../settings.json", "..", "projects/./x", "projects//x", "projects/x/",
            "projects\\x", "projects/x\u0000.json",
        ).forEach { assertFalse(LinkPaths.isSafe(it), it) }
    }

    @Test fun phoneOnlyAndHidden() {
        val hidden = setOf("abc")
        assertTrue(LinkPaths.phoneOnly("settings.json"))
        assertTrue(LinkPaths.phoneOnly("web-link/settings.json"))
        assertFalse(LinkPaths.phoneOnly("notes/settings.json"))
        assertTrue(LinkPaths.inHidden("projects/abc/project.json", hidden))
        assertFalse(LinkPaths.inHidden("projects/abcd/project.json", hidden)) // 앞부분만 같은 id
        assertFalse(LinkPaths.inHidden("notes/abc/x", hidden))
        assertTrue(LinkPaths.sendable("projects/abcd/project.json", hidden))
        assertFalse(LinkPaths.sendable("projects/abc/project.json", hidden))
        assertFalse(LinkPaths.sendable("settings.json", hidden))
    }

    @Test fun refuseReasons() {
        val hidden = setOf("abc")
        assertEquals("path", LinkPaths.refuse("../x", hidden))
        assertEquals("locked", LinkPaths.refuse("settings.json", hidden))
        assertEquals("locked", LinkPaths.refuse("web-link/a.json", hidden))
        assertEquals("locked", LinkPaths.refuse("projects/abc/pages/p.json", hidden))
        assertNull(LinkPaths.refuse("projects/p1/pages/p.json", hidden))
    }

    /** 기밀 서고(7절 5번): 휴대폰에서 연 동안만 가린 프로젝트를 보내고 받는다. 설정 파일은 늘 거절. */
    @Test fun vaultOpensOnlyHiddenProjects() {
        val hidden = setOf("abc")
        assertTrue(LinkPaths.vaultSendable("projects/abc/pages/p.json", hidden))
        assertFalse(LinkPaths.vaultSendable("projects/abcd/pages/p.json", hidden), "앞부분만 같은 id는 서고가 아니다")
        assertFalse(LinkPaths.vaultSendable("notes/pages/note/n.json", hidden))
        assertFalse(LinkPaths.vaultSendable("settings.json", hidden))
        assertNull(LinkPaths.refuse("projects/abc/pages/p.json", hidden, vaultOpen = true))
        assertEquals("locked", LinkPaths.refuse("projects/abc/pages/p.json", hidden, vaultOpen = false))
        assertEquals("locked", LinkPaths.refuse("settings.json", hidden, vaultOpen = true))
        assertEquals("path", LinkPaths.refuse("projects/abc/../x", hidden, vaultOpen = true))
    }

    @Test fun listsOnlyAppFoldersWithoutTempFiles() {
        val root = tmp.root
        fun put(p: String, s: String) = File(root, p).apply { parentFile.mkdirs(); writeText(s) }
        put("projects/p1/project.json", "{}")
        put("projects/p1/.project.json.tmp", "임시")
        put("projects/p1/.cache/x", "숨은 폴더")
        put("notes/project.json", "n")
        put("themes/my.theme.json", "t")
        put("settings.json", "설정")
        put("other/x.json", "다른 폴더")
        val files = FolderLinkFiles(root) { setOf("p9") }
        assertEquals(listOf("notes/project.json", "projects/p1/project.json", "themes/my.theme.json"), files.list().keys.toList())
        assertEquals(setOf("p9"), files.hiddenIds())
    }

    @Test fun writesAtomicallyAndDeletes() {
        val files = FolderLinkFiles(tmp.root)
        files.write("projects/p1/pages/a.json", "하나".toByteArray())
        files.write("projects/p1/pages/a.json", "둘".toByteArray())
        val f = File(tmp.root, "projects/p1/pages/a.json")
        assertEquals("둘", f.readText())
        assertFalse(File(f.parentFile, ".a.json.tmp").exists())
        files.write("projects/p1/pages/a.json", null)
        assertFalse(f.exists())
        files.write("projects/p1/pages/a.json", null) // 없는 것을 지워도 괜찮다
    }

    @Test fun refusesBadPathsWhenWriting() {
        val files = FolderLinkFiles(tmp.root)
        listOf("settings.json", "other/x.json", "projects/../settings.json", "projects/.x.tmp", "projects").forEach { p ->
            assertFailsWith<IllegalArgumentException>(p) { files.write(p, byteArrayOf(1)) }
        }
        assertFalse(File(tmp.root, "settings.json").exists())
    }

    @Test fun refusesLinkLeavingTheFolder() {
        val outside = tmp.newFolder("outside")
        val root = tmp.newFolder("root")
        File(root, "projects").mkdirs()
        val link = File(root, "projects/away").toPath()
        runCatching { java.nio.file.Files.createSymbolicLink(link, outside.toPath()) }.onFailure { return } // 링크를 못 만드는 곳이면 건너뜀
        assertFailsWith<IllegalArgumentException> { FolderLinkFiles(root).write("projects/away/x.json", byteArrayOf(1)) }
        assertFalse(File(outside, "x.json").exists())
    }

    @Test fun smallContentIsOneNoteWithoutMore() {
        val base = JsonObject(mapOf("t" to JsonPrimitive("file"), "p" to JsonPrimitive("a")))
        val one = chunked(base, "abc")
        assertEquals(1, one.size)
        assertNull(one[0]["more"])
        assertEquals("abc", one[0]["b"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, chunked(base, null)[0]["b"])
    }

    @Test fun splitAndJoinRoundTrip() {
        val text = buildString { repeat(CHUNK * 2 + 123) { append('A' + it % 26) } }
        val parts = chunked(JsonObject(mapOf("t" to JsonPrimitive("put"), "s" to JsonPrimitive(7), "p" to JsonPrimitive("notes/x"))), text)
        assertEquals(3, parts.size)
        assertEquals(listOf(true, true, false), parts.map { it["more"]!!.jsonPrimitive.booleanOrNull })
        val r = Reassembler()
        // 다른 파일 조각이 사이에 끼어도 열쇠(t + s/p)로 따로 모인다.
        val other = chunked(JsonObject(mapOf("t" to JsonPrimitive("file"), "p" to JsonPrimitive("notes/y"))), "x".repeat(CHUNK + 1))
        assertNull(r.accept(parts[0]))
        assertNull(r.accept(other[0]))
        assertNull(r.accept(parts[1]))
        val whole = r.accept(parts[2])!!
        assertEquals(text, whole["b"]!!.jsonPrimitive.content)
        assertNull(whole["more"])
        assertEquals(7, whole["s"]!!.jsonPrimitive.content.toInt())
        assertEquals("x".repeat(CHUNK + 1), r.accept(other[1])!!["b"]!!.jsonPrimitive.content)
        // more 없는 쪽지는 그대로.
        val ping = JsonObject(mapOf("t" to JsonPrimitive("ping")))
        assertEquals(ping, r.accept(ping))
    }

    @Test fun bytesSurviveBase64RoundTrip() {
        val bytes = ByteArray(100_000) { (it * 31).toByte() }
        val b64 = java.util.Base64.getEncoder().encodeToString(bytes)
        val r = Reassembler()
        val whole = chunked(JsonObject(mapOf("t" to JsonPrimitive("file"), "p" to JsonPrimitive("p"))), b64).firstNotNullOf { r.accept(it) }
        assertContentEquals(bytes, java.util.Base64.getDecoder().decode(whole["b"]!!.jsonPrimitive.content))
    }
}
