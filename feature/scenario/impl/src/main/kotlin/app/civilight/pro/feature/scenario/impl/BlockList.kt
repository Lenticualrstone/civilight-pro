package app.civilight.pro.feature.scenario.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.MenuPlace
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.Reorder
import app.civilight.pro.core.designsystem.floating
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.chapterName
import app.civilight.pro.core.ui.ro
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 지금 무엇이 열려 있는가. 쓰던 글과 달리 화면을 떠나면 사라져도 되는 것. */
@Stable
internal class ChapterUi {
    /** 메뉴가 뜬 블록, 화자를 바꾸는 블록. */
    var menu by mutableStateOf<String?>(null)
    var voice by mutableStateOf<String?>(null)
    var moving by mutableStateOf<Moving?>(null)
    var chapters by mutableStateOf(false)
    var more by mutableStateOf(false)
    var ordering by mutableStateOf(false)
    var linking by mutableStateOf(false)
    /** 「페이지와 장 찾기」. [byKey] = 자판으로 열었다(화면 자판이 없어도 바로 적게). */
    var finding by mutableStateOf(false)
    var byKey = false
    /** 입력란에 커서가 있는지, 찾기를 열 때 있었는지. 읽기만 하던 중이었으면 닫은 뒤에도 입력란을 건드리지 않는다. */
    var inField = false
    var held = false
    /** 시트에서 다른 화면으로 갔다: 쓰던 자리로 커서를 돌리지 않는다. */
    var gone = false
    /** 다른 장으로 보낼 블록(장 고르기 시트). */
    var sending by mutableStateOf<String?>(null)
    var rename by mutableStateOf<Chapter?>(null)
    /** 화자 목록: null = 닫힘, 빈 글 = 쓰는 화자, 그 밖 = 그 블록의 화자. */
    var speakers by mutableStateOf<String?>(null)
    /** 찾기에서 온 블록: 잠깐 표시. */
    var flashed by mutableStateOf<String?>(null)
        private set
    var flashes by mutableIntStateOf(0)
        private set
    var dropped: String? = null
    /** 입력란을 덮는 시트가 떠 있는가. */
    val sheet: Boolean get() = speakers != null || linking || finding || ordering || sending != null || rename != null
    /** 쓰던 중에 연 시트: 키보드를 띄운 채 초점만 시트의 검색란으로 옮긴다. */
    var find by mutableStateOf(false)
    /** 메뉴를 열기 직전에 키보드로 쓰고 있었는지. */
    var typing = false

    fun flash(id: String) { flashed = id; flashes++ }
    fun unflash() { flashed = null }

    /** 고칠 수 없게 되었다: 고치는 일로 열어 둔 것을 모두 거둔다. */
    fun settle() { moving = null; menu = null; voice = null; speakers = null; sending = null; ordering = false; linking = false }

    fun pick(speaker: String, writer: Writer) {
        val at = speakers ?: return
        speakers = null
        if (at.isEmpty()) writer.pen.speak(speaker) else writer.block(at)?.let { writer.voice(it, speaker) }
    }
}

