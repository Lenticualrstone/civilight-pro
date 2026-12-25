package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.MenuPlace
import app.civilight.pro.core.designsystem.Reorder
import app.civilight.pro.core.designsystem.floating
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.effects.light.ScrollTrail
import app.civilight.pro.core.effects.light.trailed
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
    var side by mutableStateOf(false)
    /** 다른 장으로 보낼 블록(장 고르기 시트). */
    var sending by mutableStateOf<String?>(null)
    val flights = Flights()
    val folds = Folds()
    /** 사이드바의 장으로 끌기. 접은 화면에서는 null. */
    var carry by mutableStateOf<Carry?>(null)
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
    val sheet: Boolean get() = speakers != null || linking || side || ordering || sending != null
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
    voices: List<String>, chapter: Chapter, index: Int, header: Boolean, trail: ScrollTrail, edit: Boolean, carry: Carry?, elsewhere: Boolean, onBegin: (Block) -> Unit, onAfter: (Block) -> Unit, onDelete: (Block) -> Unit,
) {
    val calm = Cv.reducedMotion
    val scope = rememberCoroutineScope()
    val pen = writer.pen
    val folds = ui.folds
    remember(lines, calm) { folds.turn(lines, calm) }
    folds.Run()
    val shown = remember(lines, order) { order?.let { arranged(lines, it) } } ?: folds.shown(lines)
    val base = if (header) 1 else 0
    val now = lines
    val acts = remember(edit) {
        BlockActs(edit, { ui.menu = it }, { ui.voice = it }, tap = { pen.insertAfter(null) }, pull = { if (ui.menu == it) ui.menu = null }) { id, by ->
            val i = writer.indexOf(id)
            if (i >= 0 && writer.move(id, i + by)) writer.light(id)
        }
    }

    val mute = remember { BlockActs(false, {}, {}, {}, {}) { _, _ -> } }

    // 보낸 블록: 맨 아래를 보고 있었으면 따라 내려가고, 끼워 넣었으면 보이는 데까지만. 위를 읽는 중이면 그대로 둔다.
    LaunchedEffect(now) {
        val sent = writer.sent ?: return@LaunchedEffect
        val id = sent.id
        val i = now.indexOfFirst { it.block.id == id }
        if (i < 0) return@LaunchedEffect
        writer.sent = null
        // 따라가는 도중에 손으로 멈추거나 또 보내도 서로 끊지 않게 따로 돌린다.
        if (sent.light) scope.launch { if (!calm) delay(CvMotion.IN + 90L); writer.light(id) }
        scope.launch { if (i == now.lastIndex) { if (writer.trailing) follow.toEnd(calm) } else follow.reveal(i + base, id, if (calm) null else CvMotion.slow()) }
    }
    // 옮길 자리와 편집할 블록은 늘 보이게.
    LaunchedEffect(ui.moving) { ui.moving?.let { m -> now.getOrNull(m.to)?.let { follow.reveal(m.to + base, it.block.id, if (calm) null else CvMotion.normal()) } } }
    val held = pen.editing?.id ?: pen.after
    LaunchedEffect(held) { now.indexOfFirst { it.block.id == held }.let { if (it >= 0) follow.reveal(it + base, held!!, if (calm) null else CvMotion.normal()) } }
    // 접고 펴면 줄바꿈이 달라진다 → 새 폭으로 놓인 뒤 붙잡은 블록을 다시 보이게.
    val turn = Cv.frame to LocalDensity.current.fontScale
    follow.turning(turn)
    LaunchedEffect(turn) {
        repeat(3) { withFrameNanos { } }
        follow.hold?.let { id -> now.indexOfFirst { it.block.id == id }.let { if (it >= 0) follow.reveal(it + base, id, null) } }
        delay(600)
        follow.settled()
    }
    LaunchedEffect(ui.flashes) { if (ui.flashed != null) { delay(1400); ui.unflash() } }

    Box(modifier.follow(follow)) {
        LazyColumn(
            Modifier.fillMaxSize().trailed(trail), list, contentPadding = PaddingValues(top = 12.dp),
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
                val leaving = folds.leaving(id)
                val below = (shown.getOrNull(i + 1)?.gap ?: GapBlock).dp / 2 - 2.dp
                BlockItem(
                    l, cast.of(l.block.speaker), links, trail, reorder, if (leaving) mute else acts,
                    selected = ui.menu == id || ui.voice == id || moving?.id == id || pen.editing?.id == id || ui.flashed == id,
                    light = writer.lights[id] ?: 0, rise = writer.fresh == id, onRisen = { writer.fresh = null }, flights = ui.flights, fold = folds.of(id), still = folds.any, carry = carry, marked = adding || slot == i || slot == i + 1,
                    extra = {
                        Slot(adding, "여기에 추가", false, below) { pen.insertAfter(null) }
                        Slot(slot == i + 1, "여기로", false, below)
                        if (i == 0) Slot(slot == 0, "여기로", true, 6.dp)
                        if (edit && !leaving) Menus(l.block, ui, writer, voices, cast, elsewhere, onBegin, onAfter, onDelete)
                    },
                )
            }
            item("~끝") { Spacer(Modifier.height(14.dp)) }
        }
        if (shown.isEmpty()) EmptyChapter(chapterName(chapter.title).ifEmpty { chapterLabel(index, "") }, edit, header)
        Flying(ui.flights, shown, cast, links)
        if (carry != null) Carried(carry, cast, links)
        ToEnd(list, Modifier.align(Alignment.BottomEnd)) { pen.insertAfter(null); follow.toEnd(calm) }
    }
}

