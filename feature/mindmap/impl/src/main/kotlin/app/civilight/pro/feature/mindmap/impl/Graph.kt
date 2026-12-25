package app.civilight.pro.feature.mindmap.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.geometry.Offset
import app.civilight.pro.core.model.Ids
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.TimeSource
import kotlin.math.max

/** 관계도가 판 밖으로 내보내는 것: 아래 알림 · 확인 창 · 가벼운 진동. */
internal interface Outside {
    fun tell(text: String, action: String? = null, onAction: () -> Unit = {})
    fun ask(title: String, body: String, action: String, danger: Boolean, onConfirm: () -> Unit)
    fun buzz(strong: Boolean)
}

/** 관계도에서 할 수 있는 일. 화면의 버튼 · 손가락 · 키보드 · 읽어 주기가 모두 여기를 부른다. */
@Stable
internal class Graph(internal val desk: GraphDesk, val state: GraphState, val kept: Kept, internal val scope: CoroutineScope, private val out: Outside) : Touches {
    val view get() = state.view
    val isNote get() = desk.isNote
    val canUndo get() = desk.canUndo
    /** 읽기 전용이면 고치는 버튼도 손짓도 없다. */
    override var canEdit by mutableStateOf(false)
    var sizer: CardSizer? = null
    /** 이 화면을 부르는 이름(「관계도」 · 「메모 관계도」). */
    var word = "관계도"
    /** 고른 카드의 막대가 판의 왼쪽 아래에 붙박여 있는지(펼친 화면은 카드 곁을 따라다닌다). */
    var barBelow = false
    /** 다음에 들어올 자리들은 천천히(자동 정렬 · 되돌리기). */
    private var give: Give? = null
    /** 고른 페이지가 바뀌면 열려 있는 사이드 보기도 따라간다. */
    var onPick: (CardInfo) -> Unit = {}

    val linking get() = kept.from != null
    /** 고른 카드의 양 끝에 끌어서 잇는 점이 달리는지. */
    val grips get() = canEdit && kept.writing == null && card.let { it != null && it.kind != CardInfo.Kind.Lost }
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
    private var letting: Job? = null
    /** 방금 놓은 카드와 놓은 때. 길게 누른 둘째 누름까지만 되살린다. */
    private var freed: String? = null
    private var freedAt = TimeSource.Monotonic.markNow()
    /** 고른 카드를 놓는다. 두 번 누름인지 가려질 때까지 잠깐 기다린다(놓았다 다시 고르며 판이 번쩍이지 않게). */
    private fun letGo() {
        val was = kept.picked
        if (was == null || kept.writing != null) return pick(null)
        endText()
        letting = scope.launch { delay(DOUBLE); if (kept.picked == was && !linking && state.tie.idle) { pick(null); freed = was; freedAt = TimeSource.Monotonic.markNow() } }
    }

    override fun tapCard(id: String) {
        if (!linking) { if (kept.picked == id) return letGo(); out.buzz(false); pick(id); uncover(id); return }
        val from = kept.from ?: return
        when {
            id == from -> Unit
            state.joined(from, id) -> missed()
            else -> { out.buzz(true); aim(id, drawn = false) }
        }
    }
    /** 막대에 덮일 카드면 판을 그만큼 올린다. */
    private fun uncover(id: String) {
        val b = state.node(id)?.spot()?.takeIf { barBelow } ?: return
        view.uncover(b, 260f * state.density, (BAR_GAP + BAR_H + 12) * state.density)
    }
    override fun tapLine(id: String) { if (!canEdit) return tapEmpty(); endText(); out.buzz(false); kept.picked = null; kept.renaming = false; kept.line = id; light(id) }
    override fun tapEmpty() { if (!linking) letGo() }
    override fun panned() { kept.listed = false }
    override fun twice(x: Float, y: Float) {
        letting?.cancel()
        // 둘째 누름이 길어 그새 놓았으면 다시 고른다.
        freed?.let { if (freedAt.elapsedNow().inWholeMilliseconds < 2 * DOUBLE && state.node(it) != null) kept.picked = it }; freed = null
        out.buzz(true); view.magnify(x, y)
    }
    override fun tick() = out.buzz(false)

