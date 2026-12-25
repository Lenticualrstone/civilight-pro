package app.civilight.pro.feature.scenario.impl

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Crumb
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvBack
import app.civilight.pro.core.designsystem.CvEmpty
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvSwap
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.LocalOverlay
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.NoticeRoom
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.rememberReorder
import app.civilight.pro.core.effects.light.ScrollLight
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalLinkDoor
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.NewChapter
import app.civilight.pro.core.ui.OnFlush
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.ReadOnlyStrip
import app.civilight.pro.core.ui.SaveSlot
import app.civilight.pro.core.ui.SaveStrip
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.comma
import app.civilight.pro.core.ui.paperBottom
import app.civilight.pro.core.ui.rememberNewPage
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberReadOnly
import app.civilight.pro.core.ui.rememberTextSender
import app.civilight.pro.core.ui.rememberTones
import app.civilight.pro.core.ui.rememberTrasher
import app.civilight.pro.core.ui.webEditing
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
    val scope = rememberCoroutineScope()
    val calm = Cv.reducedMotion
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

    val writer = remember { Writer(store, app.session, cid, notice).apply { restore() } }
    val pen = writer.pen
    val readOnly = rememberReadOnly(store)
    val web = webEditing()

    LaunchedEffect(voices, alive) { pen.forget(alive::contains); pen.suggest(firstVoice(blocks, voices, people.map { it.id }, alive::contains)) }
    LaunchedEffect(blocks) { val ids = blocks.mapTo(HashSet()) { it.id }; pen.prune(ids::contains) }
    // 글자를 칠 때마다 쓰던 글을 남긴다. 목록은 이 값을 읽지 않는다.
    LaunchedEffect(Unit) { snapshotFlow { pen.draft() to pen.editing }.distinctUntilChanged().collect { writer.remember() } }
    LaunchedEffect(cid) { app.session.touchRecent(key.projectId, "chapter", cid) }
    // 고친 글은 껍데기가 웹 편집 직전에 이미 저장했다. 웹에서 바뀔 수 있으니 옛 글을 든 채로 남지 않는다.
    LaunchedEffect(readOnly) { if (readOnly && pen.editing != null) { pen.end(); writer.remember() } }

    // ── 보던 자리 ──
    val header = !Cv.frame.compact && !Cv.frame.short
    var focused by rememberSaveable { mutableStateOf(false) }
    val list = remember { LazyListState() }
    val follow = remember { Follow(list) }
    // 「여기에 추가」가 붙은 블록은 그 표시까지 보이게.
    follow.margin = with(LocalDensity.current) { (if (pen.editing == null && pen.after != null) 28.dp else 12.dp).roundToPx() }
    remember {
        val target = key.focusBlockId?.takeIf { !focused }
        val mark = app.session.scroll(cid)
        val at = blocks.indexOfFirst { it.id == (target ?: mark?.itemId) }
        val base = if (header) 1 else 0
        follow.start = if (at < 0) Follow.Start(blocks.size + base, 0) else if (target != null) Follow.Start(at + base, middle = true) else Follow.Start(at + base, mark?.offset ?: 0)
    }
    fun look() { if (list.layoutInfo.totalItemsCount > 0) writer.look(follow.mark { id -> writer.block(id) != null }) }
    LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress }.collect { if (!it) look() } }
    OnFlush { writer.saveEdit(); writer.remember(); look() }
    DisposableEffect(writer) { onDispose { writer.leaveEdit() } }
    writer.atEnd = { follow.atEnd }
    ScrollLight(list)

    // ── 고르는 중인 것 ──
    val ui = remember { ChapterUi() }
    LaunchedEffect(Unit) { val t = key.focusBlockId; if (t != null && !focused) { focused = true; ui.flash(t) } }
    val focus = remember { FocusRequester() }
    val overlay = LocalOverlay.current
    // 메뉴나 시트가 떠 있는 동안에는 뒤 화면이 포커스를 받지 못한다 → 다 닫힌 뒤에.
    fun write() { scope.launch { snapshotFlow { overlay.open }.first { !it }; withFrameNanos { }; runCatching { focus.requestFocus() }; keyboard?.show() } }
    LaunchedEffect(pen.editing?.id, pen.after) { follow.hold = pen.editing?.id ?: pen.after }

    CvBack(ui.moving != null || pen.editing != null || pen.after != null) {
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
    )
    LaunchedEffect(blocks) { if (reorder.dragging == null) order.value = null }
    LaunchedEffect(reorder.landings) { if (reorder.landed != null && reorder.landed == ui.dropped) { ui.dropped = null; writer.light(reorder.landed as String) } }

    val trash = rememberTrasher(app)
    val send = rememberTextSender()
    val newPage = rememberNewPage(app) { made -> if (made.isChapter) nav.replace(ChapterKey(made.projectId, made.id)) else ui.pick(made.id, writer, voices) }
    fun open(c: Chapter) = nav.replace(ChapterKey(key.projectId, c.id))
    val next = live.getOrNull(live.indexOfFirst { it.id == cid } + 1)?.takeIf { it.id != cid && live.any { l -> l.id == cid } }

    Column(Modifier.fillMaxSize()) {
        Box {
            val copy = LocalAppCopy.current
            val roomy = !Cv.frame.compact && LocalDensity.current.fontScale < 1.3f
            PageBar(
                label,
                crumbs = listOf(Crumb(copy.manuscript) { nav.go(ManuscriptKey(key.projectId)) }, Crumb(chapterLabel(index, ""))),
                onTitle = { ui.chapters = true }, titleLabel = "장 목록",
            ) {
                val chars = remember(blocks, links) { charsOf(blocks, links::title) }
                if (blocks.isNotEmpty()) SaveSlot(store, prefix = if (roomy) "${chars.comma()}자 · " else "")
                if (header) IconBtn(Ic.Panel, if (shell.peek != null) "사이드 보기 닫기" else "사이드 보기", { if (shell.peek != null) shell.peek(null) else ui.side = true }, on = shell.peek != null)
                Box {
                    IconBtn(Ic.More, "더 보기", { ui.more = true })
                    val door = LocalLinkDoor.current
                    CvMenu(ui.more, { ui.more = false }, buildList {
                        if (door != null) add(MenuItem(door.title, Ic.Globe) { door.start() })
                        if (!readOnly) add(MenuItem("장 이름 변경", Ic.Pen) { ui.rename = chapter })
                        if (next != null) add(MenuItem("다음 장", Ic.Right) { open(next) })
                        if (list.canScrollBackward) add(MenuItem("맨 위로", Ic.Up) { scope.launch { follow.toTop(calm) } })
                        if (blocks.isNotEmpty()) add(MenuItem("내보내기", Ic.Download) { send(chapterText(label, blocks, links::title)) })
                        if (!readOnly) {
                            add(MenuItem(if (chapter.archived) "보관 해제" else "보관함으로 이동", Ic.Drop) {
                                store.setChapterArchived(cid, !chapter.archived)
                                notice.show(if (chapter.archived) "보관 해제됨" else "보관함으로 이동됨", "되돌리기") { store.setChapterArchived(cid, chapter.archived) }
                            })
                            add(MenuItem("삭제", Ic.Trash, danger = true) { pen.end(); trash.chapter(store, chapter.copy(index = index), blocks.size) { nav.back() } })
                        }
                    }, title = "더 보기")
                }
            }
            // 메뉴가 제목 아래에서 펼쳐지도록 제목이 놓인 자리만 잡아 준다.
            Box(Modifier.matchParentSize().padding(start = 56.dp, end = 160.dp)) {
                ChapterMenu(ui.chapters, { ui.chapters = false }, live, cid, !readOnly, ::open, { newPage.open(key.projectId, NewChapter, fixed = true) }) { ui.ordering = true }
            }
        }
        SaveStrip(store)
        BlockListPane(
            Modifier.weight(1f).fillMaxWidth(), lines, order.value, list, follow, reorder, writer, ui, cast, links, voices, chapter, index, header, edit = !readOnly,
            onBegin = { writer.begin(it); write() }, onAfter = { if (pen.editing != null) writer.leaveEdit(); pen.insertAfter(it.id); write() },
            onDelete = { trash.block(store, cid, it) },
        )
        CvSwap(if (web) "web" else if (readOnly) "lock" else if (ui.moving != null) "move" else "write", Modifier.fillMaxWidth(), Alignment.BottomCenter) { what ->
            when (what) {
                "web" -> BarRoom()
                "lock" -> Box(Modifier.paperBottom()) { ReadOnlyStrip() }
                "move" -> ui.moving.let { m ->
                    val at = blocks.indexOfFirst { it.id == m?.id }
                    MoveBar(m != null && m.to > 0, m != null && m.to < blocks.lastIndex, m != null && m.to != at, { d -> ui.moving = m?.let { it.copy(to = (it.to + d).coerceIn(blocks.indices)) } }, { ui.moving = null }) {
                        if (m != null) { if (writer.move(m.id, m.to)) { writer.sent = m.id; writer.trailing = true }; ui.moving = null }
                    }
                }
                else -> Composer(pen, stripOf(voices, pen.speaker, pen.third), cast, rememberLinkLook(links), focus, remember(voices) { ComposerActs({ writer.send() }, writer::cancel, { pen.speak(it, voices) }, { ui.speakers = "" }, { ui.linking = true }) })
            }
        }
    }
    NoticeRoom(if (Cv.frame.short) BarHeightShort else BarHeight)

    val people2 = remember(voices, people) { voices.mapNotNull { v -> people.firstOrNull { it.id == v } } }
    SpeakerSheet(ui.speakers != null, { ui.speakers = null }, store, tones, people2, people, ui.speakers.let { t -> if (t.isNullOrEmpty()) pen.speaker else blocks.firstOrNull { it.id == t }?.speaker }, { ui.pick(it.id, writer, voices) }) { name ->
        newPage.open(key.projectId, Category.Character, fixed = true, title = name)
    }
    PageSheet(ui.linking, { ui.linking = false }, "페이지 링크", store, tones, pages) { ui.linking = false; pen.insert(WikiText.linkToken(it.id)); write() }
    PageSheet(ui.side, { ui.side = false }, "사이드 보기", store, tones, pages) { ui.side = false; shell.peek(PageKey(key.projectId, it.id)) }
    OrderSheet(ui.ordering, { ui.ordering = false }, store, live)
    RenameSheet(ui.rename, { ui.rename = null }) { c, t -> store.renameChapter(c.id, t.ifEmpty { chapterLabel(index, "") }) }
}
