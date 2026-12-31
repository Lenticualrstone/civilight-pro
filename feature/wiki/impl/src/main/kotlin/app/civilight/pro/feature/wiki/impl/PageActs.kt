package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextRange
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvStrip
import app.civilight.pro.core.designsystem.CvTip
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.LocalOverlay
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.MenuPlace
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.FlightSlot
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalInPane
import app.civilight.pro.core.ui.LocalLinkDoor
import app.civilight.pro.core.ui.ReadOnlyStrip
import app.civilight.pro.core.ui.imeTargetBottom
import app.civilight.pro.core.ui.rememberNewPage
import app.civilight.pro.core.ui.rememberReadOnly
import app.civilight.pro.core.ui.rememberTrasher
import app.civilight.pro.core.ui.webEditing
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.PageKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** 화면의 누름에 붙는 일들: 쓰기를 마치기 · 페이지 열기 · 키보드 위 막대 · 이름 후보. */
internal class EditorCalls(
    private val desk: PageDesk, private val end: () -> Unit, private val openPage: (String) -> Unit, private val newPage: (String) -> Unit,
) {
    /** 다른 화면으로 가기 전: 커서를 거두고 쓰던 글을 저장한다. */
    fun leave() { desk.closeNote(back = false); desk.ed.reading = null; end(); desk.draft.flush() }
    fun open(id: String) { if (id != desk.id) { leave(); openPage(id) } }

    /** 제목에서 Enter: 첫 글 블록으로. 없으면 하나 만든다. */
    fun toFirst() {
        val b = desk.page?.blocks?.firstOrNull { it.isText } ?: textBlock().also { n -> desk.draft.blocks { listOf(n) + it } }
        desk.ed.focus(b.id, 0)
    }

    /** 막 만든 페이지: 첫 빈칸으로(틀이 있으면 첫 제목 아래). */
    fun start() { desk.page?.blocks?.firstOrNull { it.isText && it.isBare }?.let { desk.ed.focus(it.id, 0) } ?: toFirst() }

    val props = PropActs({ desk.propEdit = it }, { desk.time = true }, {
        desk.line = LineAsk("태그", "태그", "쉼표로 구분", desk.page?.tags.orEmpty().joinToString(", ")) { v -> desk.draft.edit { it.copy(tags = parseTags(v)) } }
    }) { desk.propAdd = true }

    val bar = BarActs(
        block = { desk.adding = desk.ed.block.orEmpty() },
        link = { desk.ed.seat()?.let { desk.pick = PagePick(if (desk.note) "메모 링크" else "페이지 링크", seat = it, keep = true) } },
        note = desk::addNote,
        turn = { desk.ed.block?.let { desk.menu = BlockMenu(it, true) } },
        close = end,
    )

    /** 새 페이지를 만들지 않고 닫으면 커서가 돌아갈 자리. */
    internal var asked: Seat? = null
    /** 찾기를 열기 직전: 고르지 않고 닫으면 쓰던 자리로 돌아온다. 커서가 있었으면 true. */
    fun aside(): Boolean { asked = desk.ed.seat(); return asked != null }
    /** 시트에서 다른 화면으로 간다: 쓰던 자리로 돌아오지 않는다. */
    fun away() { asked = null; leave() }

    /** `[[`에 적던 글을 고른 페이지의 링크로 바꾼다. */
    fun fill(ask: Asking, p: WikiPage) { if (desk.ed.asking != null) desk.ed.active?.let { f -> desk.ed.asking = null; desk.put(Seat(f, TextRange(ask.start, ask.end)), WikiText.linkToken(p.id)) } }

    fun fresh(ask: Asking) {
        val f = desk.ed.active?.takeIf { desk.ed.asking != null } ?: return
        desk.ed.asking = null
        waiting = PagePick("", seat = Seat(f, TextRange(ask.start, ask.end)))
        asked = waiting?.seat
        newPage(ask.query.trim())
    }

    /** 고르는 시트에서 없는 이름을 새로 만든다. 만들고 나면 묻던 자리에 들어간다. */
    fun fresh(name: String) { waiting = desk.pick ?: return; asked = waiting?.seat; desk.pick = null; newPage(name) }
    internal var waiting: PagePick? = null
}