    /** 뒤로 · Esc: 가장 최근 것부터 하나씩 푼다. 풀 것이 없으면 false. */
    fun back(): Boolean {
        when {
            // 끌고 있던 선만 놓는다. 고른 카드는 그대로.
            state.tie.pull?.let { it.quick && !it.back } == true -> state.tie.rewind()
            kept.writing != null -> { endText(); kept.picked?.let(::uncover) }
            kept.renaming -> dropRename()
            kept.to != null -> leaveLink()
            linking -> leaveLink()
            kept.listed && kept.picked != null -> { pick(null); kept.list = true }
            kept.lit != null || kept.line != null || kept.picked != null -> pick(null)
            kept.list -> kept.list = false
            else -> return false
        }
        return true
    }
    val canBack get() = kept.writing != null || linking || kept.lit != null || kept.line != null || kept.picked != null || kept.list

    /** 카드로 가서 고른다. 잇는 중이면 이을 카드를 찾는 것이므로 가기만 한다. */
    fun show(id: String) { val n = state.node(id) ?: return; view.center(n.toX, n.toY); if (!linking) pick(id) }
    /** 관계도 ↔ 리스트. 하던 일은 끝맺고 간다. */
    fun showList(on: Boolean) { endText(); if (linking) leaveLink(); kept.list = on }
    /** 리스트에서 누른 줄: 앞 카드를 가운데에 놓고 고르고, 그 줄의 선을 강조한다. */
    fun showLine(id: String) {
        val l = state.line(id)?.line ?: return
        showListed(l.from)
        light(id)
    }
    /** 리스트에서 누른 카드로. */
    fun showListed(id: String) { kept.list = false; show(id); kept.listed = kept.picked == id }

    /** 화살표: 그쪽의 가장 가까운 카드로. 고른 것이 없으면 화면 가운데에서 가장 가까운 카드. 잇는 중이면 이을 카드를 겨눈다. */
    var aimed by mutableStateOf<String?>(null); private set
    fun step(ux: Int, uy: Int): Boolean {
        val all = state.order; if (all.isEmpty()) return false
        val now = state.node(if (linking) aimed ?: kept.from else kept.picked)
        val s = view.seen()
        val to = if (now == null) all.minByOrNull { gapTo(it.spot(), s.x, s.y) } else nextCard(now.spot(), all.map { it.spot() }, ux, uy)?.let { all[it] }
        to ?: return true
        if (linking) { aimed = to.id; state.tie.toward(to) } else pick(to.id)
        val b = to.spot(); val area = view.seen(-24f)
        if (b.left < area.left || b.right > area.right || b.top < area.top || b.bottom > area.bottom) view.center(b.x, b.y, least = 0f) else if (!linking) uncover(to.id)
        return true
    }
    fun linkHere() { aimed?.let(::tapCard) }
    fun follow() = desk.follow()

    // ── 자리 ──
    /** 끌면 그 카드가 골라진다. 사이드 보기는 놓은 뒤에 따라간다. */
    override fun lifted(id: String) { endText(); kept.line = null; light(null); fresh = kept.picked != id; kept.picked = id }
    private var fresh = false
    override fun dropped(id: String, x: Float, y: Float) {
        // 적지 못했으면(그 사이 웹 편집이 시작됨) 저장된 자리로 돌아간다.
        if (desk.edit { it.moved(mapOf(id to (x to y))) } == null) desk.board().map.node(id)?.let { state.home(id, it.x + it.width / 2f, it.y + it.height / 2f) }
        cancelled()
        uncover(id)
    }
    override fun cancelled() { if (fresh) card?.let(onPick); fresh = false }
    fun nudge(id: String, dx: Float, dy: Float) { val n = state.node(id) ?: return; desk.edit { it.moved(mapOf(id to (n.toX + dx to n.toY + dy))) } }

