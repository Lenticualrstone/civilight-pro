package app.civilight.pro.feature.scenario.impl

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
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ChapterStats
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Crumb
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvBack
import app.civilight.pro.core.designsystem.CvEmpty
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvNotice
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.CvSwap
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.MenuPlace
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.Reorder
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.RowShape
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.rememberReorder
import app.civilight.pro.core.designsystem.reorderHandle
import app.civilight.pro.core.designsystem.reorderItem
import app.civilight.pro.core.effects.light.ScrollLight
import app.civilight.pro.core.effects.light.landingLight
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalLinkDoor
import app.civilight.pro.core.ui.LocalPaperBottom
import app.civilight.pro.core.ui.NewChapter
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.SaveStrip
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.comma
import app.civilight.pro.core.ui.dayLabel
import app.civilight.pro.core.ui.rememberNewPage
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberReadOnly
import app.civilight.pro.core.ui.rememberTrasher
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey

/** 장 목록. 「순서 변경」은 같은 목록에서 날짜 자리가 손잡이로 바뀔 뿐, 줄은 제자리에 있다. */
@Composable
internal fun ManuscriptContent(key: ManuscriptKey) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val notice = LocalNotice.current
    val store = rememberProjectStore(key.projectId)
    val loaded by store.loaded.collectAsState()
    val chapters by store.chapters.collectAsState()
    val stats by store.chapterStats.collectAsState()
    val readOnly = rememberReadOnly(store)
    val live = remember(chapters) { chapters.filter { !it.archived }.sortedBy { it.index } }
    var wants by rememberSaveable { mutableStateOf(false) }
    val ordering = wants && !readOnly && live.size > 1
    CvBack(ordering) { wants = false }

    val list = rememberLazyListState()
    ScrollLight(list)
    val order = rememberOrder(store, live, notice)
    val reorder = rememberReorder(list, order::over, order::drop) { order.cancel() }
    LaunchedEffect(reorder.landings) { order.landed(reorder.landed) }
    var menu by remember { mutableStateOf<String?>(null) }
    var more by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<Chapter?>(null) }
    val trash = rememberTrasher(app)
    val door = rememberNewPage(app) { nav.go(ChapterKey(it.projectId, it.id)) }
    fun new() = door.open(key.projectId, NewChapter, fixed = true)

    Column(Modifier.fillMaxSize()) {
        PageBar("", crumbs = listOf(Crumb(copy.manuscript)), onBack = if (ordering) ({ wants = false }) else null) {
            CvSwap(ordering, align = Alignment.CenterEnd) { on ->
                if (on) QuietButton("완료", { wants = false }, strong = true, description = "순서 변경 완료")
                else Row {
                    IconBtn(Ic.Search, "검색", { nav.go(SearchKey(key.projectId)) })
                    Box {
                        val link = LocalLinkDoor.current
                        IconBtn(Ic.More, "더 보기", { more = true })
                        CvMenu(more, { more = false }, buildList {
                            if (link != null) add(MenuItem(link.title, Ic.Globe) { link.start() })
                            if (!readOnly) {
                                add(MenuItem("새 장", Ic.Plus) { new() })
                                add(MenuItem("순서 변경", Ic.Swap, enabled = live.size > 1) { wants = true })
                            }
                        }, title = "더 보기")
                    }
                }
            }
        }
        SaveStrip(store, Modifier.page().padding(vertical = 8.dp), list)
        if (!loaded) return@Column
        if (live.isEmpty()) Column(Modifier.weight(1f).page().padding(top = 12.dp, bottom = LocalPaperBottom.current)) {
            Text(copy.manuscript, Modifier.semantics { heading() }, style = Cv.type.title, color = Cv.colors.on)
            CvEmpty("아직 장 없음", if (readOnly) "읽기 전용" else "첫 장을 만들면 바로 쓰기 시작") { if (!readOnly) PrimaryButton("새 장", { new() }, Modifier.fillMaxWidth(), icon = Ic.Plus) }
        } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(top = 12.dp, bottom = 48.dp + LocalPaperBottom.current)) {
            item("~제목") {
                CvSwap(ordering, Modifier.page().padding(bottom = 12.dp), Alignment.CenterStart) { Text(if (it) "순서 변경" else copy.manuscript, Modifier.semantics { heading() }, style = Cv.type.title, color = Cv.colors.on) }
            }
            chapterRows(order, reorder, ordering, stats, page = true, onOpen = { nav.go(ChapterKey(key.projectId, it.id)) }, onMenu = if (readOnly) null else ({ menu = it.id })) { c ->
                CvMenu(menu == c.id, { if (menu == c.id) menu = null }, listOf(
                    MenuItem("이름 변경", Ic.Pen) { rename = c },
                    MenuItem("순서 변경", Ic.Swap, enabled = live.size > 1) { wants = true },
                    MenuItem("보관함으로 이동", Ic.Drop) { store.shelve(c.id, notice) },
                    MenuItem("삭제", Ic.Trash, danger = true) { trash.chapter(store, c.copy(index = live.indexOf(c)), stats[c.id]?.blocks ?: c.order.size) },
                ), MenuPlace.Block, "장 메뉴")
            }
            if (!readOnly && !ordering) item("~새 장") { Box(Modifier.animateItem().page().padding(top = 12.dp)) { QuietButton("새 장", { new() }, icon = Ic.Plus, edge = EdgeAlign.Start) } }
        }
    }
    RenameSheet(rename, { rename = null }) { c, t -> store.rename(c.id, t.ifEmpty { chapterLabel(live.indexOfFirst { it.id == c.id }.coerceAtLeast(0), "") }, notice) }
}

