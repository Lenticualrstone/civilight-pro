package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.Backlinks
import app.civilight.pro.core.designsystem.BalloonState
import app.civilight.pro.core.designsystem.Crumb
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvBack
import app.civilight.pro.core.designsystem.CvEmpty
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalOverlay
import app.civilight.pro.core.designsystem.NoticeRoom
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.has
import app.civilight.pro.core.designsystem.rememberReorder
import app.civilight.pro.core.designsystem.watchOutside
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.FindSheet
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalInPane
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.OnFindKey
import app.civilight.pro.core.ui.Opening
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.RichClipboard
import app.civilight.pro.core.ui.SaveStrip
import app.civilight.pro.core.ui.childEvents
import app.civilight.pro.core.ui.imeTargetBottom
import app.civilight.pro.core.ui.isHeld
import app.civilight.pro.core.ui.isUndo
import app.civilight.pro.core.ui.pagePadding
import app.civilight.pro.core.ui.rememberNewPage
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberReadOnly
import app.civilight.pro.core.ui.rememberTones
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** 옆에 세우는 속성의 폭과 본문과의 틈. */
private val SideWidth = 232.dp
private val SideGap = 32.dp
/**
 * 펼친 화면(840부터)에서 본문 자리가 이보다 넓을 때만 속성을 옆에 세운다(232 + 틈 32를 빼고도 본문이 440). 세로로 펼친 화면(600–839)은 한 줄기.
 * 사이드바가 보이는 폴드에서는 속성이 제목 아래로 내려가 본문이 폭을 다 쓰고, 사이드바를 접으면 다시 옆에 선다.
 */
private val SideFrom = 704.dp

