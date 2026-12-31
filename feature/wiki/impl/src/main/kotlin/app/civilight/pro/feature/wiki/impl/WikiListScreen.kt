package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.data.ScrollMark
import app.civilight.pro.core.designsystem.Crumb
import app.civilight.pro.core.designsystem.CvClearChip
import app.civilight.pro.core.designsystem.CvEmpty
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.designsystem.SectionIcon
import app.civilight.pro.core.designsystem.rowLine
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.CategoryIcon
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalDetailPane
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.ReadOnlyStrip
import app.civilight.pro.core.ui.SaveStrip
import app.civilight.pro.core.ui.comma
import app.civilight.pro.core.ui.dayLabel
import app.civilight.pro.core.ui.kindIcon
import app.civilight.pro.core.ui.pagePadding
import app.civilight.pro.core.ui.rememberNewPage
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberReadOnly
import app.civilight.pro.core.ui.rememberTones
import app.civilight.pro.core.ui.webEditing
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey

/** 위키: 종류를 고르지 않았으면 종류의 목록, 골랐으면 그 종류의 페이지(사건은 타임라인). */
@Composable
internal fun WikiListScreen(key: WikiKey) {
    val kind = key.categoryId
    if (kind == null) WikiHome(key.projectId) else WikiKind(key.projectId, kind)
}

private const val RecentRows = 8

@Composable
private fun WikiHome(projectId: String) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val store = rememberProjectStore(projectId)
    val meta by store.meta.collectAsState()
    val loaded by store.loaded.collectAsState()
    val pages by store.pages.collectAsState()
    val readOnly = rememberReadOnly(store)
    val tones = rememberTones(store)
    val actions = rememberPageActions(store, readOnly)
    val door = rememberNewPage(app) { p -> nav.go(if (p.isChapter) ChapterKey(p.projectId, p.id) else PageKey(p.projectId, p.id)) }

    val kinds = meta?.categories.orEmpty()
    val live = remember(pages) { pages.filter { !it.archived } }
    val counts = remember(live) { live.groupingBy { it.kind }.eachCount() }
    val recent = remember(live) { live.filter { it.updatedAt > 0 }.sortedByDescending { it.updatedAt }.take(RecentRows) }

    Column(Modifier.fillMaxSize()) {
        PageBar(title = "", root = true, crumbs = listOf(Crumb(copy.wiki))) {
            IconBtn(Ic.Search, "검색", { nav.go(SearchKey(projectId)) })
            if (!readOnly) IconBtn(Ic.Plus, "새 페이지", { door.open(projectId, kinds.firstOrNull()?.id) })
            WikiMore(projectId, readOnly)
        }
        val shown = remember { mutableStateOf<ScrollableState?>(null) }
        Strips(store, readOnly, shown.value)
        if (!loaded) return@Column
        val keys = remember(kinds, recent) { listOf("title") + kinds.map { "k:${it.id}" } + "recent" + recent.map { it.id } }
        val list = rememberKeptList("wiki:$projectId", keys)
        SideEffect { shown.value = list }
        LazyColumn(Modifier.fillMaxSize(), list, pagePadding()) {
            item("title", "title") { PageTitle(copy.wiki, Modifier.padding(bottom = 16.dp)) }
            itemsIndexed(kinds, { _, k -> "k:${k.id}" }, { _, _ -> "kind" }) { i, k ->
                CvRow(
                    k.name, onClick = { nav.go(WikiKey(projectId, k.id)) }, lead = { RowIcon(kindIcon(k)) },
                    trail = (counts[k.id] ?: 0).comma(), line = i > 0, minHeight = 48.dp,
                )
            }
            if (recent.isNotEmpty()) item("recent", "section") { Section("최근 편집", Modifier.padding(top = 24.dp)) }
            itemsIndexed(recent, { _, p -> p.id }, { _, _ -> "page" }) { i, p ->
                PageRow(p, store, tones, actions, { nav.go(PageKey(projectId, p.id)) }, trail = dayLabel(p.updatedAt), line = i > 0)
            }
        }
    }
}

