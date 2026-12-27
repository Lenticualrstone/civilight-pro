package app.civilight.pro; import app.civilight.pro.core.jvm.*

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.PickSlide
import app.civilight.pro.core.designsystem.SideRow
import app.civilight.pro.core.designsystem.SideTitle
import app.civilight.pro.core.designsystem.pickSlide
import app.civilight.pro.core.designsystem.rememberPickSlide
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.ui.GivePlace
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalLinkDoor
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.chapterSeat
import app.civilight.pro.core.ui.dropSeat
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.home.api.ArchiveKey
import app.civilight.pro.feature.home.api.HiddenKey
import app.civilight.pro.feature.home.api.HomeKey
import app.civilight.pro.feature.home.api.LibraryKey
import app.civilight.pro.feature.home.api.NotesKey
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.home.api.TrashKey
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.mindmap.api.NoteMapKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import app.civilight.pro.feature.settings.api.SettingsKey
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey

/** 사이드바. 프로젝트 안이면 그 프로젝트의 것, 아니면 메인 홈의 것. [onGone] = 줄을 눌러 옮겨 간 뒤(서랍 닫기). */
@Composable
internal fun SideBar(stack: List<NavKey>, nav: StackNavigator, onGone: () -> Unit) {
    val top = stack.last()
    val low = when { top is NotesKey || top is NoteKey || top is NoteMapKey -> NotesKey; top is TrashKey || isSettings(top) -> SettingsKey; else -> null }
    val lowSlide = rememberPickSlide()
    val at = project(stack)
    Column(Modifier.fillMaxSize()) {
        // 프로젝트를 바꾸면 줄도 스크롤도 새것이다.
        key(at) { Box(Modifier.weight(1f).fillMaxWidth()) { if (at == null) HomeSide(top, nav, onGone) else ProjectSide(at, top, nav, onGone) } }
        // 메모와 설정은 메인 홈과 프로젝트를 오가도 그대로 있다.
        Column(Modifier.fillMaxWidth().pickSlide(lowSlide, low)) { LowRows(low, lowSlide) { nav.switchTo(it); onGone() } }
    }
}

/** 이름 줄([head])은 맨 위에 붙어 있고 가운데만 넘긴다. */
@Composable
private fun SideFrame(slide: PickSlide, selected: Any?, head: @Composable () -> Unit = {}, rows: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    head()
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().pickSlide(slide, selected.takeIf { it != NotesKey && it != SettingsKey }), content = rows)
    }
}

@Composable
private fun LowRows(top: Any?, slide: PickSlide, go: (NavKey) -> Unit) {
    SideRow(LocalAppCopy.current.notes, { go(NotesKey) }, icon = Ic.Note, selected = top == NotesKey, slide = slide, slideKey = NotesKey)
    SideRow("설정", { go(SettingsKey) }, icon = Ic.Gear, selected = top == SettingsKey, slide = slide, slideKey = SettingsKey)
}

/** 화면 → 사이드바에서 고를 줄(메인 홈). */
private fun homeRow(top: NavKey): NavKey? = when (top) {
    HomeKey, LibraryKey, HiddenKey -> top
    is SearchKey -> SearchKey()
    is NotesKey, is NoteKey, is NoteMapKey -> NotesKey
    is TrashKey -> SettingsKey
    else -> if (isSettings(top)) SettingsKey else null
}

@Composable
private fun HomeSide(top: NavKey, nav: StackNavigator, onGone: () -> Unit) {
    val copy = LocalAppCopy.current
    val slide = rememberPickSlide()
    val sel = homeRow(top)
    val door = LocalLinkDoor.current
    fun go(k: NavKey) { nav.switchTo(k); onGone() }
    SideFrame(slide, sel) {
        SideRow("홈", { go(HomeKey) }, icon = Ic.Home, selected = sel == HomeKey, slide = slide, slideKey = HomeKey)
        SideRow("검색", { nav.go(SearchKey()); onGone() }, icon = Ic.Search, selected = sel is SearchKey, slide = slide, slideKey = SearchKey())
        SideRow("모든 ${copy.project}", { go(LibraryKey) }, icon = Ic.Book, selected = sel == LibraryKey, slide = slide, slideKey = LibraryKey)
        SideRow(copy.hiddenProject, { go(HiddenKey) }, icon = Ic.Lock, selected = sel == HiddenKey, slide = slide, slideKey = HiddenKey)
        if (door != null) SideRow(door.title, { onGone(); door.start() }, icon = Ic.Globe, count = door.label, slide = slide, slideKey = "web")
    }
}

