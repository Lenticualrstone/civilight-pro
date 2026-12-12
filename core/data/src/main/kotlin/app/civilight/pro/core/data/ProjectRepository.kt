package app.civilight.pro.core.data

import android.content.Context
import android.net.Uri
import app.civilight.pro.core.format.CvltArchive
import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.ProjectMeta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * 서재: 프로젝트 목록과 프로젝트 열기 · 만들기 · 보관 · 지우기 · 파일 가져오기/내보내기.
 * 작업본은 앱 내부 `files/projects/<id>/`(압축을 푼 `.cvlt` 계층). 저장은 항목마다 바로.
 */
class ProjectRepository internal constructor(
    private val context: Context,
    private val scope: CoroutineScope,
    /** QR 무선 연결: 웹에서 고치는 동안 휴대폰은 읽기만. */
    internal val webEdit: WebEditLock = WebEditLock(),
) {
    private val root = File(context.filesDir, "projects").apply { mkdirs() }
    private val _projects = MutableStateFlow<List<ProjectMeta>>(emptyList())

    /** 최근에 연 순서. 보관한 것도 들어 있다([ProjectMeta.archived]). */
    val projects: StateFlow<List<ProjectMeta>> = _projects.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    /** 서재 목록을 처음 다 읽었으면 true (첫 실행 안내 깜빡임 방지). */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val stores = mutableMapOf<String, ProjectStore>()

    /**
     * 앱에 들어 있는 페이지 템플릿(데이터 파일 `assets/templates/` 안의 `<kind>.template.json`), 분류 id → 템플릿.
     * 새 문서를 만들 때 미리 까는 인포박스 행 · 섹션과 빈 문단의 도움말. 지금은 사건 하나.
     */
    val templates: Map<String, app.civilight.pro.core.model.PageTemplate> by lazy {
        val am = context.assets
        am.list("templates").orEmpty().filter { it.endsWith(".template.json") }.sorted().mapNotNull { name ->
            runCatching { app.civilight.pro.core.plugin.TemplateParser.parse(am.open("templates/$name").bufferedReader().readText()) }.getOrNull()
        }.associateBy { it.kind }
    }

    init {
        scope.launch(Io) { reload() }
    }

    private fun reload() {
        val list = root.listFiles()?.filter { it.isDirectory }?.mapNotNull { d ->
            val f = ProjectFolder(d)
            if (f.exists()) runCatching { f.readProject() }.getOrNull() else null
        }.orEmpty()
        _projects.value = list.sortedByDescending { maxOf(it.openedAt, it.updatedAt) }
        _loaded.value = true
    }

    /**
     * 웹이 고친 파일을 다시 읽는다(QR 무선 연결, [WebEditLock]): 서재 목록과 이미 연 저장소 모두.
     * 디스크 쓰기와 같은 줄([Io])에서 차례로 하므로 그 전에 맡긴 저장이 먼저 끝난다.
     */
    internal fun reread() {
        scope.launch(Io) { reload() }
        val open = synchronized(stores) { stores.values.toList() }
        open.forEach { it.reread() }
    }

    private fun checkUnlocked() { if (webEdit.locked) throw WebEditLockedException() }

    internal fun onMetaChanged(meta: ProjectMeta) {
        // 조사 노트 저장소는 프로젝트가 아니다 — 서재 목록에 넣지 않는다.
        if (meta.id == NOTES_ID) return
        _projects.value = (_projects.value.filter { it.id != meta.id } + meta)
            .sortedByDescending { maxOf(it.openedAt, it.updatedAt) }
    }

    /** 새 프로젝트: 빈 1장을 하나 넣어 바로 쓸 수 있게 한다. 웹에서 고치는 중이면 [WebEditLockedException]. */
    suspend fun create(title: String, logline: String = ""): ProjectMeta = withContext(Io) {
        checkUnlocked()
        val now = System.currentTimeMillis()
        val id = Ids.project()
        val folder = ProjectFolder(File(root, id))
        val chapter = Chapter(Ids.chapter(), "1장", updatedAt = now, index = 0)
        folder.writeChapter(chapter)
        folder.writeBlocks(chapter.id, emptyList())
        val meta = ProjectMeta(id, title.trim().ifEmpty { "제목 없는 세계" }, logline.trim(), now, now, lastChapterId = chapter.id, openedAt = now)
        folder.writeProject(meta)
        onMetaChanged(meta)
        meta
    }

    /**
     * 프로젝트 하나의 저장소. 같은 id면 같은 객체.
     * [NOTES_ID]는 조사 노트 저장소(프로젝트 밖 `files/notes/`, 서재 목록에 없음)를 준다.
     */
    fun open(projectId: String): ProjectStore = synchronized(stores) {
        stores.getOrPut(projectId) {
            require(Ids.isSafe(projectId))
            if (projectId == NOTES_ID) notesStore()
            else ProjectStore(projectId, ProjectFolder(File(root, projectId)), scope, this)
        }
    }

    /** 조사 노트 저장소. */
    val notes: ProjectStore get() = open(NOTES_ID)

    /**
     * 조사 노트: 어느 프로젝트에도 속하지 않는 앱 안 폴더 하나(`files/notes/`). 프로젝트 폴더와 같은 계층을 써서
     * 메모 = `pages/note/<id>.json`(위키 문서와 같은 블록 형식), 노드 노트 = `maps/<id>.canvas` + 사이드카, 그림 = `media/`.
     * 처음 열 때 `project.json`(이름표 「조사 노트」, 분류 「메모」 하나)을 만든다.
     */
    private fun notesStore(): ProjectStore {
        val folder = ProjectFolder(File(context.filesDir, "notes"))
        if (!folder.exists()) {
            val now = System.currentTimeMillis()
            folder.writeProject(
                ProjectMeta(
                    NOTES_ID, "조사 노트", createdAt = now, updatedAt = now,
                    categories = listOf(app.civilight.pro.core.model.Category(app.civilight.pro.core.model.Category.Note, "메모", "label", builtin = true)),
                ),
            )
        }
        return ProjectStore(NOTES_ID, folder, scope, this)
    }

    suspend fun setArchived(projectId: String, archived: Boolean) {
        open(projectId).updateMeta { it.copy(archived = archived) }
    }

    /**
     * 즐겨찾기(서재 책장 맨 앞 · 서재 패널 「즐겨찾기」). 프로젝트 파일에 담긴다. 「고친 때」는 바꾸지 않는다.
     * 읽기 전용 프로젝트면 바꾸지 않고 false(화면에서 「읽기 전용이라 바꿀 수 없어요」 안내).
     */
    suspend fun setFavorite(projectId: String, favorite: Boolean): Boolean = open(projectId).setFavorite(favorite)

    suspend fun rename(projectId: String, title: String, logline: String? = null) {
        open(projectId).updateMeta { it.copy(title = title.trim().ifEmpty { it.title }, logline = logline?.trim() ?: it.logline) }
    }

    /** 영구 삭제. 화면에서는 보관을 먼저 권한다. 웹에서 고치는 중이면 [WebEditLockedException]. */
    suspend fun delete(projectId: String) = withContext(Io) {
        require(Ids.isSafe(projectId))
        checkUnlocked()
        synchronized(stores) { stores.remove(projectId) }
        File(root, projectId).deleteRecursively()
        _projects.value = _projects.value.filter { it.id != projectId }
    }

    /** `.cvlt` 파일 가져오기. 같은 id가 이미 있으면 새 id로 복사본을 만든다. 웹에서 고치는 중이면 [WebEditLockedException]. */
    suspend fun importCvlt(uri: Uri): ProjectMeta = withContext(Io) {
        checkUnlocked()
        val tmp = File(context.cacheDir, "import_${System.nanoTime()}")
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("파일을 열 수 없어요")
        val unpacked = input.use { CvltArchive.unpack(it, tmp) }
        try {
            var meta = ProjectFolder(tmp).readProject()
            if (!Ids.isSafe(meta.id) || meta.id == NOTES_ID || File(root, meta.id).exists()) {
                meta = meta.copy(id = Ids.project(), title = if (File(root, meta.id).exists()) "${meta.title} (가져옴)" else meta.title)
            }
            meta = meta.copy(openedAt = System.currentTimeMillis(), archived = false)
            ProjectFolder(tmp).writeProject(meta)
            val dest = File(root, meta.id)
            if (!tmp.renameTo(dest)) {
                tmp.copyRecursively(dest, overwrite = true)
                tmp.deleteRecursively()
            }
            if (unpacked.readOnly) File(dest, READ_ONLY_MARK).writeText("${unpacked.formatVersion}")
            onMetaChanged(meta)
            meta
        } finally {
            tmp.deleteRecursively()
        }
    }

    /** `.cvlt`로 내보내기 ([uri]는 ACTION_CREATE_DOCUMENT로 받은 것). */
    suspend fun exportCvlt(projectId: String, uri: Uri) = withContext(Io) {
        require(Ids.isSafe(projectId))
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("파일에 쓸 수 없어요")
        out.use { CvltArchive.pack(File(root, projectId), it) }
    }

    /**
     * 조사 노트의 메모를 프로젝트로 보낸다 — 복사(시안 17 4부). 메모는 그대로 남고 [WikiPage.sentTo] 한 줄만 붙는다.
     * - 첫 줄 = 새 문서 이름(본문에서는 뺀다), 나머지 블록은 그대로. 링크 줄 · 메모 사이 링크는 글로, 그림은 파일째 복사.
     * - [kind] = 넣을 분류(인물 · 국가 · … · 사건). 읽기 전용 프로젝트에는 보내지 않는다.
     * 돌려주는 것: 새 문서 id(보내지 못하면 null).
     */
    suspend fun sendNote(noteId: String, projectId: String, kind: String): String? = withContext(Io) {
        if (projectId == NOTES_ID || isReadOnly(projectId) || webEdit.locked) return@withContext null
        val notes = open(NOTES_ID)
        notes.awaitLoaded()
        val memo = notes.page(noteId) ?: return@withContext null
        val target = open(projectId)
        target.awaitLoaded()
        if (target.meta.value?.categories?.none { it.id == kind } != false) return@withContext null

        val P = app.civilight.pro.core.model.PageBlock
        val linkRe = Regex("""\[\[page:([^\]|]+)(?:\|([^\]]*))?]]""")
        fun unlink(t: String) = linkRe.replace(t) { m -> m.groupValues[2].ifBlank { notes.page(m.groupValues[1].trim())?.title.orEmpty() } }
        val blocks = memo.blocks.toMutableList()
        // 첫 줄은 문서 이름으로 — 본문 첫 블록에서는 그 줄을 뺀다.
        val title = memo.title.ifBlank { NOTE_UNTITLED }
        // 제목이 된 블록은 noteTitle과 같은 조건(글이 있는 첫 블록)으로 찾는다. 그 앞의 빈 블록도 뺀다.
        val ti = blocks.indexOfFirst { it.text.isNotBlank() || it.target != null }
        if (ti >= 0 && blocks[ti].type == P.Paragraph) {
            val first = blocks[ti]
            val lines = first.text.lines()
            val at = lines.indexOfFirst { it.isNotBlank() }
            val rest = lines.drop(at + 1).joinToString("\n").trim('\n')
            if (rest.isBlank()) blocks.removeAt(ti) else blocks[ti] = first.copy(text = rest)
            // 제목 앞의 빈 블록만 뺀다 — 글 없는 색상 시안지 · 그림은 남긴다.
            val before = blocks.subList(0, ti).toList()
            repeat(ti) { blocks.removeAt(0) }
            blocks.addAll(0, before.filterNot(::isEmptyBlock))
        }
        val body = blocks.map { b ->
            when (b.type) {
                P.Link -> b.copy(type = P.Paragraph, text = listOf(b.text, b.target.orEmpty()).filter { it.isNotBlank() }.joinToString(" "), target = null)
                else -> b.copy(text = unlink(b.text))
            }
        }
        body.mapNotNull { it.image }.forEach { path -> notes.imageFile(path)?.let { target.importMedia(path, it) } }
        val created = withContext(kotlinx.coroutines.Dispatchers.Main) { target.createPage(kind, title) }
        val copied = created.copy(
            blocks = body.ifEmpty { created.blocks },
            footnotes = memo.footnotes.map { it.copy(body = unlink(it.body)) },
        )
        withContext(kotlinx.coroutines.Dispatchers.Main) {
            target.updatePage(copied)
            notes.updatePage(memo.copy(sentTo = app.civilight.pro.core.model.SentTo(projectId, created.id, System.currentTimeMillis())))
        }
        created.id
    }

    /** 앱보다 새 형식에서 가져온 프로젝트인지 (읽기 전용 안내용). */
    fun isReadOnly(projectId: String): Boolean = File(File(root, projectId), READ_ONLY_MARK).exists()

    companion object {
        private const val READ_ONLY_MARK = ".readonly"
        const val FILE_MIME = CvltArchive.MIME
        const val FILE_EXTENSION = "cvlt"
        /** 조사 노트 저장소 id(프로젝트 id는 늘 `prj_`로 시작해 겹치지 않는다). */
        const val NOTES_ID = "notes"
    }
}