    private var tidying: Job? = null
    fun tidy() {
        if (tidying?.isActive == true) return
        endText()
        // 마지막에 집은 순서가 아니라 저장된 순서로 셈한다. 그래야 같은 관계도는 늘 같은 모양이 된다.
        val nodes = desk.board().map.canvas.nodes.mapNotNull { state.node(it.id) }; val spot = nodes.withIndex().associate { it.value.id to it.index }
        val tiles = nodes.map { Tile(it.hw, it.hh) }
        val links = state.lines.mapNotNull { l -> val a = spot[l.line.a]; val b = spot[l.line.b]; if (a == null || b == null) null else a to b }
        val mid = boundsOf(nodes.map { it.spot() }) ?: return
        val aspect = if (view.h > 0f) view.w / view.h else 1f
        out.buzz(false)
        tidying = scope.launch {
            val to = withContext(Dispatchers.Default) { arrange(tiles, links, aspect, mid.x, mid.y) }
            give = TIDY
            val step = desk.edit { b -> b.moved(nodes.indices.associate { nodes[it].id to to[it] }) }
            if (step == null) { give = null; out.tell("이미 정렬됨"); view.fit(); return@launch }
            awaitSync(); view.fit()
            // 알림은 다른 화면으로 가도 남는다. 되돌리기는 바로 하고, 판을 맞추는 일만 이 화면에 맡긴다.
            out.tell("자동 정렬됨", "되돌리기") { if (revert(step)) out.tell("자동 정렬 되돌림"); scope.launch { awaitSync(); view.fit() } }
        }
    }
    /** 저장소의 새 자리가 판에 들어올 때까지(보통 한 장면). */
    internal suspend fun awaitSync() { val n = state.syncs; var t = 0; while (state.syncs == n && t++ < 20) delay(8) }

    fun revert(step: GraphDesk.Step? = null): Boolean {
        endText()
        give = TIDY
        val done = if (step != null) desk.undo(step) else desk.undo()
        if (!done) give = null
        kept.picked = kept.picked?.takeIf { p -> desk.board().map.node(p) != null }
        return done
    }

    // ── 잇기 ──
    fun startLink(from: String? = kept.picked) {
        from ?: return
        endText(); kept.line = null; kept.picked = from; kept.from = from; kept.to = null; kept.label = ""; kept.way = Way.Both
        light(null); aimed = null; state.tie.start(from)
    }
    /** 점을 잡아끄는 동안에는 고른 채로 선만 나온다. 이을 카드에 놓아야 잇는 중이 된다. */
    override fun grabbed() = endText()
    override fun missed() = out.tell("이미 연결된 카드")
    override fun linked(to: String) {
        if (kept.from == null) { kept.label = ""; kept.way = Way.Both; kept.from = state.tie.pull?.from?.id ?: return }
        aim(to, drawn = true)
    }
    /** 이을 카드가 정해졌다: 선을 미리 긋고, 선이 닿은 자리에서 그 카드의 테두리가 빛난다. */
    private fun aim(to: String, drawn: Boolean) {
        val from = kept.from ?: return
        val end = state.tie.pull?.takeIf { drawn }?.let { Offset(it.x, it.y) }
        kept.to = to
        state.tie.draft(from, to, drawn); state.tie.aimDraft(kept.way, from)
        state.node(to)?.let { n -> n.landAt = end?.let { Offset(it.x - n.x + n.hw, it.y - n.y + n.hh) * state.density }; n.landPower = if (drawn) 1f else 0.7f; n.landed++ }
    }
    fun aimWay(way: Way) { kept.way = way; kept.from?.let { state.tie.aimDraft(way, it) } }
    fun leaveLink() { if (kept.to != null) state.tie.dropDraft(); state.tie.end(); kept.from = null; kept.to = null; kept.label = "" }
    fun join() {
        val a = kept.from ?: return; val b = kept.to ?: return
        val label = kept.label; val way = kept.way
        kept.from = null; kept.to = null; kept.label = ""
        if (desk.edit { it.joined(a, b, label, way) } == null) state.tie.dropDraft()
    }
    /** 앱이 되살아났을 때 잇던 자리로. */
    fun resume() {
        val from = kept.from
        if (from != null) { val to = kept.to; if (state.node(from) == null || to != null && state.node(to) == null) leaveLink() else if (to != null) { state.tie.draft(from, to, drawn = true); state.tie.aimDraft(kept.way, from) } else state.tie.start(from) }
        light(kept.lit)
        kept.writing?.let { id ->
            // 꺼져 있던 사이에 지워졌으면 쓰던 글만 새 카드로 살린다.
            if (canEdit) saveText()
            if (kept.writing == id && desk.board().map.node(id) == null) kept.writing = null
        }
    }