/** 블록 목록: 추가할 자리 · 메뉴 · 끌기 · 맨 아래로. 입력 막대의 글은 읽지 않는다(글자마다 다시 그리지 않게). */
@Composable
internal fun BlockListPane(
    modifier: Modifier, lines: List<Line>, order: List<String>?, list: LazyListState, follow: Follow, reorder: Reorder, writer: Writer, ui: ChapterUi, cast: Cast, links: Links,
    voices: List<String>, chapter: Chapter, index: Int, header: Boolean, edit: Boolean, carry: Carry?, elsewhere: Boolean, onPage: (String) -> Unit, onBegin: (Block, Int?) -> Unit, onAfter: (Block) -> Unit, onDelete: (Block) -> Unit,
    next: (() -> Unit)?, nextName: String, onNew: (() -> Unit)?,
) {
    val pen = writer.pen
    val shown = remember(lines, order) { order?.let { arranged(lines, it) } } ?: lines
    val base = if (header) 1 else 0
    val now = lines
    val begin by rememberUpdatedState(onBegin)
    val acts = remember(edit) {
        fun aim(id: String) { val i = writer.indexOf(id); if (i >= 0) ui.moving = ui.moving?.copy(to = i) }
        BlockActs(edit, { if (ui.moving != null) aim(it) else ui.menu = it }, { if (ui.moving != null) aim(it) else ui.voice = it }, tap = { id, at ->
            when {
                // 자리를 고르는 중에 누른 블록이 갈 자리다. 제 블록을 누르면 제자리로.
                ui.moving != null -> aim(id)
                pen.after != null && pen.editing == null -> pen.insertAfter(null)
                else -> writer.block(id)?.let { begin(it, at) }
            }
        }, pull = { if (ui.menu == it) ui.menu = null }) { id, by ->
            val i = writer.indexOf(id)
            if (i >= 0 && writer.move(id, i + by)) writer.light(id)
        }
    }

    // 맨 아래를 보다가 보낸 블록은 놓이는 그 장면에 함께 보인다.
    DisposableEffect(now) {
        val sent = writer.sent
        if (sent != null && writer.trailing && now.lastOrNull()?.block?.id == sent.id) list.requestScrollToItem(now.size + base)
        onDispose {}
    }
    // 끼워 넣은 블록은 보이는 데까지만. 위를 읽는 중에 끝에 보냈으면 그대로 둔다.
    LaunchedEffect(now) {
        val sent = writer.sent ?: return@LaunchedEffect
        val i = now.indexOfFirst { it.block.id == sent.id }
        if (i < 0) return@LaunchedEffect
        writer.sent = null
        if (i < now.lastIndex) follow.reveal(i + base, sent.id)
        if (sent.light) writer.light(sent.id)
    }
    // 옮길 자리와 편집할 블록은 늘 보이게.
    LaunchedEffect(ui.moving) { ui.moving?.let { m -> now.getOrNull(m.to)?.let { follow.reveal(m.to + base, it.block.id) } } }
    val held = pen.editing?.id ?: pen.after
    LaunchedEffect(held) { now.indexOfFirst { it.block.id == held }.let { if (it >= 0) follow.reveal(it + base, held!!) } }
    // 접고 펴면 줄바꿈이 달라진다 → 새 폭으로 놓인 뒤 붙잡은 블록을 다시 보이게.
    val turn = Cv.frame to LocalDensity.current.fontScale
    follow.turning(turn)
    LaunchedEffect(turn) {
        repeat(3) { withFrameNanos { } }
        follow.hold?.let { id -> now.indexOfFirst { it.block.id == id }.let { if (it >= 0) follow.reveal(it + base, id) } }
        delay(600)
        follow.settled()
    }
    LaunchedEffect(ui.flashes) { if (ui.flashed != null) { delay(CvMotion.POINT); ui.unflash() } }

    Box(modifier.follow(follow)) {
        LazyColumn(
            Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = 12.dp),
            // 접은 화면에서는 손과 입력 막대에 가까운 아래부터, 넓은 화면에서는 종이처럼 위부터.
            verticalArrangement = if (Cv.frame.compact) Arrangement.Bottom else Arrangement.Top,
        ) {
            if (header) item("~제목") { Heading(index, chapter.title, if (edit) ({ ui.rename = chapter }) else null) }
            // 줄의 종류를 나누지 않는다 — 대사가 지침이 되어도 같은 줄로 남아 말풍선이 이어진다.
            itemsIndexed(shown, { _, l -> l.block.id }) { i, l ->
                val id = l.block.id
                val moving = ui.moving
                val at = if (moving == null) -1 else shown.indexOfFirst { it.block.id == moving.id }
                // 옮길 자리의 틈: 위로 가면 그 자리 블록의 위, 아래로 가면 그 아래.
                val slot = if (moving == null || moving.to == at) -1 else if (moving.to < at) moving.to else moving.to + 1
                val adding = pen.after == id && moving == null
                val below = (shown.getOrNull(i + 1)?.gap ?: GapBlock).dp / 2 - 2.dp
                BlockItem(
                    l, cast.of(l.block.speaker), links, reorder, acts,
                    selected = ui.menu == id || ui.voice == id || moving?.id == id || pen.editing?.id == id, flash = ui.flashed == id,
                    light = writer.lights[id] ?: 0, carry = carry, marked = adding || slot == i || slot == i + 1,
                    extra = {
                        Slot(adding, "여기에 추가", false, below) { pen.insertAfter(null) }
                        Slot(slot == i + 1, "여기로", false, below)
                        if (i == 0) Slot(slot == 0, "여기로", true, 6.dp)
                        if (edit) Menus(l.block, ui, writer, voices, cast, elsewhere, onPage, { onBegin(it, null) }, onAfter, onDelete)
                    },
                )
            }
            item("~끝") { if (shown.isEmpty()) Spacer(Modifier.height(14.dp)) else ChapterEnd(next, nextName, onNew, ui.moving == null) }
        }
        if (shown.isEmpty()) EmptyChapter(chapterName(chapter.title).ifEmpty { chapterLabel(index, "") }, edit, header)
        if (carry != null) Carried(carry, cast, links)
        ToEnd(list, Modifier.align(Alignment.BottomEnd)) { pen.insertAfter(null); follow.toEnd() }
    }
}

