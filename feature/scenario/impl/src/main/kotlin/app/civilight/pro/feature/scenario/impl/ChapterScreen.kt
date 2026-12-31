package app.civilight.pro.feature.scenario.impl

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.Draft
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Crumb
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvBack
import app.civilight.pro.core.designsystem.CvEmpty
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.LocalOverlay
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.lineAbove
import app.civilight.pro.core.designsystem.noticeAbove
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.rememberReorder
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.FindSheet
import app.civilight.pro.core.ui.FlightSlot
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalLinkDoor
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.OnFindKey
import app.civilight.pro.core.ui.OnFlush
import app.civilight.pro.core.ui.Opening
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.ReadOnlyStrip
import app.civilight.pro.core.ui.RichClipboard
import app.civilight.pro.core.ui.SaveStrip
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.chapterName
import app.civilight.pro.core.ui.chapterSeat
import app.civilight.pro.core.ui.comma
import app.civilight.pro.core.ui.isHeld
import app.civilight.pro.core.ui.isUndo
import app.civilight.pro.core.ui.rememberNewChapter
import app.civilight.pro.core.ui.rememberNewPage
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberReadOnly
import app.civilight.pro.core.ui.rememberTextSender
import app.civilight.pro.core.ui.rememberTones
import app.civilight.pro.core.ui.rememberTrasher
import app.civilight.pro.core.ui.webEditing
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import app.civilight.pro.feature.wiki.api.PageKey
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
internal fun ChapterContent(key: ChapterKey) {
    val store = rememberProjectStore(key.projectId)
    val loaded by store.loaded.collectAsState()
    if (!loaded) { PageBar("", onBack = LocalNavigator.current::back); return }
    val chapters by store.chapters.collectAsState()
    val chapter = chapters.firstOrNull { it.id == key.chapterId }
    // 지운 장의 화면은 뒤로 가는 동안 마지막 모습으로 남는다.
    var last by remember(key.chapterId) { mutableStateOf(chapter) }
    if (chapter != null) last = chapter
    val shown = last
    if (shown == null) Column(Modifier.fillMaxSize()) {
        PageBar(LocalAppCopy.current.manuscript, crumbs = listOf(Crumb(LocalAppCopy.current.manuscript)), onBack = LocalNavigator.current::back)
        Column(Modifier.weight(1f).page()) { CvEmpty("없는 장", "삭제했거나 다른 프로젝트의 장") }
    } else {
        val ready by remember(store, shown.id) { store.blocksLoaded(shown.id) }.collectAsState()
        key(shown.id) { if (ready) Chapter(key, store, shown, remember(chapters) { chapters.filter { !it.archived }.sortedBy { it.index } }) else PageBar("", onBack = LocalNavigator.current::back) }
    }
}

/** 「옮기기」로 고르는 중인 블록과 갈 자리. */
internal data class Moving(val id: String, val to: Int)