@Composable
internal fun PageDetailScreen(key: PageKey) {
    val store = rememberProjectStore(key.projectId)
    val pages by store.pages.collectAsState()
    val loaded by store.loaded.collectAsState()
    val live = pages.firstOrNull { it.id == key.pageId }
    val stored = lastSeen(key.pageId, live)
    if (stored == null) { Lost(loaded); return }
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val shell = LocalShell.current
    val copy = LocalAppCopy.current
    val meta by store.meta.collectAsState()
    val tones = rememberTones(store)
    val readOnly = rememberReadOnly(store)
    val desk = rememberPageDesk(store, key.pageId, note = false)
    FollowStore(desk, stored, readOnly)
    LaunchedEffect(key.pageId) { app.session.touchRecent(key.projectId, "page", key.pageId) }

    val p = desk.page ?: stored
    val edit = !readOnly && !p.locked && live != null
    val categories = meta?.categories.orEmpty()
    val kind = categories.firstOrNull { it.id == p.kind }?.name.orEmpty()
    val numbers = remember(p.blocks) { numbersOf(p) }
    // 이름은 지금 고치는 것이 먼저: 제목을 바꾸는 동안에도 제 이름을 가리킨 링크가 따라간다.
    val ctx = rememberRichCtx(pages, numbers)
    val fresh = rememberSaveable(key.pageId) { isUnwritten(p) && p.infobox.isEmpty() }
    val hints = remember(p.kind, p.blocks) { templateHintsFor(p, store.templateHints(p.kind)) }
    val others = remember(pages, key.pageId) { pages.filter { it.id != key.pageId } }
    val links by produceState<Backlinks?>(null, key.pageId, others) { value = runCatching { store.backlinks(key.pageId) }.getOrNull() ?: value }
    val tieList = remember(p.relations, others) { tiesOf(p, others + p) }
    val kids = remember(p.kind, others) { if (p.isEvent) childEvents(others, p.id) else emptyList() }
    val near = remember(links, tieList, kids) { otherLinks(links?.pages.orEmpty(), tieList.map { it.page.id }.toSet(), kids.map { it.id }.toSet()) }
    // 펼친 화면은 쓰던 글을 두고 옆에서 본다. 접은 화면에는 옆이 없으니 바로 그 페이지로, 뒤로 가면 보던 자리.
    val calls = rememberEditorCalls(desk) { id -> PageKey(key.projectId, id).let { if (shell.wide) shell.peek(it) else nav.go(it) } }
    LaunchedEffect(key.pageId) { if (Opening.take(key.pageId) && edit) calls.start() }
    desk.env.onGraph = { calls.leave(); nav.switchTo(NodesKey(key.projectId, focusPageId = key.pageId)) }

    // ── 찾기 ──
    var finding by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    val inPane = LocalInPane.current
    val foundPage = rememberNewPage(LocalAppContainer.current) { made -> calls.away(); nav.go(if (made.isChapter) ChapterKey(made.projectId, made.id) else PageKey(made.projectId, made.id)) }
    fun find(byKey: Boolean) { writing = calls.aside() || byKey; finding = true }
    if (!inPane) OnFindKey { find(true) }

    PageFrame(
        desk, p, pages, categories, ctx, edit, calls, name = "page:${key.pageId}",
        bar = { named ->
            PageBar(
                if (named) p.title.ifBlank { "이름 없음" } else "",
                crumbs = listOf(Crumb(copy.wiki) { calls.leave(); nav.go(WikiKey(key.projectId)) }, Crumb(kind.ifEmpty { "페이지" }) { calls.leave(); nav.go(WikiKey(key.projectId, p.kind)) }, Crumb(p.title.ifBlank { "이름 없음" })),
            ) { PageBarActions(desk, p, readOnly, edit, calls) { find(false) } }
        },
        head = { side ->
            item("~제목") {
                PageHead(p, kind, desk.env, ctx, tones, edit, { desk.portrait = true }, { calls.toFirst() })
            }
            if (!side) item("~속성") { PageProps(p, pages, desk.env, ctx, edit, fresh, calls.props, Modifier.padding(top = 12.dp)) }
        },
        side = { PageProps(p, pages, desk.env, ctx, edit, fresh, calls.props) },
        hint = { b -> hints[b.id] ?: "내용 입력".takeIf { isUnwritten(p) } },
        tail = { gap ->
            if (edit && isUnwritten(p)) item("~시작") { Starters(desk) }
            footnotes(desk, p, numbers, ctx, gap, edit)
            val quiet = p.isEvent || isUnwritten(p)
            ties(tieList, edit && !quiet, gap, store, tones, { calls.open(it) }, { desk.pick = PagePick("관계 추가", tie = true) }) { desk.tie = TieEdit(it.page, it) }
            children(kids, copy.subEvents, gap) { calls.open(it) }
            backlinks(links?.chapters.orEmpty(), near, gap, store, tones, { calls.leave(); nav.go(ChapterKey(key.projectId, it.chapter.id, it.firstBlockId)) }) { calls.open(it) }
        },
        tailKeys = buildList {
            if (edit && isUnwritten(p)) add("~시작")
            if (p.footnotes.isNotEmpty()) { add("~각주"); notesInOrder(p, numbers).forEach { add("각주:${it.id}") } }
        },
    )
    PageSheets(desk, p, pages, categories, ctx, tones, edit, calls, tieList)
    FindSheet(
        finding, { finding = false }, store, key.pageId, writing,
        onPage = { finding = false; if (it.id != key.pageId) { calls.away(); nav.go(PageKey(key.projectId, it.id)) } },
        onChapter = { finding = false; calls.away(); nav.go(ChapterKey(key.projectId, it.id)) },
        onMake = if (readOnly) null else ({ name -> finding = false; foundPage.open(key.projectId, title = name) }),
        onBody = { finding = false; calls.away(); nav.go(SearchKey(key.projectId, it)) },
    )
}