private const val STUCK = "읽기 전용이거나 웹에서 편집 중"

/** 장을 보관함으로. 받지 않았으면 옮겼다고 말하지 않는다. */
internal fun ProjectStore.shelve(id: String, notice: CvNotice) {
    if (!setChapterArchived(id, true)) { notice.show("옮기지 못함 · $STUCK"); return }
    notice.show("보관함으로 이동됨", "되돌리기") { if (!setChapterArchived(id, false)) notice.show("되돌리지 못함 · $STUCK") }
}

internal fun ProjectStore.rename(id: String, title: String, notice: CvNotice) { if (!renameChapter(id, title)) notice.show("이름을 바꾸지 못함 · $STUCK") }

/** 옮기는 동안의 차례와 저장. 놓을 때마다 저장하고, 알림에서 되돌린다. */
@Stable
internal class ChapterOrder(private val store: ProjectStore, private val notice: CvNotice) {
    var live by mutableStateOf<List<Chapter>>(emptyList())
    private var moving by mutableStateOf<List<String>?>(null)
    val lights = mutableStateMapOf<String, Int>()
    val numbers = ChapterNumbers()
    private var dropped: Any? = null
    val shown: List<Chapter> get() = moving?.let { ids -> val by = live.associateBy { it.id }; ids.mapNotNull(by::get).takeIf { it.size == live.size } } ?: live

    fun follow(now: List<Chapter>) { live = now; if (moving == now.map { it.id }) moving = null }
    fun over(a: Any, b: Any): Boolean = moved(shown.map { it.id }, a as String, b as? String ?: "")?.let { numbers.busy = true; moving = it; true } ?: false
    fun drop(key: Any) { if (save()) dropped = key }
    /** 놓지 않고 손짓을 빼앗겼다: 모두 원래 자리로. */
    fun cancel() { moving = null }
    fun landed(key: Any?) { numbers.busy = false; if (key != null && key == dropped) { dropped = null; light(key as String) } }
    fun step(id: String, by: Int) {
        val ids = shown.map { it.id }
        val to = ids.getOrNull(ids.indexOf(id) + by) ?: return
        moving = moved(ids, id, to)
        if (save()) light(id)
    }

    private fun light(id: String) { lights[id] = (lights[id] ?: 0) + 1 }
    private fun save(): Boolean {
        val next = moving ?: return false
        val before = live.map { it.id }
        if (next == before || !store.reorderChapters(next)) { moving = null; return false }
        notice.show("순서 변경됨", "되돌리기") { if (!store.reorderChapters(before)) notice.show("되돌리지 못함 · $STUCK") }
        return true
    }
}