@Composable
internal fun rememberEditorCalls(desk: PageDesk, openPage: (String) -> Unit): EditorCalls {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val uri = LocalUriHandler.current
    val nav = LocalNavigator.current
    val notice = LocalNotice.current
    val open by rememberUpdatedState(openPage)
    val holder = remember { arrayOfNulls<EditorCalls>(1) }
    val door = rememberNewPage(LocalAppContainer.current) { made ->
        holder[0]?.asked = null
        if (made.isChapter) { holder[0]?.leave(); nav.go(ChapterKey(made.projectId, made.id)) }
        else desk.store.page(made.id)?.let { p -> desk.pick = holder[0]?.waiting; desk.picked(p) }
    }
    val calls = remember(desk) {
        EditorCalls(desk, { focus.clearFocus(); keyboard?.hide(); desk.ed.asking = null }, { open(it) }) { name -> door.open(desk.store.projectId, Category.Term, title = name) }
    }
    holder[0] = calls
    // 만들지 않고 닫았다: 쓰던 자리로. 시트가 바뀌는 사이는 닫은 것이 아니다.
    val overlay = LocalOverlay.current
    LaunchedEffect(overlay, calls) {
        snapshotFlow { overlay.open }.collect { up ->
            if (up) return@collect
            calls.asked?.let { desk.ed.focus(it.field, it.range.max) }
            calls.asked = null
        }
    }
    remember(desk) {
        desk.end = { focus.clearFocus(); keyboard?.hide() }
        desk.ed.seal = desk.draft::seal
        desk.env.onSpot = { field, s ->
            when (s) {
                is Spot.Page -> calls.open(s.id)
                // 각주 안의 번호는 갈 곳이 없다.
                is Spot.Note -> if (!field.startsWith("@") && !field.startsWith("각주:")) desk.readNote(field, s)
                is Spot.Spoiler -> desk.ed.reveal(field, s.no)
            }
        }
        desk.env.onMenu = { desk.menu = BlockMenu(it, false) }
        desk.env.onPull = { if (desk.menu?.id == it) desk.menu = null }
        desk.env.onEnlarge = { desk.enlarge = it }
        desk.env.onImage = { desk.image = ImageAsk(null, it, null) }
        desk.env.onUrl = { url -> if (runCatching { uri.openUri(url) }.isFailure) notice.show("링크를 열지 못함 · 주소 확인") }
        true
    }
    return calls
}

/** 화면 키보드가 다 올라온 뒤 한 번, 커서 줄이 그래도 가려져 있으면 보이는 자리로. 오르는 동안은 [ReadingLine]이 지킨다. */
@Composable
internal fun KeepCursor(ed: EditorState) {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val target = imeTargetBottom()
    LaunchedEffect(target) {
        if (target == 0) return@LaunchedEffect
        withTimeoutOrNull(1200) { snapshotFlow { ime.getBottom(density) }.first { it == target } }
        ed.handle?.bringCursor?.invoke()
    }
}

/** 위 막대 아래의 띠: 읽기 전용 · 아직 저장되지 않은 글 · 보관된 페이지. */
@Composable
internal fun PageStrips(desk: PageDesk, p: WikiPage, at: Modifier) {
    val readOnly = rememberReadOnly(desk.store)
    if (desk.draft.stuck) CvStrip(Ic.Alert, "저장하지 못한 글 있음 · 편집이 풀리면 저장", at)
    else if (readOnly && !webEditing() && !desk.note) ReadOnlyStrip(at)
    if (p.archived) CvStrip(Ic.Book, "보관된 페이지", at, action = "복원".takeIf { !readOnly }) { desk.restore() }
}

/** 위 막대의 오른쪽 세 칸: 되돌리기(잠갔으면 그 자리에 자물쇠) · 찾기 · 더 보기. 할 수 없는 것도 흐린 채 자리를 지킨다. 저장은 실패했을 때만 띠로 알린다. */
@Composable
internal fun PageBarActions(desk: PageDesk, p: WikiPage, readOnly: Boolean, edit: Boolean, calls: EditorCalls, onFind: () -> Unit) {
    val copy = LocalAppCopy.current
    val nav = LocalNavigator.current
    val inPane = LocalInPane.current
    val trasher = rememberTrasher(LocalAppContainer.current)
    val door = LocalLinkDoor.current
    var more by remember { mutableStateOf(false) }
    if (edit) FlightSlot(desk.store)
    fun lock() { calls.leave(); desk.draft.flag { it.copy(locked = !it.locked) } }
    if (!readOnly) Box {
        if (p.locked) IconBtn(Ic.Lock, "페이지 잠금 해제", { lock() })
        else IconBtn(Ic.Undo, "되돌리기", { desk.undo() }, enabled = desk.draft.canUndo)
        key(p.id) { CvTip(if (p.locked) "페이지 잠금" else "잠금 해제") }
    }
    IconBtn(Ic.Search, "페이지와 장 찾기", onFind)
    Box {
        IconBtn(Ic.More, "더 보기", { more = true })
        CvMenu(more, { more = false }, buildList {
            if (door != null) add(MenuItem(door.title, Ic.Globe) { calls.leave(); door.start() })
            add(MenuItem("${copy.nodes}에서 보기", Ic.Board) { calls.leave(); nav.switchTo(NodesKey(desk.store.projectId, focusPageId = p.id)) })
            if (readOnly) return@buildList
            add(MenuItem(if (p.favorite) copy.favoriteRemove else copy.favoriteAdd, if (p.favorite) Ic.StarOn else Ic.Star) { desk.draft.flag { it.copy(favorite = !it.favorite) } })
            if (edit) {
                add(MenuItem("프로필 변경", Ic.Image) { desk.portrait = true })
                add(MenuItem("한 줄 설명 변경", Ic.Pen) { desk.line = LineAsk("한 줄 설명", "한 줄 설명", "예: 짧은 소개", p.subtitle) { v -> desk.draft.edit { it.copy(subtitle = v) } } })
                if (p.isEvent) add(MenuItem("관계 추가", Ic.Link) { desk.pick = PagePick("관계 추가", tie = true) })
                add(MenuItem("페이지 종류 변경", Ic.Swap) { desk.type = true })
            }
            if (!p.locked) add(MenuItem("페이지 잠금", Ic.Lock) { lock() })
            if (p.archived) add(MenuItem("복원", Ic.Undo) { calls.leave(); desk.restore() }) else add(MenuItem("${copy.archived}으로 이동", Ic.Book) { calls.leave(); desk.archive() })
            add(MenuItem("삭제", Ic.Trash, danger = true) { calls.leave(); trasher.page(desk.store, p) { if (!inPane && (nav.current as? PageKey)?.pageId == p.id) nav.back() } })
        }, title = "더 보기")
    }
}