/** 블록에 붙는 두 메뉴. 처음 열 때부터만 자리를 잡는다(스크롤하는 줄마다 메뉴를 두지 않게). */
@Composable
private fun BoxScope.Menus(b: Block, ui: ChapterUi, writer: Writer, voices: List<String>, cast: Cast, elsewhere: Boolean, onBegin: (Block) -> Unit, onAfter: (Block) -> Unit, onDelete: (Block) -> Unit) {
    var used by remember { mutableStateOf(false) }
    if (ui.menu == b.id || ui.voice == b.id) used = true
    if (!used) return
    val calm = Cv.reducedMotion
    CvMenu(ui.menu == b.id, { if (ui.menu == b.id) ui.menu = null }, buildList {
        add(MenuItem("편집", Ic.Pen) { onBegin(b) })
        // 이어진 대사에는 얼굴이 없어, 화자를 바꾸는 길을 메뉴에도 둔다.
        if (b.type == BlockType.Dialogue) add(MenuItem("화자 변경", Ic.User) { ui.voice = b.id })
        val t = b.type.next()
        add(MenuItem("${t.label().ro()} 전환", when (t) { BlockType.Dialogue -> Ic.User; BlockType.Direction -> Ic.Text; BlockType.Scene -> Ic.Lines }) { writer.turn(b, t) })
        add(MenuItem("아래에 추가", Ic.Plus) { onAfter(b) })
        add(MenuItem("옮기기", Ic.Swap) { writer.indexOf(b.id).let { if (it >= 0) ui.moving = Moving(b.id, it) } })
        if (elsewhere) add(MenuItem("다른 장으로 옮기기", Ic.Right) { ui.sending = b.id })
        add(MenuItem("삭제", Ic.Trash, danger = true) { onDelete(b) })
    }, MenuPlace.Block, "블록 메뉴")
    // 얼굴에서 펼쳐지므로 글이 아니라 얼굴에 맞춘다.
    Box(Modifier.matchParentSize()) {
        Box(Modifier.width(36.dp).fillMaxHeight()) { VoiceMenu(ui.voice == b.id, { if (ui.voice == b.id) ui.voice = null }, voices, b.speaker, cast, { v, from ->
            val was = writer.block(b.id)?.speaker
            writer.voice(b, v)
            // 고른 얼굴이 메뉴에서 대사로 옮겨 온다.
            if (!calm && from != null && was != v && writer.block(b.id)?.speaker == v) ui.flights.face = Flights.Face(b.id, v, from)
        }) { ui.speakers = b.id } }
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
    // 알림(높이 56)이 뜨면 그 위로 비킨다.
    val up by animateDpAsState(if (LocalNotice.current.shown) 64.dp else 0.dp, tween<Dp>(200).orSnap(), label = "알림 위로")
    AnimatedVisibility(far, modifier.padding(end = Cv.gutter - 8.dp, bottom = 12.dp).offset { IntOffset(0, -up.roundToPx()) }, enter = fadeIn(tween(CvMotion.IN)), exit = fadeOut(tween(CvMotion.OUT))) {
        Box(Modifier.size(48.dp).floating(CircleShape, Cv.colors.menu).tap(CircleShape, { scope.launch { go() } }).semantics { contentDescription = "맨 아래로" }, contentAlignment = Alignment.Center) {
            Icon(Ic.Down, null, Modifier.size(22.dp), tint = Cv.colors.on)
        }
    }
}
