package app.civilight.pro.core.data

import app.civilight.pro.core.format.CvltArchive
import app.civilight.pro.core.format.Layout
import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.format.SearchText
import app.civilight.pro.core.format.TrashPlace
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.format.isNoSpace
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.TrashItem
import app.civilight.pro.core.model.TrashKind
import app.civilight.pro.core.model.TrashLinks
import app.civilight.pro.core.model.UnreadPart
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 디스크 쓰기는 한 줄로 차례대로 (순서 보장). */
internal val Io = Dispatchers.IO.limitedParallelism(1)

enum class SaveState { Saved, Saving, Failed }

/** 저장하지 못한 까닭. */
enum class SaveError {
    /** 저장 공간 부족. */
    NoSpace,
    Other,
}

/**
 * 프로젝트 하나. 화면은 StateFlow를 구독하고, 바꾸는 함수를 부른다.
 * 바꾸는 함수는 메모리를 먼저 바꾸고(화면 즉시 반영) 디스크에는 뒤에서 차례대로 쓴다.
 *
 * - 바꿀 수 없으면([readOnly]) 화면 값도 바꾸지 않고 false를 돌려준다. 만든 것을 돌려주는 함수(문서 · 장 · 블록 · 분류 만들기)는
 *   만들기 전에 화면이 [readOnly]를 본다 — 그때 불리면 돌려준 것이 어디에도 남지 않는다. [createNote]만은 기기에 따로 남긴다.
 * - 쓰지 못한 것은 화면에 그대로 두고 [saveState]를 `Failed`로 둔다. 모두 다시 써질 때까지 풀리지 않는다([retrySave]).
 * - 지우기([deleteBlock] · [deleteChapter] · [deletePage] · [deleteMap])는 휴지통으로 옮기고 그 항목 id를 돌려준다
 *   (되돌리기 = [ProjectRepository.restore]). null = 지우지 않음(읽기 전용이거나 없는 것), [TrashItem.NOTHING] = 남길 글이 없어 바로 지움.
 */
