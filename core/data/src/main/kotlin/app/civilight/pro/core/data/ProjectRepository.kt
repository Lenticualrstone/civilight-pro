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
     * 앱에 들어 있는 페이지 템플릿(데이터 파일 `assets/templates/*.template.json`), 분류 id → 템플릿.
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

    internal fun onMetaChanged(meta: ProjectMeta) {
        _projects.value = (_projects.value.filter { it.id != meta.id } + meta)
            .sortedByDescending { maxOf(it.openedAt, it.updatedAt) }
    }

    /** 새 프로젝트: 빈 1장을 하나 넣어 바로 쓸 수 있게 한다. */
    suspend fun create(title: String, logline: String = ""): ProjectMeta = withContext(Io) {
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

    /** 프로젝트 하나의 저장소. 같은 id면 같은 객체. */
    fun open(projectId: String): ProjectStore = synchronized(stores) {
        stores.getOrPut(projectId) {
            require(Ids.isSafe(projectId))
            ProjectStore(projectId, ProjectFolder(File(root, projectId)), scope, this)
        }
    }

    suspend fun setArchived(projectId: String, archived: Boolean) {
        open(projectId).updateMeta { it.copy(archived = archived) }
    }

    /** 즐겨찾기(서재 책장 맨 앞 · 서재 패널 「즐겨찾기」). 프로젝트 파일에 담긴다. */
    suspend fun setFavorite(projectId: String, favorite: Boolean) {
        open(projectId).updateMeta { it.copy(favorite = favorite) }
    }

    suspend fun rename(projectId: String, title: String, logline: String? = null) {
        open(projectId).updateMeta { it.copy(title = title.trim().ifEmpty { it.title }, logline = logline?.trim() ?: it.logline) }
    }

    /** 영구 삭제. 화면에서는 보관을 먼저 권한다. */
    suspend fun delete(projectId: String) = withContext(Io) {
        require(Ids.isSafe(projectId))
        synchronized(stores) { stores.remove(projectId) }
        File(root, projectId).deleteRecursively()
        _projects.value = _projects.value.filter { it.id != projectId }
    }

    /** `.cvlt` 파일 가져오기. 같은 id가 이미 있으면 새 id로 복사본을 만든다. */
    suspend fun importCvlt(uri: Uri): ProjectMeta = withContext(Io) {
        val tmp = File(context.cacheDir, "import_${System.nanoTime()}")
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("파일을 열 수 없습니다")
        val unpacked = input.use { CvltArchive.unpack(it, tmp) }
        try {
            var meta = ProjectFolder(tmp).readProject()
            if (!Ids.isSafe(meta.id) || File(root, meta.id).exists()) {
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
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("파일에 쓸 수 없습니다")
        out.use { CvltArchive.pack(File(root, projectId), it) }
    }

    /** 앱보다 새 형식에서 가져온 프로젝트인지 (읽기 전용 안내용). */
    fun isReadOnly(projectId: String): Boolean = File(File(root, projectId), READ_ONLY_MARK).exists()

    companion object {
        private const val READ_ONLY_MARK = ".readonly"
        const val FILE_MIME = CvltArchive.MIME
        const val FILE_EXTENSION = "cvlt"
    }
}
