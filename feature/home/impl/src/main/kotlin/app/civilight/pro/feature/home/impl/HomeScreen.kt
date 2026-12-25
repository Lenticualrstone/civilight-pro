package app.civilight.pro.feature.home.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.brand.introRise
import app.civilight.pro.core.designsystem.CardShape
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.CvSwap
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.MenuPlace
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.ButtonRise
import app.civilight.pro.core.ui.DocRef
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalLinkDoor
import app.civilight.pro.core.ui.LocalPaperBottom
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.ProjectFace
import app.civilight.pro.core.ui.dayLabel
import app.civilight.pro.core.ui.rememberDocPicker
import app.civilight.pro.core.ui.rememberNewPage
import app.civilight.pro.core.ui.risesFrom
import app.civilight.pro.core.ui.shared
import app.civilight.pro.core.ui.sharedText
import app.civilight.pro.core.ui.webEditing
import app.civilight.pro.feature.home.api.HiddenKey
import app.civilight.pro.feature.home.api.LibraryKey
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.home.api.TrashKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.settings.api.SettingsKey
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/** 새 프로젝트 · 가져오기 · 예시: 메인 홈과 모든 프로젝트가 함께 쓰는 들어오는 길. [rememberHomeStart]의 shown = 가져온 것이 이 화면에 보이는지. */
internal class HomeStart(val rise: ButtonRise, val newProject: () -> Unit, val import: () -> Unit, val sample: () -> Unit, val sampling: Boolean)

@Composable
internal fun rememberHomeStart(shown: (projectId: String) -> Boolean): HomeStart {
    val app = LocalAppContainer.current
    val shell = LocalShell.current
    val notice = LocalNotice.current
    val scope = rememberCoroutineScope()
    val locked = webEditing()
    var naming by rememberSaveable { mutableStateOf(false) }
    var file by remember { mutableStateOf<DocRef?>(null) }
    var sampling by remember { mutableStateOf(false) }
    val picker = rememberDocPicker { doc, _ -> file = doc }
    val rise = remember { ButtonRise() }
    NewProjectSheet(naming, { naming = false }, rise) { shell.openProject(it) }
    ImportSheet(file, shown) { file = null }
    fun free(work: () -> Unit) { if (locked) notice.show(WEB_LOCKED) else work() }
    return HomeStart(
        rise,
        newProject = { free { naming = true } },
        import = { free { if (!picker.open()) notice.show("파일 앱을 열 수 없음") } },
        sample = {
            free {
                if (!sampling) {
                    sampling = true
                    scope.launch {
                        try { shell.openProject(createSampleWorld(app).id) } catch (e: CancellationException) { throw e } catch (e: Exception) { notice.show("예시를 만들지 못함 · 저장 공간 확인") } finally { sampling = false }
                    }
                }
            }
        },
        sampling = sampling,
    )
}

/** 메인 홈: 앱 이름 · 검색 · 새로 만들기 · 이어 쓰기 · 최근 프로젝트. 맨 아래는 빛의 자리로 비운다. */
@Composable
internal fun MainHome() {
    val app = LocalAppContainer.current
    val shelf = rememberShelf()
    val loaded by app.projects.loaded.collectAsState()
    val many = if (Cv.frame.wide) 3 else 4
    // 즐겨찾기가 앞자리를 다 채웠으면 새것이 여기 보이지 않는다.
    val start = rememberHomeStart { id ->
        val s = app.settings.settings.value
        homeOrder(shelfOf(app.projects.projects.value, emptyList(), s.hiddenProjects).live, s.homeOrder).take(many).any { it.id == id }
    }
    val paper = remember { PaperSpan() }
    Column(Modifier.fillMaxSize().onGloballyPositioned { paper.left = it.positionInWindow().x; paper.width = it.size.width }) {
        HomeBar(first = loaded && shelf.empty)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).page().padding(bottom = 72.dp + LocalPaperBottom.current)) {
            AppName()
            // 다 읽기 전에는 비었다고도 있다고도 그리지 않는다.
            if (loaded) CvSwap(shelf.empty, Modifier.fillMaxWidth(), Alignment.TopCenter) { empty -> if (empty) FirstHome(start) else FullHome(shelf, start, paper) }
        }
    }
}

/** 종이의 자리. 누른 타일이 종이의 어디인지(빛이 갈라지는 자리)를 셈한다. */
private class PaperSpan { var left = 0f; var width = 0; fun at(x: Float) = if (width > 0) ((x - left) / width).coerceIn(0f, 1f) else 0.5f }

@Composable
private fun HomeBar(first: Boolean) {
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val door = LocalLinkDoor.current
    var more by remember { mutableStateOf(false) }
    PageBar("", Modifier.introRise(0), root = true, line = false) {
        // 펼친 화면은 사이드바에 「웹 연결」이 늘 있다.
        if (door != null && !Cv.frame.wide && !first) Box {
            IconBtn(Ic.Globe, if (door.live) "웹 연결됨" else door.title, door::start)
            if (door.live) Box(Modifier.align(Alignment.Center).offset(11.dp, (-11).dp).size(8.dp).background(Cv.colors.accent, CircleShape))
        }
        Box {
            IconBtn(Ic.More, "더 보기", { more = true })
            CvMenu(more, { more = false }, listOf(
                MenuItem(copy.library, Ic.Book) { nav.toLibrary() },
                MenuItem(copy.hiddenProject, Ic.Lock) { nav.switchTo(HiddenKey) },
                MenuItem("휴지통", Ic.Trash) { nav.go(TrashKey()) },
                MenuItem("설정", Ic.Gear) { nav.switchTo(SettingsKey) },
            ), title = "더 보기")
        }
    }
}

