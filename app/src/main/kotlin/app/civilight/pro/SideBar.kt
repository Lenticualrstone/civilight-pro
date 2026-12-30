package app.civilight.pro

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.PickSlide
import app.civilight.pro.core.designsystem.SideAction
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
import app.civilight.pro.core.ui.NewPageDoor
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.chapterSeat
import app.civilight.pro.core.ui.dropSeat
import app.civilight.pro.core.ui.rememberNewChapter
import app.civilight.pro.core.ui.rememberNewPage
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberReadOnly
import app.civilight.pro.core.ui.starPages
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
import app.civilight.pro.feature.scenario.impl.SideChapterMenu
import app.civilight.pro.feature.scenario.impl.SideChapters
import app.civilight.pro.feature.scenario.impl.rememberSideChapters
import app.civilight.pro.feature.settings.api.SettingsKey
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey

/** 사이드바. 프로젝트 안이면 그 프로젝트의 것, 아니면 메인 홈의 것. [onGone] = 줄을 눌러 옮겨 간 뒤(서랍 닫기). */
@Composable
internal fun SideBar(stack: List<NavKey>, nav: StackNavigator, doors: SideDoors?, onGone: () -> Unit) {
    val top = stack.last()
    val low = when { top is NotesKey || top is NoteKey || top is NoteMapKey -> NotesKey; top is TrashKey || isSettings(top) -> SettingsKey; else -> null }
    val lowSlide = rememberPickSlide()
    val at = project(stack)
    Column(Modifier.fillMaxSize()) {
        // 프로젝트를 바꾸면 줄도 스크롤도 새것이다.
        key(at) { Box(Modifier.weight(1f).fillMaxWidth()) { if (at == null || doors == null) HomeSide(top, nav, onGone) else ProjectSide(at, top, nav, doors, onGone) } }
        // 메모와 설정은 메인 홈과 프로젝트를 오가도 그대로 있다.
        // 줄이 늘어난 만큼 한 줄에 나란히. 글자가 아주 크면 두 줄로 내려앉는다.
        FlowRow(Modifier.fillMaxWidth().pickSlide(lowSlide, low)) { LowRows(low, lowSlide) { nav.switchTo(it); onGone() } }
    }
}

/**
 * 사이드바의 줄에서 여는 것들. 사이드바는 접거나 사이드 보기가 열리거나 기기를 접고 펴면 통째로 사라지므로,
 * 떠 있는 시트와 적던 이름이 남게 뿌리([Places])가 들고 있는다.
 */
internal class SideDoors(val newPage: NewPageDoor, val newChapter: () -> Unit, val chapters: SideChapters, all: MutableState<Boolean>) {
    /** 즐겨찾기를 다섯 너머까지 펼쳤는지. */
    var allStars by all
}

@Composable
internal fun rememberSideDoors(project: String, nav: StackNavigator, onGone: () -> Unit): SideDoors {
    val app = LocalAppContainer.current
    val store = rememberProjectStore(project)
    val chapters by store.chapters.collectAsState()
    val live = remember(chapters) { chapters.filter { !it.archived }.sortedBy { it.index } }
    fun go(k: NavKey) { nav.switchTo(k); onGone() }
    // 서랍은 만들 때까지 뒤에 그대로 있다 — 그만두면 있던 자리로.
    val newPage = rememberNewPage(app) { p -> go(if (p.isChapter) ChapterKey(p.projectId, p.id) else PageKey(p.projectId, p.id)) }
    // 되돌리면 새 장을 만들기 전에 쓰던 장으로.
    val before = remember { arrayOfNulls<ChapterKey>(1) }
    val newChapter = rememberNewChapter(store, { before[0] = nav.current as? ChapterKey; go(ChapterKey(project, it)) }) { gone ->
        if ((nav.current as? ChapterKey)?.chapterId == gone) before[0]?.let(nav::replace) ?: nav.back()
    }
    val menu = rememberSideChapters(store, live)
    val all = rememberSaveable { mutableStateOf(false) }
    return remember(newPage, newChapter, menu, all) { SideDoors(newPage, newChapter, menu, all) }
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
    SideRow(LocalAppCopy.current.notes, { go(NotesKey) }, icon = Ic.Note, selected = top == NotesKey, slide = slide, slideKey = NotesKey, snug = true)
    SideRow("설정", { go(SettingsKey) }, icon = Ic.Gear, selected = top == SettingsKey, slide = slide, slideKey = SettingsKey, snug = true)
}