/** 다른 종류로 바꾸는 줄의 그림. */
private fun BlockType.icon() = when (this) { BlockType.Dialogue -> Ic.User; BlockType.Direction -> Ic.Text; BlockType.Scene -> Ic.Lines }

/** 편집 막대의 더 보기: 고치던 줄에 바로 하는 일. 화자를 바꿔도 고치던 글과 편집은 이어지고, 나머지는 고친 글을 먼저 저장한다. */
@Composable
internal fun EditMore(b: Block, ui: ChapterUi, writer: Writer, onLink: () -> Unit, onDelete: (Block) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    IconBtn(Ic.More, "블록 더 보기", { open = true })
    CvMenu(open, { open = false }, buildList {
        if (b.type == BlockType.Dialogue) add(MenuItem("화자 변경", Ic.User) { ui.speakers = "" })
        // 지침을 쓸 때 이 자리에 있던 페이지 링크. 고치는 동안에는 여기로 온다.
        if (b.type == BlockType.Direction) add(MenuItem("페이지 링크 추가", Ic.Clip, onClick = onLink))
        for (t in BlockType.entries) if (t != b.type) add(MenuItem("${t.label().ro()} 전환", t.icon()) { writer.turn(b, t) })
        add(MenuItem("옮기기", Ic.Swap) {
            writer.leaveEdit()
            if (writer.pen.editing == null) writer.indexOf(b.id).let { if (it >= 0) ui.moving = Moving(b.id, it) }
        })
        add(MenuItem("삭제", Ic.Trash, danger = true) { onDelete(b) })
    }, title = "블록 더 보기")
}

/** 블록에 붙는 두 메뉴. 처음 열 때부터만 자리를 잡는다(스크롤하는 줄마다 메뉴를 두지 않게). */
@Composable
private fun BoxScope.Menus(b: Block, ui: ChapterUi, writer: Writer, voices: List<String>, cast: Cast, elsewhere: Boolean, onPage: (String) -> Unit, onBegin: (Block) -> Unit, onAfter: (Block) -> Unit, onDelete: (Block) -> Unit) {
    var used by remember { mutableStateOf(false) }
    if (ui.menu == b.id || ui.voice == b.id) used = true
    if (!used) return
    val who = b.speaker?.takeIf(cast::has)
    CvMenu(ui.menu == b.id, { if (ui.menu == b.id) ui.menu = null }, buildList {
        add(MenuItem("편집", Ic.Pen) { onBegin(b) })
        // 이어진 대사에는 얼굴이 없어, 화자를 바꾸는 길을 메뉴에도 둔다.
        if (b.type == BlockType.Dialogue) {
            add(MenuItem("화자 변경", Ic.User) { ui.voice = b.id })
            who?.let { add(MenuItem("화자 페이지 보기", Ic.Book) { onPage(it) }) }
        }
        val t = b.type.next()
        add(MenuItem("${t.label().ro()} 전환", t.icon()) { writer.turn(b, t) })
        add(MenuItem("아래에 추가", Ic.Plus) { onAfter(b) })
        add(MenuItem("옮기기", Ic.Swap) { writer.indexOf(b.id).let { if (it >= 0) ui.moving = Moving(b.id, it) } })
        if (elsewhere) add(MenuItem("다른 장으로 옮기기", Ic.Right) { ui.sending = b.id })
        add(MenuItem("삭제", Ic.Trash, danger = true) { onDelete(b) })
    }, MenuPlace.Block, "블록 메뉴")
    // 글이 아니라 얼굴에 맞춘다.
    Box(Modifier.matchParentSize()) {
        Box(Modifier.width(36.dp).fillMaxHeight()) { VoiceMenu(ui.voice == b.id, { if (ui.voice == b.id) ui.voice = null }, voices, b.speaker, cast, { writer.voice(b, it) }, who?.let { { onPage(it) } }) { ui.speakers = b.id } }
    }
}

