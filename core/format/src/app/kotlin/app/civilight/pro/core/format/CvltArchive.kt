package app.civilight.pro.core.format; import app.civilight.pro.core.jvm.*

import kotlinx.serialization.Serializable
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * `.cvlt` 컨테이너 (OCF/OpenRaster 방식).
 * 첫 엔트리 `mimetype`(무압축) → `manifest.json` → 나머지(텍스트는 DEFLATE, 미디어는 STORED).
 */
object CvltArchive {
    const val MIME = "application/vnd.civilight.project+zip"
    /**
     * 2 = 위키 본문 블록 · id 링크(2026-12-08). 1만 아는 앱은 2를 읽기 전용으로 연다.
     * 3 = 기본 분류 「사건」 · 사건의 때(`when`) · 같은 해 순서(`order`)(2026-12-09). 2만 아는 앱이 때를 모르고 덮어쓰지 않게 읽기 전용으로.
     * 4 = 색상 시안지 블록(`swatch` · 블록 `color`) · 문서 대표색(`accent`) · 프로젝트 `showAccent` · 모래시계 색(`hourglass`)(2026-12-09, 0.4.0.0).
     *     3까지 아는 앱(0.3.0.0)은 4 파일을 **읽기 전용**으로 연다 — 모르는 칸을 버리고 덮어쓰지 않게. 그 앱에서 시안지는 모르는 종류라
     *     메모(`text`)만 문단으로 보이고 칩 · 색 이름은 안 보인다. 대표색 · 모래시계 색 · 「인물 대표색 보이기」는 보이지 않는다.
     */
    const val FORMAT_VERSION = 4

    /** 풀 때 한 파일 · 전체 크기 상한 (zip 폭탄 방지). */
    private const val MAX_ENTRY = 64L * 1024 * 1024
    private const val MAX_TOTAL = 512L * 1024 * 1024
    private const val MAX_ENTRIES = 20_000

    @Serializable
    data class Manifest(
        val formatVersion: Int,
        val generator: String = "Civilight Pro",
        val entries: List<Entry> = emptyList(),
    )

    @Serializable
    data class Entry(val path: String, val sha256: String, val size: Long)

    data class Unpacked(val formatVersion: Int) {
        /** 앱보다 새 형식이면 읽기 전용. */
        val readOnly get() = formatVersion > FORMAT_VERSION
    }

    /** 내보내고 가져올 파일인지: 점으로 시작하는 이름 · 폴더(임시 파일, `.readonly`, `.unread/` …)와 휴지통은 뺀다. */
    fun isShared(path: String): Boolean = path.split('/').let { parts -> parts.none { it.startsWith(".") } && parts[0] != Layout.TRASH && path != Layout.TRASHED }

    /**
     * 작업 폴더 → `.cvlt`. [formatVersion]은 앱보다 새 형식에서 가져온(읽기 전용) 프로젝트를 다시 내보낼 때만 — 원래 번호를 그대로 적는다.
     * [more] = 폴더 밖에 있지만 함께 담을 것(폴더 안의 자리 → 파일). 자리가 같으면 이쪽을 담는다.
     */
    fun pack(folder: File, out: OutputStream, generator: String = "Civilight Pro", formatVersion: Int = FORMAT_VERSION, more: Map<String, File> = emptyMap()) {
        val files = (folder.walkTopDown().onEnter { it == folder || !it.name.startsWith(".") }.filter { it.isFile }.associateBy { it.relativeTo(folder).invariantSeparatorsPath } + more)
            .map { (p, f) -> f to p }
            .filter { (_, p) -> isShared(p) && p != Layout.MIMETYPE && p != Layout.MANIFEST }
            .sortedBy { it.second }
        // 글 파일은 한 번만 읽어 목록과 내용이 어긋나지 않게 한다(내보내는 동안 웹이 고칠 수 있다). 그림은 이름이 곧 내용이라 다시 읽는다.
        val texts = HashMap<String, ByteArray>()
        val entries = files.map { (f, p) ->
            if (p.startsWith("${Layout.MEDIA}/")) Entry(p, sha256(f), f.length())
            else f.readBytes().let { texts[p] = it; Entry(p, sha256(it), it.size.toLong()) }
        }
        ZipOutputStream(out).use { zip ->
            zip.stored(Layout.MIMETYPE, MIME.toByteArray(Charsets.US_ASCII))
            zip.deflated(Layout.MANIFEST, CvltJson.encodeToString(Manifest.serializer(), Manifest(formatVersion, generator, entries)).toByteArray())
            for ((f, p) in files) {
                val text = texts.remove(p)
                if (text != null) zip.deflated(p, text) else zip.stored(p, f.readBytes())
            }
        }
    }

