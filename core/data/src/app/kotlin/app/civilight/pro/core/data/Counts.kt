package app.civilight.pro.core.data; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.format.SearchText
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.ProjectMeta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 프로젝트 하나의 셈(목록의 둘째 줄 · 「이어 쓰기」). 보관한 장과 페이지는 세지 않는다. */
data class ProjectSummary(
    val chapters: Int,
    val pages: Int,
    /** 페이지와 커버에 쓰인 이미지(같은 것은 한 번). */
    val images: Int,
    /** 「이어 쓰기」가 여는 장: 마지막으로 쓴 장, 그 장이 없거나 보관했으면 첫 장(프로젝트 홈과 같게). 장이 하나도 없으면 null. */
    val lastChapterId: String?,
    /** 화면에 보일 그대로: 「1장 · 첫 번째 등」. */
    val lastChapterTitle: String?,
    /** 그 장의 마지막 글이 대사면 화자의 이름. 지침 · 장면이거나 화자가 없으면 null. */
    val lastSpeaker: String?,
    /** 그 장의 마지막 글(기호를 뺀 한 줄). 비어 있으면 null. */
    val lastLine: String?,
)

/** 장 하나의 셈. */
data class ChapterStats(
    /** 글자 수: 띄어쓰기 포함, 대사 · 지침 · 장면 모두. 서식 기호는 세지 않고 링크는 보이는 이름으로 센다. */
    val chars: Int,
    val blocks: Int,
    /** 마지막 글(기호를 뺀 한 줄). 비어 있으면 null. */
    val lastLine: String?,
    /** 대사가 있는 화자(인물 문서 id), 나온 차례대로. */
    val speakers: List<String>,
)

/** 마지막 글의 길이. 목록의 한두 줄에 보일 만큼만. */
private const val LINE_MAX = 200

private fun lastLine(blocks: List<Block>, plain: (String) -> String): Pair<Block, String>? {
    for (b in blocks.asReversed()) {
        val line = SearchText.oneLine(plain(b.text))
        if (line.isNotEmpty()) return b to line.take(LINE_MAX).trimEnd { it.isHighSurrogate() }
    }
    return null
}

internal fun statsOf(blocks: List<Block>, plain: (String) -> String) = ChapterStats(
    // 두 칸을 쓰는 글자(그림 글자 등)도 하나로 센다.
    chars = blocks.sumOf { b -> plain(b.text).count { !it.isLowSurrogate() } },
    blocks = blocks.size,
    lastLine = lastLine(blocks, plain)?.second,
    speakers = blocks.mapNotNull { it.speaker.takeIf { _ -> it.type == BlockType.Dialogue } }.distinct(),
)

/** 「이어 쓰기」가 여는 장이 [ProjectText.live]의 몇 번째인지. */
private fun resumeAt(meta: ProjectMeta, all: ProjectText): Int? =
    all.live.indexOfFirst { it.id == meta.lastChapterId }.takeIf { it >= 0 } ?: all.live.indices.firstOrNull()

internal fun summaryOf(meta: ProjectMeta, all: ProjectText): ProjectSummary {
    val pages = all.pages.filter { !it.archived }
    val at = resumeAt(meta, all)
    val chapter = at?.let(all.live::get)
    val last = chapter?.let { lastLine(all.blocks(it), all::plain) }
    return ProjectSummary(
        chapters = all.live.size,
        pages = pages.size,
        images = (pages.flatMap { p -> p.blocks.map { it.image } + p.portrait?.image } + meta.cover?.image).filterNotNull().distinct().size,
        lastChapterId = chapter?.id,
        lastChapterTitle = at?.let(all::label),
        lastSpeaker = last?.first?.takeIf { it.type == BlockType.Dialogue }?.let { all.page(it.speaker)?.title },
        lastLine = last?.second,
    )
}

/**
 * 모든 프로젝트의 셈을 뒤에서 채우고, 바뀐 프로젝트만 다시 센다. 최근에 쓴 프로젝트부터 —「이어 쓰기」가 먼저 뜨게.
 * 연 프로젝트는 화면 값에서, 열지 않은 것은 파일에서([read]) 센다.
 */
internal class SummaryBook(
    private val scope: CoroutineScope,
    private val projects: StateFlow<List<ProjectMeta>>,
    /** 이미 연 저장소. 열지 않았으면 null — 세려고 열지는 않는다. */
    private val opened: (String) -> ProjectStore?,
    private val read: suspend (ProjectMeta) -> ProjectText,
) {
    /** 셀 때의 모습. 같으면 다시 세지 않는다. [changes] = 연 저장소의 바뀐 횟수(열지 않았으면 null). */
    private data class Mark(val changes: Int?, val updatedAt: Long, val lastChapterId: String?)

    /** 세는 일은 한 번에 하나 — 옛 셈이 새 셈을 덮지 않게. [known]은 이것을 잡고만 만진다. */
    private val turn = Mutex()
    private val known = HashMap<String, Mark>()
    private val _all = MutableStateFlow<Map<String, ProjectSummary>>(emptyMap())
    private val poked = MutableStateFlow(0)
    private var started = false

    /** 프로젝트 id → 셈. 아직 세지 않은 것은 없다. 처음 부를 때부터 세기 시작한다. */
    val all: StateFlow<Map<String, ProjectSummary>>
        get() {
            val first = synchronized(this) { !started.also { started = true } }
            if (first) scope.launch(Dispatchers.Default) { keepCounting() }
            return shown
        }
    private val shown = _all.asStateFlow()

    /** 연 저장소의 화면 값이 바뀌었다. */
    fun poke() = poked.update { it + 1 }

    /** 파일이 밖에서 바뀌었을 수 있다(웹 편집이 끝남) — 모두 다시 센다. 그동안 앞의 셈은 그대로 보인다. */
    suspend fun recount() {
        turn.withLock { known.clear() }
        poke()
    }

    private suspend fun keepCounting() = combine(projects, poked) { list, _ -> list }.conflate().collect { list ->
        val ids = list.mapTo(HashSet()) { it.id }
        turn.withLock {
            known.keys.retainAll(ids)
            if (_all.value.keys.any { it !in ids }) _all.update { all -> all.filterKeys { it in ids } }
        }
        list.forEach { count(it) }
        // 글자를 칠 때마다 다시 세지 않게 잠깐 모은다.
        delay(REST)
    }

    suspend fun count(meta: ProjectMeta): ProjectSummary = turn.withLock {
        val store = opened(meta.id)?.also { it.awaitLoaded() }?.takeIf { !it.broken }
        // 세는 사이에 바뀌면 옛 표시가 남아, 뒤따르는 [poke]에서 다시 센다.
        val mark = Mark(store?.changes?.value, meta.updatedAt, meta.lastChapterId)
        _all.value[meta.id]?.takeIf { known[meta.id] == mark }?.let { return@withLock it }
        val now = store?.meta?.value ?: meta
        val text = store?.text { all -> listOfNotNull(resumeAt(now, all)?.let(all.live::get)) } ?: read(meta)
        withContext(IoDispatcher) { summaryOf(now, text) }.also { s ->
            known[meta.id] = mark
            _all.update { it + (meta.id to s) }
        }
    }

    private companion object { const val REST = 300L }
}