@Composable
private fun WikiKind(projectId: String, kind: String) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val store = rememberProjectStore(projectId)
    val meta by store.meta.collectAsState()
    val loaded by store.loaded.collectAsState()
    val pages by store.pages.collectAsState()
    val readOnly = rememberReadOnly(store)

    val category = meta?.categories?.firstOrNull { it.id == kind }
    val timeline = kind == Category.Event
    val name = if (timeline) copy.timeline else category?.name.orEmpty()
    val new = "새 ${category?.name ?: "페이지"}"
    val items = remember(pages, kind) { pages.filter { it.kind == kind && !it.archived } }

    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val tags = remember(items, timeline) { if (timeline) emptyList() else tagCounts(items) }
    // 고른 태그가 어느 페이지에도 없게 되면 저절로 풀린다.
    val tag = picked?.takeIf { t -> tags.any { it.first == t } }
    LaunchedEffect(loaded, tag) { if (loaded && tag == null) picked = null }
    val listed = remember(items, tag) { withTag(items, tag) }

    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var made by remember { mutableStateOf<String?>(null) }
    val pane = LocalDetailPane.current
    val roomy = LocalShell.current.wide && pane != null
    val split = roomy && items.isNotEmpty()
    CarryOver(split, selected?.takeIf { id -> listed.any { it.id == id } }) { nav.go(PageKey(projectId, it)) }
    // 새로 만든 것이 거른 목록에 가려지지 않게 태그를 푼다.
    // 넓은 화면에서는 새로 만든 것도 옆 칸에서 연다 — 두 칸 보기를 떠나지 않는다. 타임라인은 접은 화면에서도 머물고, 새 사건이 연도 순서의 제자리에 앉는다.
    val door = rememberNewPage(app) { p -> picked = null; if (roomy) selected = p.id; if (roomy || timeline) made = p.id else nav.go(PageKey(p.projectId, p.id)) }
    val add = { door.open(projectId, kind, fixed = true) }

    val sortKey = "wiki-sort:$projectId:$kind"
    // 정렬도 보던 자리의 하나로 함께 남긴다.
    var sort by remember(sortKey) { mutableStateOf(WikiSort.entries.firstOrNull { it.name == app.session.scroll(sortKey)?.itemId } ?: WikiSort.Name) }
    val groups = remember(listed, pages, sort, timeline) { if (timeline) emptyList() else groupPages(listed, pages, sort) }
    // 거르기 전의 묶음으로 정한다: 태그를 골라도 묶음 제목과 +의 자리가 그대로.
    val titled = remember(items, pages, timeline) { !timeline && groupPages(items, pages, WikiSort.Name).let { g -> g.size > 1 || g.any { it.id != null } } }
    // 펼친 화면의 +는 첫 묶음의 제목 옆에(시안). 묶음 제목이 없으면 위 막대에.
    val addInList = LocalShell.current.wide && titled

    Column(Modifier.fillMaxSize()) {
        PageBar(title = "", crumbs = listOf(Crumb(copy.wiki) { nav.switchTo(WikiKey(projectId)) }, Crumb(name))) {
            if (items.isNotEmpty()) {
                // 펼친 타임라인에는 사이드바의 검색만(시안).
                if (!(timeline && split)) IconBtn(Ic.Search, "검색", { nav.go(SearchKey(projectId)) })
                if (!readOnly && !addInList) IconBtn(Ic.Plus, new, add)
            }
            WikiMore(projectId, readOnly, if (timeline || items.isEmpty()) emptyList() else WikiSort.entries.map { s ->
                MenuItem(s.label, if (s == WikiSort.Name) Ic.Text else Ic.Clock, checked = s == sort) { sort = s; app.session.setScroll(sortKey, ScrollMark(s.name)) }
            } + tags.map { (t, n) -> MenuItem("$t · ${n.comma()}", Ic.category(CategoryIcon.Generic), checked = t == tag) { picked = if (t == tag) null else t } })
        }
        // 목록의 상태는 읽고 난 뒤에야 생긴다(보던 자리를 찾으려면 줄이 있어야 한다) → 목록이 스스로 알린다.
        val list = remember { mutableStateOf<ScrollableState?>(null) }
        Strips(store, readOnly, list.value.takeIf { items.isNotEmpty() })
        if (!loaded) return@Column
        if (category == null) {
            EmptyKind("", "페이지 종류 없음", "프로젝트 설정에서 삭제된 종류") { SecondaryButton(copy.wiki, { nav.switchTo(WikiKey(projectId)) }, Modifier.fillMaxWidth()) }
            return@Column
        }
        if (items.isEmpty()) {
            EmptyKind(name, "${category.name} 없음", emptyHint(category, copy.manuscript)) { if (!readOnly) PrimaryButton(new, add, Modifier.fillMaxWidth(), Ic.Plus) }
            return@Column
        }
        val ordered = remember(items) { if (timeline) timelineOrder(items) else emptyList() }
        val first = if (timeline) ordered.first().id else groups.first().pages.first().id
        val shown = if (split) selected?.takeIf { id -> (if (timeline) items else listed).any { it.id == id } } ?: first else null
        val pick: (WikiPage) -> Unit = { if (split) selected = it.id else nav.go(PageKey(projectId, it.id)) }
        ListAndDetail(split, shown, { id -> pane?.invoke(PageKey(projectId, id)) }) {
            if (timeline) Timeline(store, name, ordered, pages, shown, readOnly, made, { made = null }, pick, add.takeIf { !readOnly && !LocalShell.current.wide }) { list.value = it }
            else KindList(store, "wiki:$projectId:$kind", name, groups.takeIf { titled } ?: groups.take(1), titled, sort, tag, { picked = null }, shown, readOnly, made, { made = null }, pick, add.takeIf { addInList && !readOnly }, new) { list.value = it }
        }
    }
}

