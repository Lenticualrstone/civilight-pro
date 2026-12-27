package app.civilight.pro.core.check

import app.civilight.pro.core.jvm.Charsets
import app.civilight.pro.core.jvm.DEFAULT_BUFFER_SIZE
import app.civilight.pro.core.jvm.MemoryDisk
import app.civilight.pro.core.jvm.appendText
import app.civilight.pro.core.jvm.copyRecursively
import app.civilight.pro.core.jvm.compute
import app.civilight.pro.core.jvm.computeIfAbsent
import app.civilight.pro.core.jvm.computeIfPresent
import app.civilight.pro.core.jvm.copyTo
import app.civilight.pro.core.jvm.deleteRecursively
import app.civilight.pro.core.jvm.extension
import app.civilight.pro.core.jvm.format
import app.civilight.pro.core.jvm.getOrDefault
import app.civilight.pro.core.jvm.merge
import app.civilight.pro.core.jvm.nameWithoutExtension
import app.civilight.pro.core.jvm.normalize
import app.civilight.pro.core.jvm.readBytes
import app.civilight.pro.core.jvm.readLines
import app.civilight.pro.core.jvm.readText
import app.civilight.pro.core.jvm.putIfAbsent
import app.civilight.pro.core.jvm.relativeTo
import app.civilight.pro.core.jvm.removeIf
import app.civilight.pro.core.jvm.resolve
import app.civilight.pro.core.jvm.toByteArray
import app.civilight.pro.core.jvm.useLines
import app.civilight.pro.core.jvm.walkBottomUp
import app.civilight.pro.core.jvm.walkTopDown
import app.civilight.pro.core.jvm.writeBytes
import app.civilight.pro.core.jvm.writeText
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.lang.System
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.io.encoding.Base64
import kotlin.random.Random

