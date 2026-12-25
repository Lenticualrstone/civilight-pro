package app.civilight.pro.feature.mindmap.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.CvConfirm
import app.civilight.pro.core.designsystem.CvNotice
import app.civilight.pro.core.model.Ids
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 접거나 펴거나 앱이 되살아나도 이어질 것. */
@Stable
internal class Kept(list: Boolean = false, picked: String? = null, line: String? = null, from: String? = null, to: String? = null, label: String = "", way: Way = Way.Both, renaming: Boolean = false, writing: String? = null, draft: String = "", focused: Boolean = false) {
    /** 리스트로 보는 중. */
    var list by mutableStateOf(list)
    /** 고른 카드 · 고른 선. 둘 가운데 하나만. */
    var picked by mutableStateOf(picked)
    var line by mutableStateOf(line)
    /** 강조한 선. 리스트에서 고른 것은 메뉴 없이 강조만. */
    var lit by mutableStateOf(line)
    /** 잇는 중: 어디서([from]) 어디로([to] — 정해지면 관계 시트). */
    var from by mutableStateOf(from)
    var to by mutableStateOf(to)
    var label by mutableStateOf(label)
    var way by mutableStateOf(way)
    /** 고른 선의 이름을 고치는 중. */
    var renaming by mutableStateOf(renaming)
    /** 글을 쓰는 중인 카드와 그 글. */
    var writing by mutableStateOf(writing)
    var draft by mutableStateOf(TextFieldValue(draft, TextRange(draft.length)))
    /** 부른 화면이 가리킨 페이지로 이미 갔는지. */
    var focused = focused

    companion object {
        val Keep: Saver<Kept, Any> = listSaver(
            { listOf(it.list, it.picked, it.line, it.from, it.to, it.label, it.way.name, it.renaming, it.writing, it.draft.text, it.focused) },
            { Kept(it[0] as Boolean, it[1] as String?, it[2] as String?, it[3] as String?, it[4] as String?, it[5] as String, Way.valueOf(it[6] as String), it[7] as Boolean, it[8] as String?, it[9] as String, it[10] as Boolean) },
        )
    }
}