class ProjectStore internal constructor(
    val projectId: String,
    private val folder: ProjectFolder,
    private val scope: CoroutineScope,
    private val repo: ProjectRepository,
    /** 이 저장소의 이름표가 없거나 깨졌을 때 새로 만들 것(메모 저장소만). 프로젝트는 null. */
    private val seed: (() -> ProjectMeta)? = null,
) {
    private val _meta = MutableStateFlow<ProjectMeta?>(null)
    private val _pages = MutableStateFlow<List<WikiPage>>(emptyList())
    private val _chapters = MutableStateFlow<List<Chapter>>(emptyList())
    private val _map = MutableStateFlow<NodeMap?>(null)
    private val _maps = MutableStateFlow<Map<String, NodeMap>>(emptyMap())
    private val _save = MutableStateFlow(SaveState.Saved)
    private val _saveError = MutableStateFlow<SaveError?>(null)
    private val _loaded = MutableStateFlow(false)
    private val _unread = MutableStateFlow<List<UnreadPart>>(emptyList())
    private val unreadFlow = _unread.asStateFlow()
    private val blockFlows = mutableMapOf<String, MutableStateFlow<List<Block>>>()
    private val blockLoaded = mutableMapOf<String, MutableStateFlow<Boolean>>()
    /** 디스크의 블록과 화면 값을 한 번 합친 장. 그 전에는 블록 파일을 쓰지 않는다. */
    private val blockRead = mutableSetOf<String>()

    /**
     * 받는 장에 아직 적히지 않은 옮김([moveBlockTo]), 옮긴 뒤의 블록 id로. 두 장의 화면 값을 바꾸는 일과 파일에 적을 것을 정하는 일([sheet])은
     * 이것을 잠그고 한다 — 그 사이가 벌어지면 어느 파일에도 없는 순간이 생긴다. 잠그는 차례는 늘 이것 → [blockFlows].
     */
    private val moves = LinkedHashMap<String, Moving>()
    /** 이제 앞 장의 파일에서 빼도 되는 것([Moving.held]). [Io] 줄에서만 만진다. */
    private val landed = ArrayDeque<Moving>()

    /** 기다리는 쓰기(열쇠 → 몇 개)와 실패한 쓰기(실패한 차례대로). 둘 다 [waiting]으로 잠그고 만진다. */
    private val waiting = HashMap<String, Int>()
    private val failed = LinkedHashMap<String, Failed>()
    /** [waiting]이 비지 않았는지. [saveState]는 실패한 것이 하나라도 있으면 기다리는 쓰기가 있어도 `Failed`라 이것을 따로 둔다. */
    private val _queued = MutableStateFlow(false)
    /** 아직 열지 않은 장까지 훑기([unread])를 시작했는지. */
    private var scanned = false
    /** 화면 값이 바뀔 때마다 하나씩 는다 — 셈([chapterStats] · [ProjectRepository.summaries])을 다시 할 때. */
    private val _changes = MutableStateFlow(0)
    internal val changes: StateFlow<Int> = _changes.asStateFlow()
    private val _stats = MutableStateFlow<Map<String, ChapterStats>>(emptyMap())
    private val statsFlow = _stats.asStateFlow()
    /** 세기([chapterStats])를 시작했는지. */
    private var counting = false

    /** null = 아직 읽는 중(또는 [broken]). */
    val meta: StateFlow<ProjectMeta?> = _meta.asStateFlow()
    /** 보관한 문서 포함. 화면에서 [WikiPage.archived]로 거른다. 메모 저장소는 아직 옮기지 않은 메모([ProjectRepository.inbox])도 함께. */
    val pages: StateFlow<List<WikiPage>> = _pages.asStateFlow()
    /** 보관한 장 포함, [Chapter.index] 순. */
    val chapters: StateFlow<List<Chapter>> = _chapters.asStateFlow()
    /** 노드 맵(프로젝트마다 하나). */
    val map: StateFlow<NodeMap?> = _map.asStateFlow()
    /** 이름 붙은 노드 맵(`main` 밖): 조사 노트의 노드 노트. 프로젝트에서는 비어 있다. */
    val maps: StateFlow<Map<String, NodeMap>> = _maps.asStateFlow()
    /** 쓰지 못한 것이 하나라도 있으면 `Failed`, 없고 기다리는 쓰기가 있으면 `Saving`. */
    val saveState: StateFlow<SaveState> = _save.asStateFlow()
    /** [saveState]가 `Failed`일 때 마지막 까닭. 아니면 null. */
    val saveError: StateFlow<SaveError?> = _saveError.asStateFlow()
    private val _saves = MutableStateFlow(0)
    /**
     * 저장이 끝날 때마다 하나씩 는다(원고의 「저장」 순간 효과용). [saveState]는 저장이 빨라 「저장 중」을 화면이 못 볼 수 있어 따로 둔다.
     */
    val saves: StateFlow<Int> = _saves.asStateFlow()
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    @Volatile private var _broken = false
    /**
     * 정보 파일을 읽지 못했거나 폴더가 없어졌다. 빈 것으로 덮지 않게 모든 쓰기를 막는다([readOnly]도 true).
     * [loaded]가 true가 된 뒤에 본다.
     */
    val broken: Boolean get() = _broken

    /** 앱보다 새 형식에서 가져온 프로젝트이거나, 웹에서 고치는 중(QR 무선 연결, [WebEditLock])이거나, 읽지 못했으면([broken]) true. */
    val readOnly: Boolean get() = _broken || repo.webEdit.locked || repo.isReadOnly(projectId)

    private val bin: TrashBin = repo.bin

    /** 메모 저장소의 「연결이 끝나면 저장」 자리. 다른 프로젝트는 null. */
    private val inbox: Inbox? = if (projectId == ProjectRepository.NOTES_ID) repo.inboxFiles else null

    /** 이 문서를 고칠 수 없는지. 웹에서 고치는 동안 새로 만든 메모는 저장소가 읽기 전용이어도 고칠 수 있다. */
    fun pageReadOnly(id: String): Boolean = readOnly && inbox?.contains(id) != true

    // 여기서 바로 다른 스레드가 이 물건을 읽기 시작한다 — 칸(val · var)은 모두 이 위에 둔다.
    init {
        scope.launch(Io) {
            load()
            _loaded.value = true
        }
    }

    // ── 읽기 ────────────────────────────────────────────
    /**
     * [Io] 줄에서. 디스크를 읽어 화면 값에 넣는다. 아직 쓰지 못한 것(기다리거나 실패한 것)은 화면 값이 이긴다.
     * 정보 파일이나 폴더를 읽지 못하면 화면 값은 그대로 두고 쓰기를 막는다([broken]).
     */
    private fun load() {
        _broken = runCatching {
            seed?.let { make ->
                if (!folder.exists()) folder.writeProject(make())
                else try { folder.readProject() } catch (_: IllegalArgumentException) { folder.replaceBrokenProject(make()) }
            }
            val meta = folder.readProject()
            val pages = folder.readPages()
            val chapters = folder.readChapters()
            val main = folder.readMap()
            val named = folder.listMapIds().filter { it != Layout.MAIN_MAP }.map { folder.readMap(it) }
            _meta.update { cur -> if (cur != null && unsaved(Layout.PROJECT)) cur.also(repo::onMetaChanged) else meta }
            _pages.update { cur ->
                val kept = inbox?.pages?.value.orEmpty()
                merge(pages.filter { p -> kept.none { it.id == p.id } } + kept, cur, { it.id }) { unsaved(pageKey(it)) }
            }
            _chapters.update { cur -> merge(chapters, cur, { it.id }) { unsavedUnder(chapterKey(it)) }.sortedBy { it.index } }
            _map.update { cur -> if (cur != null && unsaved(mapKey(Layout.MAIN_MAP))) cur else main }
            _maps.update { cur -> merge(named, cur.values.toList(), { it.id }) { unsaved(mapKey(it)) }.associateBy { it.id } }
        }.isFailure
        _unread.value = folder.unread
        changed()
    }

    private fun changed() { _changes.update { it + 1 }; repo.onStoreChanged() }

    /** 디스크 값 [disk]에 화면 값 [cur]을 합친다: [ours]인 것은 화면 쪽(지웠으면 뺌), 나머지는 디스크 쪽. */
    private fun <T> merge(disk: List<T>, cur: List<T>, id: (T) -> String, ours: (String) -> Boolean): List<T> {
        val mine = cur.filter { ours(id(it)) }.associateBy(id)
        val base = disk.mapNotNull { d -> if (ours(id(d))) mine[id(d)] else d }
        val seen = base.mapTo(HashSet(), id)
        return base + mine.values.filter { id(it) !in seen }
    }

    /**
     * 디스크에서 다시 읽어 화면 값을 바꾼다(QR 무선 연결: 웹이 고친 파일, [WebEditLock]). 이미 읽은 장의 블록도 다시 읽는다.
     * 아직 쓰지 못한 휴대폰 글이 있으면 먼저 다시 써 보고(웹이 고친 것은 남긴 뒤에, [keepOthers]), 그래도 안 되면 그 부분은 화면 값을 지킨다.
     */
    internal fun reread() {
        scope.launch(Io) {
            if (!folder.exists() && seed == null) { _broken = true; return@launch }
            retryFailed()
            load()
            if (_broken) return@launch
            val flows = synchronized(blockFlows) { blockFlows.toMap() }
            flows.forEach { (id, flow) ->
                val c = chapter(id) ?: return@forEach
                runCatching {
                    val disk = folder.readBlocks(c)
                    // 받는 장에 아직 적지 못해 이 장의 파일에 남겨 둔 것은 화면에서는 이미 옮긴 것이다.
                    val read = synchronized(moves) { disk.filter { b -> moves.values.none { it.home == id && it.block == b } } }
                    var ours = false
                    flow.update { cur -> ours = unsaved(Layout.blocks(id)) || unsaved(chapterKey(id)); if (ours) cur else read }
                    // 화면 값을 지켰는데 아직 디스크와 합친 적이 없으면 지금 합친다 — 안 그러면 다음 저장이 읽지 않은 원고를 덮는다.
                    if (ours) firstRead(id) else synchronized(blockFlows) { blockRead += id }
                }
            }
            flows.keys.forEach(::settleTwins)
            _unread.value = folder.unread
            changed()
        }
    }

    /** 서재에서 지운 프로젝트: 늦게 온 저장이 폴더를 되살리지 않게 쓰기를 막는다. */
    internal fun close() { _broken = true }

    // ── 읽지 못한 부분 ───────────────────────────────────
    /**
     * 읽지 못한 부분(원본은 프로젝트 폴더의 `.unread/`에 따로 둔다). 화면 「읽지 못한 부분 n곳 · 원본 보관됨」.
     * 처음 부를 때 아직 열지 않은 장의 원고까지 뒤에서 읽어 채운다.
     */
    val unread: StateFlow<List<UnreadPart>>
        get() {
            if (!scanned) { scanned = true; scope.launch(Dispatchers.Default) { scanBlocks() } }
            return unreadFlow
        }

    /** 아직 읽지 않은 장의 블록을 하나씩 읽는다(사이사이에 저장이 끼어들 수 있게). 읽은 것은 버리지 않고 화면 · 찾기 · 셈이 함께 쓴다. */
    private suspend fun scanBlocks() {
        awaitLoaded()
        for (c in _chapters.value) blocksLoaded(c.id).first { it }
        withContext(Io) { _unread.value = folder.unread }
    }

    /** 읽지 못한 부분의 원본 파일들을 zip으로([out]은 닫는다). */
    suspend fun exportUnread(out: java.io.OutputStream) {
        scanBlocks()
        withContext(Io) { CvltArchive.zip(folder.unreadOriginals(), out) }
    }

    // ── 저장 ────────────────────────────────────────────
    /**
     * 디스크에 할 일 하나. [key] = 파일 경로(여러 파일이 한 덩어리면 그 공통 경로) — 같은 열쇠의 일이 성공하면 앞의 실패는 지워진다.
     * [run]은 부른 때의 값이 아니라 **쓰는 순간의 화면 값**을 쓴다. 그래서 다시 저장해도 옛 글로 돌아가지 않는다.
     */
    private class FileOp(val key: String, val run: ProjectFolder.() -> Unit)

    /** 실패한 쓰기. [seen] = 실패했을 때 디스크에 있던 것([ProjectFolder.fingerprint]) — 다시 쓸 때 달라졌으면 그 사이 웹이 고친 것이다. null = 읽지 못함. */
    private class Failed(val op: FileOp, val seen: String?)

    private fun pageKey(id: String) = "${Layout.PAGES}/$id"
    private fun chapterKey(id: String) = "${Layout.SCENARIOS}/$id"
    private fun mapKey(id: String) = "${Layout.MAPS}/$id"

    private fun metaOp() = FileOp(Layout.PROJECT) { _meta.value?.let { writeProject(it) } }
    private fun pageOp(id: String) = FileOp(pageKey(id)) { page(id)?.let { writePage(it) } }
    private fun mapOp(id: String) = FileOp(mapKey(id)) { (if (id == Layout.MAIN_MAP) _map.value else _maps.value[id])?.let { writeMap(it) } }
    private fun blocksOp(id: String) = FileOp(Layout.blocks(id)) {
        firstRead(id)
        val now = sheet(id)
        settleBlocks(id)
        if (chapter(id) == null) return@FileOp
        writeBlocks(id, now.blocks)
        land(now.arriving)
    }

    /**
     * 장 정보. 블록을 읽은 뒤에는 순서를 지금 블록 목록에서 다시 센다(읽기 전에 붙인 블록이 있어도 어긋나지 않게).
     * 원고를 아직 적지 못했으면 이름 같은 것만 먼저 적고 순서와 고친 때는 파일의 원고에 맞는 옛것으로 둔 채 「저장 안 됨」으로 남긴다 —
     * 순서만 앞서가면 다시 켰을 때 뺀 블록이 엉뚱한 자리에 나타나고, 옮긴 블록이 어느 장의 것인지 거꾸로 읽는다([Twins.stays]).
     */
    private fun chapterOp(id: String) = FileOp(Layout.chapter(id)) {
        val now = if (synchronized(blockFlows) { id in blockRead }) sheet(id).blocks.map { it.id } else null
        settleBlocks(id)
        val c = chapter(id) ?: return@FileOp
        val old = if (now != null && synchronized(waiting) { Layout.blocks(id) in failed }) writtenChapter(id) else null
        writeChapter(if (now == null) c else if (old == null) c.copy(order = now) else c.copy(order = (old.order + now).distinct(), updatedAt = old.updatedAt))
        if (old != null) throw java.io.IOException("원고가 아직 저장되지 않음: $id")
    }

    /** 장의 파일에 적을 블록과, 그것을 적으면 받는 장에 닿게 되는 옮김. */
    private class Sheet(val blocks: List<Block>, val arriving: List<Moving>)

    /** 이 장의 파일에 지금 적을 것: 화면 값 + 여기서 떠났지만 받는 장에 아직 적히지 않은 블록(있던 자리에). */
    private fun sheet(id: String): Sheet = synchronized(moves) {
        val now = blockFlow(id).value
        val away = moves.values.filter { m -> m.home == id && now.none { it.id == m.block.id } }
        val list = if (away.isEmpty()) now else now.toMutableList().apply {
            for (m in away) { m.held = true; add(TrashPlace.place(map { it.id }, m.spot) ?: size, m.block) }
        }
        Sheet(list, moves.values.filter { it.to == id })
    }

    /**
     * [Io] 줄에서. 받는 장(또는 그 장이 간 휴지통)에 적혔다. 그 사이 받는 장에서 지운 것도 휴지통에 먼저 적히므로 마찬가지다.
     * 그 사이 또 다른 장으로 옮긴 것은 새 기록이 대신하므로 건드리지 않는다.
     */
    private fun land(arrived: List<Moving>) = synchronized(moves) {
        for (m in arrived) if (moves[m.id] === m) { moves -= m.id; if (m.held) landed += m }
    }

    /** [Io] 줄에서. 받는 장에 적힌 블록을 앞 장의 파일에서 뺀다. 앞 장을 지우려다 이 블록 때문에 멈췄으면 마저 지운다. */
    private fun leaveHome(m: Moving) {
        val c = chapter(m.home)
        val key = Layout.blocks(m.home)
        val (coming, stuck) = synchronized(waiting) { (key in waiting) to failed[if (c == null) chapterKey(m.home) else key]?.op }
        when {
            stuck != null -> attempt(stuck)
            // 곧 화면 값으로 다시 쓴다.
            c == null || coming -> Unit
            // 화면 값으로 덮지 않고 파일에서 그 블록만 뺀다 — 그 사이 웹이 고친 장이면 아직 다시 읽기 전일 수 있다.
            else -> attempt(FileOp(key) {
                val disk = readBlocks(c)
                if (m.block in disk) writeBlocks(m.home, disk - m.block)
            })
        }
    }

    /** 지운 블록은 휴지통에 적힌 뒤에만 원고와 장의 순서에서 뺀다. 적지 못하면 던진다 — 파일은 그대로 두고 「저장 안 됨」. */
    private fun ProjectFolder.settleBlocks(chapterId: String) = bin.settle(projectId, this) { it.spot?.chapterId == chapterId }

    /** 화면에만 있고 디스크에는 아직 없는지. */
    private fun unsaved(key: String): Boolean = synchronized(waiting) { key in waiting || key in failed }

    private fun unsavedUnder(key: String): Boolean =
        synchronized(waiting) { (waiting.keys + failed.keys).any { it == key || it.startsWith("$key/") } }

    /** [waiting]을 잠근 채로 부른다. */
    private fun publishSave() {
        _queued.value = waiting.isNotEmpty()
        if (failed.isEmpty()) _saveError.value = null
        _save.value = when {
            failed.isNotEmpty() -> SaveState.Failed
            waiting.isNotEmpty() -> SaveState.Saving
            else -> SaveState.Saved
        }
    }

    private fun persist(vararg ops: FileOp, change: () -> Unit = {}) = persist(ops.asList(), change)

    /**
     * 화면 값을 바꾸고([change]) [ops]의 파일을 뒤에서 차례대로 쓴다.
     * 「아직 안 쓴 것」 표시를 먼저 걸어, 바꾸는 사이에 다시 읽기([load])가 끼어도 바꾼 것을 덮지 않게 한다.
     */
    private fun persist(ops: List<FileOp>, change: () -> Unit = {}) {
        if (ops.isEmpty()) return
        synchronized(waiting) {
            ops.forEach { waiting[it.key] = (waiting[it.key] ?: 0) + 1 }
            publishSave()
        }
        change()
        changed()
        scope.launch(Io) {
            var ok = true
            for (op in ops) {
                val done = attempt(op)
                ok = ok && done
                synchronized(waiting) {
                    val left = (waiting[op.key] ?: 1) - 1
                    if (left > 0) waiting[op.key] = left else waiting -= op.key
                    publishSave()
                }
            }
            if (ok) _saves.update { it + 1 }
            _unread.value = folder.unread
        }
    }

    /** [Io] 줄에서. 한 번 해 보고 실패 목록을 맞춘다. */
    private fun attempt(op: FileOp): Boolean {
        var kept = false
        val error = runCatching {
            // 부른 뒤에 저장소가 막혔을 수 있다(첫 읽기 실패 등) — 화면 값은 남고 「저장 안 됨」이 된다.
            if (_broken && !op.key.startsWith(INBOX)) throw java.io.IOException("읽지 못한 저장소: $projectId")
            keepOthers(op.key)
            kept = true
            op.run(folder)
        }.exceptionOrNull()
        // 이 일로 디스크가 바뀌었을 수 있으니(쓰다 만 것도) 같은 파일의 실패들이 기억하는 모습을 새로 한다. 웹의 글을 아직 남기지 못했으면 옛 모습 그대로.
        val others = overlapping(op.key).map { if (kept) Failed(it.op, seenNow(it.op.key)) else it }
        val mine = if (error == null) null else Failed(op, others.firstOrNull { it.op.key == op.key }.let { if (it != null) it.seen else seenNow(op.key) })
        synchronized(waiting) {
            others.forEach { failed[it.op.key] = it }
            if (mine == null) {
                failed.keys.removeAll { it == op.key || it.startsWith("${op.key}/") }
            } else {
                failed -= op.key
                failed[op.key] = mine
                _saveError.value = if (isNoSpace(error!!, folder.root.usable())) SaveError.NoSpace else SaveError.Other
            }
            publishSave()
        }
        while (landed.isNotEmpty()) leaveHome(landed.removeFirst())
        return error == null
    }

    /** 실패로 남은 것 가운데 [key]와 같은 파일을 건드리는 것. */
    private fun overlapping(key: String): List<Failed> =
        synchronized(waiting) { failed.values.filter { f -> f.op.key.let { it == key || it.startsWith("$key/") || key.startsWith("$it/") } } }

    private fun seenNow(key: String): String? = runCatching { folder.fingerprint(key) }.getOrNull()

    /**
     * [key]를 쓰기 앞에: 휴대폰의 저장이 실패로 남은 사이에 웹이 그 파일을 고쳤으면 `.unread/`에 남기고 [unread]에 보인다.
     * 화면의 휴대폰 글이 이긴다. 남기지 못하면 던진다 — 웹의 글을 덮지 않고 「저장 안 됨」으로 둔다.
     */
    private fun keepOthers(key: String) {
        for (f in overlapping(key)) {
            val now = folder.fingerprint(f.op.key)
            if (now.isEmpty() || now == f.seen || f.op.key.startsWith("${Layout.TRASH}/") || f.op.key.startsWith("${MediaFiles.DIR}/")) continue
            folder.keepReplaced(f.op.key, replacedTitle(f.op.key), repo.now())
        }
    }

    /** 웹이 고친 것을 알릴 때의 이름. 알릴 것이 없으면 null(고친 때 · 연 때만 바뀐 프로젝트 정보). */
    private fun replacedTitle(key: String): String? {
        val id = key.split('/').getOrNull(1)
        return when (key.substringBefore('/')) {
            Layout.PAGES -> id?.let { page(it)?.title ?: bin.ofTarget(projectId, it)?.entry?.title } ?: "제목을 알 수 없는 페이지"
            Layout.SCENARIOS -> id?.let { chapter(it)?.title ?: bin.ofTarget(projectId, it)?.entry?.title } ?: "제목을 알 수 없는 장"
            Layout.MAPS -> _maps.value[id]?.sidecar?.title?.takeIf { it.isNotBlank() } ?: "관계도"
            else -> {
                fun ProjectMeta.written() = copy(updatedAt = 0, openedAt = 0, lastChapterId = null)
                "프로젝트 정보".takeIf { runCatching { folder.readProject() }.getOrNull()?.written() != _meta.value?.written() }
            }
        }
    }

    /** 있는 가장 가까운 폴더의 남은 공간(폴더가 아직 없으면 0으로 나오므로). */
    private fun java.io.File.usable(): Long = generateSequence(this) { it.parentFile }.firstOrNull { it.exists() }?.usableSpace ?: Long.MAX_VALUE

    /**
     * 저장하지 못한 것을 실패한 차례대로 다시 쓴다(「다시 저장」). 돌려준 일이 끝나면 다 해 본 것이고 결과는 [saveState]에 있다
     * — 또 실패했으면 상태는 내내 `Failed`라 [saveState]만 보아서는 끝난 줄 알 수 없다.
     */
    fun retrySave(): Job = scope.launch(Io) {
        // 읽지 못해 막힌 저장소면 읽기부터 다시(잠깐의 오류였을 수 있다).
        if (_broken && folder.exists()) load()
        retryFailed()
    }

    /** [Io] 줄에서. 잠긴 동안에는 기기에만 두는 것 말고는 쓰지 않는다. */
    private fun retryFailed() {
        // 원고를 먼저: 원고가 적혀야 장의 순서를([chapterOp]), 순서가 적혀야 되살린 것의 휴지통 파일을 정리할 수 있다.
        for (f in synchronized(waiting) { failed.values.sortedBy { !it.op.key.endsWith("/blocks.jsonl") } }) {
            if ((readOnly || repo.webEdit.busy) && !f.op.key.startsWith(INBOX)) continue
            // 앞의 것을 쓰면서 이미 풀렸다([leaveHome]).
            if (synchronized(waiting) { failed[f.op.key]?.op !== f.op }) continue
            if (attempt(f.op)) _saves.update { it + 1 }
        }
        _unread.value = folder.unread
    }

    /** 지금까지 맡긴 쓰기가 모두 끝날 때까지 기다린다(실패로 끝난 것도 끝난 것). */
    internal suspend fun settled() { _queued.first { !it } }

    /** 내보내기 전에: 맡긴 쓰기는 이미 끝났고([Io] 한 줄), 실패한 것이 있으면 한 번 더. 그래도 디스크에 없는 글이 남았으면 false. */
    internal fun settleSaves(): Boolean {
        retryFailed()
        return synchronized(waiting) { failed.isEmpty() }
    }

    /** 프로젝트 정보를 바꾼다. 바꿀 수 없거나 아직 읽지 못했으면 화면 값도 그대로 두고 false. */
    private fun touch(bumpUpdated: Boolean = true, change: (ProjectMeta) -> ProjectMeta = { it }): Boolean {
        if (readOnly || _meta.value == null) return false
        persist(metaOp()) {
            _meta.update { m -> m?.let(change)?.let { if (bumpUpdated) it.copy(updatedAt = System.currentTimeMillis()) else it } }
            _meta.value?.let(repo::onMetaChanged)
        }
        return true
    }

    // ── 프로젝트 ─────────────────────────────────────────
    /** 정보를 바꾼다. 읽기 전용이거나 웹에서 고치는 중이면 아무것도 바꾸지 않고 false. */
    suspend fun updateMeta(change: (ProjectMeta) -> ProjectMeta): Boolean {
        awaitLoaded()
        return touch(change = change)
    }

    /**
     * 즐겨찾기 켜기 · 끄기. 「고친 때」(updatedAt)는 그대로 — 즐겨찾기만 바꿔도 서재 최근 순 · 「고친 때」가 바뀌지 않게.
     * 읽기 전용 프로젝트는 저장되지 않으므로 화면 값도 바꾸지 않고 false를 돌려준다(부르는 쪽이 안내).
     */
    suspend fun setFavorite(favorite: Boolean): Boolean {
        awaitLoaded()
        return touch(bumpUpdated = false) { it.copy(favorite = favorite) }
    }

    /** 프로젝트 홈의 즐겨찾기 차례. 글이 아니므로 「고친 때」는 그대로 둔다. */
    suspend fun setStarOrder(ids: List<String>): Boolean {
        awaitLoaded()
        return touch(bumpUpdated = false) { it.copy(starOrder = ids.distinct()) }
    }

    /** 프로젝트를 열었다고 표시 (서재 정렬 · 이어 쓰기). 읽기 전용이면 바뀌지 않는다. */
    fun markOpened(): Boolean = touch(bumpUpdated = false) { it.copy(openedAt = System.currentTimeMillis()) }

    /**
     * 표지 사진에서 뽑은 모래시계 색이 아직 없으면 채운다(0.3 프로젝트를 처음 열 때 한 번). 「고친 때」는 그대로.
     * 이미 있으면 아무것도 하지 않는다(「그대로 두기」로 남긴 옛 색을 덮지 않음). 읽기 전용이면 화면 값만 바뀐다.
     */
    suspend fun fillHourglassPhoto(photo: app.civilight.pro.core.model.PhotoColors) {
        awaitLoaded()
        val m = _meta.value ?: return
        if (m.hourglass?.photo != null) return
        val hourglass = (m.hourglass ?: app.civilight.pro.core.model.HourglassColors()).copy(photo = photo)
        // 사람이 쓴 것이 아니라 표지에서 뽑아낸 값이라, 저장하지 못해도 화면에서는 쓴다.
        if (readOnly) m.copy(hourglass = hourglass).let { _meta.value = it; repo.onMetaChanged(it) }
        else touch(bumpUpdated = false) { it.copy(hourglass = hourglass) }
    }

    fun setLogline(title: String, logline: String): Boolean = touch { it.copy(title = title.trim().ifEmpty { it.title }, logline = logline.trim()) }

    fun addCategory(name: String, icon: String): Category {
        val c = Category(Ids.category(), name.trim(), icon)
        touch { it.copy(categories = it.categories + c) }
        return c
    }

    fun updateCategory(category: Category): Boolean = touch { m -> m.copy(categories = m.categories.map { if (it.id == category.id) category else it }) }

    /** 사용자가 만든 분류만 지울 수 있다. 문서가 있으면 지우지 않는다. */
    fun removeCategory(id: String): Boolean {
        val m = _meta.value ?: return false
        val c = m.categories.firstOrNull { it.id == id } ?: return false
        if (c.builtin || _pages.value.any { it.kind == id }) return false
        return touch { it.copy(categories = it.categories.filter { x -> x.id != id }) }
    }

    // ── 위키 문서 ────────────────────────────────────────
    fun page(id: String): WikiPage? = _pages.value.firstOrNull { it.id == id }

    /**
     * 새 문서. 분류에 페이지 템플릿(데이터 파일)이 있으면 그 인포박스 행 · 섹션을 미리 깐다(사건: 장소 · 관련 인물 · 세력,
     * 소개 · 배경 · 전개 · 결과). 없으면 빈 문단 하나 — 열자마자 글을 누르면 커서가 들어간다. 0.5까지는 그 앞에 제목 「개요」를 넣었다.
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
        val sections = template?.sections?.map { it.heading }.orEmpty().ifEmpty { listOf(null) }
        val p = WikiPage(
            id = Ids.page(), kind = kind, title = title.trim().ifEmpty { "제목 없음" }, affiliation = affiliation,
            subtitle = subtitle.trim(),
            infobox = template?.infobox?.map { app.civilight.pro.core.model.InfoField(it.label, "") }.orEmpty(),
            blocks = sections.flatMap { h ->
                listOfNotNull(
                    h?.let { app.civilight.pro.core.model.PageBlock(Ids.pageBlock(), app.civilight.pro.core.model.PageBlock.Section, it) },
                    app.civilight.pro.core.model.PageBlock(Ids.pageBlock(), app.civilight.pro.core.model.PageBlock.Paragraph, ""),
                )
            },
            time = if (kind == app.civilight.pro.core.model.Category.Event) time ?: app.civilight.pro.core.model.EventTime() else null,
            updatedAt = System.currentTimeMillis(),
        )
        if (readOnly) return p
        persist(pageOp(p.id)) { _pages.update { it + p } }
        touch()
        return p
    }

    /** 문서를 고친다. 고칠 수 없거나 없어진 문서면 false. 즐겨찾기 · 접기 · 잠금만 바꾼 것은 「고친 때」를 그대로 둔다. */
    fun updatePage(page: WikiPage): Boolean {
        // 메모는 제목을 따로 적지 않는다 — 첫 줄을 제목으로 맞춰 둔다(찾기 · 링크 · 카드 이름).
        val titled = if (page.kind == app.civilight.pro.core.model.Category.Note) page.copy(title = noteTitle(page.blocks)) else page
        val old = page(page.id) ?: return false
        // 즐겨찾기(고정) · 접기 · 잠금만 바꾼 것은 문서도 프로젝트도 「고친 때」를 건드리지 않는다(목록 순서가 뒤섞이지 않게).
        val quiet = asWritten(old) == asWritten(titled)
        val p = titled.copy(updatedAt = if (quiet) old.updatedAt else System.currentTimeMillis())
        // 이 순간 메모 저장소로 옮겨졌으면(잠금이 막 풀림) 아래 보통 길로 — 옮긴 뒤의 자리에 다시 적어 두면 잊힌다.
        if (inbox?.replace(p) == true) {
            persist(inboxOp(p.id)) { _pages.update { list -> list.map { if (it.id == p.id) p else it } } }
            return true
        }
        if (readOnly) return false
        persist(pageOp(p.id)) { _pages.update { list -> list.map { if (it.id == p.id) p else it } } }
        if (!quiet) touch()
        return true
    }

    /** 글이 아닌 것(즐겨찾기 · 접기 · 잠금 · 보낸 곳 · 고친 때)을 지운 모습. 둘이 같으면 글은 그대로다. */
    private fun asWritten(p: WikiPage): WikiPage =
        p.copy(favorite = false, locked = false, sentTo = null, updatedAt = 0, blocks = p.blocks.map { if (it.folded) it.copy(folded = false) else it })

    fun setPageArchived(id: String, archived: Boolean): Boolean = page(id)?.let { updatePage(it.copy(archived = archived)) } ?: false

    /** 이 분류의 템플릿 도움말: 섹션 제목 → 그 아래 빈 문단에 흐리게 보일 글. */
    fun templateHints(kind: String): Map<String, String> =
        withOldHeading(repo.templates[kind]?.sections?.filter { it.hint.isNotEmpty() }?.associate { it.heading to it.hint }.orEmpty())

    /**
     * 연표에서 같은 연도 안의 순서를 바꾼다. [ids] = 그 해 사건들의 새 순서(위에서부터).
     * 바뀐 문서만 쓴다.
     */
    fun reorderEvents(ids: List<String>): Boolean {
        if (readOnly) return false
        val now = System.currentTimeMillis()
        val changed = ids.mapIndexedNotNull { i, id -> page(id)?.takeIf { it.order != i }?.copy(order = i, updatedAt = now) }
        if (changed.isEmpty()) return true
        persist(changed.map { pageOp(it.id) }) { _pages.update { list -> list.map { p -> changed.firstOrNull { it.id == p.id } ?: p } } }
        return touch()
    }

    /**
     * 기본 분류 「사건」이 생기기 전 사용자가 만든 「사건」 분류: [move]면 그 문서들을 기본 「사건」으로 옮기고
     * 빈 사용자 분류는 지운다. 어느 쪽이든 다시 묻지 않게 표시한다.
     */
    fun resolveLegacyEvents(move: Boolean): Boolean {
        if (readOnly) return false
        val m = _meta.value ?: return false
        val legacy = app.civilight.pro.core.format.ProjectMigration.legacyEventCategory(m)
        if (move && legacy != null) {
            val now = System.currentTimeMillis()
            val moved = _pages.value.filter { it.kind == legacy.id }.map {
                it.copy(kind = app.civilight.pro.core.model.Category.Event, time = it.time ?: app.civilight.pro.core.model.EventTime(), updatedAt = now)
            }
            persist(moved.map { pageOp(it.id) }) { _pages.update { list -> list.map { p -> moved.firstOrNull { it.id == p.id } ?: p } } }
            return touch { it.copy(eventMergeAsked = true, categories = it.categories.filter { c -> c.id != legacy.id }) }
        } else {
            return touch(bumpUpdated = false) { it.copy(eventMergeAsked = true) }
        }
    }

    /**
     * 휴지통으로. 다른 문서의 관계 · 소속, 장의 화자, 노드 노트의 카드에서 이 문서를 빼고, 뺀 것도 항목에 담아 되살릴 때 다시 잇는다.
     * 프로젝트 관계도([map])의 카드는 「없는 문서」로 그 자리에 남는다. 빈 메모는 휴지통에 넣지 않는다([isBlankNote]).
     * 아직 메모 저장소로 옮기지 않은 메모([ProjectRepository.inbox])는 비었을 때만 지운다 — 휴지통에 적을 수 없는 동안이다.
     */
    fun deletePage(id: String): String? {
        val p = page(id) ?: return null
        val waiting = inbox?.contains(id) == true
        val note = p.kind == Category.Note
        val blank = note && isBlankPage(p)
        if (waiting && blank) {
            persist(inboxOp(id)) {
                inbox?.drop(id)
                _pages.update { it.filter { x -> x.id != id } }
            }
            return TrashItem.NOTHING
        }
        if (readOnly) return null
        val others = bin.links(projectId)
        val pages = _pages.value.filter { it.id != id }.mapNotNull { TrashPlace.cut(it, id, others) }
        val chapters = _chapters.value.mapNotNull { TrashPlace.cut(it, id, others) }
        val maps = _maps.value.values.mapNotNull { TrashPlace.cut(it, id, others) }
        val category = _meta.value?.categories?.firstOrNull { it.id == p.kind }
        val item = if (blank) null else TrashItem(
            Ids.trash(), if (note) TrashKind.Note else TrashKind.Page, p.title, category?.name.orEmpty(), bin.stamp(repo.now()), page = p, category = category,
            links = (pages + chapters + maps).fold(TrashLinks()) { all, c -> all + c.links },
        )
        if (item != null) putTrash(item)
        // 휴지통에 적지 못했으면 이 문서도, 이 문서를 가리키던 것도 파일에서 빼지 않는다.
        fun afterTrash(op: FileOp) = FileOp(op.key) { bin.settle(projectId, this) { it.id == item?.id }; op.run(this) }
        val ops = listOf(FileOp(pageKey(id)) { if (page(id) == null) deletePage(p) }) + pages.map { pageOp(it.rest.id) } +
            chapters.map { chapterOp(it.rest.id) } + maps.map { mapOp(it.rest.id) }
        persist(ops.map(::afterTrash) + if (waiting) listOf(inboxOp(id)) else emptyList()) {
            inbox?.drop(id)
            _pages.update { list -> list.filter { it.id != id }.map { TrashPlace.cut(it, id)?.rest ?: it } }
            if (chapters.isNotEmpty()) _chapters.update { list -> list.map { TrashPlace.cut(it, id)?.rest ?: it } }
            if (maps.isNotEmpty()) _maps.update { all -> all.mapValues { (_, m) -> TrashPlace.cut(m, id)?.rest ?: m } }
        }
        touch()
        return item?.id ?: TrashItem.NOTHING
    }

    // ── 원고 ────────────────────────────────────────────
    fun chapter(id: String): Chapter? = _chapters.value.firstOrNull { it.id == id }

    fun createChapter(title: String): Chapter {
        val now = System.currentTimeMillis()
        val idx = nextIndex()
        val c = Chapter(Ids.chapter(), title.trim().ifEmpty { "${idx + 1}장" }, updatedAt = now, index = idx)
        if (readOnly) return c
        openChapter(c)
        return c
    }

    private fun nextIndex(): Int = (_chapters.value.maxOfOrNull { it.index } ?: -1) + 1

    /** 빈 새 장 [c]를 맨 끝에 넣는다. 디스크에 읽을 것이 없으니 바로 쓸 수 있다. */
    private fun openChapter(c: Chapter) {
        synchronized(blockFlows) {
            blockFlows.getOrPut(c.id) { MutableStateFlow(emptyList()) }.value = emptyList()
            blockRead += c.id
            loadedFlow(c.id).value = true
        }
        persist(chapterOp(c.id), blocksOp(c.id)) { _chapters.update { it + c } }
        touch { it.copy(lastChapterId = c.id) }
    }

    fun updateChapter(chapter: Chapter): Boolean {
        if (readOnly || chapter(chapter.id) == null) return false
        val c = chapter.copy(updatedAt = System.currentTimeMillis())
        persist(chapterOp(c.id)) { _chapters.update { list -> list.map { if (it.id == c.id) c else it }.sortedBy { it.index } } }
        return touch()
    }

    fun renameChapter(id: String, title: String): Boolean = chapter(id)?.let { updateChapter(it.copy(title = title.trim().ifEmpty { it.title })) } ?: false

    fun setChapterArchived(id: String, archived: Boolean): Boolean = chapter(id)?.let { updateChapter(it.copy(archived = archived)) } ?: false

    /** 장 순서 바꾸기: [ids] 순서대로 index를 다시 매긴다. */
    fun reorderChapters(ids: List<String>): Boolean {
        if (readOnly) return false
        val byId = _chapters.value.associateBy { it.id }
        val next = ids.mapIndexedNotNull { i, id -> byId[id]?.copy(index = i) }
        val rest = _chapters.value.filter { it.id !in ids }.mapIndexed { i, c -> c.copy(index = next.size + i) }
        val all = next + rest
        persist(all.map { chapterOp(it.id) }) { _chapters.value = all }
        return touch()
    }

    /** 장과 그 안의 블록을 모두 휴지통으로. 빈 새 장(「N장」 그대로, 블록 없음)은 휴지통에 넣지 않는다. */
    fun deleteChapter(id: String): String? {
        val c = chapter(id) ?: return null
        if (readOnly) return null
        val (seen, read) = synchronized(blockFlows) { blockFlows[id]?.value.orEmpty() to (id in blockRead) }
        // 아직 읽지 않은 장이면 순서만 보고 정하고, 파일 일을 할 때 한 번 더 본다.
        val blank = seen.isEmpty() && (read || c.order.isEmpty()) && UNNAMED_CHAPTER.matches(c.title)
        val item = TrashItem(
            Ids.trash(), TrashKind.Chapter, c.title, "원고", bin.stamp(repo.now()), blocks = seen,
            chapter = c, last = _meta.value?.lastChapterId == id,
        )
        if (!blank) putTrash(item, whole = read)
        persist(FileOp(chapterKey(id)) {
            // 그 사이 되살렸으면 지우지 않는다.
            if (chapter(id) != null) return@FileOp
            // 여기서 다른 장으로 옮긴 블록이 그 장에 적히기 전에는 이 폴더에만 있다.
            val (away, arriving) = synchronized(moves) { moves.values.filter { it.home == id }.onEach { it.held = true } to moves.values.filter { it.to == id } }
            if (away.isNotEmpty()) throw java.io.IOException("옮긴 블록이 아직 받는 장에 적히지 않음: $id")
            val blocks = if (read) seen else readBlocks(c).let { disk -> disk + seen.filter { b -> disk.none { it.id == b.id } } }
            val lost = lostLines(id)
            if (blank && (blocks.isNotEmpty() || lost.isNotEmpty()) && bin.find(item.id) == null) putTrash(item)
            bin.amend(item.id, whole = true) { it.copy(blocks = blocks, lost = lost) }
            bin.settle(projectId, this) { it.id == item.id || it.spot?.chapterId == id }
            deleteChapter(id)
            land(arriving)
        }) {
            _chapters.update { it.filter { c -> c.id != id } }
            // 블록 흐름은 두고 간다 — 되살리면 그것을 보고 있던 화면이 그대로 이어진다.
            synchronized(blockFlows) { blockRead -= id }
        }
        touch { m -> m.copy(lastChapterId = m.lastChapterId.takeIf { it != id } ?: _chapters.value.firstOrNull { !it.archived }?.id) }
        return if (blank) TrashItem.NOTHING else item.id
    }

    private fun loadedFlow(chapterId: String) = synchronized(blockFlows) { blockLoaded.getOrPut(chapterId) { MutableStateFlow(false) } }

    /** 장의 블록. 처음 부를 때 디스크에서 읽는다. 다 읽었는지는 [blocksLoaded]. */
    fun blocks(chapterId: String): StateFlow<List<Block>> = blockFlow(chapterId).asStateFlow()

    private fun blockFlow(chapterId: String): MutableStateFlow<List<Block>> = synchronized(blockFlows) {
        blockFlows.getOrPut(chapterId) {
            scope.launch(Io) {
                runCatching { firstRead(chapterId) }
                loadedFlow(chapterId).value = true
                _unread.value = folder.unread
            }
            MutableStateFlow(emptyList())
        }
    }

    /**
     * [Io] 줄에서. 이 장의 블록을 아직 디스크와 합치지 않았으면 읽어서 합친다(읽기 전에 추가된 블록은 뒤에 — 덮어쓰지 않음).
     * 파일을 읽지 못하면 던진다 — 쓰기 앞에서도 불러, 읽지 못한 원고를 빈 목록으로 덮지 않게 한다.
     */
    private fun firstRead(chapterId: String) {
        if (synchronized(blockFlows) { chapterId in blockRead }) return
        val c = chapter(chapterId) ?: return
        val read = folder.readBlocks(c)
        synchronized(moves) {
            blockFlow(chapterId).update { cur ->
                // 읽기 전에 옮겨 온 블록이 파일에도 있으면(앞에서 옮기다 꺼진 것) 화면 값이 이긴다. 글이 다르면 둘 다 남긴다.
                val arrived = cur.filter { b -> moves[b.id]?.to == chapterId }.associateBy { it.id }
                val disk = read.mapNotNull { b -> val x = arrived[b.id]; if (x == null) b else if (b == x || b == moves[b.id]?.block) null else b.copy(id = Ids.block()) }
                val seen = disk.mapTo(HashSet()) { it.id }
                disk.toMutableList().apply {
                    for (b in cur) if (b.id !in seen) add(arrived[b.id]?.let { moves[b.id]?.at }?.coerceIn(0, size) ?: size, b)
                }
            }
        }
        synchronized(blockFlows) { blockRead += chapterId }
        settleTwins(chapterId)
        changed()
    }

    /**
     * [Io] 줄에서. 이 장의 블록이 다른 장에도 그대로 있으면(옮기는 도중에 꺼졌거나 웹과 끊김) 한 곳에만 남긴다([Twins]).
     * 글이 다르면 지우지 않고 하나에 새 id를 준다. 고칠 수 없는 동안에는 화면에서만 맞춘다.
     */
    private fun settleTwins(id: String) {
        val mine = blockFlow(id).value.mapNotNullTo(HashSet()) { b -> b.id.takeIf(Ids::isMade) }
        if (mine.isEmpty()) return
        for (other in _chapters.value) {
            if (other.id == id || other.order.none { it in mine }) continue
            // 차례에만 남고 원고에는 없는 것이 보통이다. 읽지 못하면 건드리지 않는다.
            if (runCatching { firstRead(other.id) }.isFailure) continue
            val here = blockFlow(id).value.associateBy { it.id }
            for (twin in blockFlow(other.id).value) {
                val b = here[twin.id]
                if (b == null || !Ids.isMade(b.id) || synchronized(moves) { b.id in moves }) continue
                val stays = Twins.stays(chapter(id) ?: return, chapter(other.id) ?: break, b.id)
                val leaves = if (stays.id == id) other.id else id
                val change = {
                    blockFlow(leaves).update { l -> if (b == twin) l.filter { it.id != b.id } else l.map { if (it.id == b.id) it.copy(id = Ids.block()) else it } }
                    _chapters.update { l -> l.map { if (it.id == leaves) ordered(it, it.updatedAt) else it } }
                }
                if (readOnly) change() else persist(blocksOp(leaves), chapterOp(leaves), change = change)
            }
        }
    }

    /**
     * 장의 블록을 디스크에서 다 읽었으면 true. 그 전에는 쓰지 않는다. 블록 파일이 없거나 비었어도, 읽지 못했어도 true가 된다
     * (읽지 못한 원고는 덮지 않는다 — 그 장의 저장이 실패로 남고 쓴 글은 화면에 있다).
     */
    fun blocksLoaded(chapterId: String): StateFlow<Boolean> {
        blockFlow(chapterId)
        return loadedFlow(chapterId).asStateFlow()
    }

    /**
     * [change]는 **그 순간의** 목록에 한다 — 뒤에서 첫 읽기가 끼어들어도 읽어 온 블록을 덮지 않게 목록을 통째로 넘기지 않는다.
     * 디스크에도 쓰는 순간의 목록을 쓴다(첫 읽기와 합쳐진 뒤의 값).
     */
    private fun writeBlocks(chapterId: String, change: (List<Block>) -> List<Block>): Boolean {
        if (readOnly || chapter(chapterId) == null) return false
        val now = System.currentTimeMillis()
        persist(blocksOp(chapterId), chapterOp(chapterId)) {
            blockFlow(chapterId).update(change)
            _chapters.update { list -> list.map { if (it.id == chapterId) ordered(it, now) else it } }
        }
        return touch { it.copy(lastChapterId = chapterId) }
    }

    /** 순서를 지금 블록 목록에서 다시 센 장. 아직 디스크의 블록과 합치지 않았으면 원래 순서를 지키고 뒤에 붙인다(원고 파일을 못 읽은 채 순서만 잃지 않게). */
    private fun ordered(c: Chapter, at: Long): Chapter {
        val ids = blockFlow(c.id).value.map { it.id }
        val read = synchronized(blockFlows) { c.id in blockRead }
        return c.copy(order = if (read) ids else (c.order + ids).distinct(), updatedAt = at)
    }

    private fun hasBlock(chapterId: String, blockId: String) = blockFlow(chapterId).value.any { it.id == blockId }

    /** 끝에 블록 추가. 대사면 화자를 이 장의 화자 목록 앞에 둔다. */
    fun addBlock(chapterId: String, type: BlockType, text: String, speaker: String? = null, afterId: String? = null): Block {
        val b = Block(Ids.block(), type, if (type == BlockType.Dialogue) speaker else null, text, System.currentTimeMillis())
        val added = writeBlocks(chapterId) { list ->
            val idx = afterId?.let { id -> list.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.plus(1) } ?: list.size
            list.toMutableList().apply { add(idx, b) }
        }
        if (!added) return b
        if (speaker != null && type == BlockType.Dialogue) chapter(chapterId)?.let { c ->
            if (c.speakers.firstOrNull() != speaker) {
                val updated = c.copy(speakers = listOf(speaker) + c.speakers.filter { it != speaker })
                persist(chapterOp(c.id)) { _chapters.update { l -> l.map { if (it.id == c.id) updated else it } } }
            }
        }
        return b
    }

    /** 블록을 고친다. 고칠 수 없거나 없어진 블록이면 false — 화면은 쓰던 글을 그대로 둔다. */
    fun updateBlock(chapterId: String, block: Block): Boolean {
        // 대사가 아니게 되어도 화자를 지우지 않는다 — 다시 대사로 바꾸면 제 화자로 돌아온다. 화자를 셀 때는 종류를 함께 볼 것.
        val b = block
        if (!hasBlock(chapterId, b.id) || !writeBlocks(chapterId) { list -> list.map { if (it.id == b.id) b else it } }) return false
        val sp = b.speaker
        if (b.type == BlockType.Dialogue && sp != null) chapter(chapterId)?.let { c ->
            if (sp !in c.speakers) {
                val updated = c.copy(speakers = c.speakers + sp)
                persist(chapterOp(c.id)) { _chapters.update { l -> l.map { if (it.id == c.id) updated else it } } }
            }
        }
        return true
    }

    /** 블록을 id 그대로 [index] 자리에 넣는다(지우기 되돌리기 등). 같은 id가 있으면 바꾼다. */
    fun insertBlock(chapterId: String, block: Block, index: Int): Boolean = writeBlocks(chapterId) { list ->
        list.filterTo(ArrayList()) { it.id != block.id }.apply { add(index.coerceIn(0, size), block) }
    }

    /** 막 넣은 블록을 도로 거둔다. 휴지통에 남기지 않으므로, 글은 부른 쪽이 쥐고 있을 때만. */
    fun takeBlock(chapterId: String, blockId: String): Boolean =
        hasBlock(chapterId, blockId) && writeBlocks(chapterId) { list -> list.filter { it.id != blockId } }

    /** 블록을 휴지통으로. 없는 블록이면 아무것도 바꾸지 않고 null. */
    fun deleteBlock(chapterId: String, blockId: String): String? {
        val c = chapter(chapterId) ?: return null
        val list = blockFlow(chapterId).value
        val b = list.firstOrNull { it.id == blockId }
        if (b == null || readOnly) return null
        val item = if (b.text.isBlank()) null else TrashItem(
            Ids.trash(), TrashKind.Block, plainText(b.text).replace(Regex("\\s+"), " ").trim().take(TITLE_MAX), c.title, bin.stamp(repo.now()), blocks = listOf(b),
            spot = spotOf(c, list, blockId),
        )
        if (item != null) putTrash(item)
        if (!writeBlocks(chapterId) { l -> l.filter { it.id != blockId } }) {
            item?.let { bin.forget(it.id) }
            return null
        }
        return item?.id ?: TrashItem.NOTHING
    }

    /** 장 [c]에서 이 블록의 자리. 휴지통에 있는 이웃까지 센다. */
    private fun spotOf(c: Chapter, list: List<Block>, blockId: String) = TrashPlace.spot(
        c, list.map { it.id }, blockId,
        trashed = bin.of(projectId).filter { it.spot?.chapterId == c.id }.sortedByDescending { it.entry.deletedAt }.map { it.target to it.spot!! },
    )

    /** 한 장 안에서 자리를 옮긴다. 다른 장으로는 [moveBlockTo]. */
    fun moveBlock(chapterId: String, blockId: String, toIndex: Int): Boolean =
        hasBlock(chapterId, blockId) && writeBlocks(chapterId) { list ->
            val b = list.firstOrNull { it.id == blockId } ?: return@writeBlocks list
            list.filterTo(ArrayList()) { it.id != blockId }.apply { add(toIndex.coerceIn(0, size), b) }
        }

    /**
     * 블록 하나를 다른 장으로 옮긴다. [index] = 받는 장에서의 자리(null = 맨 끝). 아직 열어 본 적 없는 장이어도 된다.
     *
     * 파일에는 받는 장부터 적고, 적힌 뒤에만 앞 장에서 뺀다. 도중에 꺼지거나 받는 장에 적지 못하면 두 곳에 있을지언정 사라지지 않고,
     * 다음에 읽을 때 한 곳으로 맞춘다([settleTwins]). 웹에서도 같은 차례로 파일이 간다.
     * 대사면 받는 장의 화자 목록 끝에 화자를 더한다. 「이어 쓰기」가 여는 장은 바꾸지 않는다 — 옮겼을 뿐 그 장을 쓴 것이 아니다.
     * 그 블록을 편집 중이면 화면이 먼저 편집을 끝낸다. 쓰던 글이 「이 블록 아래」를 가리키던 것과 보던 자리는 앞뒤 블록으로 옮겨진다.
     */
    fun moveBlockTo(from: String, blockId: String, to: String, index: Int? = null): BlockMove {
        if (readOnly) return BlockMove.Locked
        if (from == to) return BlockMove.SameChapter
        val a = chapter(from) ?: return BlockMove.Missing
        val b = chapter(to) ?: return BlockMove.Missing
        val list = blockFlow(from).value
        val at = list.indexOfFirst { it.id == blockId }
        if (at < 0) return BlockMove.Missing
        val block = list[at]
        val spot = spotOf(a, list, blockId)
        val voice = block.speaker?.takeIf { block.type == BlockType.Dialogue && it !in b.speakers }
        // 받는 장에 같은 id의 다른 글이 있으면(손으로 만든 파일) 새 id로.
        val moved = if (hasBlock(to, blockId)) block.copy(id = Ids.block()) else block
        val now = System.currentTimeMillis()
        persist(blocksOp(to), chapterOp(to), blocksOp(from), chapterOp(from)) {
            synchronized(moves) {
                blockFlow(to).update { l -> l.toMutableList().apply { add(index?.coerceIn(0, size) ?: size, moved) } }
                // 앞서 옮긴 것이 아직 적히지 않았으면 파일에는 맨 처음 장에 있다. 그 장으로 돌아가면 옮긴 적이 없는 것이다.
                val old = moves.remove(blockId)
                if (old?.home != to) moves[moved.id] = Moving(moved.id, old?.block ?: block, old?.spot ?: spot, to, index).also { it.held = old?.held == true }
                blockFlow(from).update { l -> l.filter { it.id != blockId } }
            }
            _chapters.update { l ->
                l.map { c ->
                    when (c.id) {
                        // 앞 장의 파일에 남아 있을 옛 때보다 늘 나중이다(방금 고쳤거나 시계가 뒤로 가도): 양쪽 차례에 다 남으면 나중에 고친 장의 것이 산다([Twins.stays]).
                        to -> ordered(c, maxOf(now, a.updatedAt + 1)).let { if (voice != null) it.copy(speakers = it.speakers + voice) else it }
                        from -> ordered(c, now)
                        else -> c
                    }
                }
            }
        }
        touch()
        repo.onBlockMoved(from, blockId, list.getOrNull(at - 1)?.id, list.getOrNull(at + 1)?.id)
        return BlockMove.Moved(moved.id, to, spot, voice)
    }

    /** 옮긴 것을 되돌린다: 있던 장의 있던 자리로. 그 사이 앞뒤가 바뀌었어도 남은 이웃을 보고 찾고, 옮긴 뒤에 고친 글은 고친 대로 온다. */
    fun moveBack(moved: BlockMove.Moved): BlockMove {
        val back = moveBlockTo(moved.to, moved.blockId, moved.from, TrashPlace.place(blockFlow(moved.from).value.map { it.id }, moved.spot))
        // 그 블록 때문에 들어온 화자는 그 장에 다른 대사가 없으면 함께 나간다.
        if (back is BlockMove.Moved && moved.voice != null && blockFlow(moved.to).value.none { it.speaker == moved.voice }) {
            persist(chapterOp(moved.to)) { _chapters.update { l -> l.map { if (it.id == moved.to) it.copy(speakers = it.speakers - moved.voice) else it } } }
        }
        return back
    }

    // ── 노드 맵 ─────────────────────────────────────────
    fun updateMap(map: NodeMap): Boolean {
        if (readOnly) return false
        persist(mapOp(map.id)) {
            if (map.id == Layout.MAIN_MAP) {
                _map.value = map
            } else {
                // 노드 노트: 고친 때를 사이드카에(조사 노트 목록 정렬).
                val m = map.copy(sidecar = map.sidecar.copy(updatedAt = System.currentTimeMillis()))
                _maps.update { it + (m.id to m) }
            }
        }
        return touch()
    }

    /** 이름 붙은 노드 맵 하나(조사 노트의 노드 노트). [main]은 [map]. */
    fun namedMap(id: String): NodeMap? = _maps.value[id]

    /** 새 노드 노트(빈 캔버스). */
    fun createMap(title: String): NodeMap {
        val m = NodeMap(Ids.map(), app.civilight.pro.core.model.CanvasDoc(), app.civilight.pro.core.model.MapSidecar(title = title.trim(), updatedAt = System.currentTimeMillis()))
        if (readOnly) return m
        persist(mapOp(m.id)) { _maps.update { it + (m.id to m) } }
        touch()
        return m
    }

    /** 노드 노트 이름 · 고정(고친 때는 바꾸지 않는다 — 고정만으로 순서가 뒤섞이지 않게). */
    fun setMapMeta(id: String, title: String? = null, pinned: Boolean? = null): Boolean {
        if (readOnly) return false
        val m = _maps.value[id] ?: return false
        val next = m.copy(sidecar = m.sidecar.copy(title = title?.trim() ?: m.sidecar.title, pinned = pinned ?: m.sidecar.pinned))
        persist(mapOp(id)) { _maps.update { it + (id to next) } }
        return touch(bumpUpdated = false)
    }

    /** 노드 노트를 휴지통으로. 카드로 올린 메모는 그대로다. 이름도 카드도 없는 것은 휴지통에 넣지 않는다. */
    fun deleteMap(id: String): String? {
        val m = _maps.value[id]
        if (readOnly || id == Layout.MAIN_MAP || m == null) return null
        val title = m.sidecar.title.orEmpty().trim()
        val item = if (title.isEmpty() && m.canvas.nodes.isEmpty()) null
        else TrashItem(Ids.trash(), TrashKind.Map, title.ifEmpty { "제목 없는 관계도" }, "관계도", bin.stamp(repo.now()), map = m)
        if (item != null) putTrash(item)
        persist(FileOp(mapKey(id)) {
            if (_maps.value[id] != null) return@FileOp
            bin.settle(projectId, this) { it.id == item?.id }
            deleteMap(id)
        }) { _maps.update { it - id } }
        touch()
        return item?.id ?: TrashItem.NOTHING
    }

    // ── 휴지통 ───────────────────────────────────────────
    private fun putTrash(item: TrashItem, whole: Boolean = true) = bin.put(projectId, repo.trashTitle(projectId, _meta.value), item, whole)

    /** 고친 휴지통 항목을 다시 적는다. */
    private fun trashOp(id: String) = FileOp(Layout.trash(id)) { bin.settle(projectId, this) { it.id == id } }

    /** 되살린 글([after] = 그 쓰기들의 열쇠)이 모두 적힌 뒤에만 휴지통 파일을 지운다. 그 전에 앱이 꺼지면 휴지통에 그대로 있다. */
    private fun leaveTrashOp(id: String, after: List<String>) = FileOp(Layout.trash(id)) {
        if (synchronized(waiting) { after.any { it in failed } }) throw java.io.IOException("되살린 글이 아직 저장되지 않음: $id")
        deleteTrash(id)
        bin.left(id)
    }

    /** [ops]로 되살린 글을 쓰고, 다 되면 휴지통 파일을 지운다. */
    private fun bringBack(item: TrashItem, ops: List<FileOp>, change: () -> Unit) {
        bin.leave(item.id)
        persist(ops + leaveTrashOp(item.id, ops.map { it.key }), change)
    }

    /** [Io] 줄에서. 되살리면 어디로 가는지. */
    internal fun restorePlan(item: TrashItem): RestorePlan {
        val spot = item.spot ?: return RestorePlan.Original(item.place)
        val c = chapter(spot.chapterId)
            ?: return bin.ofTarget(projectId, spot.chapterId)?.let { RestorePlan.WithParent(it.entry.title) } ?: RestorePlan.NewParent
        firstRead(c.id)
        return if (TrashPlace.place(blockFlow(c.id).value.map { it.id }, spot) != null) RestorePlan.Original(c.title) else RestorePlan.AppendTo(c.title)
    }

    /** [Io] 줄에서. 휴지통에서 되살린다. 되살릴 수 없으면 휴지통에 둔 채 null. */
    internal fun restore(item: TrashItem): RestoreTarget? = when {
        readOnly || !item.restorable -> null
        item.kind == TrashKind.Block -> restoreBlock(item)
        item.kind == TrashKind.Chapter -> RestoreTarget(projectId, chapterId = restoreChapter(item))
        item.kind == TrashKind.Map -> restoreMap(item)
        else -> restorePage(item)
    }

    private fun restoreBlock(item: TrashItem): RestoreTarget? {
        val spot = item.spot ?: return null
        var chapterId = spot.chapterId
        if (chapter(chapterId) == null) {
            val parent = bin.ofTarget(projectId, chapterId)?.let { bin.read(it.entry.id, folder) }
            chapterId = if (parent != null) restoreChapter(parent) else {
                val id = freeChapterId(chapterId)
                openChapter(Chapter(id, spot.chapterTitle, updatedAt = repo.now(), index = nextIndex()))
                moveSpots(chapterId, id, except = item.id)
                id
            }
        }
        // 원고 파일을 읽지 못하면 던진다 — 자리를 모르는 채 붙이지 않는다.
        firstRead(chapterId)
        val old = item.blocks.single()
        val b = if (hasBlock(chapterId, old.id)) old.copy(id = Ids.block()) else old
        val done = writeBlocks(chapterId) { list ->
            list.toMutableList().apply { add(TrashPlace.place(list.map { it.id }, spot) ?: size, b) }
        }
        if (!done) return null
        bin.leave(item.id)
        persist(leaveTrashOp(item.id, listOf(Layout.blocks(chapterId), Layout.chapter(chapterId), chapterKey(chapterId))))
        return RestoreTarget(projectId, chapterId = chapterId, blockId = b.id)
    }

    /**
     * [Io] 줄에서. 이 id로 장을 다시 만들어도 되면 그대로, 아니면 새 id. 목록에 없어도 디스크에 원고가 남아 있을 수 있다
     * (장 정보만 깨져 읽지 못한 장, 웹이 다시 쓴 것) — 그 위에 쓰지 않는다. 지우기가 아직 끝나지 않은 우리 파일은 괜찮다.
     */
    private fun freeChapterId(id: String): String =
        if (chapter(id) == null && (unsavedUnder(chapterKey(id)) || !folder.hasChapterFiles(id))) id else Ids.chapter()

    /** 장이 새 id로 돌아왔으면 그 장에서 지운 다른 블록도 새 장을 가리키게 한다 — 되살릴 때마다 장이 하나씩 생기지 않게. */
    private fun moveSpots(from: String, to: String, except: String) {
        if (from == to) return
        for (k in bin.of(projectId).filter { it.entry.id != except && it.spot?.chapterId == from }) {
            val other = bin.read(k.entry.id, folder) ?: continue
            bin.put(projectId, k.entry.projectTitle, other.copy(spot = other.spot?.copy(chapterId = to)), whole = bin.isWhole(other.id))
            persist(trashOp(other.id))
        }
    }

    /** 되살린 장의 id를 돌려준다(같은 id가 이미 있거나, 그 id의 읽지 못한 원고가 남아 있으면 새 id). */
    private fun restoreChapter(item: TrashItem): String {
        val old = item.chapter!!
        val c = old.copy(id = freeChapterId(old.id))
        val whole = bin.isWhole(item.id)
        val moved = TrashPlace.insert(_chapters.value, c).filter { n -> chapter(n.id)?.let { it.index != n.index } == true }
        synchronized(blockFlows) {
            blockFlows.getOrPut(c.id) { MutableStateFlow(emptyList()) }.value = item.blocks
            // 원고를 다 담기 전에 되살렸으면 원고는 아직 디스크에 있다 — 쓰기 전에 읽어서 합친다.
            if (whole) blockRead += c.id
            loadedFlow(c.id).value = true
        }
        val op = FileOp(chapterKey(c.id)) {
            val now = chapter(c.id) ?: return@FileOp
            firstRead(c.id)
            restoreLostLines(c.id, item.lost)
            val sheet = sheet(c.id)
            writeChapter(now.copy(order = sheet.blocks.map { it.id }))
            writeBlocks(c.id, sheet.blocks)
            land(sheet.arriving)
        }
        bringBack(item, listOf(op) + moved.map { chapterOp(it.id) }) { _chapters.update { TrashPlace.insert(it, c) } }
        if (chapter(old.id) == null) moveSpots(old.id, c.id, except = item.id)
        touch { if (item.last) it.copy(lastChapterId = c.id) else it }
        return c.id
    }

    private fun restorePage(item: TrashItem): RestoreTarget {
        val old = item.page!!
        val again = page(old.id) != null
        val p = if (again) old.copy(id = if (old.kind == Category.Note) Ids.note() else Ids.page()) else old
        // 같은 id의 문서가 이미 있으면 관계는 그쪽 것이다.
        val links = if (again) TrashLinks() else item.links ?: TrashLinks()
        val rewritten = LinkedHashSet<String>()
        /** 그 문서 · 장 · 맵도 휴지통에 있으면 그쪽 내용에 이어 두어, 되살아날 때 함께 돌아오게 한다. */
        fun inTrash(target: String, edit: (TrashItem) -> TrashItem) {
            val other = bin.ofTarget(projectId, target)?.let { bin.read(it.entry.id, folder) } ?: return
            val next = edit(other)
            if (next == other) return
            bin.put(projectId, repo.trashTitle(projectId, _meta.value), next, whole = bin.isWhole(other.id))
            rewritten += other.id
        }
        val from = (links.members + links.relations.map { it.from }).distinct()
        val heard = links.speakers.map { it.chapterId }
        val boards = links.cards.map { it.mapId }.distinct()
        val others = bin.links(projectId, except = item.id)
        from.filter { page(it) == null }.forEach { id -> inTrash(id) { o -> o.copy(page = o.page?.let { TrashPlace.join(it, p.id, links, others) }) } }
        heard.filter { chapter(it) == null }.forEach { id -> inTrash(id) { o -> o.copy(chapter = o.chapter?.let { TrashPlace.join(it, p.id, links, others) }) } }
        for (id in boards) {
            var homeless = _maps.value[id]?.let { TrashPlace.join(it, links, others).homeless }.orEmpty()
            if (id !in _maps.value) inTrash(id) { o -> o.copy(map = o.map?.let { m -> TrashPlace.join(m, links, others).also { homeless = it.homeless }.rest }) }
            // 다른 끝의 카드도 휴지통에 있으면 그 문서가 되살아날 때 선을 잇는다.
            for (e in homeless) {
                val holder = bin.of(projectId).firstOrNull { k ->
                    k.entry.id != item.id && k.links?.cards.orEmpty().any { c -> c.mapId == id && c.nodes.any { it.node.id == e.edge.fromNode || it.node.id == e.edge.toNode } }
                } ?: continue
                inTrash(holder.target) { o -> o.copy(links = o.links?.let { l -> l.copy(cards = l.cards.map { if (it.mapId == id) it.copy(edges = it.edges + e) else it }) }) }
            }
        }
        val ops = listOf(pageOp(p.id)) + from.filter { page(it) != null }.map(::pageOp) + heard.filter { chapter(it) != null }.map(::chapterOp) +
            boards.filter { it in _maps.value }.map(::mapOp) + rewritten.map(::trashOp)
        bringBack(item, ops) {
            _pages.update { list -> list.map { TrashPlace.join(it, p.id, links, others) } + p }
            if (heard.isNotEmpty()) _chapters.update { list -> list.map { TrashPlace.join(it, p.id, links, others) } }
            if (boards.isNotEmpty()) _maps.update { all -> all.mapValues { (_, m) -> TrashPlace.join(m, links, others).rest } }
        }
        touch { m -> item.category?.takeIf { c -> c.id == p.kind && m.categories.none { it.id == c.id } }?.let { m.copy(categories = m.categories + it) } ?: m }
        return RestoreTarget(projectId, pageId = p.id)
    }

    private fun restoreMap(item: TrashItem): RestoreTarget {
        val old = item.map!!
        val m = if (_maps.value[old.id] == null) old else old.copy(id = Ids.map())
        bringBack(item, listOf(mapOp(m.id))) { _maps.update { it + (m.id to m) } }
        touch()
        return RestoreTarget(projectId, mapId = m.id)
    }

    // ── 조사 노트의 메모 ──────────────────────────────────
    /**
     * 새 메모: 제목 칸 없이 첫 줄(첫 블록)이 제목. [first] = 첫 줄 글, [rest] = 그 아래 블록(받은 링크 · 사진 등).
     * 맨 끝에 빈 문단을 하나 두어 바로 이어 쓸 수 있게 한다.
     * 웹에서 고치는 중이거나 메모 저장소를 읽지 못했으면 기기에만 있는 자리에 바로 적고([ProjectRepository.inbox]), 풀리면 옮긴다.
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
        if (readOnly) {
            if (inbox != null) saveToInbox(p)
            return p
        }
        persist(pageOp(p.id)) { _pages.update { it + p } }
        touch()
        return p
    }

    private fun inboxOp(id: String) = FileOp("$INBOX$id") { inbox?.save(id) }

    /** 「연결이 끝나면 저장」 자리에 적는다. 목록에는 바로 보인다. */
    private fun saveToInbox(p: WikiPage) {
        persist(inboxOp(p.id)) {
            inbox?.put(p)
            _pages.update { list -> if (list.any { it.id == p.id }) list.map { if (it.id == p.id) p else it } else list + p }
        }
    }

    /** 메모가 비었는지(글 · 그림 · 링크가 하나도 없음). 비운 채 나가면 남기지 않는다. */
    fun isBlankNote(id: String): Boolean = page(id)?.let(::isBlankPage) ?: false

    /** 다른 저장소의 그림 파일을 이 프로젝트 `media/`에 같은 이름으로 복사(이미 있으면 그대로). */
    internal fun importMedia(path: String, src: java.io.File) {
        if (readOnly || !MediaFiles.isSafePath(path) || !src.isFile) return
        val f = java.io.File(folder.root, path)
        if (!f.isFile || f.length() != src.length()) MediaFiles.atomicWrite(f, src.readBytes())
    }

    // ── 찾기 · 백링크 · 셈 ─────────────────────────────────
    /**
     * 찾은 것 하나.
     * 둘째 줄은 [reason]을 그대로 보이면 된다. 맞은 글자의 자리는 [SearchText.ranges]로 찾는다.
     */
    data class SearchHit(
        val kind: Kind,
        val id: String,
        /** 페이지 제목. 장과 블록은 화면에 보일 장 이름(「2장 · 젖은 발자국」). */
        val title: String,
        /** 맞은 둘레의 글(한 줄). 제목이 맞은 페이지는 한 줄 설명, 제목이 맞은 장은 빈 글. */
        val snippet: String,
        val chapterId: String? = null,
        val matched: Match = Match.Title,
        /** 둘째 줄: 제목이면 종류 이름(「세력」), 속성이면 「소속: 등불조합」, 태그 · 각주도 같은 꼴, 본문이면 맞은 둘레의 글, 블록이면 「2장 · 무진」. 장이면 빈 글. */
        val reason: String = "",
        /** 대사면 화자의 이름. */
        val speaker: String? = null,
        /** 마지막으로 고친 때(블록이면 그 장의). */
        val updatedAt: Long = 0,
        /**
         * 맞은 정도: 0 제목 그대로 · 1 제목 앞부분 · 2 제목 안 · 3 그 밖, 치는 중인 말로 맞았으면 거기에 [SearchText.PART]를 더한 것.
         * 여러 프로젝트의 것을 섞어 보일 때 이 차례로. 제목에서 맞았는지는 이 수가 아니라 [matched]로 본다.
         */
        val rank: Int = SearchText.ELSEWHERE,
        /** 얼굴을 그릴 페이지: 페이지면 그 페이지, 대사면 화자. */
        val page: WikiPage? = null,
        /** [page]가 인물이면 그 프로젝트의 인물 가운데 만든 차례(0부터, 정한 색이 없을 때의 색). 아니면 -1. */
        val nth: Int = -1,
    ) {
        enum class Kind { Page, Chapter, Block }
        /** 어디에서 맞았는지. */
        enum class Match { Title, Body, Property, Tag, Footnote }
    }

    private val snapshot get() = ProjectText(_meta.value?.categories.orEmpty(), _pages.value, _chapters.value) { blockFlow(it.id).value }

    /** 지금 화면 값 그대로의 글. [needed] 장만 읽어 온다 — 한 장씩이라 사이사이에 저장이 끼어들 수 있다. */
    internal suspend fun text(needed: (ProjectText) -> List<Chapter> = { it.live }): ProjectText {
        awaitLoaded()
        for (c in needed(snapshot)) blocksLoaded(c.id).first { it }
        return snapshot
    }

    /**
     * 제목 · 본문 · 속성 · 태그 · 각주와 원고에서 찾는다. 띄어쓰기와 대소문자가 달라도, 링크로 된 글자도 찾는다. 보관한 것은 뺀다.
     * 제목이 맞은 것이 먼저다([SearchHit.rank]). [limit] = 페이지와 원고 각각의 최대 수. 글자마다 불러도 되고, 취소하면 바로 멈춘다.
     */
    suspend fun search(query: String, limit: Int = 50): List<SearchHit> {
        val key = SearchText.key(query)
        if (key.isEmpty()) return emptyList()
        val all = text()
        return withContext(Dispatchers.Default) { searchIn(all, key, limit) { ensureActive() } }
    }

    /** 이 페이지를 가리키는 페이지(관계 · 소속 · 속성 · 본문 · 각주)와 이 페이지가 나오는 장. */
    suspend fun backlinks(pageId: String): Backlinks {
        val all = text()
        return withContext(Dispatchers.Default) { backlinksOf(all, pageId) { ensureActive() } }
    }

    /**
     * 장 id → 글자 수 등. 아직 세지 않은 장은 없다. 처음 부를 때부터 세기 시작하고(이미 읽은 장부터, 나머지는 뒤에서 읽어 가며)
     * 그 뒤로는 바뀐 장만 다시 센다. 보관한 장도 센다.
     */
    val chapterStats: StateFlow<Map<String, ChapterStats>>
        get() {
            val first = synchronized(blockFlows) { !counting.also { counting = true } }
            if (first) scope.launch(Dispatchers.Default) { keepCounting() }
            return statsFlow
        }

    private suspend fun keepCounting() {
        /** 마지막으로 센 목록과, 셀 때 찾아본 페이지 이름(id → 이름). */
        class Counted(val list: List<Block>, val names: Map<String, String?>)
        awaitLoaded()
        val counted = HashMap<String, Counted>()
        _changes.collect {
            val titles = _pages.value.associate { p -> p.id to p.title }
            val now = _chapters.value
            if (_stats.value.size != now.size || now.any { it.id !in _stats.value }) {
                val ids = now.mapTo(HashSet()) { it.id }
                counted.keys.retainAll(ids)
                _stats.update { all -> all.filterKeys { it in ids } }
            }
            val (ready, rest) = now.partition { loadedFlow(it.id).value }
            for (c in ready + rest) {
                blocksLoaded(c.id).first { it }
                val list = blockFlow(c.id).value
                // 링크는 보이는 이름으로 세므로, 그 장에 나오는 페이지의 이름이 바뀌었을 때도 다시 센다.
                if (counted[c.id]?.let { old -> old.list === list && old.names.all { (id, name) -> titles[id] == name } } == true) continue
                val names = HashMap<String, String?>()
                val stats = statsOf(list) { text -> WikiText.plain(text) { id -> titles[id].also { names[id] = it } } }
                counted[c.id] = Counted(list, names)
                _stats.update { it + (c.id to stats) }
            }
        }
    }

    // ── 그림(표지 · 프로필) ─────────────────────────────
    /**
     * 자르고 다듬어 굳힌 그림(WEBP 바이트)을 프로젝트의 `media/<sha256>.webp`로 저장하고 상대 경로를 돌려준다.
     * - WEBP(손실, 품질 85). 긴 변은 [maxEdge]px로 줄인다(기본 1024).
     * - 같은 그림이면 같은 이름이라 한 번만 저장된다.
     * - 파일을 다 쓴 뒤에 돌아온다(바로 [imageFile]로 읽을 수 있다).
     * - 읽기 전용 프로젝트에는 쓰지 않는다([java.io.IOException]). 메모 저장소는 그동안 기기에만 있는 자리에 둔다([createNote]).
     * - 쓰지 않게 된 옛 그림은 아직 지우지 않는다(정리 기능 없음).
     */
    suspend fun saveImageBytes(bytes: ByteArray): String {
        if (readOnly && inbox == null) throw java.io.IOException("읽기 전용 · 그림 추가 안 됨")
        val rel = "${MediaFiles.DIR}/${MediaFiles.sha256(bytes)}.webp"
        withContext(Io) {
            val f = if (readOnly && inbox != null) inbox.media(rel) else java.io.File(folder.root, rel)
            if (!f.isFile || f.length() != bytes.size.toLong()) MediaFiles.atomicWrite(f, bytes)
        }
        return rel
    }

    /** 본문 글에서 기호를 뺀 것(찾기 · 미리보기). id 링크는 그 문서의 지금 제목으로. */
    fun plainText(text: String): String = WikiText.plain(text) { id -> page(id)?.title }

    /**
     * 그림을 더는 아무도 쓰지 않으면 지운다(위키 이미지 블록을 지울 때, 휴지통에서 영구 삭제할 때).
     * 표지 · 프로필 · 다른 이미지 블록 · 휴지통 어디에서도 쓰지 않을 때만. 같은 그림은 이름(sha256)이 같아 여러 곳이 함께 쓸 수 있다.
     */
    fun deleteImageIfUnused(path: String) {
        if (readOnly || !MediaFiles.isSafePath(path) || usesImage(path)) return
        // 차례를 기다리는 사이에 되살아났을 수 있어 지우기 바로 앞에서 한 번 더 본다. 읽지 못한 문서가 쓰는지는 원문에서 찾는다.
        // 저장하지 못한 것이 남아 있으면 디스크의 옛 문서가 아직 그 그림을 쓴다 — 지우지 않는다.
        persist(FileOp(path) { if (synchronized(waiting) { failed.isEmpty() } && !usesImage(path) && !unreadMentions(path)) java.io.File(root, path).delete() })
    }

    private fun usesImage(path: String): Boolean = usesImage(path, _meta.value, _pages.value) || bin.usesImage(projectId, path)

    /** 그림 경로 → 파일. 경로가 `media/` 아래의 안전한 이름이 아니거나 파일이 없으면 null. */
    fun imageFile(path: String): java.io.File? {
        if (!MediaFiles.isSafePath(path)) return null
        return java.io.File(folder.root, path).takeIf { it.isFile } ?: inbox?.media(path)?.takeIf { it.isFile }
    }

    suspend fun awaitLoaded() {
        while (!_loaded.value) kotlinx.coroutines.delay(10)
    }

    private companion object {
        /** 기기에만 두는 메모의 열쇠 앞부분([Inbox]). */
        const val INBOX = "inbox/"
        /** 휴지통 목록에 보일 블록 글의 길이. */
        const val TITLE_MAX = 80
        /** 이름을 짓지 않은 새 장([createChapter] · [ProjectRepository.create]). */
        val UNNAMED_CHAPTER = Regex("\\d+장")
    }
}

