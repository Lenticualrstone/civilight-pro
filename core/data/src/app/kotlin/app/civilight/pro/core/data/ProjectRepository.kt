package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.format.CvltArchive
import app.civilight.pro.core.format.ImportException
import app.civilight.pro.core.format.ImportFail
import app.civilight.pro.core.format.Layout
import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.format.ProjectRescue
import app.civilight.pro.core.format.SearchText
import app.civilight.pro.core.format.isNoSpace
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.TrashKind
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * 서재: 프로젝트 목록과 프로젝트 열기 · 만들기 · 보관 · 지우기 · 파일 가져오기/내보내기.
 * 작업본은 앱 내부 `files/projects/<id>/`(압축을 푼 `.cvlt` 계층). 저장은 항목마다 바로.
 */
class ProjectRepository internal constructor(
    /** 앱 내부 폴더(`filesDir`). */
    private val files: File,
    private val scope: CoroutineScope,
    /** QR 무선 연결: 웹에서 고치는 동안 휴대폰은 읽기만. */
    internal val webEdit: WebEditLock = WebEditLock(),
    /** 0.5까지 가져오기가 쓰던 임시 자리(`cacheDir`) — 남은 것을 치우기만 한다. */
    private val oldCache: File? = null,
    private val templateTexts: () -> List<String> = { emptyList() },
    private val input: (DocUri) -> InputStream? = { null },
    private val output: (DocUri) -> OutputStream? = { null },
    /** 프로젝트를 영구 삭제했다(그 id) — 숨긴 목록 같은 설정에서 뺀다. */
    private val onPurged: (String) -> Unit = {},
    internal val now: () -> Long = System::currentTimeMillis,
) {
    private val root = File(files, "projects").apply { mkdirs() }
    /** 만들다 만 것 · 풀다 만 것을 두는 자리. 다 되면 [root]로 한 번에 옮긴다. 앱을 켤 때 비운다. */
    private val staging = File(files, "staging")
    private val _projects = MutableStateFlow<List<ProjectMeta>>(emptyList())

    /** 최근에 연 순서. 보관한 것도 들어 있다([ProjectMeta.archived]). 휴지통에 있는 것은 빠진다. */
    val projects: StateFlow<List<ProjectMeta>> = _projects.asStateFlow()

    private val _damaged = MutableStateFlow<List<DamagedProject>>(emptyList())
    /** 정보 파일이 깨져 열 수 없는 프로젝트(「열 수 없음」). 숨긴 프로젝트도 들어 있으니 화면이 설정으로 거른다. */
    val damaged: StateFlow<List<DamagedProject>> = _damaged.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    /** 서재 목록을 처음 다 읽었으면 true (첫 실행 안내 깜빡임 방지). */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val stores = mutableMapOf<String, ProjectStore>()
    /** 프로젝트 id → 읽기 전용 표시에 적힌 형식 번호([readOnlyMark]). */
    private val marks = mutableMapOf<String, Int>()

    internal val inboxFiles = Inbox(File(files, "inbox"))
    /** 웹에서 고치는 동안 새로 생긴 메모(공유로 받은 글 포함). 기기에만 있고 연결이 끝나면 메모 저장소로 옮겨진다. [notes]의 목록에도 보인다. */
    val inbox: StateFlow<List<WikiPage>> = inboxFiles.pages

    internal val bin = TrashBin()
    /**
     * 휴지통: 지운 지 [app.civilight.pro.core.model.TRASH_DAYS]일이 안 된 것, 새것부터. 지난 것은 앱을 켤 때 영구 삭제한다.
     * 통째로 지운 프로젝트는 한 줄로만 보인다. 숨긴 프로젝트의 것도 들어 있으니 화면이 [TrashEntry.projectId]로 거른다.
     */
    val trash: StateFlow<List<TrashEntry>> = bin.entries

    private val book = SummaryBook(scope, projects, opened = ::opened, read = { m -> withContext(IoDispatcher) { readText(m) } })
    /** 연 저장소의 화면 값이 바뀌었다([ProjectStore]). */
    internal fun onStoreChanged() = book.poke()

    /** 열지 않은 프로젝트의 글(프로젝트 id → 고친 때와 글). 글자마다 찾는 동안만 들고 있는다([searchAll]). */
    private val texts = HashMap<String, Pair<Long, Deferred<ProjectText>>>()
    private var textsEnd: Job? = null

    /**
     * 기기에 있던 프로젝트의 사본이 새 id로 생겼다(앞 = 원래 id): 읽히는 부분만 옮김([openReadable]), 같은 프로젝트를 가져옴([commitImport]).
     * 목록에 보이기 전에 부른다 — 숨긴 프로젝트의 사본도 숨긴 채 두게 [AppContainer]가 잇는다.
     */
    internal var onRescued: (from: String, to: String) -> Unit = { _, _ -> }

    /** 블록이 다른 장으로 갔다([ProjectStore.moveBlockTo]): 있던 장, 그 블록, 바로 앞과 뒤의 블록. 이어 쓰기 자리를 맞추게 [AppContainer]가 잇는다. */
    internal var onBlockMoved: (chapterId: String, blockId: String, before: String?, after: String?) -> Unit = { _, _, _, _ -> }

    /**
     * 앱에 들어 있는 페이지 템플릿(데이터 파일 `assets/templates/` 안의 `<kind>.template.json`), 분류 id → 템플릿.
     * 새 문서를 만들 때 미리 까는 인포박스 행 · 섹션과 빈 문단의 도움말. 지금은 사건 하나.
     */
    val templates: Map<String, app.civilight.pro.core.model.PageTemplate> by lazy {
        templateTexts().mapNotNull { runCatching { app.civilight.pro.core.plugin.TemplateParser.parse(it) }.getOrNull() }.associateBy { it.kind }
    }

    // 여기서 바로 다른 스레드가 이 물건을 읽기 시작한다 — 칸(val · var)은 모두 이 위에 둔다.
    init {
        scope.launch(Io) {
            // 치우기가 맨 먼저다. 뒤에 오는 가져오기도 [Io] 한 줄이라 방금 푼 것을 지우지 않는다.
            staging.deleteRecursively()
            oldCache?.listFiles().orEmpty().filter { it.name.startsWith("import_") }.forEach { it.deleteRecursively() }
            inboxFiles.load()
            drainInbox()
            reload()
            // 읽기 전용(새 형식)인 프로젝트의 것은 통째로 지운 것도 저절로 없애지 않는다. 사람이 영구 삭제하거나, 앱이 형식을 따라잡은 뒤에.
            // 휴지통에 들어간 뒤에도 고친 프로젝트(휴지통을 모르는 옛 웹에서)도 마찬가지 — 새로 쓴 글을 묻지 않고 없애지 않는다.
            erase(bin.all().filter { it.entry.daysLeft(now()) == 0 && !isReadOnly(it.storeId) && !editedInTrash(it) }.map { it.entry.id })
        }
    }

    /** [Io] 줄에서. 통째로 지운 프로젝트를 그 뒤에 또 고쳤는지. 지운 바로 뒤에 온 것은 휴대폰의 늦은 저장이다. */
    private fun editedInTrash(k: TrashBin.Kept): Boolean = k.entry.kind == TrashKind.Project && folderOf(k.storeId).editedAfter(k.entry.deletedAt + LATE_SAVES)

    private fun reload() {
        val good = ArrayList<ProjectMeta>()
        val bad = ArrayList<DamagedProject>()
        val dirs = root.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith(".") }
        // 화면이 물을 때 디스크를 읽지 않게 모두 미리 읽어 한 번에 바꾼다.
        val fresh = dirs.associate { it.name to readMark(it.name) } + (NOTES_ID to 0)
        synchronized(marks) { marks.clear(); marks += fresh }
        for (d in dirs) look(d, good::add, bad::add)
        bin.load(NOTES_ID, NOTES_TITLE, ProjectFolder(notesDir))
        // 열 수 없는 프로젝트의 휴지통은 보이지 않고 날이 지나도 지우지 않는다(되살릴 수 없으므로).
        bin.keepOnly(dirs.mapTo(hashSetOf(NOTES_ID)) { it.name } - bad.map { it.id }.toSet())
        _projects.value = good.sortedByDescending { maxOf(it.openedAt, it.updatedAt) }
        _damaged.value = bad.sortedByDescending { it.at }
        _loaded.value = true
    }

    /** 프로젝트 폴더 하나를 읽어 목록 가운데 하나에 넣는다: 휴지통 · 서재([good], 그 휴지통 항목도 함께) · 열 수 없음([bad]). */
    private fun look(d: File, good: (ProjectMeta) -> Unit, bad: (DamagedProject) -> Unit) {
        val f = ProjectFolder(d)
        val meta = if (f.exists()) runCatching { f.readProject() }.getOrNull() else null
        // 정보 파일이 없거나 깨졌는데 다른 파일은 남아 있다. 빈 폴더만 남은 것은 지운 것이다.
        if (meta == null && !f.hasContent()) return
        val title = meta?.title ?: f.looseTitle()
        val trashedAt = f.trashedAt()
        if (trashedAt != null) return bin.loadTrashed(d.name, title ?: "제목을 알 수 없는 프로젝트", trashedAt)
        if (meta != null) {
            bin.load(d.name, meta.title, f)
            good(meta)
        } else bad(DamagedProject(d.name, title, File(d, Layout.PROJECT).lastModified().takeIf { it > 0 } ?: d.lastModified()))
    }

    /** [Io] 줄에서. 웹이 붙어 있지 않으면 기기에만 두었던 메모를 메모 저장소로 옮긴다. */
    private fun drainInbox() {
        if (webEdit.busy || inbox.value.isEmpty()) return
        val folder = ProjectFolder(notesDir)
        runCatching {
            if (!folder.exists()) folder.writeProject(notesMeta())
            inboxFiles.drainTo(folder)
        }
    }

    /**
     * 웹이 고친 파일을 다시 읽는다(QR 무선 연결, [WebEditLock]): 서재 목록과 이미 연 저장소 모두.
     * 디스크 쓰기와 같은 줄([Io])에서 차례로 하므로 그 전에 맡긴 저장이 먼저 끝난다. 잠금이 풀렸으면 기기에만 두었던 메모부터 옮긴다.
     */
    internal fun reread() {
        scope.launch(Io) {
            drainInbox(); reload()
            synchronized(texts) { texts.clear() }
            // 고치는 동안에는 고친 때가 바뀐 프로젝트만, 끝나면 모두 다시 센다(정보 파일보다 늦게 온 글이 있을 수 있다).
            if (!webEdit.busy) book.recount()
        }
        rereadStores()
    }

    private fun rereadStores() = synchronized(stores) { stores.values.toList() }.forEach { it.reread() }

    /** 연 저장소를 모두 다시 읽은 뒤 [then]을 부른다 — 웹의 마지막 글까지 화면에 온 뒤에 잠금을 풀게([WebEditLock.beforeUnlock]). */
    internal fun rereadThen(then: () -> Unit) {
        rereadStores()
        scope.launch(Io) { then() }
    }

    /** 연 저장소에 맡긴 저장이 모두 끝날 때까지 기다린다(실패로 끝난 것도 끝난 것). 웹에 서재를 보내기 앞에 부른다. */
    suspend fun settled() = synchronized(stores) { stores.values.toList() }.forEach { it.settled() }

    private fun checkUnlocked() { if (webEdit.locked) throw WebEditLockedException() }

    internal fun onMetaChanged(meta: ProjectMeta) {
        // 조사 노트 저장소는 프로젝트가 아니다 — 서재 목록에 넣지 않는다.
        if (meta.id == NOTES_ID) return
        // 화면과 디스크 줄 양쪽에서 부른다 — 서로의 바꿈을 덮지 않게 한 번에. 휴지통에 있는 프로젝트는 늦은 저장이 와도 목록에 돌아오지 않는다.
        _projects.update { list ->
            val rest = list.filter { it.id != meta.id }
            if (bin.isTrashed(meta.id)) rest else (rest + meta).sortedByDescending { maxOf(it.openedAt, it.updatedAt) }
        }
        bin.retitle(meta.id, meta.title)
    }

    /** 새 프로젝트: 빈 1장을 하나 넣어 바로 쓸 수 있게 한다. 웹에서 고치는 중이면 [WebEditLockedException]. */
    suspend fun create(title: String, logline: String = ""): ProjectMeta = withContext(Io) {
        checkUnlocked()
        val now = System.currentTimeMillis()
        val id = Ids.project()
        val chapter = Chapter(Ids.chapter(), "1장", updatedAt = now, index = 0)
        val meta = ProjectMeta(id, title.trim().ifEmpty { "제목 없는 세계" }, logline.trim(), now, now, lastChapterId = chapter.id, openedAt = now, categories = Category.Starting)
        staged { dir ->
            val folder = ProjectFolder(dir)
            folder.writeChapter(chapter)
            folder.writeBlocks(chapter.id, emptyList())
            folder.writeProject(meta)
            moveIn(dir, id)
        }
        onMetaChanged(meta)
        meta
    }

    /** 새 임시 폴더에서 [build]하고, 옮기지 않은 것은 치운다. 만들다 실패해도 서재에 반쪽 프로젝트가 남지 않는다. */
    private fun <T> staged(build: (File) -> T): T {
        val dir = File(staging, "${System.nanoTime()}")
        dir.mkdirs()
        try {
            return build(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    /** 다 만든 폴더를 서재로 옮긴다(이름만 바꾸므로 한 번에 나타난다). */
    private fun moveIn(dir: File, id: String) {
        val dest = File(root, id)
        if (dest.exists() || !dir.renameTo(dest)) throw IOException("프로젝트 추가 안 됨 · 다시 시도")
        readMark(id).let { synchronized(marks) { marks[id] = it } }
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
     * 처음 열 때 `project.json`(이름표 「조사 노트」, 분류 「메모」 하나)을 만든다. 이름표만 깨졌으면 원본을 남기고 새로 만든다.
     */
    private fun notesStore() = ProjectStore(NOTES_ID, ProjectFolder(notesDir), scope, this, seed = ::notesMeta)

    private val notesDir get() = File(files, "notes")

    private fun notesMeta(): ProjectMeta {
        val now = System.currentTimeMillis()
        return ProjectMeta(
            NOTES_ID, "조사 노트", createdAt = now, updatedAt = now,
            categories = listOf(app.civilight.pro.core.model.Category(app.civilight.pro.core.model.Category.Note, "메모", "label", builtin = true)),
        )
    }

    /** 보관 · 보관 풀기. 읽기 전용이거나 웹에서 고치는 중이면 바꾸지 않고 false. */
    suspend fun setArchived(projectId: String, archived: Boolean): Boolean =
        open(projectId).updateMeta { it.copy(archived = archived) }

    /**
     * 즐겨찾기(서재 책장 맨 앞 · 서재 패널 「즐겨찾기」). 프로젝트 파일에 담긴다. 「고친 때」는 바꾸지 않는다.
     * 읽기 전용 프로젝트면 바꾸지 않고 false(화면에서 「읽기 전용이라 바꿀 수 없어요」 안내).
     */
    suspend fun setFavorite(projectId: String, favorite: Boolean): Boolean = open(projectId).setFavorite(favorite)

    /** 이름 · 한 줄 소개. 읽기 전용이거나 웹에서 고치는 중이면 바꾸지 않고 false. */
    suspend fun rename(projectId: String, title: String, logline: String? = null): Boolean =
        open(projectId).updateMeta { it.copy(title = title.trim().ifEmpty { it.title }, logline = logline?.trim() ?: it.logline) }

    // ── 열지 않고 보기 ────────────────────────────────────
    /**
     * [open]하지 않고 프로젝트 안의 그림을 찾는다(표지 하나 때문에 프로젝트를 통째로 읽지 않게). 규칙은 [ProjectStore.imageFile]과 같다:
     * 경로가 `media/` 아래의 안전한 이름이 아니거나 파일이 없으면 null. 메인 스레드에서 부르지 않는다.
     */
    fun imageFile(projectId: String, path: String): File? {
        opened(projectId)?.let { return it.imageFile(path) }
        if (!Ids.isSafe(projectId) || !MediaFiles.isSafePath(path)) return null
        return if (projectId == NOTES_ID) File(notesDir, path).takeIf { it.isFile } ?: inboxFiles.media(path)?.takeIf { it.isFile }
        else File(File(root, projectId), path).takeIf { it.isFile }
    }

    /**
     * 최근에 연 것([SessionStore.recent])을 한 줄로 보일 만큼만. 이미 연 프로젝트면 화면 값, 아니면 [open]하지 않고 그 페이지의 파일 하나(장이면 장 정보들)만 읽는다.
     * 지웠거나 보관했거나 읽지 못하면 null — 그 줄을 뺀다. 서재에 없는 프로젝트(휴지통 · 열 수 없는 것)의 것도. 숨긴 프로젝트를 거르는 일은 화면이 한다.
     */
    suspend fun recentItem(projectId: String, ref: RecentRef): RecentItem? {
        if (!Ids.isSafe(projectId)) return null
        loaded.first { it }
        if (projectId != NOTES_ID && _projects.value.none { it.id == projectId }) return null
        opened(projectId)?.let { s ->
            s.awaitLoaded()
            if (!s.broken) return recentItem(ref, s::page, { s.pages.value.filter { it.kind == Category.Character }.map { it.id } }, { s.chapters.value })
        }
        return withContext(IoDispatcher) {
            val folder = ProjectFolder(if (projectId == NOTES_ID) notesDir else File(root, projectId), keepOriginals = false)
            runCatching { recentItem(ref, folder::findPage, { folder.pageIds(Category.Character) }, folder::readChapters) }.getOrNull()
        }
    }

    private fun recentItem(ref: RecentRef, page: (String) -> WikiPage?, people: () -> List<String>, chapters: () -> List<Chapter>): RecentItem? {
        if (ref.kind == "page") return page(ref.id)?.takeIf { !it.archived }?.let { p -> RecentItem(p, null, if (p.kind == Category.Character) people().sorted().indexOf(p.id) else -1) }
        val live = chapters().filter { !it.archived }.sortedBy { it.index }
        return live.indexOfFirst { it.id == ref.id }.takeIf { it >= 0 }?.let { RecentItem(null, live[it], it) }
    }

    /** 이미 연 저장소. 열지 않았으면 null. */
    internal fun opened(projectId: String): ProjectStore? = synchronized(stores) { stores[projectId] }

    // ── 셈 · 찾기 ─────────────────────────────────────────
    /**
     * 프로젝트 id → 셈([ProjectSummary]). 아직 세지 않은 프로젝트는 없다. 처음 부를 때부터 최근에 쓴 것부터 세고, 그 뒤로는 바뀐 것만 다시 센다.
     * 숨긴 프로젝트의 것도 들어 있으니 화면이 거른다.
     */
    val summaries: StateFlow<Map<String, ProjectSummary>> get() = book.all

    /** 프로젝트 하나의 셈. 이미 세었고 바뀌지 않았으면 바로 돌아온다. 서재에 없으면(휴지통 · 열 수 없는 것 포함) null. */
    suspend fun summary(id: String): ProjectSummary? {
        loaded.first { it }
        return _projects.value.firstOrNull { it.id == id }?.let { book.count(it) }
    }

    /** 열지 않은 프로젝트를 파일에서 읽기만 한다. 읽지 못한 것은 빠진다(따로 남기고 알리는 일은 저장소를 열 때). */
    private fun readText(m: ProjectMeta): ProjectText {
        val folder = ProjectFolder(File(root, m.id), keepOriginals = false)
        val pages = runCatching { folder.readPages() }.getOrDefault(emptyList())
        val chapters = runCatching { folder.readChapters() }.getOrDefault(emptyList())
        return ProjectText(m.categories, pages, chapters) { c -> runCatching { folder.readBlocks(c) }.getOrDefault(emptyList()) }
    }

    /** 찾을 글 전부. 연 프로젝트는 화면 값, 아니면 파일에서 — 읽는 도중에 찾기를 취소해도 읽기는 끝까지 가서 다음 글자가 쓴다. */
    private suspend fun textOf(m: ProjectMeta): ProjectText {
        opened(m.id)?.let { s ->
            s.awaitLoaded()
            if (!s.broken) return s.text()
        }
        return synchronized(texts) {
            texts[m.id]?.takeIf { it.first == m.updatedAt }?.second ?: scope.async(IoDispatcher) {
                val all = readText(m)
                val blocks = Twins.once(all.live, all.live.associate { it.id to all.blocks(it) })
                ProjectText(all.categories, all.pages, all.chapters) { blocks[it.id].orEmpty() }
            }.also { texts[m.id] = m.updatedAt to it }
        }.await()
    }

    /**
     * 모든 프로젝트와 메모에서 찾는다([ProjectStore.search]와 같은 규칙). 프로젝트마다 한 묶음, 최근에 쓴 프로젝트부터, 메모는 맨 뒤.
     * 맞은 것이 없는 프로젝트는 없다. [skip] = 뺄 프로젝트(숨긴 것; [NOTES_ID]도 된다). 보관한 프로젝트와 휴지통은 늘 뺀다.
     * [limit] = 프로젝트마다 페이지와 원고 각각의 최대 수. 글자마다 불러도 되고, 취소하면 바로 멈춘다.
     */
    suspend fun searchAll(query: String, skip: Set<String> = emptySet(), limit: Int = 60): List<ProjectHits> {
        val key = SearchText.key(query)
        if (key.isEmpty()) return emptyList()
        loaded.first { it }
        // 취소되어도 읽어 둔 글은 곧 놓는다.
        synchronized(texts) {
            textsEnd?.cancel()
            textsEnd = scope.launch(Dispatchers.Default) { delay(TEXTS_KEEP); synchronized(texts) { texts.clear() } }
        }
        val found = coroutineScope {
            _projects.value.filter { !it.archived && it.id !in skip }.map { m ->
                async(Dispatchers.Default) { ProjectHits(m.id, m.title, searchIn(textOf(m), key, limit) { ensureActive() }) }
            }.awaitAll()
        }
        val memos = if (NOTES_ID in skip) emptyList() else notes.search(query, limit)
        return (found + ProjectHits(NOTES_ID, NOTES_TITLE, memos)).filter { it.hits.isNotEmpty() }
    }

    /**
     * [Io] 줄에서. 기기에 있는 모든 프로젝트(휴지통 · 열 수 없는 것도) · 장 · 문서 · 맵과 휴지통에 든 것의 id.
     * 읽지 못한 폴더나 휴지통 항목이 하나라도 있거나 웹에서 고치는 중이면 null — 무엇이 없어졌는지 모른다.
     */
    internal fun livingIds(): Set<String>? {
        fun names(dir: File): List<String> = if (!dir.isDirectory) emptyList() else dir.list()?.filter { !it.startsWith(".") } ?: throw IOException("폴더를 읽을 수 없음: ${dir.name}")
        if (!root.isDirectory || webEdit.locked) return null
        return try {
            val ids = bin.all().mapTo(HashSet()) { it.target }
            inbox.value.mapTo(ids) { it.id }
            val dirs = names(root).map { File(root, it) } + notesDir
            for (d in dirs) {
                ids += d.name
                ids += names(File(d, Layout.SCENARIOS))
                val pages = File(d, Layout.PAGES)
                names(pages).forEach { kind -> names(File(pages, kind)).mapTo(ids) { it.removeSuffix(".json") } }
                names(File(d, Layout.MAPS)).mapTo(ids) { it.removeSuffix(".canvas") }
                // 통째로 휴지통에 있거나 열 수 없는 프로젝트의 것은 목록([bin])에 없다.
                val folder = ProjectFolder(d, keepOriginals = false)
                for (t in folder.listTrashIds()) if (bin.find(t) == null) ids += (folder.readTrash(t) ?: return null).target
            }
            ids
        } catch (_: Exception) { null }
    }

    // ── 휴지통 ───────────────────────────────────────────
    /**
     * 프로젝트를 통째로 휴지통에 넣는다(열 수 없는 프로젝트도). 폴더는 그대로 두고 표시만 한다.
     * 돌려주는 것 = 휴지통 항목 id(프로젝트 id와 같다). 웹에서 고치는 중이거나, 없거나, 표시를 적지 못하면 그대로 두고 null.
     * 새 형식이라 읽기 전용인 프로젝트도 넣을 수 있다(내용은 건드리지 않는다).
     */
    suspend fun delete(projectId: String): String? = withContext(Io) {
        val dir = projectDirOrNull(projectId)
        if (webEdit.locked || dir == null) return@withContext null
        if (bin.isTrashed(projectId)) return@withContext projectId
        val folder = ProjectFolder(dir)
        // 저장하지 못한 글이 있으면 한 번 더 써 본다. 저장소는 닫지 않는다 — 늦게 온 저장도 폴더에 남아 함께 되살아난다.
        val store = synchronized(stores) { stores[projectId] }?.also { it.settleSaves() }
        val at = bin.stamp(now())
        try { folder.setTrashedAt(at) } catch (_: IOException) { return@withContext null }
        val title = store?.meta?.value?.title ?: _projects.value.firstOrNull { it.id == projectId }?.title ?: folder.looseTitle()
        bin.loadTrashed(projectId, title ?: "제목을 알 수 없는 프로젝트", at)
        unlist(projectId)
        projectId
    }

    private fun unlist(projectId: String) {
        _projects.update { list -> list.filter { it.id != projectId } }
        _damaged.update { list -> list.filter { it.id != projectId } }
    }

    /** 되살리면 어디로 가는지(확인 창). 휴지통에 없거나 지금 되살릴 수 없으면(읽기 전용 · 웹에서 고치는 중) null. */
    suspend fun restorePlan(id: String): RestorePlan? = withTrashed(id) { store, item -> if (store.readOnly) null else store.restorePlan(item) }
        ?: bin.find(id)?.takeIf { it.entry.kind == TrashKind.Project && !webEdit.locked }?.let { RestorePlan.Original(it.entry.place) }

    /**
     * 휴지통에서 되살린다([restorePlan]대로). 문서면 끊었던 관계 · 소속 · 화자 · 카드도 다시 잇는다. 같은 id가 이미 있으면 새 id로.
     * 휴지통에 없거나 지금 되살릴 수 없으면(읽기 전용 · 웹에서 고치는 중 · 원고를 읽지 못함) 휴지통에 둔 채 null.
     */
    suspend fun restore(id: String): RestoreTarget? =
        if (bin.find(id)?.entry?.kind == TrashKind.Project) withContext(Io) { restoreProject(id) } else withTrashed(id) { store, item -> store.restore(item) }

    /** [Io] 줄에서 [use]를 부른다. 프로젝트 통째가 아닌 항목만. 내용을 읽지 못하면 null. */
    private suspend fun <T : Any> withTrashed(id: String, use: (ProjectStore, app.civilight.pro.core.model.TrashItem) -> T?): T? {
        val storeId = bin.find(id)?.takeIf { it.entry.kind != TrashKind.Project }?.storeId ?: return null
        val store = open(storeId)
        store.awaitLoaded()
        return withContext(Io) {
            // 기다리는 사이에 되살렸거나(두 번 누름) 영구 삭제했을 수 있다.
            val item = bin.find(id)?.let { bin.read(id, folderOf(storeId)) } ?: return@withContext null
            try { use(store, item) } catch (_: IOException) { null }
        }
    }

    private fun restoreProject(id: String): RestoreTarget? {
        val dir = projectDirOrNull(id)
        if (webEdit.locked || dir == null) return null
        try { ProjectFolder(dir).setTrashedAt(null) } catch (_: IOException) { return null }
        bin.untrash(id)
        // 열려 있던 저장소가 있으면 그 화면 값이 더 새것이다.
        val open = synchronized(stores) { stores[id] }?.meta?.value
        look(dir, good = { onMetaChanged(open ?: it) }, bad = { d -> _damaged.update { list -> (list + d).sortedByDescending { it.at } } })
        return RestoreTarget(id)
    }

    /** 영구 삭제. 되돌릴 수 없다. 휴지통에 없거나, 웹에서 고치는 중이거나, 지우지 못하면 false. */
    suspend fun purge(id: String): Boolean = emptyTrash(listOf(id)) == 1

    /** 여러 개를 영구 삭제하고 지운 개수를 돌려준다(「휴지통 비우기」). [ids] = 화면에 보이는 것 — 숨긴 프로젝트의 것은 화면이 뺀다. */
    suspend fun emptyTrash(ids: Collection<String>): Int = withContext(Io) { erase(ids) }

    /** [Io] 줄에서. 지운 뒤 아무도 쓰지 않게 된 그림도 치운다. */
    private fun erase(ids: Collection<String>): Int {
        if (webEdit.locked) return 0
        val gone = ids.toSet().mapNotNull(bin::find).filter { k ->
            if (k.entry.kind == TrashKind.Project) eraseProject(k.storeId)
            else !isReadOnly(k.storeId) && bin.erase(k.entry.id, folderOf(k.storeId))
        }
        gone.groupBy { it.storeId }.forEach { (storeId, items) -> sweepImages(storeId, items.flatMapTo(HashSet()) { it.images }) }
        return gone.size
    }

    private fun eraseProject(id: String): Boolean {
        val dir = projectDirOrNull(id) ?: return false
        // 이름을 바꿔 한 번에 사라지게 한다. 지우다 꺼져도 반쪽 프로젝트가 남지 않고, 남은 것은 다음에 켤 때 치운다.
        val away = File(staging.apply { mkdirs() }, "${System.nanoTime()}")
        if (!dir.renameTo(away)) return false
        synchronized(stores) { stores.remove(id) }?.close()
        away.deleteRecursively()
        synchronized(marks) { marks -= id }
        bin.dropStore(id)
        unlist(id)
        onPurged(id)
        return true
    }

    /** 휴지통에서 지운 항목이 쓰던 그림 가운데 이제 아무도 쓰지 않는 것을 지운다. */
    private fun sweepImages(storeId: String, paths: Set<String>) {
        if (paths.isEmpty()) return
        val store = synchronized(stores) { stores[storeId] }
        if (store != null && store.loaded.value) return paths.forEach(store::deleteImageIfUnused)
        // 열지 않은 프로젝트는 파일만 읽어 본다. 읽지 못한 문서가 쓰는지는 원문에서 찾고, 폴더를 읽지 못하면 그대로 둔다.
        val folder = ProjectFolder(folderOf(storeId).root, keepOriginals = false)
        val (meta, pages) = runCatching { folder.readProject() to folder.readPages() }.getOrNull() ?: return
        paths.filter { MediaFiles.isSafePath(it) && !usesImage(it, meta, pages) && !bin.usesImage(storeId, it) && !folder.unreadMentions(it) }.forEach { File(folder.root, it).delete() }
    }

    private fun folderOf(storeId: String) = ProjectFolder(if (storeId == NOTES_ID) notesDir else File(root, storeId))

    /** 휴지통 목록에 보일 저장소 이름. */
    internal fun trashTitle(storeId: String, meta: ProjectMeta?): String = if (storeId == NOTES_ID) NOTES_TITLE else meta?.title.orEmpty()

    // ── 가져오기 ─────────────────────────────────────────
    /** `.cvlt` 파일을 묻지 않고 바로 가져온다([prepareImport] + [commitImport]). 실패는 [ImportException]. */
    suspend fun importCvlt(uri: DocUri): ProjectMeta = commitImport(prepareImport(uri))

    /**
     * 가져오기 준비: 임시 폴더에 풀고 끝까지 읽혔는지 · 목록과 맞는지 · 꼭 있을 것이 있는지 본다. 서재는 그대로다.
     * 화면이 확인을 받은 뒤 [commitImport]나 [discardImport]를 부른다. 실패는 [ImportException].
     */
    suspend fun prepareImport(uri: DocUri, onRead: (Float) -> Unit = {}): PendingImport = prepareImport(onRead) { input(uri) }

    internal suspend fun prepareImport(onRead: (Float) -> Unit = {}, open: () -> InputStream?): PendingImport {
        var made: PendingImport? = null
        // 다 푼 바로 그때 그만두면 받는 쪽이 없다: 여기서 치운다.
        return try { unpacked(onRead, open) { made = it } } catch (e: CancellationException) { made?.let(::discardImport); throw e }
    }

    private suspend fun unpacked(onRead: (Float) -> Unit, open: () -> InputStream?, made: (PendingImport) -> Unit): PendingImport = withContext(Io) {
        if (webEdit.locked) throw ImportException(ImportFail.Locked)
        val dir = File(staging, "${System.nanoTime()}")
        try {
            val stream = runCatching { open() }.getOrNull() ?: throw ImportException(ImportFail.Broken, "파일을 열 수 없음 · 다른 파일 선택")
            val unpacked = stream.use { CvltArchive.unpack(ReadingFile(it, coroutineContext[Job], onRead), dir) }
            val meta = try { ProjectFolder(dir).readProject() } catch (e: IllegalArgumentException) { throw ImportException(ImportFail.Broken, cause = e) }
            PendingImport(
                title = meta.title, chapters = countChapters(dir), pages = countPages(dir),
                images = File(dir, Layout.MEDIA).listFiles().orEmpty().count { it.isFile },
                updatedAt = meta.updatedAt, readOnly = unpacked.readOnly, existing = existing(meta.id),
                dir = dir, formatVersion = unpacked.formatVersion,
            ).also(made)
        } catch (t: Throwable) {
            dir.deleteRecursively()
            throw t
        }
    }

    /**
     * 확인받은 가져오기를 서재에 넣는다. 같은 프로젝트가 있으면 새 id의 사본으로(덮어쓰기 없음). 실패는 [ImportException].
     * 숨긴 프로젝트의 사본이면 숨긴 채 들어온다 — 화면은 돌려준 id가 설정의 `hiddenProjects`에 있으면 열지 말고 그렇다고 알린다.
     */
    suspend fun commitImport(p: PendingImport): ProjectMeta = withContext(Io) {
        // 물어보는 사이에 웹과 이어졌을 수 있다. 준비한 것은 그대로 두어 풀린 뒤 다시 할 수 있게.
        if (webEdit.locked) throw ImportException(ImportFail.Locked)
        try {
            val folder = ProjectFolder(p.dir)
            val id = folder.readProject().id
            val usable = Ids.isSafe(id) && id != NOTES_ID
            val same = if (usable) existing(id) else null
            val to = if (usable && !File(root, id).exists()) id else Ids.project()
            // 앱이 모르는 칸(새 형식)을 잃지 않게 바뀌는 칸만 고친다.
            folder.patchProject(
                mapOf(
                    "id" to JsonPrimitive(to),
                    "title" to JsonPrimitive(if (same != null) "${p.title} (가져옴)" else p.title),
                    "openedAt" to JsonPrimitive(System.currentTimeMillis()),
                    "archived" to JsonPrimitive(false),
                ),
            )
            if (p.readOnly) File(p.dir, READ_ONLY_MARK).writeText("${p.formatVersion}")
            val meta = folder.readProject()
            moveIn(p.dir, to)
            if (usable && to != id) onRescued(id, to)
            onMetaChanged(meta)
            meta
        } catch (e: Exception) {
            p.dir.deleteRecursively()
            throw e as? ImportException ?: if (isNoSpace(e, files.usableSpace)) ImportException(ImportFail.TooBig, "저장 공간 부족 · 공간을 비운 뒤 가져오기", e)
            else ImportException(ImportFail.Broken, "프로젝트 추가 안 됨 · 파일을 다시 선택", e)
        }
    }

    /** 가져오지 않기로 했다: 임시로 푼 것을 지운다. */
    fun discardImport(p: PendingImport) {
        scope.launch(Io) { p.dir.deleteRecursively() }
    }

    /** 같은 id의 프로젝트가 기기에 있으면 그 모습(열 수 없는 것도). */
    private fun existing(id: String): ExistingProject? {
        if (!Ids.isSafe(id)) return null
        val dir = File(root, id)
        val folder = ProjectFolder(dir)
        // 휴지통에 있는 것은 사용자에게 없는 것이다(가져온 것은 새 id로 들어온다).
        if (!dir.isDirectory || !folder.hasContent() || folder.trashedAt() != null) return null
        val meta = _projects.value.firstOrNull { it.id == id } ?: runCatching { folder.readProject() }.getOrNull()
        return ExistingProject(
            id, meta?.title ?: folder.looseTitle() ?: "열 수 없는 프로젝트", countChapters(dir), countPages(dir),
            meta?.updatedAt ?: File(dir, Layout.PROJECT).lastModified(),
        )
    }

    private fun countChapters(dir: File) = File(dir, Layout.SCENARIOS).listFiles().orEmpty().count { File(it, Layout.SCENARIO_JSON).isFile }

    private fun countPages(dir: File) =
        File(dir, Layout.PAGES).walkTopDown().onEnter { !it.name.startsWith(".") }.count { it.isFile && it.name.endsWith(".json") && !it.name.startsWith(".") }

    // ── 내보내기 ─────────────────────────────────────────
    /**
     * `.cvlt`로 내보내기 ([uri]는 ACTION_CREATE_DOCUMENT로 받은 것). 읽기 전용 프로젝트는 원래 형식 번호를 그대로 적는다.
     * 저장하지 못한 글이 남아 있으면 나머지를 끝까지 쓴 뒤 [UnsavedException].
     */
    suspend fun exportCvlt(projectId: String, uri: DocUri) = exportCvlt(projectId) { output(uri) }

    internal suspend fun exportCvlt(projectId: String, open: () -> OutputStream?) = withContext(Io) {
        require(Ids.isSafe(projectId))
        var whole = true
        writeTo(open) { whole = pack(projectId, it) }
        if (!whole) throw UnsavedException()
    }

    /**
     * [Io] 줄에서. 저장소 하나를 `.cvlt`로 묶는다. 저장하지 못한 글이 있으면 한 번 더 써 본 뒤에 — 그래도 남았으면 그것 없이 묶고 false.
     * 메모면 아직 옮기지 않은 메모([inbox])도 함께.
     */
    private fun pack(storeId: String, out: OutputStream): Boolean {
        val whole = synchronized(stores) { stores[storeId] }?.settleSaves() ?: true
        val version = readOnlyMark(storeId).let { if (it == UNKNOWN_FORMAT) CvltArchive.FORMAT_VERSION + 1 else it }
        val waiting = if (storeId == NOTES_ID) inboxFiles.files() else emptyMap()
        CvltArchive.pack(folderOf(storeId).root, out, formatVersion = maxOf(version, CvltArchive.FORMAT_VERSION), more = waiting)
        return whole
    }

    /**
     * 모두 내보내기: 프로젝트마다 `.cvlt` 하나(보관한 것도), 메모 `메모.cvlt`, 열 수 없는 프로젝트는 폴더 그대로 「… 원본.zip」 — 를 담은 zip.
     * 하나씩 꺼내 「가져오기」로 되돌릴 수 있다. 휴지통에 있는 것과 [skip](숨긴 프로젝트)은 뺀다. 하나라도 쓰지 못하면 던진다.
     * 저장하지 못한 글이 남아 있으면 나머지를 끝까지 쓴 뒤 [UnsavedException].
     */
    suspend fun exportAll(uri: DocUri, skip: Set<String> = emptySet()) = exportAll(skip) { output(uri) }

    internal suspend fun exportAll(skip: Set<String>, open: () -> OutputStream?) = withContext(IoDispatcher) {
        loaded.first { it }
        notes.awaitLoaded()
        var whole = true
        CvltArchive.Bundle(open() ?: throw IOException(NO_OUTPUT)).use { all ->
            // [Io] 줄은 하나를 묶는 동안만 잡는다 — 오래 걸려도 그 사이에 쓰는 글이 저장되게.
            for (m in _projects.value.filter { it.id !in skip }) withContext(Io) {
                if (projectDirOrNull(m.id) != null) all.add(m.title, FILE_EXTENSION) { if (!pack(m.id, it)) whole = false }
            }
            for (d in _damaged.value.filter { it.id !in skip }) withContext(Io) {
                projectDirOrNull(d.id)?.let { dir -> all.add("${d.title ?: d.id} 원본", "zip") { CvltArchive.zip(rawFiles(dir), it) } }
            }
            withContext(Io) {
                if (notes.broken) rawFiles(notesDir).let { raw -> if (raw.isNotEmpty()) all.add("$NOTES_TITLE 원본", "zip") { CvltArchive.zip(raw, it) } }
                else if (notes.pages.value.isNotEmpty() || notes.maps.value.isNotEmpty()) all.add(NOTES_TITLE, FILE_EXTENSION) { if (!pack(NOTES_ID, it)) whole = false }
            }
        }
        if (!whole) throw UnsavedException()
    }

    /** 프로젝트 폴더를 있는 그대로 zip으로(열 수 없는 프로젝트의 「원본 파일 내보내기」). 따로 둔 원본(`.unread/`)도 함께. */
    suspend fun exportRaw(projectId: String, uri: DocUri) = exportRaw(projectId) { output(uri) }

    internal suspend fun exportRaw(projectId: String, open: () -> OutputStream?) = withContext(Io) {
        val files = rawFiles(projectDir(projectId))
        writeTo(open) { CvltArchive.zip(files, it) }
    }

    /** 폴더 안의 모든 파일(보일 경로 → 파일). */
    private fun rawFiles(dir: File): Map<String, File> =
        dir.walkTopDown().filter { it.isFile && !it.name.endsWith(".tmp") }.associateBy { it.relativeTo(dir).invariantSeparatorsPath }.toSortedMap()

    /** 이 프로젝트에서 읽지 못한 부분의 원본만 zip으로([ProjectStore.exportUnread]). */
    suspend fun exportUnread(projectId: String, uri: DocUri) = withContext(Io) { output(uri) ?: throw IOException(NO_OUTPUT) }.let { open(projectId).exportUnread(it) }

    private fun writeTo(open: () -> OutputStream?, write: (OutputStream) -> Unit) = (open() ?: throw IOException(NO_OUTPUT)).use(write)

    /** 서재 안 폴더. [id]는 폴더 이름 그대로(깨진 프로젝트는 id 규칙에 맞지 않을 수도 있다). */
    private fun projectDir(id: String): File = projectDirOrNull(id) ?: throw IOException("프로젝트 폴더가 없음")

    private fun projectDirOrNull(id: String): File? = root.listFiles().orEmpty().firstOrNull { it.isDirectory && it.name == id && !it.name.startsWith(".") }

    /**
     * 열 수 없는 프로젝트([damaged])에서 읽히는 장 · 문서 · 맵 · 그림만 모아 새 id의 사본을 만든다. 원래 폴더는 그대로 둔다.
     * 웹에서 고치는 중이면 [WebEditLockedException].
     */
    suspend fun openReadable(projectId: String): ProjectMeta = withContext(Io) {
        checkUnlocked()
        val from = projectDir(projectId)
        val id = Ids.project()
        val meta = staged { dir -> ProjectRescue.copy(from, dir, id, System.currentTimeMillis()).also { moveIn(dir, id) } }
        onRescued(projectId, id)
        onMetaChanged(meta)
        meta
    }

    /**
     * 조사 노트의 메모를 프로젝트로 보낸다 — 복사(시안 17 4부). 메모는 그대로 남고 [WikiPage.sentTo] 한 줄만 붙는다.
     * - 첫 줄 = 새 문서 이름(본문에서는 뺀다), 나머지 블록은 그대로. 링크 줄 · 메모 사이 링크는 글로, 그림은 파일째 복사.
     * - [kind] = 넣을 분류(인물 · 국가 · … · 사건). 읽기 전용 프로젝트에는 보내지 않는다.
     * 돌려주는 것: 새 문서 id(보내지 못하면 null).
     */
    suspend fun sendNote(noteId: String, projectId: String, kind: String): String? = withContext(Io) {
        if (projectId == NOTES_ID || webEdit.locked) return@withContext null
        val notes = open(NOTES_ID)
        notes.awaitLoaded()
        val memo = notes.page(noteId) ?: return@withContext null
        val target = open(projectId)
        target.awaitLoaded()
        if (target.readOnly) return@withContext null
        if (target.meta.value?.categories?.none { it.id == kind } != false) return@withContext null

        val copy = noteCopy(memo) { notes.page(it)?.title }
        copy.blocks.mapNotNull { it.image }.forEach { path -> notes.imageFile(path)?.let { target.importMedia(path, it) } }
        withContext(Dispatchers.Main) {
            target.receive(kind, copy)?.also { id ->
                // 보내는 사이에 고친 글을 옛 글로 덮지 않게 지금 것에 적는다.
                notes.page(noteId)?.let { now -> notes.updatePage(now.copy(sentTo = app.civilight.pro.core.model.SentTo(projectId, id, System.currentTimeMillis()))) }
            }
        }
    }

    /**
     * 앱보다 새 형식에서 가져온 프로젝트인지 (읽기 전용 안내용). 표시에 적힌 형식 번호를 앱이 따라잡으면 저절로 풀린다.
     * 번호를 읽을 수 없으면 잠근 쪽(true).
     */
    fun isReadOnly(projectId: String): Boolean = readOnlyMark(projectId) > CvltArchive.FORMAT_VERSION

    /** 읽기 전용 표시의 형식 번호. 화면이 자주 물어 기억해 둔다([reload]). 서재를 처음 읽기 전에만 물은 자리에서 읽는다. */
    private fun readOnlyMark(projectId: String): Int =
        synchronized(marks) { marks[projectId] } ?: readMark(projectId).let { read -> synchronized(marks) { marks.getOrPut(projectId) { read } } }

    /** 표시 파일을 읽는다. 없으면 0, 읽을 수 없으면 [UNKNOWN_FORMAT]. */
    private fun readMark(projectId: String): Int {
        val f = File(File(root, projectId), READ_ONLY_MARK)
        return if (!f.exists()) 0 else runCatching { f.readText().trim().toInt() }.getOrDefault(UNKNOWN_FORMAT)
    }

    companion object {
        private const val READ_ONLY_MARK = ".readonly"
        private const val UNKNOWN_FORMAT = Int.MAX_VALUE
        private const val NO_OUTPUT = "저장 위치에 쓸 수 없음 · 다른 위치 선택"
        const val FILE_MIME = CvltArchive.MIME
        const val FILE_EXTENSION = "cvlt"
        /** 조사 노트 저장소 id(프로젝트 id는 늘 `prj_`로 시작해 겹치지 않는다). */
        const val NOTES_ID = "notes"
        /** 메모 저장소를 부르는 이름: [TrashEntry.projectTitle] · [ProjectHits.projectTitle] · 「모두 내보내기」의 파일. */
        private const val NOTES_TITLE = "메모"
        /** 찾기가 끝난 뒤 읽어 둔 글([texts])을 들고 있는 때. */
        private const val TEXTS_KEEP = 60_000L
        /** 프로젝트를 지운 뒤 이만큼까지 온 저장은 지우기 전에 쓴 것으로 본다([editedInTrash]). */
        private const val LATE_SAVES = 60_000L
    }
}
