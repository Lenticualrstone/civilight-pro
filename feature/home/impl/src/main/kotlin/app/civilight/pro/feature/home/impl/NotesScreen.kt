package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvEmpty
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.MenuPlace
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.iconSize
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.rowLine
import app.civilight.pro.core.effects.light.ScrollLight
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.GivePlace
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalDetailPane
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.NoteHand
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.SaveStrip
import app.civilight.pro.core.ui.SendNoteSheet
import app.civilight.pro.core.ui.SentNote
import app.civilight.pro.core.ui.dayLabel
import app.civilight.pro.core.ui.giveRow
import app.civilight.pro.core.ui.noteText
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberReadOnly
import app.civilight.pro.core.ui.rememberTextSender
import app.civilight.pro.core.ui.rememberTrasher
import app.civilight.pro.core.ui.ro
import app.civilight.pro.core.ui.webEditing
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.home.api.TrashKey
import app.civilight.pro.feature.mindmap.api.NoteMapKey
import app.civilight.pro.feature.wiki.api.NoteKey

/** 메모: 프로젝트에 속하지 않는 메모와 메모 관계도. 아래 막대에서 바로 적고, 펼친 화면에서는 옆 칸에 연다. */
@Composable
internal fun NoteShelf() {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val nav = LocalNavigator.current
    val notice = LocalNotice.current
    val store = rememberProjectStore(ProjectRepository.NOTES_ID)
    val pages by store.pages.collectAsState()
    val maps by store.maps.collectAsState()
    val loaded by store.loaded.collectAsState()
    val inbox by app.projects.inbox.collectAsState()
    val web = webEditing()
    val trasher = rememberTrasher(app)
    val share = rememberTextSender()
    val pane = LocalDetailPane.current
    val pen = rememberNotePen(app.session)
    val here = LocalShell.current.project

    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var fresh by rememberSaveable { mutableStateOf<String?>(null) }
    var sending by rememberSaveable { mutableStateOf<String?>(null) }
    var made by remember { mutableStateOf<String?>(null) }

    val shown = remember { arrayOf(emptyList<NoteLine>()) }
    val lines = remember(pages, maps) { keepNotes(shown[0], noteLines(pages, maps.values, store::plainText)).also { shown[0] = it } }
    val waiting = remember(inbox) { inbox.mapTo(HashSet()) { it.id } }
    val locked = rememberReadOnly(store)
    val out = rememberNoteOut(lines)
    val split = Cv.frame.wide && pane != null && lines.any { it.page != null }
    // 고른 것이 없으면 맨 위 메모를 연다. 관계도는 넓은 자리가 있어야 해서 늘 화면 전체로 연다.
    val picked = selected?.takeIf { id -> lines.any { it.id == id && it.page != null } }
    val open = if (split) picked ?: lines.firstOrNull { it.page != null }?.id else null
    CarryOver(split, picked) { nav.go(NoteKey(it)) }

    fun open(l: NoteLine) { if (l.page == null) nav.go(NoteMapKey(l.id)) else if (split) { fresh = null; selected = l.id } else nav.go(NoteKey(l.id)) }
    fun add() {
        val (first, rest) = splitNote(pen.input.text)
        val id = store.createNote(first, rest).id
        // 목록에 들어간 것을 보고서야 입력란을 비운다.
        if (store.page(id) == null) { notice.show(READ_ONLY); return }
        made = id
        pen.clear()
    }
    // 잇달아 누르면 이미 가는 중이다. 빈 것을 하나 더 만들지 않는다.
    fun blank() { if (nav.current !is NoteKey) store.createNote().id.let { if (split) { fresh = it; selected = it; made = it } else nav.go(NoteKey(it, focusEnd = true)) } }
    fun pin(l: NoteLine) {
        val ok = if (l.page == null) store.setMapMeta(l.id, pinned = !l.pinned) else store.page(l.id)?.let { store.updatePage(it.copy(favorite = !l.pinned)) } == true
        if (!ok) notice.show(if (web) WEB_LOCKED else READ_ONLY)
    }
    fun menu(l: NoteLine): List<MenuItem> = buildList {
        val p = l.page
        add(MenuItem(if (l.pinned) copy.unpin else copy.pin, Ic.Tack, enabled = if (p == null) !locked else !store.pageReadOnly(l.id)) { pin(l) })
        if (p != null) {
            add(MenuItem("${copy.project.ro()} 보내기", Ic.Right, enabled = !locked) { sending = l.id })
            // 원고 줄에 끌어 놓는 것과 같은 일. 프로젝트에 들어와 있을 때만 갈 원고가 정해진다.
            if (here != null) add(MenuItem("${copy.manuscript.ro()} 보내기", Ic.Pen, enabled = !locked) { out.give(l.id, GivePlace.Manuscript, fly = true) })
            add(MenuItem("공유", Ic.Send) { noteText(p, store::plainText).let { if (it.isEmpty()) notice.show("공유할 글 없음") else share(it) } })
        }
        add(MenuItem("삭제", Ic.Trash, danger = true, enabled = !locked) { if (p != null) trasher.page(store, p) else trasher.map(store, l.id, l.title) })
    }

    ListAndDetail(split, open, { id -> pane?.invoke(NoteKey(id, focusEnd = id == fresh)) }) {
        Column(Modifier.fillMaxSize()) {
            NotesBar(!split && (!loaded || lines.isNotEmpty()), locked) { if (nav.current !is NoteMapKey) store.createMap("").id.let { nav.go(NoteMapKey(it)) } }
            val keys = remember(lines) { listOf("title") + lines.map { it.id } + "new" }
            val at = lines.indexOfFirst { it.id == open }
            // 보던 자리는 줄이 있어야 찾는다.
            val list = if (loaded && lines.isNotEmpty()) rememberKeptList("notes", keys) else null
            SaveStrip(store, Modifier.page().padding(vertical = 8.dp), list)
            if (!loaded) Box(Modifier.weight(1f))
            else if (list == null) Column(Modifier.weight(1f).page().padding(top = 12.dp)) {
                NotesTitle()
                CvEmpty("${copy.memo} 없음", "첫 줄이 제목 · 다른 앱에서 공유한 글도 여기에")
            }
            else {
                ScrollLight(list)
                LaunchedEffect(made, keys) {
                    val i = made?.let(keys::indexOf) ?: -1
                    // 새 줄이 맨 위 첫 줄이면 큰 제목까지 함께 보인다.
                    if (i >= 0) { if (list.layoutInfo.visibleItemsInfo.none { it.key == made }) list.animateScrollToItem((i - 1).coerceAtLeast(0)); made = null }
                }
                LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(top = 12.dp, bottom = if (split) 48.dp else 16.dp)) {
                    item("title", "title") { Moving { NotesTitle(if (split) 16.dp else 12.dp) } }
                    itemsIndexed(lines, { _, l -> l.id }, { _, _ -> "note" }) { i, l ->
                        val desc = if (l.id in waiting) "연결이 끝나면 저장" else out.desc(l, copy)
                        // 펼친 화면에서 프로젝트에 들어와 있으면 끌어서 사이드바로 보낼 수 있다.
                        Moving { NoteRow(l, desc, l.id == open, rowLine(i, at), dated = !split, hand = out.hand.takeIf { split && here != null && l.page != null }, menu = { menu(l) }) { open(l) } }
                    }
                    if (split) item("new", "new") { Moving { Box(Modifier.padding(top = 8.dp)) { QuietButton("새 ${copy.memo}", { blank() }, icon = Ic.Plus, edge = EdgeAlign.Start) } } }
                }
            }
            // 펼친 화면은 옆 칸에서 바로 쓰므로 막대가 없다. 접은 채로 쓰던 글이 있으면 보낼 때까지 남긴다.
            if (!split || !pen.blank || pen.focused) NoteBar(pen, onSave = { add() })
        }
    }

    // 닫히는 동안에도 속이 남아 있게.
    var last by remember { mutableStateOf("") }
    sending?.let { last = it }
    // 보내는 사이에 시트를 닫고 다른 메모를 골라도 결과는 누른 그 메모의 것이다.
    val id = last
    // 보내기 앞의 「보낸 곳」. 되돌리면 이것으로 돌아간다.
    val was = remember(sending) { store.page(id)?.sentTo }
    SendNoteSheet(sending != null, { sending = null }, id) { project, page ->
        if (sending == id) sending = null
        out.sent(SentNote(id, project, page, chapter = false, was = was), fly = true)
    }
}