/** 관계도에서 할 수 있는 일. 화면의 버튼 · 손가락 · 키보드 · 읽어 주기가 모두 여기를 부른다. */
@Stable
internal class Graph(
    private val store: ProjectStore, private val desk: GraphDesk, val state: GraphState, val kept: Kept, private val scope: CoroutineScope,
    private val notice: CvNotice, private val confirm: CvConfirm, private val buzz: (strong: Boolean) -> Unit,
) : Touches {
    val view get() = state.view
    val isNote get() = desk.mapId != null
    val canUndo get() = desk.canUndo
    /** 읽기 전용이면 고치는 버튼도 손짓도 없다. */
    override var canEdit by mutableStateOf(false)
    var sizer: CardSizer? = null
    /** 이 화면을 부르는 이름(「관계도」 · 「메모 관계도」). */
    var word = "관계도"
    /** 다음에 들어올 자리들은 천천히(자동 정렬 · 되돌리기). */
    private var give: Give? = null
    /** 고른 페이지가 바뀌면 열려 있는 사이드 보기도 따라간다. */
    var onPick: (CardInfo) -> Unit = {}

    val linking get() = kept.from != null
    override val writing get() = kept.writing
    val card: CardInfo? get() = kept.picked?.let { state.node(it)?.info }
    val line: Line? get() = state.line(kept.line)?.line
    fun name(id: String?) = state.node(id)?.info?.name.orEmpty()

    fun takeGive(): Give = (give ?: Give(0.9f, 700f)).also { give = null }

    private fun light(id: String?) { kept.lit = id; state.light(id) }

    // ── 고르기 ──
    fun pick(id: String?) {
        endText()
        kept.line = null; kept.renaming = false; light(null)
        kept.picked = id
        card?.let(onPick)
    }
    private var before: String? = null

    override fun tapCard(id: String) {
        if (!linking) { before = null; if (kept.picked != id) buzz(false); pick(id); return }
        val from = kept.from ?: return
        when {
            id == from -> Unit
            state.joined(from, id) -> notice.show("이미 연결된 카드")
            else -> { buzz(true); aim(id, drawn = false) }
        }
    }
    override fun tapLine(id: String) { if (!canEdit) return tapEmpty(); endText(); buzz(false); kept.picked = null; kept.renaming = false; kept.line = id; light(id) }
    override fun tapEmpty() { if (linking) return; before = kept.picked; pick(null) }
    /** 첫 누름에 풀린 고름을 되살린다. */
    override fun twice() { buzz(true); before?.let { if (state.node(it) != null) kept.picked = it }; view.fit() }
    override fun tick() = buzz(false)

    /** 뒤로 · Esc: 가장 최근 것부터 하나씩 푼다. 풀 것이 없으면 false. */
    fun back(): Boolean {
        when {
            kept.writing != null -> endText()
            kept.renaming -> { kept.renaming = false; kept.line = null; kept.label = ""; light(null) }
            kept.to != null -> leaveLink()
            linking -> leaveLink()
            kept.lit != null || kept.line != null || kept.picked != null -> pick(null)
            kept.list -> kept.list = false
            else -> return false
        }
        return true
    }
    val canBack get() = kept.writing != null || linking || kept.lit != null || kept.line != null || kept.picked != null || kept.list

    /** 카드로 가서 고른다. */
    fun show(id: String) { val n = state.node(id) ?: return; view.center(n.toX, n.toY); pick(id) }
    /** 선으로 가서 강조한다(리스트에서 누른 줄). */
    fun showLine(id: String) {
        val e = state.line(id) ?: return
        kept.list = false; kept.picked = null; kept.line = null; kept.renaming = false
        view.center((e.a.toX + e.b.toX) / 2, (e.a.toY + e.b.toY) / 2)
        light(id)
    }

    /** 화살표: 그쪽의 가장 가까운 카드로. 고른 것이 없으면 화면 가운데에서 가장 가까운 카드. 잇는 중이면 이을 카드를 겨눈다. */
    var aimed by mutableStateOf<String?>(null); private set
    fun step(ux: Int, uy: Int): Boolean {
        val all = state.order; if (all.isEmpty()) return false
        val now = state.node(if (linking) aimed ?: kept.from else kept.picked)
        val s = view.seen()
        val to = if (now == null) all.minByOrNull { gapTo(it.spot(), s.x, s.y) } else nextCard(now.spot(), all.map { it.spot() }, ux, uy)?.let { all[it] }
        to ?: return true
        if (linking) { aimed = to.id; state.pullToward(to) } else pick(to.id)
        val b = to.spot(); val area = view.seen(-24f)
        if (b.left < area.left || b.right > area.right || b.top < area.top || b.bottom > area.bottom) view.center(b.x, b.y, least = 0f)
        return true
    }
    fun linkHere() { aimed?.let(::tapCard) }
    fun follow() = desk.follow()

    // ── 자리 ──
    override fun lifted(id: String) { endText(); kept.line = null; kept.renaming = false; light(null); if (kept.picked != id) kept.picked = null }
    override fun dropped(id: String, x: Float, y: Float) { desk.edit { it.moved(mapOf(id to (x to y))) } }
    fun nudge(id: String, dx: Float, dy: Float) { val n = state.node(id) ?: return; desk.edit { it.moved(mapOf(id to (n.toX + dx to n.toY + dy))) } }

    private var tidying: Job? = null
    fun tidy() {
        if (tidying?.isActive == true) return
        endText()
        val nodes = state.order; val spot = nodes.withIndex().associate { it.value.id to it.index }
        val tiles = nodes.map { Tile(it.hw, it.hh) }
        val links = state.lines.mapNotNull { l -> val a = spot[l.line.a]; val b = spot[l.line.b]; if (a == null || b == null) null else a to b }
        val mid = boundsOf(nodes.map { it.spot() }) ?: return
        val aspect = if (view.h > 0f) view.w / view.h else 1f
        buzz(false)
        tidying = scope.launch {
            val to = withContext(Dispatchers.Default) { arrange(tiles, links, aspect, mid.x, mid.y) }
            give = TIDY
            val step = desk.edit { b -> b.moved(nodes.indices.associate { nodes[it].id to to[it] }) }
            if (step == null) { give = null; notice.show("이미 정렬됨"); view.fit(); return@launch }
            awaitSync(); view.fit()
            notice.show("자동 정렬됨", "되돌리기") { scope.launch { revert(step); awaitSync(); view.fit(); notice.show("자동 정렬 되돌림") } }
        }
    }
    /** 저장소의 새 자리가 판에 들어올 때까지(보통 한 장면). */
    private suspend fun awaitSync() { val n = state.syncs; var t = 0; while (state.syncs == n && t++ < 20) delay(8) }

    fun revert(step: GraphDesk.Step? = null) {
        endText()
        give = TIDY
        val done = if (step != null) desk.undo(step) else desk.undo()
        if (!done) give = null
        kept.picked = kept.picked?.takeIf { p -> desk.board().map.node(p) != null }
    }

    // ── 잇기 ──
    fun startLink(from: String? = kept.picked) {
        from ?: return
        endText(); kept.line = null; kept.picked = from; kept.from = from; kept.to = null; kept.label = ""; kept.way = Way.Both
        light(null); aimed = null; state.startPull(from)
    }
    override fun linked(to: String) = aim(to, drawn = true)
    private fun aim(to: String, drawn: Boolean) { val from = kept.from ?: return; kept.to = to; state.draft(from, to, drawn); state.aimPending(kept.way, from); state.node(to)?.let { it.landAt = null; it.landPower = 0.7f; it.landed++ } }
    fun aimWay(way: Way) { kept.way = way; kept.from?.let { state.aimPending(way, it) } }
    fun leaveLink() { if (kept.to != null) state.dropPending(); state.endPull(); kept.from = null; kept.to = null; kept.label = "" }
    fun join() {
        val a = kept.from ?: return; val b = kept.to ?: return
        val label = kept.label; val way = kept.way
        kept.from = null; kept.to = null; kept.label = ""
        if (desk.edit { it.joined(a, b, label, way) } == null) state.dropPending()
    }
    /** 앱이 되살아났을 때 잇던 자리로. */
    fun resume() {
        val from = kept.from
        if (from != null) { val to = kept.to; if (state.node(from) == null || to != null && state.node(to) == null) leaveLink() else if (to != null) { state.draft(from, to, drawn = true); state.aimPending(kept.way, from) } else state.startPull(from) }
        light(kept.lit)
        if (kept.writing != null && state.node(kept.writing) == null) kept.writing = null
    }

    // ── 선 ──
    // 메뉴는 닫히면서 고른 선을 먼저 놓는다. 그래서 어느 선인지 받는다.
    fun startRename(id: String) { val l = state.line(id)?.line ?: return; kept.picked = null; kept.line = id; kept.label = l.label; kept.renaming = true; light(id) }
    fun endRename() { val l = line; val text = kept.label; kept.renaming = false; kept.line = null; kept.label = ""; light(null); if (l != null) desk.edit { it.renamed(l, text) } }
    fun flip(id: String) { val l = state.line(id)?.line ?: return; buzz(false); desk.edit { it.flipped(l) } }
    fun askCut(id: String) {
        val l = state.line(id)?.line ?: return
        kept.picked = null; light(id)
        val a = name(l.from); val b = name(l.to)
        val both = state.node(l.a)?.info?.page != null && state.node(l.b)?.info?.page != null
        val body = when { isNote || !both -> "두 카드는 그대로"; l.label.isEmpty() -> "위키의 관계도 함께 삭제 · 두 페이지는 그대로"; else -> "관계 「${l.label.cut()}」도 함께 삭제 · 두 페이지는 그대로" }
        confirm.ask("${a.cut()} · ${b.cut()} 연결 끊기", body, "연결 끊기", danger = true) {
            kept.line = null; light(null); buzz(true)
            desk.edit { it.cut(l) }?.let { step -> notice.show("연결 끊김", "되돌리기") { revert(step) } }
        }
    }

    // ── 카드 ──
    fun askRemove(id: String? = kept.picked) {
        val n = state.node(id) ?: return
        val i = n.info
        val name = "「${i.name.cut()}」"
        val body = when { i.isText -> "카드의 글도 함께 삭제"; i.kind == CardInfo.Kind.Lost -> "이미 삭제된 페이지의 카드"; i.kind == CardInfo.Kind.Chapter -> "장은 그대로"; else -> if (isNote) "메모는 그대로" else "페이지와 관계는 그대로" }
        confirm.ask(if (i.isText) "$name 삭제" else "$name ${word}에서 빼기", body, if (i.isText) "삭제" else "빼기", danger = i.isText) {
            if (kept.picked == n.id) pick(null)
            desk.edit { it.without(n.id) }?.let { step -> notice.show(if (i.isText) "글 카드 삭제됨" else "$name 뺌", "되돌리기") { revert(step) } }
        }
    }

    /** 고른 것들을 보이는 곳의 빈자리에. 하나면 고르고, 여럿이면 덩어리로 모아 놓는다. */
    fun put(items: List<Item>, all: Boolean = false) {
        if (items.isEmpty()) return
        endText()
        val ids = items.map { Ids.node() }
        val taken = state.order.map { it.spot() }.toMutableList()
        val s = view.seen()
        val hw = 88f; val hh = CARD_H / 2
        val half = if (taken.isEmpty()) 0f to 0f else s.x to s.y
        val spots = if (taken.isEmpty() && items.size > 1) gather(items, half) else items.map { val (x, y) = freeSpot(taken, half.first, half.second, hw, hh); taken += CardBox(x, y, hw, hh); x to y }
        desk.edit { b -> items.foldIndexed(b) { i, acc, it -> acc.put(it, spots[i].first, spots[i].second, ids[i]) } } ?: return
        scope.launch {
            awaitSync()
            if (all) view.fit(false) else {
                if (ids.size == 1) pick(ids[0]) else pick(null)
                val seen = view.seen(-24f)
                val nodes = ids.mapNotNull { state.node(it) }
                if (nodes.any { val b = it.spot(); b.left < seen.left || b.right > seen.right || b.top < seen.top || b.bottom > seen.bottom }) { if (nodes.size == 1) view.center(nodes[0].toX, nodes[0].toY) else view.fit() }
            }
        }
    }

    /** 빈 관계도에 한꺼번에 놓을 때: 이미 있는 관계대로 자동 정렬한 모양. */
    private fun gather(items: List<Item>, mid: Pair<Float, Float>): List<Pair<Float, Float>> {
        val sizer = sizer
        val at = items.withIndex().mapNotNull { (i, it) -> (it as? Item.Page)?.page?.id?.let { id -> id to i } }.toMap()
        val links = items.withIndex().flatMap { (i, it) -> (it as? Item.Page)?.page?.relations.orEmpty().mapNotNull { r -> at[r.to]?.let { j -> i to j } } }.filter { it.first != it.second && !isNote }
        val tiles = items.map { sizer?.guess(it) ?: Tile(80f, CARD_H / 2) }
        return arrange(tiles, links, if (view.h > 0f) view.w / view.h else 1f, mid.first, mid.second)
    }

    // ── 글 카드 ──
    private var origin: Board? = null
    private var saving: Job? = null

    /** 빈 곳을 꾹 누른 자리에 글 카드. */
    override fun hold(x: Float, y: Float) = addText(x, y)
    fun addText(x: Float? = null, y: Float? = null, link: String? = null) {
        endText()
        val id = Ids.node()
        val s = view.seen()
        val base = state.node(link)
        val taken = state.order.map { it.spot() }
        val (px, py) = if (x != null && y != null) x to y else freeSpot(taken, base?.toX ?: s.x, if (base != null) base.toY + 88f else s.y, 88f, CARD_H / 2)
        val was = desk.board()
        if (!desk.quiet { b -> b.put(Item.Text(""), px, py, id).let { if (link != null) it.joined(link, id, "", Way.Out) else it } }) return
        kept.line = null; light(null); kept.picked = id; kept.draft = TextFieldValue(""); origin = was; kept.writing = id
    }
    fun editText(id: String? = kept.picked) {
        val n = state.node(id) ?: return
        if (!n.info.isText || !canEdit) return
        endText()
        kept.picked = n.id; kept.line = null; light(null)
        kept.draft = TextFieldValue(n.info.title, TextRange(n.info.title.length)); origin = desk.board(); kept.writing = n.id
    }
    fun write(v: TextFieldValue) {
        val id = kept.writing ?: return
        val changed = v.text != kept.draft.text
        kept.draft = v
        if (!changed) return
        val n = state.node(id); val z = sizer
        if (n != null && z != null) state.rewrite(n, v.text, z::of)
        saving?.cancel(); saving = scope.launch { delay(400); flush() }
    }
    /** 쓰던 글을 저장소로. 여러 번 불려도 괜찮다. */
    fun flush() { val id = kept.writing ?: return; desk.quiet { it.written(id, kept.draft.text) } }
    fun endText() {
        if (kept.renaming) endRename()
        val id = kept.writing ?: return
        saving?.cancel()
        val was = origin ?: desk.board(); origin = null
        val blank = kept.draft.text.isBlank()
        flush(); kept.writing = null
        // 아무것도 쓰지 않은 글 카드는 남기지 않는다.
        if (blank) { desk.quiet { it.without(id) }; if (kept.picked == id) kept.picked = null }
        desk.mark(was)
    }
}

/** 확인 창 · 알림에 넣을 만큼만. */
internal fun String.cut(max: Int = 16) = if (length > max) take(max).trimEnd() + "…" else this