/** 지운 페이지는 화면이 물러나는 동안 마지막 모습을 그대로 둔다. 그래도 남아 있으면(다른 곳에서 지움) null. */
@Composable
internal fun lastSeen(id: String, now: WikiPage?): WikiPage? {
    var last by remember(id) { mutableStateOf(now) }
    SideEffect { if (now != null) last = now }
    LaunchedEffect(id, now == null) { if (now == null) { delay(600); last = null } }
    return now ?: last
}

/** 새 페이지의 첫 걸음 셋. 무엇이든 적으면 사라진다. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Starters(desk: PageDesk) = FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
    SecondaryButton("소개", {
        val body = textBlock()
        desk.draft.blocks { listOf(textBlock("소개", PageBlock.Section), body) }
        desk.ed.focus(body.id, 0)
    }, icon = Ic.Text)
    SecondaryButton("이미지", { desk.image = ImageAsk(null, null, null) }, icon = Ic.Image)
    SecondaryButton("관계", { desk.pick = PagePick("관계 추가", tie = true) }, icon = Ic.Link)
}

@Composable
private fun Lost(loaded: Boolean) {
    val nav = LocalNavigator.current
    Column(Modifier.fillMaxSize()) {
        PageBar("")
        if (loaded) CvEmpty("페이지 없음", "삭제되었거나 이 프로젝트에 없는 페이지") { SecondaryButton("뒤로", { nav.back() }) }
    }
}

/**
 * 페이지와 메모가 함께 쓰는 틀: 위 막대 · 본문 목록 · 키보드 위 막대 · 이름 후보.
 * 폭이 바뀌어도 목록과 막대는 같은 자리에 남아, 접고 펴도 쓰던 글과 보던 자리가 이어진다.
 */
