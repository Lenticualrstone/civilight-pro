package app.civilight.pro.feature.wiki.impl; import java.lang.*

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 글자 입력은 이만큼 멈추면 저장한다. */
private const val TypingDebounceMs = 400L

/** 같은 칸에 이만큼 안 쉬고 이어 친 글은 되돌리기 한 번으로 묶는다. */
private const val TypingGroupMs = 1500L

/** 되돌릴 수 있는 만큼. */
private const val Steps = 100

/**
 * 페이지 한 장의 편집 초안. 화면에서 페이지를 바꾸는 길은 이것 하나뿐이다.
 *
 * - 글자 입력([edit]의 `typing`)은 400ms 멈추면 저장소에 적는다. 그 밖의 바꿈은 바로(기다리던 입력도 함께).
 * - 저장소 쪽 페이지가 바뀌면 기다리는 저장이 없을 때만 받아들인다(입력 중인 칸에 옛 글자를 밀어 넣으면 한글 조합이 깨진다).
 * - 저장소가 받지 않으면(읽기 전용이 됨) 글을 버리지 않고 쥐고 있다가 [flush] 때 다시 적는다.
 * - 저장을 기다리거나 막힌 사이 저장소의 글도 바뀌었으면 합쳐 적는다([mergePage]).
 * - [undo]는 이 페이지에서 한 일을 차례로 되돌린다. 잠금 · 즐겨찾기 · 보관 · 프로필은 되돌리는 일에 넣지 않는다.
 */
