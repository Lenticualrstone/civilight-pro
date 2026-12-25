package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.MenuPlace
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.Reorder
import app.civilight.pro.core.designsystem.RowShape
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.designsystem.rememberReorder
import app.civilight.pro.core.designsystem.reorderHandle
import app.civilight.pro.core.designsystem.reorderItem
import app.civilight.pro.core.designsystem.rowLine
import app.civilight.pro.core.effects.light.ScrollLight
import app.civilight.pro.core.effects.light.landingLight
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.OnFlush
import app.civilight.pro.core.ui.RowSeat
import app.civilight.pro.core.ui.pagePadding
import app.civilight.pro.core.ui.seatName
import app.civilight.pro.core.ui.seatRow
import app.civilight.pro.core.ui.seatYear

/**
 * 타임라인: 사건을 「때」의 차례로. 왼쪽 칸에 연도, 하위 사건은 들여 쓴다.
 * 꾹 눌러 끌면 놓을 자리의 앞뒤 사건에서 연도가 정해진다([yearAt]). 끌지 않는 길은 줄의 메뉴 「연도 변경」과 「위로 · 아래로 옮기기」.
 * 어느 길이든 한 번에 저장하고 알림에서 되돌린다.
 */
@Composable
internal fun Timeline(
    store: ProjectStore, name: String, ordered: List<WikiPage>, all: List<WikiPage>, selected: String?, readOnly: Boolean,
    made: String?, onShown: () -> Unit, onOpen: (WikiPage) -> Unit, onAdd: (() -> Unit)?, seat: RowSeat, onList: (LazyListState) -> Unit,
) {
    val copy = LocalAppCopy.current
    val notice = LocalNotice.current
    val actions = rememberPageActions(store, readOnly)
    // 옮기는 동안의 순서. 저장된 것이 돌아오면(ordered가 바뀌면) 저절로 비워진다.
    val moved = remember(ordered) { mutableStateOf<List<WikiPage>?>(null) }
    val now = moved.value ?: ordered
    // 끄는 동안 이웃의 글(상위 사건의 이름)이 바뀌어 높이가 흔들리지 않게, 줄은 저장된 차례로 한 번만 짠다.
    val rowOf = remember(ordered, all) { timelineRows(ordered, all, copy.timeUnknown).associateBy { it.page.id } }
    val rows = remember(now, rowOf) { now.mapNotNull { rowOf[it.id] } }
    val keys = remember(now) { listOf(TimelineTitle) + now.map { it.id } + "new" }
    val list = rememberKeptList("timeline:${store.projectId}", keys)
    SideEffect { onList(list) }
    val lights = remember { mutableStateMapOf<String, Int>() }
    fun light(id: String) { lights[id] = (lights[id] ?: 0) + 1 }
    Reveal(list, keys, made) { val id = made; onShown(); if (id != null && !seat.busy) light(id) }
    LaunchedEffect(seat) { seat.landed = { light(it) } }
    ScrollLight(list)

    /** 저장하고 알린다. 고칠 수 없으면 false. */
    fun commit(next: List<WikiPage>, page: WikiPage, time: EventTime?): Boolean {
        val c = seatChanges(next, page.id, time)
        if (c.isEmpty()) return true
        if (!c.apply(store::page, store::updatePage)) { notice.show("옮기지 못함 · 읽기 전용"); return false }
        notice.show(movedNotice(page, time), "되돌리기") { if (!c.revert(store::page, store::updatePage)) notice.show("되돌리지 못함 · 읽기 전용") }
        return true
    }

    val tag = rememberYearTag(list)
    // 놓았지만 저장하지 못한 것(읽기 전용)은 앉은 뒤에 온 자리로 돌아간다.
    val back = remember { booleanArrayOf(false) }
    val tagHome = remember { arrayOfNulls<(Int?) -> Unit>(1) }
    val lit = remember { arrayOfNulls<String>(1) }
    val reorder = rememberReorder(list, onMove = { a, b ->
        val next = moveTo(moved.value ?: ordered, a as String, b as String)
        if (next != null) moved.value = next
        next != null
    }, onDrop = { key ->
        val page = ordered.firstOrNull { it.id == key }
        val next = moved.value
        val same = page == null || next == null || next.map { it.id } == ordered.map { it.id }
        val ok = !same && commit(next!!, page!!, page.time.at(tag.year))
        back[0] = !same && !ok
        if (ok) lit[0] = page!!.id
        // 손가락 옆에 나와 있던 연도 글은 놓은 해로, 저장하지 못했으면 온 해로.
        tagHome[0]?.invoke(if (ok) tag.year else page?.time?.year)
    }, onCancel = { key ->
        moved.value = null
        tagHome[0]?.invoke(ordered.firstOrNull { it.id == key }?.time?.year)
    })
    tagHome[0] = { tag.home(it, reorder) }
    // 줄 번호는 제목 한 줄만큼 밀려 있다.
    tag.look = { id, laid, raw -> (moved.value ?: ordered).let { l -> yearAt(l, id, ordered.indexOfFirst { it.id == id }, partOf(l.indexOfFirst { it.id == id }, laid - 1, raw)) } }
    tag.onBegin = { if (back[0]) { back[0] = false; moved.value = null } }
    LaunchedEffect(reorder.landings) {
        if (reorder.dragging != null) return@LaunchedEffect
        if (back[0]) { back[0] = false; moved.value = null }
        lit[0]?.let { if (it == reorder.landed) { lit[0] = null; light(it) } }
    }
    fun step(p: WikiPage, by: Int) { stepInYear(ordered, p.id, by)?.let { if (commit(it, p, p.time)) light(p.id) } }

    // 「연도 변경」: 시트를 닫을 때 한 번만 저장한다(한 글자마다 줄이 옮겨 다니지 않게). 화면을 떠나거나 앱이 뒤로 가도 적은 것은 저장된다.
    var asked by rememberSaveable { mutableStateOf<String?>(null) }
    // 닫히는 동안에도 적은 글이 보이게 닫을 때 비우지 않는다. 다시 열 때 새로 채운다.
    var time by remember { mutableStateOf<EventTime?>(null) }
    val page = ordered.firstOrNull { it.id == asked }
    fun save() {
        val t = time ?: return
        if (page != null && t != (page.time ?: EventTime()) && commit(seatedAt(ordered, page.id, t.year), page, t)) light(page.id)
    }
    OnFlush { save() }
    TimeSheet(page != null, copy.time, time ?: page?.time, { save(); asked = null }) { _, t -> time = t }

    BoxWithConstraints(Modifier.fillMaxSize().onPlaced { tag.stage = it }) {
        val yearWidth = yearWidth(rowOf.values, maxWidth - Cv.gutter * 2)
        LazyColumn(Modifier.fillMaxSize(), list, pagePadding()) {
            item(TimelineTitle, "title") { PageTitle(name, Modifier.padding(bottom = 16.dp)) }
            val at = rows.indexOfFirst { it.page.id == selected }
            itemsIndexed(rows, { _, r -> r.page.id }, { _, _ -> "event" }) { i, r ->
                val p = r.page
                EventRow(
                    r, yearWidth, reorder.takeIf { !readOnly && rows.size > 1 }, tag, lights[p.id] ?: 0, seat, actions, rowLine(i, at), i == at, { onOpen(p) },
                    onYear = if (readOnly) null else ({ asked = p.id; time = p.time ?: EventTime() }),
                ) { by -> if (readOnly || stepInYear(ordered, p.id, by) == null) null else ({ step(p, by) }) }
            }
            if (onAdd != null) item("new", "new") { QuietButton("새 사건", onAdd, moving().padding(top = 8.dp), Ic.Plus, edge = EdgeAlign.Start) }
        }
        YearTagView(tag) { id, year -> yearText(year, rowOf[id]?.page?.time?.approx == true, copy.timeUnknown) }
    }
}