@Composable
internal fun rememberOrder(store: ProjectStore, live: List<Chapter>, notice: CvNotice): ChapterOrder {
    val o = remember(store) { ChapterOrder(store, notice).also { it.live = live } }
    LaunchedEffect(live) { o.follow(live) }
    o.numbers.Follow(o.shown.map { it.id })
    return o
}

/** 장의 줄들. 순서 변경 중이면 오른쪽 끝이 손잡이. */
internal fun LazyListScope.chapterRows(
    order: ChapterOrder, reorder: Reorder, ordering: Boolean, stats: Map<String, ChapterStats>, page: Boolean,
    onOpen: (Chapter) -> Unit, onMenu: ((Chapter) -> Unit)?, menu: @Composable (Chapter) -> Unit,
) = itemsIndexed(order.shown, { _, c -> c.id }, { _, _ -> "장" }) { i, c -> ChapterRow(i, c, order, reorder, ordering, stats[c.id], page, onOpen, onMenu, menu) }

@Composable
private fun LazyItemScope.ChapterRow(
    i: Int, c: Chapter, order: ChapterOrder, reorder: Reorder, ordering: Boolean, stats: ChapterStats?, page: Boolean,
    onOpen: (Chapter) -> Unit, onMenu: ((Chapter) -> Unit)?, menu: @Composable (Chapter) -> Unit,
) {
    val held = reorder.moving(c.id)
    val menuBg = Cv.colors.menu
    val number = order.numbers.of(c.id, i)
    val label = chapterLabel(number, c.title)
    // 셈이 아직 없으면(처음 여는 동안) 블록 수로 갈음한다.
    val empty = if (stats != null) stats.blocks == 0 else c.order.isEmpty()
    val much = when {
        empty -> "아직 비어 있음"
        stats != null -> "${stats.chars.comma()}자"
        else -> "블록 ${c.order.size.comma()}개"
    }
    Box((if (page) Modifier.page() else Modifier).then(reorderItem(reorder, c.id, RowShape)).landingLight(order.lights[c.id] ?: 0, RowShape, pad = DpSize(12.dp, 0.dp))) {
        CvRow(
            label, Modifier.drawBehind { if (held) { val x = 12.dp.toPx(); drawRoundRect(menuBg, Offset(-x, 0f), Size(size.width + x * 2, size.height), CornerRadius(16.dp.toPx())) } },
            onClick = if (ordering) null else ({ onOpen(c) }), desc = much, line = i > 0 && !held,
            onLongClick = if (ordering || onMenu == null) null else ({ onMenu(c) }), longLabel = "장 메뉴",
            name = { NumberedTitle(label, number + 1, order.numbers.turn(c.id) * 50) },
            end = {
                CvSwap(ordering, align = Alignment.CenterEnd) { on ->
                    if (on) Box(
                        Modifier.padding(start = 8.dp).size(48.dp).reorderHandle(reorder, c.id, onStep = { order.step(c.id, it) }).semantics { contentDescription = "$label 옮기기" },
                        contentAlignment = Alignment.CenterEnd,
                    ) { RowIcon(Ic.Drag) }
                    else if (!empty) Text(dayLabel(c.updatedAt), style = Cv.type.caption, color = Cv.colors.sub, maxLines = 1)
                }
            },
        )
        menu(c)
    }
}

/** 원고를 쓰다가 장 목록 메뉴에서 여는 순서 변경. */
@Composable
internal fun OrderSheet(open: Boolean, onDismiss: () -> Unit, store: ProjectStore, live: List<Chapter>) =
    CvSheet(open, onDismiss, "순서 변경", scroll = false, footer = { PrimaryButton("완료", onDismiss, Modifier.fillMaxWidth()) }) {
        val stats by store.chapterStats.collectAsState()
        val list = rememberLazyListState()
        val order = rememberOrder(store, live, LocalNotice.current)
        val reorder = rememberReorder(list, order::over, order::drop) { order.cancel() }
        LaunchedEffect(reorder.landings) { order.landed(reorder.landed) }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), list, verticalArrangement = Arrangement.Top) {
            chapterRows(order, reorder, true, stats, page = false, {}, null) {}
        }
    }