@Composable
internal fun PageFrame(
    desk: PageDesk, p: WikiPage, pages: List<WikiPage>, categories: List<Category>, ctx: RichCtx, edit: Boolean, calls: EditorCalls, name: String,
    bar: @Composable (named: Boolean) -> Unit, head: LazyListScope.(side: Boolean) -> Unit, side: (@Composable () -> Unit)?, hint: (PageBlock) -> String?, tail: LazyListScope.(gap: Dp) -> Unit, tailKeys: List<String>,
) {
    val ed = desk.ed
    val density = LocalDensity.current
    val copy = LocalAppCopy.current
    val tones = rememberTones(desk.store)
    val gutter = Cv.gutter
    val wide = Cv.frame.wide
    val overlay = LocalOverlay.current
    var split by remember { mutableStateOf(side != null && wide) }

    // ── 차례와 보던 자리 ──
    var moving by remember { mutableStateOf<List<String>?>(null) }
    val blocks = remember(p.blocks, moving) { moving?.let { ids -> val by = p.blocks.associateBy { it.id }; ids.mapNotNull(by::get).takeIf { it.size == p.blocks.size } } ?: p.blocks }
    val heads = if (desk.note) emptyList() else if (split) listOf("~제목") else listOf("~제목", "~속성")
    val keys = remember(blocks, heads, tailKeys) { heads + blocks.map { it.id } + tailKeys }
    val list = rememberKeptList(name, keys)
    val reading = remember(list) { ReadingLine(list) }
    val reorder = rememberReorder(
        list,
        onMove = { a, b ->
            val now = moving ?: p.blocks.map { it.id }
            val from = now.indexOf(a); val to = now.indexOf(b)
            if (from < 0 || to < 0) false else { moving = now.moved(from, to); true }
        },
        onDrop = { moving?.let(desk::order); moving = null },
        // 놓지 않고 손짓을 빼앗겼으면(접고 펴기 · 시스템 손짓 · 잠김) 옮기지 않은 것이다.
        onCancel = { moving = null },
    )

    // ── 커서 ──
    val focus = LocalFocusManager.current
    EndWithKeyboard(ed, LocalWindowInfo.current.containerSize) { desk.closeNote(back = false); focus.clearFocus() }
    KeepCursor(ed)
    CvBack(ed.noting != null) { desk.closeNote() }
    CvBack(ed.asking != null) { ed.asking = null }
    LaunchedEffect(ed.want, keys) {
        val w = ed.want ?: return@LaunchedEffect
        // 칸이 화면 밖이면 데려온다. 놓인 칸은 스스로 커서를 받는다.
        withFrameNanos { }
        withFrameNanos { }
        if (ed.want !== w || w.field in ed.fields || w.field.startsWith(NoteField)) return@LaunchedEffect
        val at = keys.indexOf(if (w.field == TitleField) "~제목" else if (w.field.startsWith("@")) "~속성" else w.field.substringBefore(':'))
        if (at >= 0) list.scrollToItem(at, -list.layoutInfo.viewportSize.height / 3) else ed.want = null
    }
    var had by remember { mutableStateOf(false) }
    val writing = edit && (ed.block != null || (had && (overlay.open || ed.want != null)))
    SideEffect { had = writing || ed.noting?.back != null }
    // 키보드 위에 설 것: 적는 각주 · 서식 막대([Unit]) · 없음. 다 적은 각주의 칸은 커서가 쓰던 문장으로 옮겨 간 뒤에 거둔다 — 초점이 끊기면 키보드가 접혔다 오른다.
    val noted = remember { arrayOfNulls<NoteEdit>(1) }
    val dock: Any? = if (!edit) null else ed.noting ?: noted[0]?.takeIf { ed.want != null && ed.active == it.field } ?: if (writing) Unit else null
    SideEffect { noted[0] = dock as? NoteEdit }
    LaunchedEffect(dock == null) { if (dock == null && ed.active?.startsWith(NoteField) == true) focus.clearFocus() }
    // 빈자리를 눌러 만든 빈 블록은 커서가 떠나면 남기지 않는다.
    LaunchedEffect(ed.active, ed.want, overlay.open) { if (desk.spare != null && ed.active != desk.spare && ed.want == null && !overlay.open) { delay(300); desk.dropSpare() } }

    // ── 각주 ──
    val balloon = remember { BalloonState() }
    var body by remember { mutableStateOf(Rect.Zero) }
    val lift = with(density) { 8.dp.toPx() }
    val calm = Cv.reducedMotion
    val places by rememberUpdatedState(keys)
    /** 본문의 번호를 보이는 자리로. [center]면 화면의 45% 높이로 바로, 아니면 가려진 만큼만. */
    suspend fun bring(l: NoteLit, center: Boolean) {
        if (ed.seatOf(l) == null) {
            val at = places.indexOf(l.field.substringBefore(':'))
            if (at < 0) return
            val down = -(list.layoutInfo.viewportSize.height * 0.45f).toInt()
            if (list.layoutInfo.visibleItemsInfo.none { it.index == at }) list.scrollToItem(at, down)
            withTimeoutOrNull(600) { snapshotFlow { ed.seatOf(l) }.first { it != null } }
        }
        val r = ed.seatOf(l) ?: return
        val by = if (center) r.center.y - (body.top + body.height * 0.45f) else if (r.bottom > body.bottom - lift) r.bottom - body.bottom + lift else if (r.top < body.top + lift) r.top - body.top - lift else 0f
        if (abs(by) > 1f) { if (center || calm) list.scrollBy(by) else list.animateScrollBy(by, CvMotion.quick(0.5f)) }
    }
    LaunchedEffect(ed.lit == null) { if (ed.lit == null) ed.litAt = null }
    // 적는 도중에 잠기거나 웹에서 편집하기 시작하면 막대를 거둔다. 적은 글은 초안이 쥐고 있다.
    LaunchedEffect(edit) { if (!edit) desk.closeNote(back = false) }
    LaunchedEffect(desk.seek) {
        val s = desk.seek ?: return@LaunchedEffect
        bring(s.lit, center = true)
        delay(CvMotion.POINT)
        if (ed.flash == s.lit) ed.flash = null
        if (desk.seek === s) desk.seek = null
    }
    val ime = WindowInsets.ime
    val imeTo = imeTargetBottom()
    LaunchedEffect(ed.noting, imeTo) {
        val l = ed.noting?.lit ?: return@LaunchedEffect
        // 화면 밖의 번호는 먼저 데려와 키보드가 오른 뒤에 또 넘기지 않는다. 보이던 것은 키보드가 다 올라와 본문의 높이가 정해진 뒤에.
        if (ed.seatOf(l) == null) bring(l, center = false)
        withTimeoutOrNull(1200) { snapshotFlow { ime.getBottom(density) }.first { it == imeTo } }
        withFrameNanos { }
        bring(l, center = false)
    }

    val named by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 0 || (list.layoutInfo.visibleItemsInfo.firstOrNull()?.let { list.firstVisibleItemScrollOffset > it.size - 16 } ?: false) } }
    RichClipboard(p.id, { ctx.names[it] }, { ctx.notes[it] }, whole = ed::whole) { BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = maxWidth
        val room = full - gutter * 2
        val two = side != null && wide && room >= SideFrom && density.fontScale < 1.5f
        SideEffect { split = two }
        // [keys]는 한 번 늦게 따라오므로 지금 짜는 차례를 따로 넘긴다.
        reading.keys = (if (desk.note) emptyList() else if (two) listOf("~제목") else listOf("~제목", "~속성")) + blocks.map { it.id } + tailKeys
        reading.hold = ed.block
        reading.margin = with(density) { CursorLine.toPx() }
        // 각주를 적는 칸은 목록 밖에, 옆에 세운 속성은 제 칸에 있다.
        reading.cursor = { ed.active?.takeIf { !it.startsWith(NoteField) && !(two && it.startsWith("@prop")) }?.let { ed.fields[it] }?.cursorAt?.invoke() }
        val column = (if (two) room - SideWidth - SideGap else room).coerceAtMost(Cv.readable)
        val whole = if (two) column + SideGap + SideWidth else column
        val left = gutter + (room - whole) / 2
        // 위의 띠와 각주 막대는 본문과 같은 끝선에서 시작한다. 너무 길어지면 본문의 폭까지만.
        val band = Modifier.padding(start = left).width(if (whole > Cv.readable) column else whole)
        Column(
            // 칸이 저마다 가진 되돌리기 대신 페이지의 것을 쓴다: 다른 블록에서 한 일까지 차례로.
            Modifier.onPreviewKeyEvent { e -> edit && e.isUndo && true.also { if (e.type == KeyEventType.KeyDown && !e.isHeld()) desk.draft.undo() } }
            // 각주를 읽거나 적는 동안 다른 곳을 누르면 닫는다. 다른 번호를 누른 것은 옮겨 간 것이다.
            .fillMaxSize().watchOutside(
                ed.guarded, { ed.reading ?: ed.noting }, drags = ed.reading != null,
                inside = { at -> if (ed.reading != null) balloon.has(at) else ed.noteAt.contains(at) || ed.askAt.contains(at) },
            ) { ed.reading = null; desk.closeNote() },
        ) {
            bar(named)
            SaveStrip(desk.store, band.padding(vertical = 8.dp), list)
            PageStrips(desk, p, band.padding(vertical = 8.dp))
            // 키보드가 오르내리면 이 자리의 높이가 매 장면 바뀐다. BoxWithConstraints로 감싸면 그때마다 본문을 모두 다시 짠다.
            Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { body = it.boundsInWindow() }) {
                val pad = pagePadding(top = if (wide) 24.dp else 16.dp)
                val gap = if (wide) 24.dp else 16.dp
                val line = with(density) { CursorLine.toPx() }
                val tall = with(density) { Cv.type.title.lineHeight.toPx() * 1.2f }
                CompositionLocalProvider(LocalBringIntoViewSpec provides remember(line, tall, ed) { CursorBand(line, tall) { ed.active != null } }) {
                    LazyColumn(Modifier.fillMaxSize().keeps(reading).belowTap(list, edit) { if (!ed.guarded) desk.writeAtEnd() }, list, PaddingValues(start = left, end = full - left - column, top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding())) {
                        head(two)
                        blocks.forEachIndexed { i, b ->
                            item(b.id, contentType = "블록") {
                                val m = desk.menu?.takeIf { it.id == b.id }
                                BlockItem(
                                    b, i == 0, if (i == 0 && !desk.note) (if (two) gap else 12.dp) else blockGap(blocks.getOrNull(i - 1), b, desk.note, wide), desk.env, ctx, reorder, edit, m != null, hint(b), tones,
                                    desk::step,
                                ) { BlockMenus(desk, b, m, i, blocks.size, copy) }
                            }
                        }
                        tail(gap)
                        if (edit && !desk.note) item("~추가") { QuietButton("블록 추가", { desk.adding = "" }, Modifier.padding(top = 8.dp), icon = Ic.Plus, edge = EdgeAlign.Start) }
                    }
                    if (two) Beside(list, left + column + SideGap, pad, side!!)
                }
                if (edit) AskCard(ed, pages, categories, p.id, { ask, x -> calls.fill(ask, x) }, if (desk.note) null else ({ ask -> calls.fresh(ask) }))
                NoteBalloon(desk, balloon, p, ctx.notes, ctx, edit)
            }
            KeyboardDock<Any>(dock, { ed.active == null || ed.active == (it as? NoteEdit)?.field }) { on, live ->
                if (on is NoteEdit) NoteBar(on, desk, p, ctx.notes, ctx, band)
                else EditorBar(ed, p.blocks.firstOrNull { it.id == ed.block }?.isText == true && !(desk.note && p.blocks.firstOrNull()?.id == ed.block), calls.bar, live)
            }
        }
    } }
    if (edit && ed.noting != null) NoticeRoom(with(density) { ed.noteTall.toDp() }) else if (writing) NoticeRoom(maxOf(EditorBarHeight, with(density) { ed.barTall.toDp() }))
}