@Composable
private fun FirstHome(start: HomeStart) = Column(Modifier.introRise(1).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    val c = Cv.colors
    val project = LocalAppCopy.current.project
    Text("첫 이야기", Modifier.semantics { heading() }, style = Cv.type.heading, color = c.on, textAlign = TextAlign.Center)
    Spacer(Modifier.height(4.dp))
    Text("이름만 정하면 바로 쓰기", style = Cv.type.input, color = c.sub, textAlign = TextAlign.Center)
    Spacer(Modifier.height(24.dp))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryButton("새 $project", start.newProject, Modifier.fillMaxWidth().risesFrom(start.rise, "새 $project"), Ic.Plus)
        SecondaryButton("예시로 둘러보기", start.sample, Modifier.fillMaxWidth(), Ic.Book, busy = start.sampling, busyText = "예시 만드는 중")
        QuietButton("가져오기", start.import, Modifier.fillMaxWidth(), Ic.Download)
    }
}

@Composable
private fun FullHome(shelf: Shelf, start: HomeStart, paper: PaperSpan) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val door = rememberProjectDoor()
    val order = app.settings.settings.collectAsState().value.homeOrder
    val resume = resumeOf(shelf.live, rememberSummaries())
    val now = remember(shelf, order) { homeOrder(shelf.live, order) }
    // 손으로 옮긴 차례는 바로 보인다.
    val tiles = key(order) { rememberStill(now) { it.id } }
    val stars = remember(now) { now.filter { it.favorite }.map { it.id } }
    val notice = LocalNotice.current
    val move = { id: String, by: Int ->
        movedTo(stars, id, stars.indexOf(id) + by)?.let { next ->
            app.settings.setHomeOrder(keptOrder(next, order))
            notice.show("순서 변경됨", "되돌리기") { app.settings.setHomeOrder(order) }
        }
        Unit
    }
    Column(Modifier.fillMaxWidth()) {
        SearchPill("모든 ${copy.project}에서 검색") { nav.go(SearchKey()) }
        Spacer(Modifier.height(24.dp))
        MakeRow(start)
        Spacer(Modifier.height(24.dp))
        AnimatedVisibility(
            resume != Resume.None, enter = EnterTransition.None,
            exit = shrinkVertically(CvMotion.normal<IntSize>().orSnap()) + fadeOut(CvMotion.vanish<Float>().orSnap()),
        ) {
            // 사라지는 동안에도 마지막 글이 남아 있게.
            val here = remember { mutableStateOf<Resume.Here?>(null) }
            if (resume is Resume.Here) here.value = resume
            val h = here.value
            ResumeCard(h?.title, h?.line.orEmpty(), Modifier.introRise(6).padding(bottom = 16.dp).then(if (h != null) Modifier.shared("resume-${h.chapterId}") else Modifier)) {
                if (h != null) { app.projects.open(h.project.id).markOpened(); nav.go(ChapterKey(h.project.id, h.chapterId)) }
            }
        }
        Section("최근 ${copy.project}", Modifier.introRise(7), line = false) { QuietButton("모두 보기", { nav.go(LibraryKey) }, edge = EdgeAlign.End) }
        Spacer(Modifier.height(4.dp))
        if (tiles.isEmpty()) Text("쓰는 중인 ${copy.project} 없음", Modifier.introRise(8), style = Cv.type.note, color = Cv.colors.sub)
        else Tiles(tiles, order, door, paper) { m -> if (m.favorite && stars.size > 1) stepItems(stars.indexOf(m.id), stars.size, "앞으로 이동", "뒤로 이동") { move(m.id, it) } else emptyList() }
    }
}