/** 블록의 메뉴: 전환 · 종류마다의 일 · 추가 · 옮기기 · 삭제. */
@Composable
internal fun BlockMenus(desk: PageDesk, b: PageBlock, now: BlockMenu?, index: Int, count: Int, copy: AppCopy) {
    val last = remember { arrayOf(now) }
    if (now != null) last[0] = now
    val m = last[0] ?: return
    val turn = turnItems(b, copy) { desk.turn(b, it) }
    val title = desk.note && index == 0
    CvMenu(
        now != null, { desk.menu = null }, place = MenuPlace.Block, title = "블록 메뉴",
        items = if (m.turn) turn else buildList {
            if (b.isText && !title) add(MenuItem("전환", Ic.Text, stay = true) { desk.menu = BlockMenu(b.id, true) })
            when (b.shownType) {
                PageBlock.Quote -> if (b.source.isNullOrEmpty()) add(MenuItem("출처 추가", Ic.Pen) { desk.ed.opened = "${b.id}:source"; desk.ed.focus("${b.id}:source") })
                PageBlock.Callout -> for (k in listOf(PageBlock.Memo, PageBlock.Warn, PageBlock.Todo)) add(MenuItem(calloutName(k, copy), calloutIcon(k), checked = (b.kind ?: PageBlock.Memo) == k) { desk.draft.block(b.id) { it.copy(kind = k) } })
                PageBlock.Image -> {
                    add(MenuItem("이미지 변경", Ic.Image) { desk.image = ImageAsk(null, b.id, null) })
                    if (b.image != null) add(MenuItem("이미지 자르기", Ic.Fit) { desk.image = ImageAsk(null, b.id, b.image) })
                    if (b.text.isEmpty()) add(MenuItem("설명 추가", Ic.Pen) { desk.ed.opened = b.id; desk.ed.focus(b.id) })
                }
                PageBlock.Swatch -> {
                    add(MenuItem("색 변경", Ic.Drop) { desk.color = ColorPick(b.id, b.color, false) })
                    val mine = desk.page?.accent == b.id
                    if (!desk.note && desk.page?.let(::accentAllowed) == true) add(MenuItem(if (mine) "대표색 해제" else "대표색으로 지정", if (mine) Ic.StarOn else Ic.Star) { desk.accent(b, !mine) })
                }
                PageBlock.Link -> {
                    add(MenuItem("주소 변경", Ic.Link) { desk.line = LineAsk("링크", "주소", "https://", b.target.orEmpty(), url = true) { v -> if (v.isNotEmpty()) desk.draft.block(b.id) { it.copy(target = v) } } })
                    add(MenuItem("이름 변경", Ic.Pen) { desk.line = LineAsk("링크", "이름", "이름", b.text) { v -> desk.draft.block(b.id) { it.copy(text = v) } } })
                }
            }
            add(MenuItem("아래에 추가", Ic.Plus) { desk.adding = b.id })
            if (index > 0) add(MenuItem("위로 이동", Ic.Up) { desk.step(b.id, -1) })
            if (index < count - 1) add(MenuItem("아래로 이동", Ic.Down) { desk.step(b.id, 1) })
            add(MenuItem("삭제", Ic.Trash, danger = true) { desk.deleteBlock(b) })
        },
    )
}