/** 마지막 것의 아래 빈자리를 눌렀을 때. 넘기는 중의 누름과 꾹 누르기는 받지 않는다. */
private fun Modifier.belowTap(list: LazyListState, on: Boolean, onTap: () -> Unit): Modifier = if (!on) this else pointerInput(list) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val info = list.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull()
        if (list.isScrollInProgress || last == null || last.index != info.totalItemsCount - 1 || down.position.y < last.offset + last.size - info.viewportStartOffset) return@awaitEachGesture
        if (withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() } != null) onTap()
    }
}

/** 본문 옆에 세운 속성. 제목 아래에서 시작해 제목이 넘어가면 위에 붙는다. 여기서 넘겨도 본문이 넘어간다. */
@Composable
private fun Beside(list: LazyListState, x: Dp, pad: PaddingValues, content: @Composable () -> Unit) {
    val top = pad.calculateTopPadding()
    Box(
        Modifier.offset {
            val first = list.layoutInfo.visibleItemsInfo.firstOrNull()
            val y = if (first != null && first.index == 0) list.layoutInfo.beforeContentPadding + first.offset + first.size + 24.dp.roundToPx() else 0
            IntOffset(x.roundToPx(), y.coerceAtLeast(top.roundToPx()))
        }.width(SideWidth).layout { m, c ->
            val b = m.measure(c.copy(minHeight = 0, maxHeight = (c.maxHeight - top.roundToPx()).coerceAtLeast(0)))
            layout(b.width, b.height) { b.place(0, 0) }
        }.scrollable(list, Orientation.Vertical, reverseDirection = true).verticalScroll(rememberScrollState()),
    ) { Box(Modifier.padding(bottom = pad.calculateBottomPadding())) { content() } }
}