@Stable
internal class PageDraft(
    initial: WikiPage?,
    private val scope: CoroutineScope,
    private val now: () -> Long = { System.currentTimeMillis() },
    /** 저장소의 지금 페이지. */
    private val stored: () -> WikiPage? = { null },
    private val write: (WikiPage) -> Boolean,
) {
    private class Step(val page: WikiPage, val typing: String?, val back: (() -> Unit)?)

    var page by mutableStateOf(initial)
        private set

    /** 저장소가 받지 않아 아직 화면에만 있는 글이 있다. */
    var stuck by mutableStateOf(false)
        private set

    /** 되돌리거나 밖에서 바뀐 횟수. 바뀌면 입력란이 제가 들고 있던 글을 버리고 [page]를 따른다. */
    var rewound by mutableIntStateOf(0)
        private set

    private val past = mutableStateListOf<Step>()
    val canUndo: Boolean get() = past.isNotEmpty()

    /** 아직 저장하지 않은 바꿈이 있는지. */
    var pending = false
        private set
    private var job: Job? = null
    private var typedAt = 0L
    private var sealed = false
    /** 저장소와 마지막으로 같았던 모습. */
    private var base = initial
    /** 저장을 기다리는 동안 저장소에 생긴 모습. */
    private var offered: WikiPage? = null

    /** 저장소의 페이지를 받아들인다(기다리는 저장이 없을 때만). */
    fun adopt(p: WikiPage) {
        if (pending) { offered = p; return }
        val was = page
        base = p
        page = p
        if (was != null && was.written() != p.written()) { past.clear(); rewound++ }
    }

    /**
     * 고친다. [typing] = 글자를 치는 칸의 이름(이어 친 글을 한 번에 되돌리고, 저장을 잠깐 모은다).
     * [back] = 이 일을 되돌릴 때 함께 할 일(상대 페이지의 관계).
     */
    fun edit(typing: String? = null, back: (() -> Unit)? = null, change: (WikiPage) -> WikiPage) {
        val cur = page ?: return
        // 글에서 번호가 생기고 사라지면 각주도 한 걸음에 함께 생기고 사라진다.
        val next = followNotes(cur, change(cur))
        if (next == cur && back == null) return
        val t = now()
        val last = past.lastOrNull()
        if (typing == null || sealed || last?.typing != typing || t - typedAt > TypingGroupMs) {
            past += Step(cur, typing, back)
            if (past.size > Steps) past.removeAt(0)
        }
        sealed = false
        typedAt = t
        put(next, typing != null)
    }

    /** 글을 치지 않고 바꿨다: 커서가 있는 칸도 제가 들고 있던 글을 버리고 따르게 한다. */
    fun follow() { rewound++ }

    /** 여기서 끊는다: 다음에 치는 글은 앞의 글과 따로 되돌린다. */
    fun seal() { sealed = true }

    /** 지금까지 한 일의 자리. [forget]으로 여기까지 걷는다. */
    fun mark(): Any? = past.lastOrNull()

    /** [mark] 뒤에 한 일을 되돌릴 일에서 빼고 [change]한다. 넣자마자 거둔 것처럼 애초에 없던 일로 만들 때. */
    fun forget(mark: Any?, change: (WikiPage) -> WikiPage) {
        val at = past.indexOfFirst { it === mark }
        if (mark == null || at >= 0) while (past.size > at + 1) past.removeAt(past.lastIndex)
        flag(change)
    }

    /** 글이 아닌 것(잠금 · 즐겨찾기 · 보관 · 프로필). 되돌리기에 넣지 않고 바로 저장한다. */
    fun flag(change: (WikiPage) -> WikiPage) { page?.let { put(change(it), false) } }

    /** 마지막에 한 일을 되돌린다. */
    fun undo() {
        val step = past.removeLastOrNull() ?: return
        val cur = page ?: return
        put(step.page.copy(favorite = cur.favorite, locked = cur.locked, archived = cur.archived, portrait = cur.portrait, order = cur.order, sentTo = cur.sentTo), false)
        step.back?.invoke()
        rewound++
    }

    private fun put(next: WikiPage, wait: Boolean) {
        page = next
        pending = true
        job?.cancel()
        job = if (wait) scope.launch { delay(TypingDebounceMs); job = null; save() } else null
        if (!wait) save()
    }

    /** 기다리는 저장을 지금 한다. */
    fun flush() {
        job?.cancel()
        job = null
        save()
    }

    /** 화면을 떠날 때: 제목 앞뒤 공백을 지우고(비면 「제목 없음」) 적는다. 치는 중에는 하지 않는다(띄어쓰기를 먹지 않게). */
    fun finish() {
        val p = page ?: return
        val t = p.title.trim().ifEmpty { "제목 없음" }
        if (p.kind != Category.Note && t != p.title) { page = p.copy(title = t); pending = true }
        flush()
    }

    private fun save() {
        if (!pending) return
        val from = base
        val theirs = stored() ?: offered
        // 기다리는 사이 다른 화면이나 웹에서 바뀐 저장소의 글을 덮지 않는다.
        if (from != null && theirs != null && theirs.written() != from.written()) {
            page = page?.let { mergePage(from, it, theirs, latest = !stuck) }
            base = theirs
            past.clear()
            rewound++
        }
        followShelf()
        val p = page ?: return
        val done = write(p)
        pending = !done
        stuck = !done
        if (done) { base = p; offered = null }
    }

    /**
     * 치는 사이 다른 데서 바꾼 것(타임라인의 때와 순서 · 목록의 즐겨찾기와 보관 · 메모의 보낸 곳)은, 여기서 고치지 않았으면 저장소의 것을 따른다.
     * 뒤늦은 저장이 옛것으로 돌려놓지 않게.
     */
    private fun followShelf() {
        val p = page ?: return; val from = base ?: return; val here = stored() ?: return
        fun <T> pick(of: (WikiPage) -> T): T = if (of(p) == of(from)) of(here) else of(p)
        val next = p.copy(
            time = pick { it.time }, order = pick { it.order }, favorite = pick { it.favorite }, locked = pick { it.locked }, archived = pick { it.archived },
            portrait = pick { it.portrait }, sentTo = pick { it.sentTo },
        )
        if (next == p) return
        // 앞의 걸음에는 옛 때가 들어 있다. 되돌리기가 옮긴 것까지 물리지 않게.
        if (next.time != p.time) past.clear()
        page = next
    }

    /** 밖에서 바뀌었는지 볼 때 견주는 모습: 저장소가 스스로 적는 것(때 · 메모의 제목)과 글이 아닌 것은 뺀다. */
    private fun WikiPage.written() = copy(
        title = if (kind == Category.Note) "" else title, updatedAt = 0, favorite = false, locked = false, archived = false, portrait = null, order = null, sentTo = null,
    )
}

// ── 자주 쓰는 바꿈 ──

internal fun PageDraft.block(id: String, typing: String? = null, change: (PageBlock) -> PageBlock) =
    edit(typing) { p -> p.copy(blocks = p.blocks.map { if (it.id == id) change(it) else it }) }

internal fun PageDraft.blocks(change: (List<PageBlock>) -> List<PageBlock>) = edit { p -> p.copy(blocks = change(p.blocks)) }