/** 펼친 화면에서만: 사이드바를 접는다. 다시 펴는 것은 위 막대의 ≡. */
@Composable
private fun shutAction(): SideAction? {
    if (!LocalShell.current.wide) return null
    val settings = LocalAppContainer.current.settings
    return SideAction(Ic.Panel, "사이드바 접기") { settings.update { it.copy(sideShut = true) } }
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
        SideRow("홈", { go(HomeKey) }, icon = Ic.Home, selected = sel == HomeKey, slide = slide, slideKey = HomeKey, action = shutAction())
        SideRow("검색", { nav.go(SearchKey()); onGone() }, icon = Ic.Search, selected = sel is SearchKey, slide = slide, slideKey = SearchKey())
        SideRow("모든 ${copy.project}", { go(LibraryKey) }, icon = Ic.Book, selected = sel == LibraryKey, slide = slide, slideKey = LibraryKey)
        SideRow(copy.hiddenProject, { go(HiddenKey) }, icon = Ic.Lock, selected = sel == HiddenKey, slide = slide, slideKey = HiddenKey)
        if (door != null) SideRow(door.title, { onGone(); door.start() }, icon = Ic.Globe, count = door.label, slide = slide, slideKey = "web")
    }
}

@Composable
private fun ProjectSide(project: String, top: NavKey, nav: StackNavigator, doors: SideDoors, onGone: () -> Unit) {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val store = rememberProjectStore(project)
    val meta by store.meta.collectAsState()
    val chapters by store.chapters.collectAsState()
    val pages by store.pages.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val slide = rememberPickSlide()
    val readOnly = rememberReadOnly(store)

    val live = remember(chapters) { chapters.filter { !it.archived }.sortedBy { it.index } }
    val counts = remember(pages) { pages.filter { !it.archived }.groupingBy { it.kind }.eachCount() }
    val total = counts.values.sum()
    val stars = remember(pages, meta?.starOrder) { starPages(pages, meta?.starOrder.orEmpty()) }
    val shownStars = sideStars(stars, doors.allStars)
    val openCh = settings.sideChapters
    val openWiki = settings.sideWiki
    val openStars = settings.sideStars
    val page = (top as? PageKey)?.let { k -> pages.firstOrNull { it.id == k.pageId } }
    val category = page?.kind ?: (top as? WikiKey)?.categoryId

    val sel: Any? = when (top) {
        is SearchKey -> "search"
        is OverviewKey, is ArchiveKey -> "home"
        is ManuscriptKey -> "chapters"
        is ChapterKey -> if (openCh) "c" + top.chapterId else "chapters"
        // 즐겨찾기에 보이는 페이지면 그 줄을, 아니면 위키의 종류를.
        is WikiKey, is PageKey -> if (page != null && openStars && shownStars.any { it.id == page.id }) "s" + page.id else if (openWiki && category != null) "w$category" else "wiki"
        is NodesKey -> "board"
        is NotesKey, is NoteKey, is NoteMapKey -> NotesKey
        else -> if (isSettings(top)) SettingsKey else "home"
    }
    fun go(k: NavKey) { nav.switchTo(k); onGone() }

    SideFrame(slide, sel, head = { ProjectSwitch(project, meta?.title.orEmpty(), nav, onGone) }) {
        SideRow("검색", { nav.go(SearchKey(project)); onGone() }, icon = Ic.Search, selected = sel == "search", slide = slide, slideKey = "search")
        SideRow("홈", { go(OverviewKey(project)) }, icon = Ic.Home, selected = sel == "home", slide = slide, slideKey = "home")
        if (stars.isNotEmpty()) {
            val fold = { app.settings.update { it.copy(sideStars = !it.sideStars) } }
            SideRow(copy.favorites, fold, icon = Ic.Star, count = "${stars.size}", fold = openStars, onFold = fold, slide = slide, slideKey = "stars")
            if (openStars) {
                shownStars.forEach { p -> key(p.id) { SideRow(p.title.ifBlank { "이름 없음" }, { go(PageKey(project, p.id)) }, indent = true, selected = sel == "s" + p.id, slide = slide, slideKey = "s" + p.id) } }
                if (stars.size > SideStars) SideRow(if (doors.allStars) "적게 보기" else "모두 보기", { doors.allStars = !doors.allStars }, indent = true, slide = slide, slideKey = "stars-all")
            }
        }
        SideRow(
            copy.manuscript, { go(ManuscriptKey(project)) }, Modifier.dropSeat(GivePlace.Manuscript), icon = Ic.Pen, selected = sel == "chapters", count = live.size.takeIf { it > 0 }?.toString(),
            fold = openCh.takeIf { live.isNotEmpty() }, onFold = { app.settings.update { it.copy(sideChapters = !it.sideChapters) } }, folds = true,
            action = if (readOnly) null else SideAction(Ic.Plus, "새 장", doors.newChapter), slide = slide, slideKey = "chapters",
        )
        if (openCh) live.forEachIndexed { i, c ->
            key(c.id) {
                Box {
                    SideRow(
                        chapterLabel(i, c.title), { go(ChapterKey(project, c.id)) }, Modifier.dropSeat(chapterSeat(c.id)), indent = true, selected = sel == "c" + c.id, slide = slide, slideKey = "c" + c.id,
                        onLongClick = if (readOnly) null else ({ doors.chapters.open(c) }), longLabel = "장 메뉴",
                    )
                    if (!readOnly) SideChapterMenu(doors.chapters, store, live, c) { if ((nav.current as? ChapterKey)?.chapterId == c.id) nav.back() }
                }
            }
        }
        SideRow(
            copy.wiki, { go(WikiKey(project)) }, Modifier.dropSeat(GivePlace.Wiki), icon = Ic.Book, selected = sel == "wiki", count = total.takeIf { it > 0 }?.toString(),
            fold = openWiki.takeIf { total > 0 }, onFold = { app.settings.update { it.copy(sideWiki = !it.sideWiki) } }, folds = true,
            action = if (readOnly) null else SideAction(Ic.Plus, "새 페이지") { doors.newPage.open(project) }, slide = slide, slideKey = "wiki",
        )
        if (openWiki) {
            meta?.categories.orEmpty().filter { (counts[it.id] ?: 0) > 0 }.forEach { k: Category ->
                SideRow(k.name, { go(WikiKey(project, k.id)) }, indent = true, count = "${counts[k.id]}", selected = sel == "w" + k.id, slide = slide, slideKey = "w" + k.id)
            }
        }
        SideRow(copy.nodes, { go(NodesKey(project)) }, icon = Ic.Board, selected = sel == "board", slide = slide, slideKey = "board")
    }
}

