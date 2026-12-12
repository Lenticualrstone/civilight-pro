package app.civilight.pro.core.data

import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 디스크 쓰기는 한 줄로 차례대로 (순서 보장). */
internal val Io = Dispatchers.IO.limitedParallelism(1)

enum class SaveState { Saved, Saving, Failed }

/**
 * 프로젝트 하나. 화면은 StateFlow를 구독하고, 바꾸는 함수를 부른다.
 * 바꾸는 함수는 메모리를 먼저 바꾸고(화면 즉시 반영) 디스크에는 뒤에서 차례대로 쓴다.
 */
class ProjectStore internal constructor(
    val projectId: String,
    private val folder: ProjectFolder,
    private val scope: CoroutineScope,
    private val repo: ProjectRepository,
) {
    private val _meta = MutableStateFlow<ProjectMeta?>(null)
    private val _pages = MutableStateFlow<List<WikiPage>>(emptyList())
    private val _chapters = MutableStateFlow<List<Chapter>>(emptyList())
    private val _map = MutableStateFlow<NodeMap?>(null)
    private val _maps = MutableStateFlow<Map<String, NodeMap>>(emptyMap())
    private val _save = MutableStateFlow(SaveState.Saved)
    private val _loaded = MutableStateFlow(false)
    private val blockFlows = mutableMapOf<String, MutableStateFlow<List<Block>>>()
    private val blockLoaded = mutableMapOf<String, MutableStateFlow<Boolean>>()

    /** null = 아직 읽는 중. */
    val meta: StateFlow<ProjectMeta?> = _meta.asStateFlow()
    /** 보관한 문서 포함. 화면에서 [WikiPage.archived]로 거른다. */
    val pages: StateFlow<List<WikiPage>> = _pages.asStateFlow()
    /** 보관한 장 포함, [Chapter.index] 순. */
    val chapters: StateFlow<List<Chapter>> = _chapters.asStateFlow()
    /** 노드 맵(프로젝트마다 하나). */
    val map: StateFlow<NodeMap?> = _map.asStateFlow()
    /** 이름 붙은 노드 맵(`main` 밖): 조사 노트의 노드 노트. 프로젝트에서는 비어 있다. */
    val maps: StateFlow<Map<String, NodeMap>> = _maps.asStateFlow()
    val saveState: StateFlow<SaveState> = _save.asStateFlow()
    private val _saves = MutableStateFlow(0)
    /**
     * 저장이 끝날 때마다 하나씩 는다(원고의 「저장」 순간 효과용). [saveState]는 저장이 빨라 「저장 중」을 화면이 못 볼 수 있어 따로 둔다.
     */
    val saves: StateFlow<Int> = _saves.asStateFlow()
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    /** 앱보다 새 형식에서 가져온 프로젝트이거나, 웹에서 고치는 중(QR 무선 연결, [WebEditLock])이면 true. */
    val readOnly: Boolean get() = repo.webEdit.locked || repo.isReadOnly(projectId)

    init {
        scope.launch(Io) {
            runCatching {
                // 읽기 전에 만든 것(드묾)은 버리지 않고 합친다.
                val meta = folder.readProject()
                val pages = folder.readPages()
                val chapters = folder.readChapters()
                _meta.value = _meta.value ?: meta
                _pages.update { cur -> pages.filter { p -> cur.none { it.id == p.id } } + cur }
                _chapters.update { cur -> (chapters.filter { c -> cur.none { it.id == c.id } } + cur).sortedBy { it.index } }
                _map.value = _map.value ?: folder.readMap()
                val named = folder.listMapIds().filter { it != app.civilight.pro.core.format.Layout.MAIN_MAP }.associateWith { folder.readMap(it) }
                _maps.update { cur -> named + cur }
            }
            _loaded.value = true
        }
    }

    /**
     * 디스크에서 다시 읽어 화면 값을 바꾼다(QR 무선 연결: 웹이 고친 파일, [WebEditLock]).
     * 잠긴 동안에만 부르므로 휴대폰에서 바꾼 값과 합치지 않고 그대로 덮는다. 이미 읽은 장의 블록도 다시 읽는다.
     */
    internal fun reread() {
        scope.launch(Io) {
            runCatching {
                if (!folder.exists()) return@runCatching
                _meta.value = folder.readProject()
                _pages.value = folder.readPages()
                val chapters = folder.readChapters().sortedBy { it.index }
                _chapters.value = chapters
                _map.value = folder.readMap()
                _maps.value = folder.listMapIds().filter { it != app.civilight.pro.core.format.Layout.MAIN_MAP }.associateWith { folder.readMap(it) }
                val flows = synchronized(blockFlows) { blockFlows.toMap() }
                flows.forEach { (id, flow) -> chapters.firstOrNull { it.id == id }?.let { c -> flow.value = folder.readBlocks(c) } }
            }
        }
    }

    private fun persist(block: ProjectFolder.() -> Unit) {
        if (readOnly) return
        _save.value = SaveState.Saving
        scope.launch(Io) {
            val ok = runCatching { folder.block() }.isSuccess
            _save.value = if (ok) SaveState.Saved else SaveState.Failed
            if (ok) _saves.update { it + 1 }
        }
    }

    private fun touch(bumpUpdated: Boolean = true, change: (ProjectMeta) -> ProjectMeta = { it }) {
        val m = _meta.value ?: return
        val next = change(m).let { if (bumpUpdated) it.copy(updatedAt = System.currentTimeMillis()) else it }
        _meta.value = next
        repo.onMetaChanged(next)
        persist { writeProject(next) }
    }

    // ── 프로젝트 ─────────────────────────────────────────
    suspend fun updateMeta(change: (ProjectMeta) -> ProjectMeta) {
        awaitLoaded()
        touch(change = change)
    }

    /**
     * 즐겨찾기 켜기 · 끄기. 「고친 때」(updatedAt)는 그대로 — 즐겨찾기만 바꿔도 서재 최근 순 · 「고친 때」가 바뀌지 않게.
     * 읽기 전용 프로젝트는 저장되지 않으므로 화면 값도 바꾸지 않고 false를 돌려준다(부르는 쪽이 안내).
     */
    suspend fun setFavorite(favorite: Boolean): Boolean {
        awaitLoaded()
        if (readOnly) return false
        touch(bumpUpdated = false) { it.copy(favorite = favorite) }
        return true
    }

    /** 프로젝트를 열었다고 표시 (서재 정렬 · 이어 쓰기). */
    fun markOpened() = touch(bumpUpdated = false) { it.copy(openedAt = System.currentTimeMillis()) }

    /**
     * 표지 사진에서 뽑은 모래시계 색이 아직 없으면 채운다(0.3 프로젝트를 처음 열 때 한 번). 「고친 때」는 그대로.
     * 이미 있으면 아무것도 하지 않는다(「그대로 두기」로 남긴 옛 색을 덮지 않음). 읽기 전용이면 화면 값만 바뀐다.
     */
    suspend fun fillHourglassPhoto(photo: app.civilight.pro.core.model.PhotoColors) {
        awaitLoaded()
        if (_meta.value?.hourglass?.photo != null) return
        touch(bumpUpdated = false) { m ->
            if (m.hourglass?.photo != null) m
            else m.copy(hourglass = (m.hourglass ?: app.civilight.pro.core.model.HourglassColors()).copy(photo = photo))
        }
    }

    fun setLogline(title: String, logline: String) = touch { it.copy(title = title.trim().ifEmpty { it.title }, logline = logline.trim()) }

    fun addCategory(name: String, icon: String): Category {
        val c = Category(Ids.category(), name.trim(), icon)
        touch { it.copy(categories = it.categories + c) }
        return c
    }

    fun updateCategory(category: Category) = touch { m -> m.copy(categories = m.categories.map { if (it.id == category.id) category else it }) }

    /** 사용자가 만든 분류만 지울 수 있다. 문서가 있으면 지우지 않는다. */
    fun removeCategory(id: String): Boolean {
        val m = _meta.value ?: return false
        val c = m.categories.firstOrNull { it.id == id } ?: return false
        if (c.builtin || _pages.value.any { it.kind == id }) return false
        touch { it.copy(categories = it.categories.filter { x -> x.id != id }) }
        return true
    }

    // ── 위키 문서 ────────────────────────────────────────
    fun page(id: String): WikiPage? = _pages.value.firstOrNull { it.id == id }

    /**
     * 새 문서. 분류에 페이지 템플릿(데이터 파일)이 있으면 그 인포박스 행 · 섹션을 미리 깐다(사건: 장소 · 관련 인물 · 세력,
     * 개요 · 배경 · 전개 · 결과). 없으면 첫 섹션 「개요」 + 빈 문단 하나 — 열자마자 글을 누르면 커서가 들어간다.
     * [time]은 사건의 때(사건이 아니면 무시).
     */
    fun createPage(
        kind: String,
        title: String,
        affiliation: String? = null,
        subtitle: String = "",
        time: app.civilight.pro.core.model.EventTime? = null,
    ): WikiPage {
        val template = repo.templates[kind]
        val sections = template?.sections?.map { it.heading }?.takeIf { it.isNotEmpty() } ?: listOf("개요")
        val p = WikiPage(
            id = Ids.page(), kind = kind, title = title.trim().ifEmpty { "제목 없음" }, affiliation = affiliation,
            subtitle = subtitle.trim(),
            infobox = template?.infobox?.map { app.civilight.pro.core.model.InfoField(it.label, "") }.orEmpty(),
            blocks = sections.flatMap { h ->
                listOf(
                    app.civilight.pro.core.model.PageBlock(Ids.pageBlock(), app.civilight.pro.core.model.PageBlock.Section, h),
                    app.civilight.pro.core.model.PageBlock(Ids.pageBlock(), app.civilight.pro.core.model.PageBlock.Paragraph, ""),
                )
            },
            time = if (kind == app.civilight.pro.core.model.Category.Event) time ?: app.civilight.pro.core.model.EventTime() else null,
            updatedAt = System.currentTimeMillis(),
        )
        _pages.update { it + p }
        persist { writePage(p) }
        touch()
        return p
    }

    fun updatePage(page: WikiPage) {
        // 메모는 제목을 따로 적지 않는다 — 첫 줄을 제목으로 맞춰 둔다(찾기 · 링크 · 카드 이름).
        val titled = if (page.kind == app.civilight.pro.core.model.Category.Note) page.copy(title = noteTitle(page.blocks)) else page
        // 즐겨찾기 · 고정만 바꾼 것은 「고친 때」를 건드리지 않는다(조사 노트 · 목록 순서가 뒤섞이지 않게).
        val old = page(page.id)
        val onlyFavorite = old != null && old.favorite != titled.favorite && old.copy(favorite = titled.favorite, updatedAt = 0) == titled.copy(updatedAt = 0)
        val p = titled.copy(updatedAt = if (onlyFavorite) old!!.updatedAt else System.currentTimeMillis())
        _pages.update { list -> list.map { if (it.id == p.id) p else it } }
        persist { writePage(p) }
        touch()
    }

    fun setPageArchived(id: String, archived: Boolean) = page(id)?.let { updatePage(it.copy(archived = archived)) }

    /** 이 분류의 템플릿 도움말: 섹션 제목 → 그 아래 빈 문단에 흐리게 보일 글. */
    fun templateHints(kind: String): Map<String, String> =
        repo.templates[kind]?.sections?.filter { it.hint.isNotEmpty() }?.associate { it.heading to it.hint }.orEmpty()

    /**
     * 연표에서 같은 연도 안의 순서를 바꾼다. [ids] = 그 해 사건들의 새 순서(위에서부터).
     * 바뀐 문서만 쓴다.
     */
    fun reorderEvents(ids: List<String>) {
        val now = System.currentTimeMillis()
        val changed = ids.mapIndexedNotNull { i, id -> page(id)?.takeIf { it.order != i }?.copy(order = i, updatedAt = now) }
        if (changed.isEmpty()) return
        _pages.update { list -> list.map { p -> changed.firstOrNull { it.id == p.id } ?: p } }
        persist { changed.forEach { writePage(it) } }
        touch()
    }

    /**
     * 기본 분류 「사건」이 생기기 전 사용자가 만든 「사건」 분류: [move]면 그 문서들을 기본 「사건」으로 옮기고
     * 빈 사용자 분류는 지운다. 어느 쪽이든 다시 묻지 않게 표시한다.
     */
    fun resolveLegacyEvents(move: Boolean) {
        val m = _meta.value ?: return
        val legacy = app.civilight.pro.core.format.ProjectMigration.legacyEventCategory(m)
        if (move && legacy != null) {
            val now = System.currentTimeMillis()
            val moved = _pages.value.filter { it.kind == legacy.id }.map {
                it.copy(kind = app.civilight.pro.core.model.Category.Event, time = it.time ?: app.civilight.pro.core.model.EventTime(), updatedAt = now)
            }
            _pages.update { list -> list.map { p -> moved.firstOrNull { it.id == p.id } ?: p } }
            persist { moved.forEach { writePage(it) } }
            touch { it.copy(eventMergeAsked = true, categories = it.categories.filter { c -> c.id != legacy.id }) }
        } else {
            touch(bumpUpdated = false) { it.copy(eventMergeAsked = true) }
        }
    }

    /** 영구 삭제. 다른 문서의 관계 · 소속에서 이 문서를 뺀다. */
    fun deletePage(id: String) {
        val p = page(id) ?: return
        _pages.update { it.filter { x -> x.id != id } }
        val touched = _pages.value.filter { o -> o.affiliation == id || o.relations.any { it.to == id } }
            .map { o -> o.copy(affiliation = o.affiliation.takeIf { it != id }, relations = o.relations.filter { it.to != id }) }
        _pages.update { list -> list.map { o -> touched.firstOrNull { it.id == o.id } ?: o } }
        val chs = _chapters.value.filter { id in it.speakers }.map { it.copy(speakers = it.speakers - id) }
        if (chs.isNotEmpty()) _chapters.update { l -> l.map { c -> chs.firstOrNull { it.id == c.id } ?: c } }
        persist {
            deletePage(p)
            touched.forEach { writePage(it) }
            chs.forEach { writeChapter(it) }
        }
        removeCardsOf(id)
        touch()
    }

    // ── 원고 ────────────────────────────────────────────
    fun chapter(id: String): Chapter? = _chapters.value.firstOrNull { it.id == id }

    fun createChapter(title: String): Chapter {
        val now = System.currentTimeMillis()
        val idx = (_chapters.value.maxOfOrNull { it.index } ?: -1) + 1
        val c = Chapter(Ids.chapter(), title.trim().ifEmpty { "${idx + 1}장" }, updatedAt = now, index = idx)
        _chapters.update { it + c }
        blockFlows[c.id] = MutableStateFlow(emptyList())
        persist { writeChapter(c); writeBlocks(c.id, emptyList()) }
        touch { it.copy(lastChapterId = c.id) }
        return c
    }

    fun updateChapter(chapter: Chapter) {
        val c = chapter.copy(updatedAt = System.currentTimeMillis())
        _chapters.update { list -> list.map { if (it.id == c.id) c else it }.sortedBy { it.index } }
        persist { writeChapter(c) }
        touch()
    }

    fun renameChapter(id: String, title: String) = chapter(id)?.let { updateChapter(it.copy(title = title.trim().ifEmpty { it.title })) }

    fun setChapterArchived(id: String, archived: Boolean) = chapter(id)?.let { updateChapter(it.copy(archived = archived)) }

    /** 장 순서 바꾸기: [ids] 순서대로 index를 다시 매긴다. */
    fun reorderChapters(ids: List<String>) {
        val byId = _chapters.value.associateBy { it.id }
        val next = ids.mapIndexedNotNull { i, id -> byId[id]?.copy(index = i) }
        val rest = _chapters.value.filter { it.id !in ids }.mapIndexed { i, c -> c.copy(index = next.size + i) }
        val all = next + rest
        _chapters.value = all
        persist { all.forEach { writeChapter(it) } }
        touch()
    }

    fun deleteChapter(id: String) {
        _chapters.update { it.filter { c -> c.id != id } }
        blockFlows.remove(id)
        persist { deleteChapter(id) }
        touch { m -> m.copy(lastChapterId = m.lastChapterId.takeIf { it != id } ?: _chapters.value.firstOrNull { !it.archived }?.id) }
    }

    private fun loadedFlow(chapterId: String) = synchronized(blockFlows) { blockLoaded.getOrPut(chapterId) { MutableStateFlow(false) } }

    /** 장의 블록. 처음 부를 때 디스크에서 읽는다. 다 읽었는지는 [blocksLoaded]. */
    fun blocks(chapterId: String): StateFlow<List<Block>> = synchronized(blockFlows) {
        blockFlows.getOrPut(chapterId) {
            MutableStateFlow<List<Block>>(emptyList()).also { flow ->
                scope.launch(Io) {
                    awaitLoadedBlocking()
                    // 읽기 전에 추가된 블록이 있으면 뒤에 합친다(덮어쓰지 않음).
                    chapter(chapterId)?.let { c ->
                        val read = folder.readBlocks(c)
                        flow.update { cur -> read + cur.filter { b -> read.none { it.id == b.id } } }
                    }
                    loadedFlow(chapterId).value = true
                }
            }
        }
    }.asStateFlow()

    /** 장의 블록을 디스크에서 다 읽었으면 true. 그 전에는 쓰지 않는다(빈 목록으로 덮어쓰기 방지). */
    fun blocksLoaded(chapterId: String): StateFlow<Boolean> {
        blocks(chapterId)
        return loadedFlow(chapterId).asStateFlow()
    }

    private fun writeBlocks(chapterId: String, blocks: List<Block>) {
        val flow = synchronized(blockFlows) { blockFlows.getOrPut(chapterId) { MutableStateFlow(emptyList()) } }
        flow.value = blocks
        val c = chapter(chapterId) ?: return
        val updated = c.copy(order = blocks.map { it.id }, updatedAt = System.currentTimeMillis())
        _chapters.update { list -> list.map { if (it.id == c.id) updated else it } }
        // 디스크에는 쓰는 순간의 목록을 쓴다(첫 읽기와 합쳐진 뒤의 값).
        persist {
            val now = flow.value
            writeBlocks(chapterId, now)
            writeChapter((chapter(chapterId) ?: updated).copy(order = now.map { it.id }))
        }
        touch { it.copy(lastChapterId = chapterId) }
    }

    /** 끝에 블록 추가. 대사면 화자를 이 장의 화자 목록 앞에 둔다. */
    fun addBlock(chapterId: String, type: BlockType, text: String, speaker: String? = null, afterId: String? = null): Block {
        val b = Block(Ids.block(), type, if (type == BlockType.Dialogue) speaker else null, text, System.currentTimeMillis())
        val list = blocks(chapterId).value
        val idx = afterId?.let { id -> list.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.plus(1) } ?: list.size
        writeBlocks(chapterId, list.toMutableList().apply { add(idx, b) })
        if (speaker != null && type == BlockType.Dialogue) chapter(chapterId)?.let { c ->
            if (c.speakers.firstOrNull() != speaker) {
                val updated = c.copy(speakers = listOf(speaker) + c.speakers.filter { it != speaker })
                _chapters.update { l -> l.map { if (it.id == c.id) updated else it } }
                persist { writeChapter(updated) }
            }
        }
        return b
    }

    fun updateBlock(chapterId: String, block: Block) {
        val b = if (block.type == BlockType.Dialogue) block else block.copy(speaker = null)
        writeBlocks(chapterId, blocks(chapterId).value.map { if (it.id == b.id) b else it })
        val sp = b.speaker
        if (b.type == BlockType.Dialogue && sp != null) chapter(chapterId)?.let { c ->
            if (sp !in c.speakers) {
                val updated = c.copy(speakers = c.speakers + sp)
                _chapters.update { l -> l.map { if (it.id == c.id) updated else it } }
                persist { writeChapter(updated) }
            }
        }
    }

    /** 블록을 id 그대로 [index] 자리에 넣는다(지우기 되돌리기 등). 같은 id가 있으면 바꾼다. */
    fun insertBlock(chapterId: String, block: Block, index: Int) {
        val list = blocks(chapterId).value.filter { it.id != block.id }.toMutableList()
        list.add(index.coerceIn(0, list.size), block)
        writeBlocks(chapterId, list)
    }

    fun deleteBlock(chapterId: String, blockId: String) {
        writeBlocks(chapterId, blocks(chapterId).value.filter { it.id != blockId })
    }

    fun moveBlock(chapterId: String, blockId: String, toIndex: Int) {
        val list = blocks(chapterId).value.toMutableList()
        val i = list.indexOfFirst { it.id == blockId }
        if (i < 0) return
        val b = list.removeAt(i)
        list.add(toIndex.coerceIn(0, list.size), b)
        writeBlocks(chapterId, list)
    }

    // ── 노드 맵 ─────────────────────────────────────────
    fun updateMap(map: NodeMap) {
        if (map.id == app.civilight.pro.core.format.Layout.MAIN_MAP) {
            _map.value = map
            persist { writeMap(map) }
        } else {
            // 노드 노트: 고친 때를 사이드카에(조사 노트 목록 정렬).
            val m = map.copy(sidecar = map.sidecar.copy(updatedAt = System.currentTimeMillis()))
            _maps.update { it + (m.id to m) }
            persist { writeMap(m) }
        }
        touch()
    }

    /** 이름 붙은 노드 맵 하나(조사 노트의 노드 노트). [main]은 [map]. */
    fun namedMap(id: String): NodeMap? = _maps.value[id]

    /** 새 노드 노트(빈 캔버스). */
    fun createMap(title: String): NodeMap {
        val m = NodeMap(Ids.map(), app.civilight.pro.core.model.CanvasDoc(), app.civilight.pro.core.model.MapSidecar(title = title.trim(), updatedAt = System.currentTimeMillis()))
        _maps.update { it + (m.id to m) }
        persist { writeMap(m) }
        touch()
        return m
    }

    /** 노드 노트 이름 · 고정(고친 때는 바꾸지 않는다 — 고정만으로 순서가 뒤섞이지 않게). */
    fun setMapMeta(id: String, title: String? = null, pinned: Boolean? = null) {
        val m = _maps.value[id] ?: return
        val next = m.copy(sidecar = m.sidecar.copy(title = title?.trim() ?: m.sidecar.title, pinned = pinned ?: m.sidecar.pinned))
        _maps.update { it + (id to next) }
        persist { writeMap(next) }
        touch(bumpUpdated = false)
    }

    fun deleteMap(id: String) {
        if (id == app.civilight.pro.core.format.Layout.MAIN_MAP || _maps.value[id] == null) return
        _maps.update { it - id }
        persist { deleteMap(id) }
        touch()
    }

    // ── 조사 노트의 메모 ──────────────────────────────────
    /**
     * 새 메모: 제목 칸 없이 첫 줄(첫 블록)이 제목. [first] = 첫 줄 글, [rest] = 그 아래 블록(받은 링크 · 사진 등).
     * 맨 끝에 빈 문단을 하나 두어 바로 이어 쓸 수 있게 한다.
     */
    fun createNote(first: String = "", rest: List<app.civilight.pro.core.model.PageBlock> = emptyList()): WikiPage {
        val P = app.civilight.pro.core.model.PageBlock
        val blocks = buildList {
            add(app.civilight.pro.core.model.PageBlock(Ids.pageBlock(), P.Paragraph, first))
            addAll(rest)
            if (rest.isNotEmpty()) add(app.civilight.pro.core.model.PageBlock(Ids.pageBlock(), P.Paragraph, ""))
        }
        val p = WikiPage(
            id = Ids.note(), kind = app.civilight.pro.core.model.Category.Note,
            title = noteTitle(blocks), blocks = blocks, updatedAt = System.currentTimeMillis(),
        )
        _pages.update { it + p }
        persist { writePage(p) }
        touch()
        return p
    }

    /** 메모가 비었는지(글 · 그림 · 링크가 하나도 없음). 비운 채 나가면 남기지 않는다. */
    fun isBlankNote(id: String): Boolean {
        val p = page(id) ?: return false
        return p.footnotes.all { it.body.isBlank() } && p.blocks.all(::isEmptyBlock)
    }

    /** 이 메모를 가리키는 노드 노트의 카드를 모두 뺀다(메모를 지울 때). */
    private fun removeCardsOf(pageId: String) {
        val changed = _maps.value.values.mapNotNull { m ->
            val ids = m.sidecar.nodes.filterValues { it.pageId == pageId }.keys
            if (ids.isEmpty()) null
            else m.copy(
                canvas = m.canvas.copy(
                    nodes = m.canvas.nodes.filter { it.id !in ids },
                    edges = m.canvas.edges.filter { it.fromNode !in ids && it.toNode !in ids },
                ),
                sidecar = m.sidecar.copy(nodes = m.sidecar.nodes - ids),
            )
        }
        if (changed.isEmpty()) return
        _maps.update { cur -> cur + changed.associateBy { it.id } }
        persist { changed.forEach { writeMap(it) } }
    }

    /** 다른 저장소의 그림 파일을 이 프로젝트 `media/`에 같은 이름으로 복사(이미 있으면 그대로). */
    internal fun importMedia(path: String, src: java.io.File) {
        if (readOnly || !MediaFiles.isSafePath(path) || !src.isFile) return
        val f = java.io.File(folder.root, path)
        if (!f.isFile || f.length() != src.length()) MediaFiles.atomicWrite(f, src.readBytes())
    }


    // ── 찾기 ────────────────────────────────────────────
    data class SearchHit(val kind: Kind, val id: String, val title: String, val snippet: String, val chapterId: String? = null) {
        enum class Kind { Page, Chapter, Block }
    }

    /** 이름 · 본문 찾기 (위키 문서 · 장 제목 · 원고 블록). 보관한 것은 뺀다. */
    suspend fun search(query: String, limit: Int = 50): List<SearchHit> = withContext(Dispatchers.Default) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val hits = mutableListOf<SearchHit>()
        for (p in _pages.value) {
            if (p.archived) continue
            val body = buildString {
                append(p.subtitle).append(' ')
                p.infobox.forEach { append(it.value).append(' ') }
                p.blocks.forEach { append(plainText(it.text)).append(' '); it.title?.let { t -> append(t).append(' ') } }
            }
            when {
                p.title.contains(q, true) -> hits += SearchHit(SearchHit.Kind.Page, p.id, p.title, p.subtitle)
                body.contains(q, true) -> hits += SearchHit(SearchHit.Kind.Page, p.id, p.title, snippet(body, q))
            }
        }
        for (c in _chapters.value) {
            if (c.archived) continue
            if (c.title.contains(q, true)) hits += SearchHit(SearchHit.Kind.Chapter, c.id, c.title, "", c.id)
            val blocks = withContext(Io) { folder.readBlocks(c) }
            for (b in blocks) if (b.text.contains(q, true)) {
                hits += SearchHit(SearchHit.Kind.Block, b.id, c.title, snippet(b.text, q), c.id)
                if (hits.size >= limit) break
            }
            if (hits.size >= limit) break
        }
        hits.take(limit)
    }

    private fun snippet(text: String, q: String): String {
        val i = text.indexOf(q, ignoreCase = true).coerceAtLeast(0)
        val start = (i - 20).coerceAtLeast(0)
        val s = text.substring(start, (i + q.length + 40).coerceAtMost(text.length)).replace('\n', ' ').trim()
        return (if (start > 0) "…" else "") + s
    }

    // ── 그림(표지 · 프로필) ─────────────────────────────
    /**
     * 자르고 다듬은 그림을 프로젝트의 `media/<sha256>.webp`로 저장하고 상대 경로를 돌려준다.
     * - WEBP(손실, 품질 85). 긴 변은 [maxEdge]px로 줄인다(기본 1024).
     * - 같은 그림이면 같은 이름이라 한 번만 저장된다.
     * - 파일을 다 쓴 뒤에 돌아온다(바로 [imageFile]로 읽을 수 있다).
     * - 읽기 전용 프로젝트에는 쓰지 않는다([java.io.IOException]).
     * - 쓰지 않게 된 옛 그림은 아직 지우지 않는다(정리 기능 없음).
     */
    suspend fun saveImage(bitmap: android.graphics.Bitmap, maxEdge: Int = MediaFiles.MAX_EDGE): String {
        if (readOnly) throw java.io.IOException("읽기 전용이라 수정할 수 없어요")
        val bytes = withContext(Dispatchers.Default) { MediaFiles.encodeWebp(bitmap, maxEdge) }
        val rel = "${MediaFiles.DIR}/${MediaFiles.sha256(bytes)}.webp"
        withContext(Io) {
            val f = java.io.File(folder.root, rel)
            if (!f.isFile || f.length() != bytes.size.toLong()) MediaFiles.atomicWrite(f, bytes)
        }
        return rel
    }

    /** 본문 글에서 기호를 뺀 것(찾기 · 미리보기). id 링크는 그 문서의 지금 제목으로. */
    fun plainText(text: String): String = app.civilight.pro.core.format.WikiText.plain(text) { id -> page(id)?.title }

    /**
     * 그림을 더는 아무도 쓰지 않으면 지운다(위키 이미지 블록을 지울 때).
     * 표지 · 프로필 · 다른 이미지 블록 어디에서도 쓰지 않을 때만. 같은 그림은 이름(sha256)이 같아 여러 곳이 함께 쓸 수 있다.
     */
    fun deleteImageIfUnused(path: String) {
        if (readOnly || !MediaFiles.isSafePath(path)) return
        val m = _meta.value
        val used = m?.cover?.image == path || m?.cover?.shelf == path || _pages.value.any { p ->
            p.portrait?.image == path || p.blocks.any { it.image == path }
        }
        if (used) return
        persist { java.io.File(root, path).delete() }
    }

    /** 그림 경로 → 파일. 경로가 `media/` 아래의 안전한 이름이 아니거나 파일이 없으면 null. */
    fun imageFile(path: String): java.io.File? {
        if (!MediaFiles.isSafePath(path)) return null
        return java.io.File(folder.root, path).takeIf { it.isFile }
    }

    suspend fun awaitLoaded() {
        while (!_loaded.value) kotlinx.coroutines.delay(10)
    }

    private fun awaitLoadedBlocking() {
        while (!_loaded.value) Thread.sleep(5)
    }
}

/** 글 · 그림 · 링크 · 색 · 이름이 하나도 없는 블록(색상 시안지는 글이 없어도 색 · 이름이 있으면 빈 블록이 아님). */
internal fun isEmptyBlock(b: app.civilight.pro.core.model.PageBlock): Boolean =
    b.text.isBlank() && b.image == null && b.target == null && b.color == null && b.title.isNullOrBlank()

/** 메모 제목 = 첫 블록 글의 첫 줄(기호를 뺀 것). 비어 있으면 「제목 없는 메모」. */
fun noteTitle(blocks: List<app.civilight.pro.core.model.PageBlock>): String {
    val first = blocks.firstOrNull { it.text.isNotBlank() || it.target != null } ?: return NOTE_UNTITLED
    val line = if (first.type == app.civilight.pro.core.model.PageBlock.Link) first.text.ifBlank { first.target.orEmpty() }
    else app.civilight.pro.core.format.WikiText.plain(first.text).lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
    return line.trim().take(120).ifEmpty { NOTE_UNTITLED }
}

const val NOTE_UNTITLED = "제목 없는 메모"
