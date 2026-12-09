package app.civilight.pro.core.format

import kotlinx.serialization.Serializable
import java.io.File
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

    fun pack(folder: File, out: OutputStream, generator: String = "Civilight Pro") {
        val files = folder.walkTopDown()
            .filter { it.isFile && !it.name.startsWith(".") }
            .map { it to it.relativeTo(folder).invariantSeparatorsPath }
            .filter { (_, p) -> p != Layout.MIMETYPE && p != Layout.MANIFEST }
            .sortedBy { it.second }
            .toList()
        val manifest = Manifest(FORMAT_VERSION, generator, files.map { (f, p) -> Entry(p, sha256(f), f.length()) })
        ZipOutputStream(out).use { zip ->
            val mime = MIME.toByteArray(Charsets.US_ASCII)
            zip.putNextEntry(ZipEntry(Layout.MIMETYPE).apply {
                method = ZipEntry.STORED
                size = mime.size.toLong()
                compressedSize = mime.size.toLong()
                crc = CRC32().apply { update(mime) }.value
            })
            zip.write(mime)
            zip.closeEntry()

            zip.putNextEntry(ZipEntry(Layout.MANIFEST))
            zip.write(CvltJson.encodeToString(Manifest.serializer(), manifest).toByteArray())
            zip.closeEntry()

            for ((f, p) in files) {
                val stored = p.startsWith("${Layout.MEDIA}/")
                val entry = ZipEntry(p)
                if (stored) {
                    val bytes = f.readBytes()
                    entry.method = ZipEntry.STORED
                    entry.size = bytes.size.toLong()
                    entry.compressedSize = bytes.size.toLong()
                    entry.crc = CRC32().apply { update(bytes) }.value
                    zip.putNextEntry(entry)
                    zip.write(bytes)
                } else {
                    zip.putNextEntry(entry)
                    f.inputStream().use { it.copyTo(zip) }
                }
                zip.closeEntry()
            }
        }
    }

    /** [dest]는 비어 있어야 한다. 실패하면 [dest]를 지우고 예외. */
    fun unpack(input: InputStream, dest: File): Unpacked {
        dest.mkdirs()
        val base = dest.canonicalFile
        var version = 0
        var sawMime = false
        var total = 0L
        var count = 0
        try {
            ZipInputStream(input).use { zip ->
                var first = true
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (++count > MAX_ENTRIES) throw IOException("항목이 너무 많아요")
                    val name = e.name
                    if (first) {
                        first = false
                        if (name != Layout.MIMETYPE) throw IOException("Civilight 파일(.cvlt)이 아니에요")
                        val mime = zip.readBytes().toString(Charsets.US_ASCII).trim()
                        if (mime != MIME) throw IOException("Civilight 파일(.cvlt)이 아니에요")
                        sawMime = true
                        continue
                    }
                    if (e.isDirectory) continue
                    val out = File(base, name).canonicalFile
                    if (!out.path.startsWith(base.path + File.separator)) throw IOException("잘못된 경로: $name")
                    out.parentFile?.mkdirs()
                    var written = 0L
                    out.outputStream().use { os ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = zip.read(buf)
                            if (n < 0) break
                            written += n
                            total += n
                            if (written > MAX_ENTRY || total > MAX_TOTAL) throw IOException("파일이 너무 커요")
                            os.write(buf, 0, n)
                        }
                    }
                    if (name == Layout.MANIFEST) {
                        version = CvltJson.decodeFromString(Manifest.serializer(), out.readText()).formatVersion
                    }
                }
            }
            if (!sawMime) throw IOException("Civilight 파일(.cvlt)이 아니에요")
            if (!File(base, Layout.PROJECT).exists()) throw IOException("project.json이 없어요")
            File(base, Layout.MANIFEST).delete()
            return Unpacked(version)
        } catch (t: Throwable) {
            dest.deleteRecursively()
            throw t
        }
    }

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
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