/** `:core:jvm`이 실제 JVM처럼 구는지. 기대값은 JDK에서 같은 일을 시켜 얻은 것이다. */
internal val ShimCases = listOf(
    Case("파일의 이름과 길") {
        assertEquals("/a/b", File("/a//b/").path)
        assertEquals("..", File("a/b/..").name)
        assertEquals("q", File(null as String?, "q").path)
        assertEquals("", File("/").name)
        assertNull(File("/").parent)
        assertEquals("/", File("/a").parent)
        assertNull(File("a").parent)
        assertEquals("/b", File(File(""), "b").path)
        assertEquals("/a", File("/a", "").path)
        assertEquals("/a/c", File("/a/./b/../c").canonicalPath)
        assertEquals("tar" to "x.y", File("/x.y.tar").let { it.extension to it.nameWithoutExtension })
        assertEquals("../c/d", File("/a/c/d").relativeTo(File("/a/b")).path)
        assertEquals("/c", File("/a").resolve("/c").path)
        assertEquals("/a/c", File("/a/b/../c/.").normalize().path)
        assertEquals(listOf(File("/a"), File("/b")), listOf(File("/b"), File("/a")).sorted())
    },
    Case("폴더 만들기 · 지우기 · 이름 바꾸기") {
        val d = MemoryDisk("t").root
        val x = File(d, "a")
        assertEquals(listOf(true, false, false), listOf(x.mkdirs(), x.mkdirs(), x.mkdir()))
        assertEquals(0, x.list()!!.size)
        assertNull(File(x, "z").list())
        assertFalse(File(x, "z").delete())
        FileOutputStream(File(x, "f")).use { it.write(1) }
        assertFalse(x.delete(), "빈 폴더가 아님")
        assertEquals(1L, File(x, "f").length())
        assertFalse(File(x, "f").createNewFile())
        val y = File(d, "y").apply { mkdirs() }
        assertTrue(x.renameTo(y))
        assertFalse(x.exists())
        File(x, "n").mkdirs()
        File(y, "g").mkdirs()
        assertFalse(y.renameTo(x), "빈 폴더 자리에만")
        assertFalse(y.renameTo(File(y, "g/in")), "제 안으로는 못 옮김")
        assertFalse(File("/어디에도-없음").mkdirs())
        assertFalse(d.delete())
        assertTrue(y.deleteRecursively() && !y.exists())
        assertTrue(y.deleteRecursively(), "없으면 참")
    },
    Case("없는 파일") {
        val d = MemoryDisk("t").root
        assertFailsWith<FileNotFoundException> { FileOutputStream(File(d, "no/f")) }
        assertFailsWith<FileNotFoundException> { FileOutputStream(d) }
        assertFailsWith<FileNotFoundException> { FileInputStream(d) }
        assertFailsWith<FileNotFoundException> { File(d, "f").readText() }
        assertEquals(0L, File(d, "none").usableSpace)
        assertTrue(d.usableSpace > 0)
        assertEquals(0L, File(d, "none").lastModified())
    },
    Case("Files.move") {
        val d = MemoryDisk("t").root
        val y = File(d, "y").apply { mkdirs(); File(this, "g").mkdirs() }
        val a = File(d, "a").apply { writeText("1") }
        val b = File(d, "b").apply { writeText("2") }
        assertFailsWith<java.nio.file.NoSuchFileException> { Files.move(File(d, "q").toPath(), y.toPath()) }
        assertFailsWith<FileAlreadyExistsException> { Files.move(a.toPath(), b.toPath()) }
        Files.move(a.toPath(), b.toPath(), StandardCopyOption.ATOMIC_MOVE)
        assertEquals("1" to false, b.readText() to a.exists())
        assertFailsWith<java.nio.file.FileSystemException> { Files.move(b.toPath(), y.toPath(), StandardCopyOption.ATOMIC_MOVE) }
        assertFailsWith<java.nio.file.DirectoryNotEmptyException> { Files.move(b.toPath(), y.toPath(), StandardCopyOption.REPLACE_EXISTING) }
        assertFailsWith<java.nio.file.NoSuchFileException> { Files.move(y.toPath(), File(d, "none/x").toPath(), StandardCopyOption.ATOMIC_MOVE) }
    },
    Case("쓰기 · 잇기 · 열어 둔 채 지우기") {
        val d = MemoryDisk("t").root
        val f = File(d, "f")
        f.writeText("하나\n둘\r\n셋")
        f.appendText("\n넷")
        assertEquals(listOf("하나", "둘", "셋", "넷"), f.readLines())
        assertEquals("셋", f.useLines { l -> l.first { it.startsWith("셋") } })
        val r = FileInputStream(f)
        f.delete()
        f.writeText("새것")
        assertEquals("하나\n둘\r\n셋\n넷", r.readBytes().decodeToString(), "열 때의 파일을 끝까지")
        val w = FileOutputStream(f)
        assertEquals(0L, f.length(), "열면 바로 비움")
        w.write("가".toByteArray()); w.fd.sync(); w.close()
        assertEquals("가", f.readText(Charsets.UTF_8))
        assertFailsWith<IOException> { w.write(1) }
        assertFailsWith<IOException> { w.fd.sync() }
        val big = Random(1).nextBytes(DEFAULT_BUFFER_SIZE * 3 + 7)
        f.writeBytes(big)
        assertContentEquals(big, f.copyTo(File(d, "deep/g")).readBytes())
        assertFailsWith<IOException> { f.copyTo(File(d, "deep/g")) }
    },
    Case("폴더 훑기 · 통째 복사") {
        val d = MemoryDisk("t", mapOf("p/a/1" to ByteArray(1), "p/a/.x/2" to ByteArray(2), "p/b" to ByteArray(3))).root
        val p = File(d, "p")
        assertEquals(listOf("", "a", "a/1", "a/.x", "a/.x/2", "b"), p.walkTopDown().map { it.relativeTo(p).path }.toList())
        assertEquals(listOf("a/1", "a/.x/2", "a/.x", "a", "b", ""), p.walkBottomUp().map { it.relativeTo(p).path }.toList())
        assertEquals(listOf("a/1", "b"), p.walkTopDown().onEnter { !it.name.startsWith(".") }.filter { it.isFile }.map { it.relativeTo(p).path }.toList())
        assertTrue(p.copyRecursively(File(d, "q")))
        assertEquals(2L, File(d, "q/a/.x/2").length())
        assertFailsWith<IOException> { p.copyRecursively(File(d, "q")) }
        assertTrue(p.copyRecursively(File(d, "q"), overwrite = true))
        assertEquals(emptyList(), File(d, "none").walkTopDown().toList())
    },
    Case("디스크: 바뀐 것 알리기") {
        val told = ArrayList<String>()
        val disk = MemoryDisk("t", mapOf("a/1" to byteArrayOf(1), "a/2" to byteArrayOf(2))) { path, bytes -> told += "$path ${bytes?.size}" }
        fun said() = told.toList().also { told.clear() }
        val d = disk.root
        // 앱의 원자적 쓰기: 점 이름 임시 파일에 쓰고 바꿔 넣음 → 한 번만.
        File(d, ".1.tmp").writeText("abc")
        assertEquals(emptyList(), said())
        Files.move(File(d, ".1.tmp").toPath(), File(d, "a/1").toPath(), StandardCopyOption.ATOMIC_MOVE)
        assertEquals(listOf("a/1 3"), said())
        val w = FileOutputStream(File(d, "a/3")); w.write(ByteArray(5))
        assertEquals(emptyList(), said(), "닫기 전에는 알리지 않음")
        w.close(); w.close()
        assertEquals(listOf("a/3 5"), said())
        assertTrue(File(d, "a").renameTo(File(d, "b")))
        assertEquals(setOf("b/1 3", "b/2 1", "b/3 5", "a/1 null", "a/2 null", "a/3 null"), said().toSet())
        File(d, "b").renameTo(File(d, ".b"))
        assertEquals(setOf("b/1 null", "b/2 null", "b/3 null"), said().toSet())
        File(d, ".b").renameTo(File(d, "c"))
        assertEquals(setOf("c/1 3", "c/2 1", "c/3 5"), said().toSet())
        val late = FileOutputStream(File(d, "c/1"))
        File(d, "c").deleteRecursively()
        assertEquals(setOf("c/1 null", "c/2 null", "c/3 null"), said().toSet())
        late.write(1); late.close()
        assertEquals(emptyList(), said(), "지운 파일에 쓰던 흐름")
        disk.eject()
        assertFailsWith<IOException> { File(d, "x").writeText("늦은 글") }
        assertEquals(emptyList(), said())
    },
    Case("디스크: 넘겨준 바이트는 그대로") {
        val given = byteArrayOf(1, 2, 3)
        val disk = MemoryDisk("t", mapOf("a" to given))
        FileOutputStream(File(disk.root, "a")).use { it.write(ByteArray(3)) }
        File(disk.root, "a").appendText("x")
        assertContentEquals(byteArrayOf(1, 2, 3), given)
        assertContentEquals(byteArrayOf(0, 0, 0, 'x'.code.toByte()), disk.snapshot()["a"])
    },
    Case("CRC32 · SHA-256") {
        assertEquals(0xCBF43926L, CRC32().apply { update("123456789".encodeToByteArray()) }.value)
        fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", sha(ByteArray(0)))
        assertEquals("248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1", sha("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq".encodeToByteArray()))
        assertEquals("cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0", sha(ByteArray(1_000_000) { 'a'.code.toByte() }))
        val d = MessageDigest.getInstance("SHA-256")
        val b = Random(2).nextBytes(1000)
        for (i in b.indices step 63) d.update(b, i, minOf(63, b.size - i))
        assertEquals(sha(b), d.digest().joinToString("") { "%02x".format(it) }, "나눠 넣어도 같음")
    },
    Case("String.format") {
        assertEquals(
            "ff|0a|0ABCDE|+5|-5|3:07|1.01|2.68|0.3|-0.0|3|   42|42   |-0042|1,234,567|null|   ab|ab   |ab|x|%|10|ffffffffffffffff|0.000|10000000000.00|100.0|-003.142",
            "%02x|%02x|%06X|%+d|%+d|%d:%02d|%.2f|%.2f|%.1f|%.1f|%.0f|%5d|%-5d|%05d|%,d|%s|%5s|%-5s|%.2s|%c|%%|%2\$s|%x|%.3f|%.2f|%.1f|%08.3f".format(
                (-1).toByte(), 10.toByte(), 0xABCDE, 5, -5, 3, 7, 1.005, 2.675, 0.25, -0.04, 2.5, 42, 42, -42, 1234567, null, "ab", "ab", "abc", 'x', -1L, 1e-7, 1e10, 99.95, -3.14159,
            ),
        )
        assertEquals("0.50", "%.2f".format(0.5f))
        assertFailsWith<IllegalArgumentException> { "%d".format("a") }
        assertFailsWith<IllegalArgumentException> { "%d".format() }
    },
    Case("시계") {
        var last = System.nanoTime()
        repeat(1000) { val n = System.nanoTime(); assertTrue(n > last); last = n }
        assertTrue(System.currentTimeMillis() > 1_700_000_000_000)
    },
    Case("Map의 기본 함수") {
        val m = hashMapOf("a" to 1)
        assertEquals(1, m.putIfAbsent("a", 9)); assertNull(m.putIfAbsent("b", 2)); assertEquals(2, m["b"])
        assertEquals(1, m.computeIfAbsent("a") { 9 }); assertEquals(3, m.computeIfAbsent("c") { 3 })
        assertEquals(5, m.merge("c", 2) { x, y -> x + y }); assertEquals(7, m.merge("d", 7) { _, _ -> fail() })
        assertNull(m.merge("d", 0) { _, _ -> null }); assertFalse("d" in m)
        assertNull(m.computeIfPresent("a") { _, _ -> null }); assertFalse("a" in m)
        assertEquals(8, m.compute("a") { _, old -> assertNull(old); 8 }); assertEquals(0, m.getOrDefault("z", 0))
        val l = mutableListOf(1, 2, 3); assertTrue(l.removeIf { it > 1 }); assertEquals(listOf(1), l)
    },
    Case("zip: JDK가 쓴 것 읽기") {
        val got = unzip(Base64.decode(JDK_ZIP))
        assertEquals(listOf("mimetype", "pages/한글 이름.json", "empty.txt"), got.keys.toList())
        assertEquals("application/x-cvlt", got.getValue("mimetype").decodeToString())
        val text = buildString { for (i in 0 until 400) append("등대 ").append(i * 7919 % 1000).append(if (i % 3 == 0) "\n" else " · ") }
        assertEquals(text, got.getValue("pages/한글 이름.json").decodeToString())
        assertEquals(0, got.getValue("empty.txt").size)
    },
    Case("zip: 쓰고 읽기") {
        val r = Random(3)
        val files = linkedMapOf(
            "빈 것" to ByteArray(0), "한 글자" to byteArrayOf(7), "두 글자" to byteArrayOf(7, 7), "같은 글자" to ByteArray(70_000) { 65 },
            "아무 글자" to r.nextBytes(50_000), "글" to buildString { repeat(20_000) { append("불을 켜 줘 ").append(r.nextInt(300)) } }.encodeToByteArray(),
            "두 값" to ByteArray(100_000) { r.nextInt(2).toByte() }, "치우친 값" to ByteArray(200_000) { (r.nextDouble() * r.nextDouble() * r.nextDouble() * r.nextDouble() * 256).toInt().toByte() },
        )
        val bytes = zip(files)
        val got = unzip(bytes)
        assertEquals(files.keys.toList(), got.keys.toList())
        for ((k, v) in files) assertContentEquals(v, got[k], k)
        assertTrue(bytes.size < files.values.sumOf { it.size } / 2, "줄어듦: ${bytes.size}")
        // 한 바이트씩 읽는 입력 · 한 바이트씩 꺼내기.
        val small = zip(mapOf("a" to "가나다가나다가나다".encodeToByteArray(), "b" to byteArrayOf(1)))
        val slow = object : FilterInputStream(ByteArrayInputStream(small)) { override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(len, 1)) }
        ZipInputStream(slow).use { z ->
            assertEquals("a", z.nextEntry?.name)
            val out = ByteArrayOutputStream()
            while (true) { val c = z.read(); if (c < 0) break; out.write(c) }
            assertEquals("가나다가나다가나다", out.toByteArray().decodeToString())
            assertEquals("b", z.nextEntry?.name)
            assertNull(z.nextEntry)
        }
    },
    Case("zip: 잘린 것 · 깨진 것은 IOException") {
        for (bytes in listOf(Base64.decode(JDK_ZIP), zip(mapOf("a" to Random(4).nextBytes(300), "b" to ByteArray(3000) { (it / 9).toByte() })))) {
            val whole = unzip(bytes)
            var cut = 0
            for (n in 0 until bytes.size) {
                try {
                    val got = unzip(bytes.copyOf(n))
                    got.forEach { (k, v) -> assertContentEquals(whole[k], v, k) }
                } catch (_: IOException) { cut++ }
            }
            assertTrue(cut > 0)
            var caught = 0
            for (n in bytes.indices) {
                val b = bytes.copyOf().also { it[n] = (it[n].toInt() xor (1 shl n % 8)).toByte() }
                try { unzip(b) } catch (_: IOException) { caught++ }
            }
            assertTrue(caught > bytes.size / 3, "잡은 것 $caught / ${bytes.size}")
        }
        val z = ZipInputStream(ByteArrayInputStream(Base64.decode(JDK_ZIP).copyOf(300)))
        z.nextEntry; z.nextEntry
        assertFailsWith<EOFException> { z.readBytes() }
    },
    Case("zip: 쓰기 규칙") {
        val z = ZipOutputStream(ByteArrayOutputStream())
        z.putNextEntry(ZipEntry("a"))
        assertFailsWith<ZipException> { z.putNextEntry(ZipEntry("a")) }
        assertFailsWith<ZipException> { z.putNextEntry(ZipEntry("s").apply { method = ZipEntry.STORED }) }
        assertFailsWith<ZipException> { ZipOutputStream(ByteArrayOutputStream()).write(byteArrayOf(1)) }
        val e = ZipEntry("s").apply { method = ZipEntry.STORED; size = 1; crc = 5 }
        z.putNextEntry(e); z.write(1)
        assertFailsWith<ZipException> { z.closeEntry() }
    },
)

private fun unzip(bytes: ByteArray): Map<String, ByteArray> = unzip(ByteArrayInputStream(bytes))
private fun unzip(input: InputStream): Map<String, ByteArray> =
    ZipInputStream(input).use { z -> LinkedHashMap<String, ByteArray>().also { out -> while (true) { val e = z.nextEntry ?: break; out[e.name] = z.readBytes() } } }

private fun zip(files: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
    ZipOutputStream(out).use { z ->
        for ((name, b) in files) {
            z.putNextEntry(ZipEntry(name).apply { if (b.size == 1) { method = ZipEntry.STORED; size = 1; crc = CRC32().apply { update(b) }.value } })
            z.write(b)
            z.closeEntry()
        }
    }
}.toByteArray()