/** 누르면 검색 화면으로 이어지는 입력란 모양의 버튼. */
@Composable
private fun SearchPill(hint: String, onClick: () -> Unit) {
    val c = Cv.colors
    Row(
        Modifier.introRise(1).fillMaxWidth().shared("search").heightIn(min = 56.dp).background(c.bg, CircleShape).border(1.dp, c.edge, CircleShape).tap(CircleShape, onClick, label = "검색").padding(start = 17.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(17.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.Search, null, Modifier.size(22.dp), tint = c.on)
        Text(hint, Modifier.weight(1f), style = Cv.type.input, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MakeRow(start: HomeStart) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val notice = LocalNotice.current
    val locked = webEditing()
    val page = rememberNewPage(app, start.newProject) { p -> nav.go(if (p.isChapter) ChapterKey(p.projectId, p.id) else PageKey(p.projectId, p.id)) }
    Row(Modifier.fillMaxWidth()) {
        Make("새 ${copy.project}", Ic.Book, Modifier.weight(1f).introRise(2), start.newProject)
        Make("새 페이지", Ic.Page, Modifier.weight(1f).introRise(3)) { if (locked) notice.show(WEB_LOCKED) else page.open(null) }
        // 잇달아 누르면 이미 새 메모로 가는 중이다. 빈 메모를 하나 더 쌓지 않는다.
        Make("새 ${copy.memo}", Ic.Note, Modifier.weight(1f).introRise(4)) { if (nav.current !is NoteKey) nav.go(NoteKey(app.projects.notes.createNote().id, focusEnd = true)) }
        Make("가져오기", Ic.Download, Modifier.weight(1f).introRise(5), start.import)
    }
}

/** 새로 만들기 하나: 원 56과 글. 누르는 면은 원과 글을 함께 덮는다. */
@Composable
private fun Make(text: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) = Box(modifier, contentAlignment = Alignment.TopCenter) {
    val c = Cv.colors
    Column(Modifier.defaultMinSize(minWidth = 88.dp).tap(CardShape, onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(56.dp).background(c.fill, CircleShape), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp), tint = c.on) }
        Text(text, style = Cv.type.plain.copy(fontSize = 14.sp, lineHeight = 20.sp), color = c.on, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** 접은 화면은 두 줄에 넷, 펼친 화면은 한 줄에 셋. 글자를 크게 하면 한 칸씩 줄인다. [order] = 손으로 정한 차례, [steps] = 그 차례를 옮기는 메뉴 줄. */
@Composable
private fun Tiles(all: List<ProjectMeta>, order: List<String>, door: ProjectDoor, paper: PaperSpan, steps: (ProjectMeta) -> List<MenuItem>) {
    val wide = Cv.frame.wide
    val big = LocalDensity.current.fontScale >= BIG_TEXT
    val columns = (if (wide) 3 else 2) - (if (big) 1 else 0)
    Layout({ all.take(if (wide) 3 else 4).forEachIndexed { i, m -> key(m.id) { Tile(m, door, paper, steps(m), Modifier.glide(order).introRise(8 + i)) } } }, Modifier.fillMaxWidth()) { tiles, c ->
        val gap = 12.dp.roundToPx()
        val w = (c.maxWidth - gap * (columns - 1)) / columns
        val rows = tiles.map { it.measure(Constraints.fixedWidth(w)) }.chunked(columns)
        val heights = rows.map { row -> row.maxOf { it.height } }
        layout(c.maxWidth, heights.sum() + gap * (rows.size - 1).coerceAtLeast(0)) {
            var y = 0
            rows.forEachIndexed { r, row -> row.forEachIndexed { i, p -> p.placeRelative(i * (w + gap), y) }; y += heights[r] + gap }
        }
    }
}

/** [turn]이 바뀌어 자리가 옮겨지면 보이던 자리에서 새 자리로 미끄러진다. 창의 크기가 바뀌어 옮겨진 것은 따라 움직이지 않는다. */
@Composable
private fun Modifier.glide(turn: Any): Modifier {
    val scope = rememberCoroutineScope()
    val slide = remember { Animatable(IntOffset.Zero, IntOffset.VectorConverter) }
    val seen = remember { arrayOfNulls<Any>(2) }
    val move = CvMotion.normal<IntOffset>()
    val calm = Cv.reducedMotion
    return layout { m, c ->
        val p = m.measure(c)
        layout(p.width, p.height) {
            coordinates?.positionInParent()?.round()?.let { at ->
                val was = seen[1] as IntOffset?
                if (was != null && was != at && seen[0] != turn && !calm) {
                    val from = was - at + slide.value
                    scope.launch(start = CoroutineStart.UNDISPATCHED) { slide.snapTo(from); slide.animateTo(IntOffset.Zero, move) }
                }
                if (was != at) seen[1] = at
                seen[0] = turn
            }
            p.place(slide.value)
        }
    }
}

private val TileShape = RoundedCornerShape(20.dp)

@Composable
private fun Tile(m: ProjectMeta, door: ProjectDoor, paper: PaperSpan, steps: List<MenuItem>, modifier: Modifier) {
    val c = Cv.colors
    val shell = LocalShell.current
    var menu by remember { mutableStateOf(false) }
    val at = remember { floatArrayOf(0f) }
    val open = { shell.openProject(m.id, paper.at(at[0])) }
    Box(modifier.onGloballyPositioned { at[0] = it.positionInWindow().x + it.size.width / 2f }) {
        Row(
            Modifier.arriving(m.id, TileShape).fillMaxWidth().heightIn(min = 72.dp).border(1.dp, c.line, TileShape).tap(TileShape, open, onLongClick = { menu = true }, longLabel = "메뉴").padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            ProjectFace(m)
            Column(Modifier.weight(1f)) {
                Text(m.title, Modifier.sharedText("name-${m.id}", Cv.type.strong, Cv.type.title), style = Cv.type.strong, color = c.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(dayLabel(lastUsed(m)), style = Cv.type.caption, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        CvMenu(menu, { menu = false }, door.menu(m, steps, open), MenuPlace.Block, m.title)
    }
}