    // ── 선 ──
    // 메뉴는 닫히면서 고른 선을 먼저 놓는다. 그래서 어느 선인지 받는다.
    fun startRename(id: String) { val l = state.line(id)?.line ?: return; kept.picked = null; kept.line = id; kept.label = l.label; kept.old = l.label; named = desk.board(); kept.renaming = true; light(id) }
    /** 이름을 고치기 전의 관계도(되돌리기에는 한 걸음으로 남긴다). */
    private var named: Board? = null
    /** 입력란이 이름표로 줄어드는 동안 보일 이름. */
    var called by mutableStateOf(""); private set
    /** 완료 키 · 바깥을 누름 · 다른 일을 시작함: 고친 이름으로. */
    fun endRename() { val l = written(); val was = named ?: desk.board(); val text = kept.label.trim(); quitRename(text); if (l != null) { desk.quiet { it.renamed(l, text) }; desk.mark(was) } }
    /** 뒤로 · Esc: 그만두고 옛 이름으로. 그 사이 [flush]로 적힌 것도 물린다. */
    private fun dropRename() { val l = written(); val old = kept.old; quitRename(old); if (l != null) desk.quiet { it.renamed(l, old) } }
    private fun quitRename(name: String) { called = name; named = null; kept.renaming = false; kept.line = null; kept.label = ""; kept.old = ""; light(null) }
    /** 고치는 선의 저장된 모습. 판의 것은 한 장면 늦을 수 있다. */
    private fun written(): Line? = kept.line?.let { id -> linesOf(desk.board().map).firstOrNull { it.id == id } }
    /** 고치던 선이 사라졌으면(위키에서 그 관계를 지움 · 되돌리기) 입력란도, 고름과 강조도 거둔다. 남으면 뒤로가 한 번 헛돈다. */
    fun settle() {
        if (kept.renaming && line == null) quitRename("")
        if (state.order.isEmpty()) return
        if (kept.line != null && line == null) kept.line = null
        if (kept.lit != null && state.line(kept.lit) == null) light(null)
        if (kept.picked != null && kept.writing == null && !linking && state.node(kept.picked) == null) kept.picked = null
    }
    /** 리스트에서 바로 이름 변경(읽어 주기의 「작업」): 판의 그 선으로 가서 입력란을 연다. */
    fun renameListed(id: String) {
        val e = state.line(id) ?: return
        if (!canEdit) return
        endText(); kept.list = false
        val c = e.shape(); view.center(c.x(e.at), c.y(e.at))
        startRename(id)
    }
    /** 화살표를 반대로. 「서로」인 선에는 바꿀 방향이 없다. */
    fun flip(id: String) { val l = state.line(id)?.line?.takeIf { !it.mutual } ?: return; out.buzz(false); desk.edit { it.flipped(l) } }
    fun askCut(id: String) {
        val l = state.line(id)?.line ?: return
        kept.picked = null; light(id); asking = id
        val a = name(l.from); val b = name(l.to)
        val both = state.node(l.a)?.info?.page != null && state.node(l.b)?.info?.page != null
        val body = when { isNote || !both -> "두 카드는 그대로"; l.label.isEmpty() -> "위키의 관계도 함께 삭제 · 두 페이지는 그대로"; else -> "관계 「${l.label.cut()}」도 함께 삭제 · 두 페이지는 그대로" }
        out.ask("${a.cut()} · ${b.cut()} 연결 끊기", body, "연결 끊기", danger = true) {
            asking = null; kept.line = null; light(null); out.buzz(true)
            desk.edit { it.cut(l) }?.let { step -> out.tell("연결 끊김", "되돌리기") { revert(step) } }
        }
    }

    /** 끊을지 묻는 중인 선. 그만두면([asked]) 강조를 거둔다. */
    var asking by mutableStateOf<String?>(null); private set
    fun asked() { if (asking == null) return; asking = null; light(null) }

    // ── 카드 ──
    fun askRemove(id: String? = kept.picked) {
        val n = state.node(id) ?: return
        val i = n.info
        val name = "「${i.name.cut()}」"
        val body = when { i.isText -> "카드의 글도 함께 삭제"; i.kind == CardInfo.Kind.Lost -> "이미 삭제된 페이지의 카드"; i.kind == CardInfo.Kind.Chapter -> "장은 그대로"; else -> if (isNote) "메모는 그대로" else "페이지와 관계는 그대로" }
        out.ask(if (i.isText) "$name 삭제" else "$name ${word}에서 빼기", body, if (i.isText) "삭제" else "빼기", danger = i.isText) {
            if (kept.picked == n.id) pick(null)
            desk.edit { it.without(n.id) }?.let { step -> out.tell(if (i.isText) "글 카드 삭제됨" else "$name 뺌", "되돌리기") { revert(step) } }
        }
    }

    // ── 글 카드 ──
    private var origin: Board? = null
    private var saving: Job? = null