@Composable
private fun Chapter(key: ChapterKey, store: ProjectStore, chapter: Chapter, live: List<Chapter>) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val shell = LocalShell.current
    val notice = LocalNotice.current
    val confirm = LocalConfirm.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val cid = chapter.id

    val blocks by store.blocks(cid).collectAsState()
    val pages by store.pages.collectAsState()
    val links = remember(pages) { Links(pages) { shell.peek(PageKey(key.projectId, it)) } }
    val tones = rememberTones(store)
    val cast = remember(links, tones) { Cast(links, store, tones) }
    val people = remember(pages) { pages.filter { it.kind == Category.Character && !it.archived } }
    val alive = remember(people) { people.mapTo(HashSet()) { it.id } }
    // 아직 대사가 없는 장에서도 얼굴 한 번으로 화자를 고르게, 다른 장의 화자와 인물에서 셋까지 먼저 보인다.
    val voices = remember(blocks, chapter.speakers, alive) {
        voicesOf(blocks, chapter.speakers, alive::contains).ifEmpty { (live.flatMap { it.speakers }.filter(alive::contains) + people.map { it.id }).distinct().take(3) }
    }

    val writer = remember { Writer(store, app.session, cid, tell = { notice.show(it) }, hush = { notice.clear(it) }) { text, undo -> notice.show(text, "되돌리기", undo) }.apply { restore() } }
    val pen = writer.pen
    val readOnly = rememberReadOnly(store)
    val web = webEditing()

    LaunchedEffect(voices, alive) { pen.forget(alive::contains); pen.suggest(firstVoice(blocks, voices, people.map { it.id }, alive::contains)) }
    // 다른 곳(웹 등)에서 바뀐 것을 쥔 편집에 맞춘다. 잠겨서 넣지 못한 글은 풀리면 다시.
    LaunchedEffect(blocks, chapter.order, readOnly) { writer.tidy() }
    // 글자를 칠 때마다 쓰던 글을 남긴다. 목록은 이 값을 읽지 않는다.
    LaunchedEffect(Unit) {
        var was: Pair<Draft, Block?>? = null
        snapshotFlow { pen.draft() to pen.editing }.distinctUntilChanged().collect { now ->
            writer.remember()
            if (was?.let { it.first.editing == now.first.editing && it.first.text != now.first.text } == true) writer.typed()
            was = now
        }
    }
    LaunchedEffect(cid) { app.session.touchRecent(key.projectId, "chapter", cid) }

    // ── 보던 자리 ──
    val header = !Cv.frame.compact && !Cv.frame.short
    var focused by rememberSaveable { mutableStateOf(false) }
    val list = remember { LazyListState() }
    val follow = remember { Follow(list) }
    // 「여기에 추가」가 붙은 블록은 그 표시까지 보이게.
    follow.margin = with(LocalDensity.current) { (if (pen.editing == null && pen.after != null) 28.dp else 12.dp).roundToPx() }
    remember {
        // 찾기에서 온 블록 → 편집하던 블록 · 추가할 자리 → 보던 자리.
        val target = key.focusBlockId?.takeIf { !focused } ?: pen.editing?.id ?: pen.after
        val mark = app.session.scroll(cid)
        val at = blocks.indexOfFirst { it.id == (target ?: mark?.itemId) }
        val base = if (header) 1 else 0
        follow.start = if (at < 0) Follow.Start(blocks.size + base, 0) else if (target != null) Follow.Start(at + base, middle = true) else Follow.Start(at + base, mark?.offset ?: 0)
    }
    fun look() { if (list.layoutInfo.totalItemsCount > 0) writer.look(follow.mark { id -> writer.block(id) != null }) }
    LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress }.collect { if (!it) look() } }
    OnFlush { writer.saveEdit(); writer.remember(); look() }
    DisposableEffect(writer) { onDispose { writer.leaveEdit() } }
    writer.atEnd = { follow.seesEnd }
    writer.below = { text -> notice.show(text, "보기") { scope.launch { follow.toEnd() } } }

    // ── 고르는 중인 것 ──
    val ui = remember { ChapterUi() }
    // 웹에서 바뀔 수 있으니 옛 글이나 고르던 자리를 든 채로 남지 않는다.
    LaunchedEffect(readOnly) { if (readOnly) { writer.lock(); ui.settle() } }
    LaunchedEffect(Unit) { val t = key.focusBlockId; if (t != null && !focused) { focused = true; ui.flash(t) } }
    val focus = remember { FocusRequester() }
    val overlay = LocalOverlay.current
    // 메뉴나 시트가 떠 있는 동안에는 뒤 화면이 포커스를 받지 못한다 → 다 닫힌 뒤에.
    // 닫힌 바로 그때 한 번: 시트의 입력란이 치워지기 전에 초점을 이어받아야 키보드가 접히지 않는다. 그때 받지 못했으면 다음 장면에 다시.
    fun write() {
        scope.launch {
            snapshotFlow { overlay.open }.first { !it }
            runCatching { focus.requestFocus() }
            withFrameNanos { }
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }
    // 막 만든 장이거나 쓰던 중에 넘어왔으면 입력란에 커서를 두고 키보드를 잇는다.
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val config = LocalConfiguration.current
    val keys by rememberUpdatedState(config.keyboard == Configuration.KEYBOARD_QWERTY && config.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_NO)
    // 물리 키보드로 쓰면 화면 자판이 없으므로 입력란의 커서를 본다.
    fun typing() = ime.getBottom(density) > 0 || keys && ui.inField
    LaunchedEffect(Unit) { if (Opening.take(cid) && !readOnly) write() }
    // 시트가 뜨면 뒤의 입력란은 초점을 놓는다 — 시트를 보며 친 글이 뒤의 대사로 들어가지 않게.
    // 쓰던 중이었고 시트에 검색란이 있으면 키보드를 띄운 채 초점만 그리로 옮기고, 없거나 낮은 창이면 키보드를 내린다. 닫히면 쓰던 자리로.
    val focuser = LocalFocusManager.current
    val searchable by rememberUpdatedState(!Cv.frame.short to people.isNotEmpty())
    LaunchedEffect(Unit) {
        var back = false
        snapshotFlow { ui.sheet }.collect { open ->
            if (open) {
                back = typing() || ui.finding && ui.byKey && ui.held
                ui.gone = false
                val (tall, some) = searchable
                ui.find = back && tall && (ui.linking || ui.finding || ui.speakers != null && some) || ui.finding && ui.byKey
                // 이름 시트의 칸은 스스로 초점을 받는다.
                if (!ui.find && ui.rename == null) { focuser.clearFocus(); keyboard?.hide() }
            } else { ui.find = false; if (back) { back = false; if (!ui.gone) write() } }
        }
    }
    LaunchedEffect(pen.editing?.id, pen.after) { follow.hold = pen.editing?.id ?: pen.after }

    CvBack(!readOnly && (ui.moving != null || pen.editing != null || pen.after != null)) {
        when {
            ui.moving != null -> ui.moving = null
            pen.editing != null -> writer.leaveEdit()
            else -> pen.insertAfter(null)
        }
    }

    val index = live.indexOfFirst { it.id == cid }.let { if (it < 0) chapter.index else it }
    val label = chapterLabel(index, chapter.title)
    val order = remember { mutableStateOf<List<String>?>(null) }
    val lines = remember(blocks) { linesOf(blocks) }
    val reorder = rememberReorder(
        list,
        onMove = { a, b -> moved(order.value ?: blocks.map { it.id }, a as String, b as? String ?: "")?.let { order.value = it; true } ?: false },
        onDrop = { id -> order.value?.indexOf(id)?.let { to -> if (writer.move(id as String, to)) ui.dropped = id else order.value = null } },
        onCancel = { order.value = null },
    )
    LaunchedEffect(blocks) { if (reorder.dragging == null) order.value = null }
    LaunchedEffect(reorder.landings) { if (reorder.landed != null && reorder.landed == ui.dropped) { ui.dropped = null; writer.light(reorder.landed as String) } }

    // ── 다른 장으로 ──
    val others = remember(live, cid) { live.filter { it.id != cid } }
    fun sendTo(id: String, to: String): Boolean = writer.sendTo(id, to, chapterLabel(live.indexOfFirst { it.id == to }, ""))
    val carry = rememberCarry(
        Cv.frame.wide, takes = { k -> others.any { chapterSeat(it.id) == k } }, lineOf = { id -> lines.firstOrNull { it.block.id == id } },
        give = { id, seat -> others.firstOrNull { chapterSeat(it.id) == seat }?.let { sendTo(id, it.id) } == true }, leave = { order.value = null },
    )

    val trash = rememberTrasher(app)
    val export = rememberTextSender()
    val newPage = rememberNewPage(app) { made -> ui.pick(made.id, writer) }
    val newChapter = rememberNewChapter(store, { nav.replace(ChapterKey(key.projectId, it)) }) { gone -> if ((nav.current as? ChapterKey)?.chapterId == gone) nav.replace(ChapterKey(key.projectId, cid)) }
    // 찾기에서 만든 페이지는 쓰던 장을 두고 옆에서 본다.
    val foundPage = rememberNewPage(app) { made -> if (made.isChapter) nav.replace(ChapterKey(key.projectId, made.id)) else shell.peek(PageKey(key.projectId, made.id)) }
    fun delete(b: Block) { writer.saveEdit(); trash.block(store, cid, writer.block(b.id) ?: b) { restore -> writer.deleted(b.id, restore) } }
    fun find(byKey: Boolean) { ui.held = ui.inField; ui.typing = typing() || ui.inField; ui.byKey = byKey; ui.finding = true }
    OnFindKey { find(byKey = true) }
    fun open(c: Chapter) { if (ui.typing) Opening.mark(c.id); nav.replace(ChapterKey(key.projectId, c.id)) }
    val next = live.getOrNull(live.indexOfFirst { it.id == cid } + 1)?.takeIf { it.id != cid && live.any { l -> l.id == cid } }

    // 입력란 밖에 초점이 있을 때의 Ctrl + Z. 입력란의 것은 막대가 먼저 받는다.
    Column(Modifier.fillMaxSize().onKeyEvent { e -> e.isUndo && e.type == KeyEventType.KeyDown && !e.isHeld() && ui.moving == null && writer.canUndo.also { if (it) writer.undo() } }) {
        Box {
            val copy = LocalAppCopy.current
            val roomy = !Cv.frame.compact && LocalDensity.current.fontScale < 1.3f
            PageBar(
                label,
                crumbs = listOf(Crumb(copy.manuscript) { nav.go(ManuscriptKey(key.projectId)) }, Crumb(chapterLabel(index, ""))),
                onTitle = { ui.typing = typing(); ui.chapters = true }, titleLabel = "장 목록", titleOpen = ui.chapters,
            ) {
                val chars = remember(blocks, links) { charsOf(blocks, links::title) }
                if (blocks.isNotEmpty() && roomy) Text("${chars.comma()}자", Modifier.padding(horizontal = 8.dp), style = Cv.type.caption, color = Cv.colors.sub, maxLines = 1)
                FlightSlot(store)
                // 자리를 지키고, 할 수 없으면 흐리게만.
                if (!readOnly) IconBtn(Ic.Undo, "되돌리기", { writer.undo() }, enabled = writer.canUndo && ui.moving == null)
                IconBtn(Ic.Search, "페이지와 장 찾기", { find(byKey = false) })
                Box {
                    IconBtn(Ic.More, "더 보기", { ui.typing = typing(); ui.more = true })
                    val door = LocalLinkDoor.current
                    CvMenu(ui.more, { ui.more = false }, buildList {
                        if (door != null) add(MenuItem(door.title, Ic.Globe) { door.start() })
                        if (!readOnly) add(MenuItem("장 이름 변경", Ic.Pen) { ui.rename = chapter })
                        // 할 수 없는 줄은 흐리게 둔다. 빠지면 아래의 줄이 올라와 외운 자리에서 다른 것이 눌린다.
                        add(MenuItem("다음 장", Ic.Right, enabled = next != null) { next?.let(::open) })
                        add(MenuItem("맨 위로", Ic.Up, enabled = list.canScrollBackward) { scope.launch { follow.toTop() } })
                        add(MenuItem("내보내기", Ic.Download, enabled = blocks.isNotEmpty()) { export(chapterText(label, blocks, links::title)) })
                        if (!readOnly) {
                            if (chapter.archived) add(MenuItem("복원", Ic.Undo) {
                                val name = chapterName(chapter.title).ifEmpty { label }
                                confirm.ask("「$name」 복원", "${copy.manuscript} 목록으로", "복원") { notice.show(if (store.setChapterArchived(cid, false)) "「$name」 복원됨" else "복원하지 못함 · 읽기 전용이거나 웹에서 편집 중") }
                            }) else add(MenuItem("보관함으로 이동", Ic.Drop) { store.shelve(cid, notice) })
                            add(MenuItem("삭제", Ic.Trash, danger = true) { writer.saveEdit(); trash.chapter(store, chapter.copy(index = index), blocks.size) { pen.end(); nav.back() } })
                        }
                    }, title = "더 보기")
                }
            }
            // 메뉴가 제목 아래에 놓이도록 제목이 놓인 자리만 잡아 준다.
            Box(Modifier.matchParentSize().padding(start = 56.dp, end = 160.dp)) {
                ChapterMenu(ui.chapters, { ui.chapters = false }, live, cid, !readOnly, { open(it) }, newChapter) { ui.ordering = true }
            }
        }
        SaveStrip(store, Modifier.page().padding(vertical = 8.dp), list)
        BlockListPane(
            Modifier.weight(1f).fillMaxWidth(), lines, order.value, list, follow, reorder, writer, ui, cast, links, voices, chapter, index, header, edit = !readOnly,
            // 사이드바가 나란히 보이는 화면에서만 끌어 보낸다. 접은 화면은 메뉴로.
            carry = carry.takeIf { Cv.frame.wide && !shell.shut && !readOnly && others.isNotEmpty() }, elsewhere = others.isNotEmpty(),
            onPage = { shell.peek(PageKey(key.projectId, it)) }, onBegin = { b, at -> writer.begin(b, at); write() }, onAfter = { if (pen.editing != null) writer.leaveEdit(); pen.insertAfter(it.id); write() },
            next = next?.let { n -> { ui.typing = typing(); open(n) } }, nextName = next?.let { n -> chapterName(n.title).ifEmpty { chapterLabel(live.indexOf(n), "") } }.orEmpty(),
            onNew = newChapter.takeIf { !readOnly && !chapter.archived },
            // 고치던 글도 휴지통에 함께 담기게 먼저 저장한다. 확인 창에서 그만두면 편집은 이어진다.
            onDelete = ::delete,
        )
        // 막대가 바뀌어도 본문과의 선은 한 줄로 그대로 있다. 띠만 있는 자리에서는 아래에 글이 더 남았을 때만 보인다.
        val more by remember(list) { derivedStateOf { list.canScrollForward } }
        // 막대는 키보드의 높이를 스스로 더하므로, 크기를 한 장면이라도 늦추는 것으로 감싸지 않는다.
        Box(Modifier.fillMaxWidth().noticeAbove().lineAbove(if (more || !readOnly) Cv.colors.line else Color.Transparent)) {
            val m = ui.moving
            when {
                web -> BarRoom()
                readOnly -> BarRoom { ReadOnlyStrip() }
                m != null -> MoveBar(m.to > 0, m.to < blocks.lastIndex, m.to != blocks.indexOfFirst { it.id == m.id }, { d -> ui.moving = m.copy(to = (m.to + d).coerceIn(blocks.indices)) }, { ui.moving = null }) {
                    if (writer.move(m.id, m.to)) { writer.sent = Writer.Sent(m.id, light = true); writer.trailing = true }
                    ui.moving = null
                }
                // 복사한 글에 링크의 기호가 나가지 않고, 앱에서 복사한 링크는 붙여도 링크로 남는다.
                else -> RichClipboard(null, { links.title(it) }, literal = true) {
                    Composer(pen, voices, alive, cast, rememberLinkLook(links), focus, remember { ComposerActs({ writer.send() }, { writer.cancel() }, { pen.speak(it) }, { ui.speakers = "" }, { ui.linking = true }, { writer.canUndo.also { if (it) writer.undo() } }) }, { ui.inField = it }) {
                        pen.editing?.let { b -> EditMore(b, ui, writer, onLink = { ui.linking = true }, onDelete = ::delete) }
                    }
                }
            }
        }
    }

    val people2 = remember(voices, people) { voices.mapNotNull { v -> people.firstOrNull { it.id == v } } }
    SpeakerSheet(ui.speakers != null, { ui.speakers = null }, store, tones, people2, people, ui.speakers.let { t -> if (t.isNullOrEmpty()) pen.speaker else blocks.firstOrNull { it.id == t }?.speaker }, ui.find, { ui.pick(it.id, writer) }) { name ->
        newPage.open(key.projectId, Category.Character, fixed = true, title = name)
    }
    PageSheet(ui.linking, { ui.linking = false }, "페이지 링크", store, tones, pages, ui.find) { ui.linking = false; pen.insert(WikiText.linkToken(it.id)) }
    FindSheet(
        ui.finding, { ui.finding = false }, store, cid, ui.find, remember(people2, blocks) { people2.filter { p -> blocks.any { it.speaker == p.id } } },
        // 페이지는 쓰던 장을 두고 옆에서. 닫으면 쓰던 자리로 돌아온다.
        onPage = { ui.finding = false; shell.peek(PageKey(key.projectId, it.id)) },
        onChapter = { ui.finding = false; if (it.id != cid) { ui.gone = true; open(it) } },
        onMake = if (readOnly) null else ({ name -> ui.finding = false; foundPage.open(key.projectId, title = name) }),
        onBody = { ui.gone = true; ui.finding = false; nav.go(SearchKey(key.projectId, it)) },
    )
    SendSheet(ui.sending != null, { ui.sending = null }, live, cid) { c ->
        val id = ui.sending
        ui.sending = null
        if (id != null) sendTo(id, c.id)
    }
    OrderSheet(ui.ordering, { ui.ordering = false }, store, live)
    RenameSheet(ui.rename, { ui.rename = null }) { c, t -> store.rename(c.id, t.ifEmpty { chapterLabel(index, "") }, notice) }
}
