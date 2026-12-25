package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.pagePadding

/**
 * 타임라인: 사건을 「때」의 차례로. 왼쪽 칸에 연도(같은 해는 첫 줄에만), 하위 사건은 들여 쓴다.
 * 꾹 눌러 끄는 것은 같은 해 안에서만 — 다른 해로 옮기려면 사건의 「때」를 고친다.
 */
@Composable
internal fun Timeline(
    store: ProjectStore, name: String, ordered: List<WikiPage>, all: List<WikiPage>, selected: String?, readOnly: Boolean,
    made: String?, onShown: () -> Unit, onOpen: (WikiPage) -> Unit, onAdd: (() -> Unit)?,
) {
    val copy = LocalAppCopy.current
    val actions = rememberPageActions(store, readOnly)
    // 옮기는 동안의 순서. 저장된 것이 돌아오면(ordered가 바뀌면) 저절로 비워진다.
    val moved = remember(ordered) { mutableStateOf<List<WikiPage>?>(null) }
    val now = moved.value ?: ordered
    val rows = remember(now, all) { timelineRows(now, all, copy.timeUnknown) }
    val years = remember(ordered) { ordered.groupingBy { it.time?.year }.eachCount() }
    val keys = remember(now) { listOf("title") + now.map { it.id } + "new" }
    val list = rememberKeptList("timeline:${store.projectId}", keys)
    Reveal(list, keys, made, onShown)
    ScrollLight(list)

    fun save(id: String) {
        val order = moved.value ?: return
        if (!store.reorderEvents(sameYear(order, id))) moved.value = null
    }
    val reorder = rememberReorder(list, onMove = { a, b ->
        val next = moveInYear(moved.value ?: ordered, a as String, b as String)
        if (next != null) moved.value = next
        next != null
    }, onDrop = { save(it as String) })
    fun step(id: String, by: Int) { stepInYear(moved.value ?: ordered, id, by)?.let { moved.value = it; save(id) } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val yearWidth = yearWidth(rows, maxWidth - Cv.gutter * 2)
        LazyColumn(Modifier.fillMaxSize(), list, pagePadding()) {
            item("title", "title") { PageTitle(name, Modifier.padding(bottom = 16.dp)) }
            val at = rows.indexOfFirst { it.page.id == selected }
            itemsIndexed(rows, { _, r -> r.page.id }, { _, _ -> "event" }) { i, r ->
                val movable = !readOnly && (years[r.page.time?.year] ?: 0) > 1
                EventRow(r, yearWidth, reorder.takeIf { movable }, actions, rowLine(i, at), i == at, { onOpen(r.page) }) { by -> if (stepInYear(now, r.page.id, by) == null) null else ({ step(r.page.id, by) }) }
            }
            if (onAdd != null) item("new", "new") { QuietButton("새 사건", onAdd, moving().padding(top = 8.dp), Ic.Plus, edge = EdgeAlign.Start) }
        }
    }
}

/** 연도 칸의 폭: 글자의 4.2배(시안), 더 긴 연도가 있으면 그만큼. 기기의 글자 크기를 따라 넓어지되 줄의 절반은 넘지 않는다. */
@Composable
private fun yearWidth(rows: List<TimeRow>, room: Dp): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = Cv.type.plain
    val widest = remember(rows, density, style) { rows.mapNotNull { it.label }.distinct().maxOfOrNull { measurer.measure(it, style, maxLines = 1).size.width } ?: 0 }
    return with(density) { widest.toDp().coerceAtLeast((15.sp * 4.2f).toDp()) }.coerceAtMost(room * 0.45f)
}

/** [reorder]가 null이면 옮길 이웃이 없는 줄(꾹 누르면 바로 메뉴). [step] = 그 방향으로 옮기는 일, 끝이면 null. */
@Composable
private fun LazyItemScope.EventRow(
    row: TimeRow, yearWidth: Dp, reorder: Reorder?, actions: PageActions, line: Boolean, selected: Boolean, onClick: () -> Unit, step: (Int) -> (() -> Unit)?,
) {
    val p = row.page
    val copy = LocalAppCopy.current
    val c = Cv.colors
    var menu by remember { mutableStateOf(false) }
    val lifted = reorder?.moving(p.id) == true
    val desc = listOfNotNull(
        p.time?.text?.trim(),
        row.parent?.takeIf { !row.under }?.let { "${copy.parentEvent} ${it.title}" },
        p.subtitle,
    ).filter { it.isNotBlank() }.joinToString(" · ")
    // 떠오른 것의 면과 그림자가 글보다 12 넓은 줄 전체에 맞게, 넓히는 일을 줄 밖에서 한다.
    val place = Modifier.bleed(12.dp).then(if (reorder != null) reorderItem(reorder, p.id, RowShape) else moving())
        .then(if (lifted) Modifier.background(c.bg, RowShape) else Modifier)
        .landingLight(if (reorder != null && reorder.landed == p.id) reorder.landings else null, RowShape)
    Box(place) {
        CvRow(
            p.title,
            if (reorder != null) Modifier.reorderHandle(reorder, p.id, hold = true, onHold = { menu = true }, onStep = { by -> step(by)?.invoke() }) else Modifier,
            onClick = onClick, onLongClick = if (reorder == null) ({ menu = true }) else null, longLabel = "메뉴 열기",
            lead = {
                Box(Modifier.width(yearWidth + if (row.parent != null) 16.dp else 0.dp).semantics { if (row.label == null) contentDescription = row.time }) {
                    if (row.label != null) Text(row.label, Modifier.width(yearWidth), style = Cv.type.plain, color = c.sub)
                }
            },
            desc = desc.ifEmpty { null }, end = favoriteMark(p), selected = selected, line = line && !lifted, minHeight = 64.dp, bleed = false,
        )
        CvMenu(menu, { menu = false }, actions.items(p, listOfNotNull(
            step(-1)?.let { MenuItem("위로 옮기기", Ic.Up, onClick = it) }, step(1)?.let { MenuItem("아래로 옮기기", Ic.Down, onClick = it) },
        )), MenuPlace.Block, p.title)
    }
}