/** 사이드바에 먼저 보이는 즐겨찾기의 수. 원고와 위키가 첫 화면에서 밀려나지 않게. */
internal const val SideStars = 5

/** 즐겨찾기 가운데 사이드바에 보일 것. [all]이면 모두. */
internal fun <T> sideStars(stars: List<T>, all: Boolean): List<T> = if (all) stars else stars.take(SideStars)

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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SideTitle(title, { open = true }, "${copy.project} 전환", Modifier.weight(1f))
            shutAction()?.let { IconBtn(it.icon, it.label, it.onClick, tint = Cv.colors.sub, size = 20.dp) }
        }
        val others = all.filter { !it.archived && it.id !in settings.hiddenProjects && it.id != project }.sortedByDescending { maxOf(it.openedAt, it.updatedAt) }.take(6)
        CvMenu(open, { open = false }, title = "${copy.project} 전환", items = buildList {
            add(MenuItem(title, checked = true) { onGone() })
            others.forEach { p -> add(MenuItem(p.title) { shell.openProject(p.id); onGone() }) }
            add(MenuItem("모든 ${copy.project}", Ic.Book) { nav.toLibrary(); onGone() })
            add(MenuItem("메인 홈", Ic.Home) { nav.toHome(); onGone() })
        })
    }
}