@Composable
private fun Heading(index: Int, title: String, onClick: (() -> Unit)?) = Column(Modifier.page()) {
    val c = Cv.colors
    val name = chapterName(title)
    if (name.isNotEmpty()) Text(chapterLabel(index, ""), Modifier.padding(bottom = 2.dp), style = Cv.type.caption, color = c.sub)
    Text(name.ifEmpty { chapterLabel(index, "") }, (if (onClick == null) Modifier else Modifier.tap(androidx.compose.ui.graphics.RectangleShape, onClick, label = "장 이름 변경")).semantics { heading() }, style = Cv.type.title, color = c.on)
    Spacer(Modifier.height(20.dp))
}

/** 빈 장: 입력 막대 바로 위에서(넓은 화면은 제목 아래에서) 무엇을 할지 한 줄. 넓은 화면은 제목이 이미 위에 있다. */
@Composable
private fun EmptyChapter(name: String, edit: Boolean, header: Boolean) = Column(
    Modifier.fillMaxSize().page().padding(top = if (header) 92.dp else 12.dp, bottom = 16.dp),
    verticalArrangement = if (Cv.frame.compact) Arrangement.spacedBy(8.dp, Alignment.Bottom) else Arrangement.spacedBy(8.dp, Alignment.Top),
) {
    if (!header) Text(name, Modifier.semantics { heading() }, style = Cv.type.heading, color = Cv.colors.on)
    if (edit) Text("아래에 첫 줄 입력 · 얼굴을 눌러 화자 전환", style = Cv.type.input, color = Cv.colors.sub)
}

/** 장의 맨 끝: 다음 장으로, 마지막 장이면 새 장. 읽기 전용인 마지막 장에는 아무것도 없다. 줄의 아래 여백까지 더해 늘 같은 높이다. */
@Composable
private fun ChapterEnd(next: (() -> Unit)?, name: String, onNew: (() -> Unit)?, enabled: Boolean) = Box(Modifier.page().padding(vertical = 8.dp).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
    if (next != null) QuietButton("다음 장 · $name", next, icon = Ic.Right, edge = EdgeAlign.Start, enabled = enabled)
    else if (onNew != null) QuietButton("새 장", onNew, icon = Ic.Plus, edge = EdgeAlign.Start, enabled = enabled)
}

/** 한 화면 넘게 올라가 있을 때만: 맨 아래로. */
@Composable
private fun ToEnd(list: LazyListState, modifier: Modifier, go: suspend () -> Unit) {
    val far by remember(list) {
        derivedStateOf {
            val i = list.layoutInfo
            val end = i.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            val seen = i.visibleItemsInfo.size.coerceAtLeast(1)
            list.canScrollForward && i.totalItemsCount - 1 - end > seen
        }
    }
    val scope = rememberCoroutineScope()
    if (!far) return
    // 알림(높이 56)이 뜨는 자리 위에 늘 있다. 누르려는 순간 알림이 떠도 달아나지 않는다.
    Box(modifier.padding(end = Cv.gutter - 8.dp, bottom = 76.dp).size(48.dp).floating(CircleShape, Cv.colors.menu).tap(CircleShape, { scope.launch { go() } }).semantics { contentDescription = "맨 아래로" }, contentAlignment = Alignment.Center) {
        Icon(Ic.Down, null, Modifier.size(22.dp), tint = Cv.colors.on)
    }
}