/** 표지 · 프로필 · 이미지 블록 가운데 이 그림을 쓰는 곳이 있는지. */
internal fun usesImage(path: String, meta: ProjectMeta?, pages: List<WikiPage>): Boolean =
    meta?.cover?.image == path || meta?.cover?.shelf == path || pages.any { p ->
        p.portrait?.image == path || p.portrait?.shelf == path || p.blocks.any { it.image == path }
    }

/** 사건의 첫 제목이 「개요」이던 때 만든 페이지에도 「소개」의 도움말을 그대로 보인다. */
internal fun withOldHeading(hints: Map<String, String>): Map<String, String> = hints["소개"]?.let { mapOf("개요" to it) + hints } ?: hints

/** 글 · 그림 · 링크 · 색 · 각주가 하나도 없는 문서(비운 메모). */
internal fun isBlankPage(p: WikiPage): Boolean = p.footnotes.all { it.body.isBlank() } && p.blocks.all(::isEmptyBlock)

/** 글 · 그림 · 링크 · 색 · 이름이 하나도 없는 블록(색상 시안지는 글이 없어도 색 · 이름이 있으면 빈 블록이 아님). */
internal fun isEmptyBlock(b: app.civilight.pro.core.model.PageBlock): Boolean =
    b.text.isBlank() && b.image == null && b.target == null && b.color == null && b.title.isNullOrBlank()

/** 메모 제목 = 첫 블록 글의 첫 줄(기호를 뺀 것). 비어 있으면 「제목 없는 메모」. */
fun noteTitle(blocks: List<app.civilight.pro.core.model.PageBlock>): String {
    val first = blocks.firstOrNull { it.text.isNotBlank() || it.target != null } ?: return NOTE_UNTITLED
    val line = if (first.type == app.civilight.pro.core.model.PageBlock.Link) first.text.ifBlank { first.target.orEmpty() }
    else WikiText.plain(first.text).lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
    return line.trim().take(NOTE_TITLE_MAX).ifEmpty { NOTE_UNTITLED }
}

const val NOTE_UNTITLED = "제목 없는 메모"

/** 제목으로 쓰는 첫 줄의 가장 긴 길이. */
const val NOTE_TITLE_MAX = 120