    /** 파일들을 있는 그대로 zip으로(원본 내보내기). [files] = 보일 경로 → 파일. */
    fun zip(files: Map<String, File>, out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            for ((name, f) in files) {
                zip.putNextEntry(ZipEntry(name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * 여러 묶음(`.cvlt` · zip)을 담는 바깥 zip(「모두 내보내기」). 담는 것은 이미 눌러 묶은 것이라 다시 누르지 않는다.
     * 이름은 제목에서 만들고, 겹치면 번호를 붙인다. 다 담고 닫는다([out]도 닫힌다).
     */
    class Bundle(out: OutputStream) : AutoCloseable {
        private val zip = ZipOutputStream(out).apply { setLevel(0) }
        private val names = HashSet<String>()

        fun add(title: String, extension: String, write: (OutputStream) -> Unit) {
            val base = fileName(title)
            // 대소문자를 가리지 않는 컴퓨터에서 풀어도 서로 덮지 않게.
            val name = generateSequence(1) { it + 1 }.map { n -> (if (n == 1) base else "$base ($n)") + ".$extension" }.first { names.add(it.lowercase()) }
            zip.putNextEntry(ZipEntry(name))
            write(object : OutputStream() {
                override fun write(b: Int) = zip.write(b)
                override fun write(b: ByteArray, off: Int, len: Int) = zip.write(b, off, len)
                override fun flush() = zip.flush()
                /** 안쪽 묶음은 저마다 닫지만 바깥 zip은 이어진다. */
                override fun close() = Unit
            })
            zip.closeEntry()
        }

        override fun close() = zip.close()
    }

    /** 제목에서 파일 이름으로 못 쓰는 글자를 빼고 길이를 줄인다. 남는 것이 없으면 「프로젝트」. */
    private fun fileName(title: String): String {
        val clean = title.map { if (it in "\\/:*?\"<>|" || it.isISOControl()) ' ' else it }.joinToString("")
        return SearchText.oneLine(clean).trim('.', ' ').take(60).trimEnd { it == ' ' || it == '.' || it.isHighSurrogate() }.ifEmpty { "프로젝트" }
    }

    private fun ZipOutputStream.stored(name: String, bytes: ByteArray) {
        putNextEntry(ZipEntry(name).apply {
            method = ZipEntry.STORED
            size = bytes.size.toLong()
            compressedSize = bytes.size.toLong()
            crc = CRC32().apply { update(bytes) }.value
        })
        write(bytes)
        closeEntry()
    }

    private fun ZipOutputStream.deflated(name: String, bytes: ByteArray) {
        putNextEntry(ZipEntry(name))
        write(bytes)
        closeEntry()
    }

    /** 지나가는 바이트에서 zip의 맺음 표시(`PK\u0005\u0006`)를 찾는 입력. 그것이 있으면 파일이 끝까지 온 것이다. */
    private class Tail(input: InputStream) : FilterInputStream(input) {
        private var seen = 0
        var whole = false
            private set

        private fun pass(b: Int) {
            seen = (seen shl 8) or (b and 0xFF)
            if (seen == 0x504B0506) whole = true
        }

        override fun read(): Int = super.read().also { if (it >= 0) pass(it) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { n -> for (i in off until off + n) pass(b[i].toInt()) }

        /** zip 쪽만 닫히고 입력은 열어 둔다([drained]가 남은 것을 마저 본다). 입력은 [unpack]이 닫는다. */
        override fun close() = Unit

        /** 남은 것을 끝까지 흘려보내고, 온전히 왔는지 돌려준다. */
        fun drained(): Boolean {
            runCatching {
                val buf = ByteArray(16 * 1024)
                var left = MAX_TOTAL
                while (!whole && left > 0) { val n = read(buf, 0, buf.size); if (n < 0) break; left -= n }
            }
            return whole
        }
    }

    /**
     * [dest]는 비어 있어야 한다. 끝까지 풀고, manifest에 적힌 파일이 모두 있고 크기 · sha256이 맞는지 본다
     * (목록이 없는 옛 파일은 이 확인만 건너뛴다). 점으로 시작하는 것은 버린다.
     * 실패하면 [dest]를 지우고 [ImportException].
     */
    fun unpack(input: InputStream, dest: File): Unpacked {
        val tail = Tail(input)
        try {
            return unpackAll(tail, dest)
        } catch (t: Throwable) {
            dest.deleteRecursively()
            throw when {
                t is ImportException -> t
                // 도중에 끝나면 zip은 자리에 따라 여러 오류를 낸다 — 오류 종류가 아니라 맺음 표시로 가른다.
                t is IOException -> ImportException(if (tail.drained()) ImportFail.Broken else ImportFail.Truncated, cause = t)
                t is IllegalArgumentException -> ImportException(ImportFail.Broken, cause = t)
                else -> t
            }
        } finally {
            runCatching { input.close() }
        }
    }

    private fun unpackAll(input: Tail, dest: File): Unpacked {
        dest.mkdirs()
        val base = dest.canonicalFile
        var manifest: Manifest? = null
        val got = HashMap<String, Entry>()
        var total = 0L
        var count = 0
        ZipInputStream(input).use { zip ->
            var first = true
            while (true) {
                val e = zip.nextEntry ?: break
                if (++count > MAX_ENTRIES) throw ImportException(ImportFail.TooBig)
                val name = e.name
                if (first) {
                    first = false
                    if (name != Layout.MIMETYPE) throw ImportException(ImportFail.NotCivilight)
                    val mime = ByteArray(1024)
                    var len = 0
                    while (len < mime.size) { val n = zip.read(mime, len, mime.size - len); if (n < 0) break; len += n }
                    if (String(mime, 0, len, Charsets.US_ASCII).trim() != MIME) throw ImportException(ImportFail.NotCivilight)
                    continue
                }
                if (e.isDirectory) continue
                val out = File(base, name).canonicalFile
                if (!out.path.startsWith(base.path + File.separator)) throw ImportException(ImportFail.Broken)
                val path = out.relativeTo(base).invariantSeparatorsPath
                val shared = isShared(path)
                val md = MessageDigest.getInstance("SHA-256")
                var written = 0L
                (if (shared) create(out) else null).use { os ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = zip.read(buf)
                        if (n < 0) break
                        written += n
                        total += n
                        if (written > MAX_ENTRY || total > MAX_TOTAL) throw ImportException(ImportFail.TooBig)
                        md.update(buf, 0, n)
                        if (os != null) onDisk(dest) { os.write(buf, 0, n) }
                    }
                }
                if (path == Layout.MANIFEST) manifest = CvltJson.decodeFromString(Manifest.serializer(), out.readText())
                else if (shared) got[path] = Entry(path, hex(md), written)
            }
            if (first) throw ImportException(ImportFail.NotCivilight)
        }
        val listed = manifest?.entries.orEmpty().filter { isShared(it.path) }
        fun missing() = ImportException(if (input.drained()) ImportFail.Broken else ImportFail.Truncated)
        if (listed.isEmpty() && !input.drained()) throw missing()
        for (e in listed) {
            val g = got[e.path] ?: throw missing()
            if (g.size != e.size || !g.sha256.equals(e.sha256, ignoreCase = true)) throw ImportException(ImportFail.Broken)
        }
        if (Layout.PROJECT !in got) throw missing()
        File(base, Layout.MANIFEST).delete()
        return Unpacked(manifest?.formatVersion ?: 0)
    }

    private fun create(f: File): OutputStream = onDisk(f) { f.parentFile?.mkdirs(); f.outputStream() }

    /** 기기에 쓰다가 난 오류는 파일 탓이 아니다. */
    private inline fun <T> onDisk(at: File, write: () -> T): T = try {
        write()
    } catch (e: IOException) {
        val space = generateSequence(at) { it.parentFile }.firstOrNull { it.exists() }?.usableSpace ?: Long.MAX_VALUE
        if (isNoSpace(e, space)) throw ImportException(ImportFail.TooBig, "저장 공간 부족 · 공간을 비운 뒤 가져오기", e)
        throw ImportException(ImportFail.Broken, "기기에 풀 수 없는 파일 · 다른 파일 선택", e)
    }

    private fun sha256(bytes: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").apply { update(bytes) })

    private fun hex(md: MessageDigest): String = md.digest().joinToString("") { "%02x".format(it) }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return hex(md)
    }
}