    /** 빈 곳을 꾹 누른 자리에 글 카드. */
    override fun hold(x: Float, y: Float) = addText(x, y)
    fun addText(x: Float? = null, y: Float? = null, link: String? = null) {
        endText(); if (linking) leaveLink()
        val id = Ids.node()
        val s = view.seen()
        val base = state.node(link)
        val taken = state.order.map { it.spot() }
        val (px, py) = if (x != null && y != null) x to y else freeSpot(taken, base?.toX ?: s.x, if (base != null) base.toY + 88f else s.y, 88f, CARD_H / 2)
        val was = desk.board()
        if (!desk.quiet { b -> b.put(Item.Text(""), px, py, id).let { if (link != null) it.joined(link, id, "", Way.Out) else it } }) return
        kept.line = null; light(null); kept.picked = id; kept.draft = TextFieldValue(""); kept.base = ""; origin = was; kept.writing = id
    }
    fun editText(id: String? = kept.picked) {
        val n = state.node(id) ?: return
        if (!n.info.isText || !canEdit) return
        endText()
        kept.picked = n.id; kept.line = null; light(null)
        kept.draft = TextFieldValue(n.info.title, TextRange(n.info.title.length)); origin = desk.board(); kept.base = origin?.map?.node(n.id)?.text.orEmpty(); kept.writing = n.id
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
    /** 쓰던 글과 고치던 이름을 저장소로. 여러 번 불려도 괜찮다. */
    fun flush() {
        // 같은 이름의 선이 있어 하나로 합쳐질 이름은 끝맺을 때만 적는다. 쓰다 만 이름에 다른 선이 먹히지 않게.
        if (kept.renaming) written()?.let { l -> desk.quiet { b -> b.renamed(l, kept.label).takeIf { it.map.canvas.edges.size == b.map.canvas.edges.size } ?: b } }
        saveText()
    }
    /** 쓰던 글을 적는다. 그 사이 웹이나 다른 화면이 같은 카드를 고쳤거나 지웠으면 그것은 그대로 두고, 쓰던 글은 옆의 새 카드로 살린다. */
    private fun saveText() {
        val id = kept.writing ?: return
        val text = kept.draft.text
        val now = desk.board().map
        val node = now.node(id); val there = node?.text.orEmpty()
        when {
            node != null && (there == kept.base || there == text) -> if (there == text || desk.quiet { it.written(id, text) }) kept.base = text
            // 여기서 고친 것이 없으면 다른 곳의 것을 따른다.
            text == kept.base || text.isBlank() -> if (node != null) { kept.draft = TextFieldValue(there, TextRange(there.length)); kept.base = there }
            else -> {
                val taken = state.order.map { it.spot() }
                val was = state.node(id)
                val (x, y) = freeSpot(taken, was?.toX ?: view.seen().x, was?.toY ?: view.seen().y, 88f, max(was?.hh ?: 0f, CARD_H / 2))
                val new = Ids.node()
                if (!desk.quiet { it.put(Item.Text(text), x, y, new) }) return
                kept.picked = new; kept.writing = new; kept.base = text
                out.tell(if (node != null) "다른 곳에서 고친 글 유지 · 쓰던 글은 옆에 추가됨" else "다른 곳에서 삭제된 카드 · 쓰던 글은 옆에 추가됨")
            }
        }
    }
    /** 고칠 수 없게 되었다(웹 편집 시작). 글은 그 직전에 [flush]로 적혔으니 하던 일을 거두기만 한다. */
    fun halt() {
        saving?.cancel(); letting?.cancel(); origin = null
        kept.writing = null; quitRename(kept.label.trim())
        leaveLink()
    }
    /** 쓰던 글과 고치던 이름을 끝맺는다. 다른 일은 모두 이것부터 하고 시작한다. */
    fun endText() {
        letting?.cancel(); freed = null; kept.listed = false
        if (kept.renaming) endRename()
        if (kept.writing == null) return
        saving?.cancel()
        val was = origin ?: desk.board(); origin = null
        saveText()
        val id = kept.writing ?: return
        val blank = kept.draft.text.isBlank(); kept.writing = null
        // 아무것도 쓰지 않은 글 카드는 남기지 않는다.
        if (blank) { desk.quiet { it.without(id) }; if (kept.picked == id) kept.picked = null }
        desk.mark(was)
    }
}

/** 확인 창 · 알림에 넣을 만큼만. */
internal fun String.cut(max: Int = 16) = if (length > max) take(max).trimEnd() + "…" else this