@Composable
private fun NotesTitle(gap: Dp = 12.dp) = Text(LocalAppCopy.current.notes, Modifier.padding(bottom = gap).semantics { heading() }, style = Cv.type.title, color = Cv.colors.on)

@Composable
private fun NotesBar(search: Boolean, locked: Boolean, onMap: () -> Unit) {
    val nav = LocalNavigator.current
    var more by remember { mutableStateOf(false) }
    PageBar("", root = true) {
        // 펼친 화면은 사이드바에 검색이 늘 있고, 비어 있으면 찾을 것이 없다.
        if (search) IconBtn(Ic.Search, "검색", { nav.go(SearchKey()) })
        Box {
            IconBtn(Ic.More, "더 보기", { more = true })
            CvMenu(more, { more = false }, listOf(
                MenuItem("새 관계도", Ic.Board, enabled = !locked, onClick = onMap),
                MenuItem("휴지통", Ic.Trash) { nav.go(TrashKey()) },
            ), title = "더 보기")
        }
    }
}

@Composable
private fun NoteRow(l: NoteLine, desc: String, selected: Boolean, line: Boolean, dated: Boolean, hand: NoteHand?, menu: () -> List<MenuItem>, onOpen: () -> Unit) {
    var up by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        CvRow(
            l.title, if (hand == null) Modifier else Modifier.giveRow(hand, l.id, l.title, l.desc) { up = true },
            onClick = onOpen, desc = desc, selected = selected, line = line, minHeight = 64.dp, onLongClick = if (hand == null) ({ up = true }) else null, longLabel = "메뉴",
            lead = if (l.page == null) ({ Icon(Ic.Board, "관계도", Modifier.size(iconSize()), tint = Cv.colors.sub) }) else null,
            end = if (!l.pinned && !dated) null else ({
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (dated) Text(dayLabel(l.at), style = Cv.type.caption, color = Cv.colors.sub, maxLines = 1)
                    if (l.pinned) Icon(Ic.Tack, "상단에 고정됨", Modifier.size(iconSize()), tint = Cv.colors.sub)
                }
            }),
        )
        CvMenu(up, { up = false }, menu(), MenuPlace.Block, l.title)
    }
}
