package app.civilight.pro.core.format

import kotlinx.serialization.Serializable

/**
 * `.cvlt` 컨테이너의 공통 부분(안드로이드 · 웹). 형식 버전 설명은 [FORMAT_VERSION].
 * 안드로이드는 스트림 · 디스크로 묶고 푸는 `CvltArchive`(jvm), 웹은 바이트 배열 ↔ [Vfs]로 묶고 푸는 [pack] · [unpack].
 */
object CvltFormat {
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
    const val MAX_ENTRY = 64L * 1024 * 1024
    const val MAX_TOTAL = 512L * 1024 * 1024
    const val MAX_ENTRIES = 20_000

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

    /** 묶을 파일: 숨은 파일(이름이 `.`로 시작) · mimetype · manifest를 뺀 전부, 경로 순. */
    fun packPaths(fs: Vfs): List<String> = fs.walkFiles()
        .filter { !it.substringAfterLast('/').startsWith(".") && it != Layout.MIMETYPE && it != Layout.MANIFEST }
        .sorted()

    /** 작업 폴더 → `.cvlt` 바이트(공통 zip, 압축 없음). */
    fun pack(fs: Vfs, generator: String = "Civilight Pro"): ByteArray {
        val paths = packPaths(fs)
        val data = paths.associateWith { fs.readBytes(it) }
        val manifest = Manifest(FORMAT_VERSION, generator, paths.map { Entry(it, Sha256.hex(data.getValue(it)), data.getValue(it).size.toLong()) })
        val items = ArrayList<MiniZip.Item>(paths.size + 2)
        items += MiniZip.Item(Layout.MIMETYPE, MIME.encodeToByteArray())
        items += MiniZip.Item(Layout.MANIFEST, CvltJson.encodeToString(Manifest.serializer(), manifest).encodeToByteArray())
        paths.forEach { items += MiniZip.Item(it, data.getValue(it)) }
        return MiniZip.write(items)
    }

    /** 안전한 상대 경로인가(`..` · 절대 경로 · 역슬래시 · 빈 조각 금지). */
    fun isSafeEntry(name: String): Boolean {
        if (name.isEmpty() || name.startsWith("/") || '\\' in name || ':' in name) return false
        return name.split('/').none { it.isEmpty() || it == "." || it == ".." }
    }

    /** `.cvlt` 바이트 → [dest](비어 있어야 함). 실패하면 [dest]에 쓴 것을 지우고 예외. */
    fun unpack(zip: ByteArray, dest: Vfs): Unpacked {
        val written = ArrayList<String>()
        try {
            val entries = MiniZip.entries(zip)
            if (entries.size > MAX_ENTRIES) throw CvltIOException("항목이 너무 많아요")
            val first = entries.firstOrNull() ?: throw CvltIOException("Civilight 파일(.cvlt)이 아니에요")
            if (first.name != Layout.MIMETYPE) throw CvltIOException("Civilight 파일(.cvlt)이 아니에요")
            if (MiniZip.read(zip, first, 1024).decodeToString().trim() != MIME) throw CvltIOException("Civilight 파일(.cvlt)이 아니에요")
            var version = 0
            var total = 0L
            for (e in entries.drop(1)) {
                if (e.name.endsWith("/")) continue
                if (!isSafeEntry(e.name)) throw CvltIOException("잘못된 경로: ${e.name}")
                total += e.size
                if (total > MAX_TOTAL) throw CvltIOException("파일이 너무 커요")
                val bytes = MiniZip.read(zip, e, MAX_ENTRY)
                if (e.name == Layout.MANIFEST) {
                    version = CvltJson.decodeFromString(Manifest.serializer(), bytes.decodeToString()).formatVersion
                    continue
                }
                dest.writeAtomic(e.name, bytes)
                written += e.name
            }
            if (!dest.isFile(Layout.PROJECT)) throw CvltIOException("project.json이 없어요")
            return Unpacked(version)
        } catch (t: Throwable) {
            written.forEach { runCatching { dest.delete(it) } }
            throw t
        }
    }
}