@Composable
private fun ProjectSide(project: String, top: NavKey, nav: StackNavigator, onGone: () -> Unit) {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val store = rememberProjectStore(project)
    val meta by store.meta.collectAsState()
    val chapters by store.chapters.collectAsState()
    val pages by store.pages.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val slide = rememberPickSlide()

    val live = remember(chapters) { chapters.filter { !it.archived }.sortedBy { it.index } }
    val counts = remember(pages) { pages.filter { !it.archived }.groupingBy { it.kind }.eachCount() }
    val total = counts.values.sum()
    val openCh = settings.sideChapters
    val openWiki = settings.sideWiki
    val page = (top as? PageKey)?.let { k -> pages.firstOrNull { it.id == k.pageId } }
    val category = page?.kind ?: (top as? WikiKey)?.categoryId

    val sel: Any? = when (top) {
        is SearchKey -> "search"
        is OverviewKey, is ArchiveKey -> "home"
        is ManuscriptKey -> "chapters"
        is ChapterKey -> if (openCh) "c" + top.chapterId else "chapters"
        is WikiKey, is PageKey -> if (openWiki && category != null) "w$category" else "wiki"
        is NodesKey -> "board"
        is NotesKey, is NoteKey, is NoteMapKey -> NotesKey
        else -> if (isSettings(top)) SettingsKey else "home"
    }
    fun go(k: NavKey) { nav.switchTo(k); onGone() }

    SideFrame(slide, sel, head = { ProjectSwitch(project, meta?.title.orEmpty(), nav, onGone) }) {
        SideRow("검색", { nav.go(SearchKey(project)); onGone() }, icon = Ic.Search, selected = sel == "search", slide = slide, slideKey = "search")
        SideRow("홈", { go(OverviewKey(project)) }, icon = Ic.Home, selected = sel == "home", slide = slide, slideKey = "home")
        SideRow(
            copy.manuscript, { go(ManuscriptKey(project)) }, Modifier.dropSeat(GivePlace.Manuscript), icon = Ic.Pen, selected = sel == "chapters", count = live.size.takeIf { it > 0 }?.toString(),
            fold = openCh.takeIf { live.isNotEmpty() }, onFold = { app.settings.update { it.copy(sideChapters = !it.sideChapters) } }, slide = slide, slideKey = "chapters",
        )
        if (openCh) {
            live.forEachIndexed { i, c -> SideRow(chapterLabel(i, c.title), { go(ChapterKey(project, c.id)) }, Modifier.dropSeat(chapterSeat(c.id)), indent = true, selected = sel == "c" + c.id, slide = slide, slideKey = "c" + c.id) }
        }
        SideRow(
            copy.wiki, { go(WikiKey(project)) }, Modifier.dropSeat(GivePlace.Wiki), icon = Ic.Book, selected = sel == "wiki", count = total.takeIf { it > 0 }?.toString(),
            fold = openWiki.takeIf { total > 0 }, onFold = { app.settings.update { it.copy(sideWiki = !it.sideWiki) } }, slide = slide, slideKey = "wiki",
        )
        if (openWiki) {
            meta?.categories.orEmpty().filter { (counts[it.id] ?: 0) > 0 }.forEach { k: Category ->
                SideRow(k.name, { go(WikiKey(project, k.id)) }, indent = true, count = "${counts[k.id]}", selected = sel == "w" + k.id, slide = slide, slideKey = "w" + k.id)
            }
        }
        SideRow(copy.nodes, { go(NodesKey(project)) }, icon = Ic.Board, selected = sel == "board", slide = slide, slideKey = "board")
    }
}

/** 맨 위 프로젝트 이름: 누르면 다른 프로젝트로. */
@Composable
private fun ProjectSwitch(project: String, title: String, nav: StackNavigator, onGone: () -> Unit) {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val shell = LocalShell.current
    val all by app.projects.projects.collectAsState()
    val settings by app.settings.settings.collectAsState()
    var open by remember { mutableStateOf(false) }
    Box {
        SideTitle(title, { open = true }, "${copy.project} 전환")
        val others = all.filter { !it.archived && it.id !in settings.hiddenProjects && it.id != project }.sortedByDescending { maxOf(it.openedAt, it.updatedAt) }.take(6)
        CvMenu(open, { open = false }, title = "${copy.project} 전환", items = buildList {
            add(MenuItem(title, checked = true) { onGone() })
            others.forEach { p -> add(MenuItem(p.title) { shell.openProject(p.id); onGone() }) }
            add(MenuItem("모든 ${copy.project}", Ic.Book) { nav.toLibrary(); onGone() })
            add(MenuItem("메인 홈", Ic.Home) { nav.toHome(); onGone() })
        })
    }
}
