package app.civilight.pro.core.data; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.format.CvltJson
import app.civilight.pro.core.format.Layout
import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

/**
 * 웹에서 고치는 동안 휴대폰에 새로 생긴 메모(공유로 받은 글 포함)를 두는 곳: `files/inbox/<id>.json`, 그림은 `files/inbox/media/`.
 * 이 폴더는 웹 연결이 다루지 않는다(기기에만). 잠금이 풀리면 메모 저장소로 옮기고 지운다([drainTo]).
 * 목록([pages])은 화면 어디서나 읽고, 파일 일은 [Io] 줄에서만 한다.
 */
internal class Inbox(private val dir: File) {
    private val _pages = MutableStateFlow<List<WikiPage>>(emptyList())
    val pages: StateFlow<List<WikiPage>> = _pages.asStateFlow()

    operator fun contains(id: String): Boolean = _pages.value.any { it.id == id }

    /** 목록에 넣는다(같은 id면 바꾼다). 파일에는 [save]. */
    fun put(page: WikiPage) = _pages.update { list -> if (list.any { it.id == page.id }) list.map { if (it.id == page.id) page else it } else list + page }

    /** 목록에 있는 것을 고친다. 그 사이 메모 저장소로 옮겨져 여기 없으면 아무것도 하지 않고 false. */
    fun replace(page: WikiPage): Boolean {
        while (true) {
            val now = _pages.value
            if (now.none { it.id == page.id }) return false
            if (_pages.compareAndSet(now, now.map { if (it.id == page.id) page else it })) return true
        }
    }

    fun drop(id: String) = _pages.update { list -> list.filter { it.id != id } }

    /** 지금 목록에 있는 대로 파일을 맞춘다: 있으면 쓰고, 없으면 지운다. */
    fun save(id: String) {
        val page = _pages.value.firstOrNull { it.id == id }
        if (page != null) ProjectFolder.atomicWrite(file(id), CvltJson.encodeToString(WikiPage.serializer(), page)) else file(id).delete()
    }

    fun media(path: String): File = File(dir, path)

    private fun images(): List<File> = File(dir, MediaFiles.DIR).listFiles().orEmpty().filter { MediaFiles.isSafePath("${MediaFiles.DIR}/${it.name}") }

    /** 내보낼 때 메모 저장소와 함께 담을 것(그 저장소 안의 자리 → 파일). 비운 메모는 뺀다. */
    fun files(): Map<String, File> {
        val pages = _pages.value.filter { !isBlankPage(it) && file(it.id).isFile }.associate { Layout.page(it.kind, it.id) to file(it.id) }
        return if (pages.isEmpty()) pages else pages + images().associateBy { "${MediaFiles.DIR}/${it.name}" }
    }

    /** 앱이 꺼지기 전에 남은 것을 읽는다. 읽지 못하는 파일은 그대로 둔다. */
    fun load() {
        val read = dir.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".json") && !it.name.startsWith(".") }.sorted()
            .mapNotNull { f -> runCatching { CvltJson.decodeFromString(WikiPage.serializer(), f.readText()) }.getOrNull() }
        _pages.update { cur -> read.filter { r -> cur.none { it.id == r.id } } + cur }
    }

    /** 메모 저장소([notes])로 옮긴다. 옮긴 것만 여기서 지우고, 쓰지 못한 것은 남긴다. */
    fun drainTo(notes: ProjectFolder) {
        // 그림은 이름이 곧 내용이라 먼저 모두 복사해 둔다(그림만 받아 두고 메모를 만드는 사이에 풀렸을 수도 있다).
        val copied = images().all { from ->
            val to = File(notes.root, "${MediaFiles.DIR}/${from.name}")
            to.isFile || runCatching { ProjectFolder.atomicWrite(to, from.readBytes()) }.isSuccess
        }
        if (!copied) return
        for (id in _pages.value.map { it.id }) {
            // 옮긴 뒤 지우기 전에 꺼졌으면 메모 저장소에 이미 있다 — 나중에 고친 쪽이 맞다(같으면 이미 옮긴 것).
            var known = _pages.value.firstOrNull { it.id == id }?.takeIf { p -> (notes.pageUpdatedAt(p) ?: Long.MIN_VALUE) >= p.updatedAt }
            val ok = runCatching {
                while (true) {
                    val page = _pages.value.firstOrNull { it.id == id } ?: break
                    // 비운 채 나간 메모는 남기지 않는다.
                    if (page !== known && !isBlankPage(page)) notes.writePage(page)
                    known = page
                    // 쓰는 사이에 고쳤으면 새 글로 한 번 더.
                    _pages.update { list -> list.filter { it !== page } }
                }
            }.isSuccess
            if (ok) file(id).delete()
        }
        if (_pages.value.isEmpty()) File(dir, MediaFiles.DIR).deleteRecursively()
    }

    private fun file(id: String) = File(dir, "$id.json")
}