/** 연도 칸의 폭: 글자의 4.2배(시안), 더 긴 연도가 있으면 그만큼. 기기의 글자 크기를 따라 넓어지되 줄의 절반은 넘지 않는다. */
@Composable
private fun yearWidth(rows: Collection<TimeRow>, room: Dp): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = Cv.type.plain
    val widest = remember(rows, density, style) { rows.map { it.time }.distinct().maxOfOrNull { measurer.measure(it, style, maxLines = 1).size.width } ?: 0 }
    return with(density) { widest.toDp().coerceAtLeast((15.sp * 4.2f).toDp()) }.coerceAtMost(room * 0.45f)
}

/** [reorder]가 null이면 옮길 이웃이 없는 줄(꾹 누르면 바로 메뉴). [step] = 그 방향으로 옮기는 일, 끝이면 null. [onYear] = 때를 고침. */
@Composable
private fun LazyItemScope.EventRow(
    row: TimeRow, yearWidth: Dp, reorder: Reorder?, tag: YearTag, lights: Int, seat: RowSeat, actions: PageActions, line: Boolean, selected: Boolean, onClick: () -> Unit,
    onYear: (() -> Unit)?, step: (Int) -> (() -> Unit)?,
) {
    val p = row.page
    val copy = LocalAppCopy.current
    val c = Cv.colors
    var menu by remember { mutableStateOf(false) }
    val lifted = reorder?.moving(p.id) == true
    DisposableEffect(tag, p.id) { onDispose { tag.rows -= p.id; tag.cells -= p.id } }
    val desc = listOfNotNull(
        p.time?.text?.trim(),
        row.parent?.takeIf { !row.under }?.let { "${copy.parentEvent} ${it.title}" },
        p.subtitle,
    ).filter { it.isNotBlank() }.joinToString(" · ")
    // 떠오른 것의 면과 그림자가 글보다 12 넓은 줄 전체에 맞게, 넓히는 일을 줄 밖에서 한다.
    val place = Modifier.bleed(12.dp).then(if (reorder != null) reorderItem(reorder, p.id, RowShape) else moving())
        .onPlaced { tag.rows[p.id] = it }
        .then(if (lifted) Modifier.background(c.bg, RowShape) else Modifier)
        .landingLight(lights, RowShape)
        .seatRow(seat, p.id)
    Box(place) {
        CvRow(
            p.title,
            if (reorder != null) Modifier.reorderHandle(reorder, p.id, hold = true, onHold = { menu = true }, onStep = { by -> step(by)?.invoke() }, carry = tag) else Modifier,
            onClick = onClick, onLongClick = if (reorder == null) ({ menu = true }) else null, longLabel = "메뉴 열기",
            lead = {
                Text(
                    row.time, Modifier.padding(end = if (row.parent != null) 16.dp else 0.dp).width(yearWidth).onPlaced { tag.cells[p.id] = it }.seatYear(seat, p.id)
                        .graphicsLayer { alpha = if (tag.id == p.id) 0f else 1f },
                    style = Cv.type.plain, color = c.sub,
                )
            },
            desc = desc.ifEmpty { null }, end = favoriteMark(p), selected = selected, line = line && !lifted, minHeight = 64.dp, bleed = false, titleModifier = Modifier.seatName(seat, p.id),
        )
        CvMenu(menu, { menu = false }, actions.items(p, listOfNotNull(
            onYear?.let { MenuItem("연도 변경", Ic.Clock, onClick = it) },
            step(-1)?.let { MenuItem("위로 옮기기", Ic.Up, onClick = it) }, step(1)?.let { MenuItem("아래로 옮기기", Ic.Down, onClick = it) },
        )), MenuPlace.Block, p.title)
    }
}