@Composable
private fun KindList(
    store: ProjectStore, place: String, name: String, groups: List<PageGroup>, titled: Boolean, sort: WikiSort, tag: String?, onClear: () -> Unit, selected: String?, readOnly: Boolean,
    made: String?, onShown: () -> Unit, onOpen: (WikiPage) -> Unit, onAdd: (() -> Unit)?, addLabel: String, onList: (LazyListState) -> Unit,
) {
    val tones = rememberTones(store)
    val actions = rememberPageActions(store, readOnly)
    val keys = remember(groups, titled, tag) { listOfNotNull("title", "tag".takeIf { tag != null }) + groups.flatMap { g -> (if (titled) listOf(g.key) else emptyList()) + g.pages.map { it.id } } }
    val list = rememberKeptList(place, keys)
    SideEffect { onList(list) }
    Reveal(list, keys, made, onShown)
    // 고르면 고른 태그가 보이는 맨 위로.
    val was = remember { arrayOf(tag) }
    LaunchedEffect(tag) { if (was[0] != tag) { was[0] = tag; if (tag != null) list.scrollToItem(0) } }
    LazyColumn(Modifier.fillMaxSize(), list, pagePadding()) {
        item("title", "title") { PageTitle(name, Modifier.padding(bottom = 16.dp)) }
        if (tag != null) item("tag", "tag") { Box(Modifier.padding(bottom = 16.dp)) { CvClearChip(tag, "태그 거르기 해제", onClear) } }
        groups.forEachIndexed { gi, g ->
            if (titled) item(g.key, "section") {
                Section(g.title, Modifier.padding(top = if (gi == 0) 0.dp else 16.dp), action = if (gi == 0 && onAdd != null) ({ SectionIcon(Ic.Plus, addLabel, onAdd) }) else null)
            }
            val at = g.pages.indexOfFirst { it.id == selected }
            itemsIndexed(g.pages, { _, p -> p.id }, { _, _ -> "page" }) { i, p ->
                PageRow(p, store, tones, actions, { onOpen(p) }, trail = if (sort == WikiSort.Recent) dayLabel(p.updatedAt) else null, line = rowLine(i, at), selected = i == at)
            }
        }
    }
}

private val PageGroup.key get() = "g:${id.orEmpty()}"

/** 위 막대 아래의 띠. [list] = 저장 실패 띠가 내려올 때 읽던 줄을 제자리에 둘 목록. 웹에서 편집 중인 것은 껍데기의 막대가 이미 알린다. */
@Composable
private fun Strips(store: ProjectStore, readOnly: Boolean, list: ScrollableState?) {
    val pad = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
    if (readOnly && !webEditing()) ReadOnlyStrip(pad) else SaveStrip(store, pad, list)
}

@Composable
private fun EmptyKind(name: String, title: String, desc: String, action: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().padding(pagePadding(bottom = 0.dp))) {
    if (name.isNotEmpty()) PageTitle(name, Modifier.padding(bottom = 24.dp))
    CvEmpty(title, desc, actions = action)
}

/** 빈 목록의 둘째 줄: 여기에 만들면 무엇이 되는지. */
private fun emptyHint(k: Category, manuscript: String): String = when (k.id) {
    Category.Character -> "이름만 적어도 ${manuscript}의 화자로 사용 가능"
    Category.Nation -> "세력과 인물의 소속으로 선택 가능"
    Category.Faction -> "인물의 소속으로 선택 가능"
    Category.Event -> "연도를 적으면 순서대로 정렬"
    else -> "글 속의 이름을 링크로 연결 가능"
}
