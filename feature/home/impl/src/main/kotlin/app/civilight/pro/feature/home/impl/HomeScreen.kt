package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.CardShape
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMenu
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
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.DocRef
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalLinkDoor
import app.civilight.pro.core.ui.LocalPaperBottom
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.NewPageDoor
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.ProjectFace
import app.civilight.pro.core.ui.dayLabel
import app.civilight.pro.core.ui.rememberDocPicker
import app.civilight.pro.core.ui.rememberNewPage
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
import kotlinx.coroutines.launch

/** 새 프로젝트 · 가져오기 · 예시: 메인 홈과 모든 프로젝트가 함께 쓰는 들어오는 길. [rememberHomeStart]의 shown = 가져온 것이 이 화면에 보이는지. */
internal class HomeStart(val newProject: () -> Unit, val import: () -> Unit, val sample: () -> Unit, val sampling: Boolean)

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
    NewProjectSheet(naming, { naming = false }) { shell.openProject(it) }
    ImportSheet(file, shown) { file = null }
    fun free(work: () -> Unit) { if (locked) notice.show(WEB_LOCKED) else work() }
    return HomeStart(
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

/** 메인 홈: 앱 이름 · 검색 · 새로 만들기 · 이어 쓰기 · 최근 프로젝트. 한 화면에 맞춘다. */
@Composable
internal fun MainHome() {
    val app = LocalAppContainer.current
    val shelf = rememberShelf()
    val loaded by app.projects.loaded.collectAsState()
    val seats = remember { TileSeats() }
    // 즐겨찾기가 앞자리를 다 채웠으면 새것이 여기 보이지 않는다.
    val start = rememberHomeStart { id ->
        val s = app.settings.settings.value
        homeOrder(shelfOf(app.projects.projects.value, emptyList(), s.hiddenProjects).live, s.homeOrder).take(seats.count).any { it.id == id }
    }
    Column(Modifier.fillMaxSize()) {
        HomeBar(first = loaded && shelf.empty)
        // 다 읽기 전에는 비었다고도 있다고도 그리지 않는다.
        val parts = if (!loaded) HomeParts() else if (shelf.empty) HomeParts(listOf<@Composable () -> Unit>({ FirstHome(start) })) else fullHome(shelf, start)
        HomeBody(parts, seats, Modifier.weight(1f))
    }
}

/** 메인 홈에 놓을 것. [blocks]와 [tiles]의 하나하나는 부품 하나씩만 그린다([tiles]는 열쇠와 함께). [head]가 없으면 「최근」 묶음이 없다. */
private class HomeParts(
    val blocks: List<@Composable () -> Unit> = emptyList(), val near: Boolean = false, val head: (@Composable () -> Unit)? = null,
    val tiles: List<Pair<String, @Composable () -> Unit>> = emptyList(), val columns: Int = 1,
)

/** 지금의 창에 놓을 수 있는 타일의 수. 재면서 적고, 가져온 것이 여기 보일지 볼 때 읽는다. */
private class TileSeats { var count = MOST }

/** 접은 화면의 타일은 많아야 넷. */
private const val MOST = 4

/**
 * 머리 막대 아래의 남은 자리에 온전히 들어가는 것만 놓는다([homeFit]). 재기와 놓기를 한 번에 끝낸다.
 * 가장 줄여도 들어가지 않을 때만 넘길 수 있다. 바닥의 빛 위로 글이 내려가는 것은 자리가 모자랄 때뿐이다.
 */
@Composable
private fun HomeBody(parts: HomeParts, seats: TileSeats, modifier: Modifier) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val floor = HOME_FLOOR.dp + LocalPaperBottom.current
    val room = constraints.maxHeight - with(LocalDensity.current) { floor.roundToPx() }
    val most = if (Cv.frame.wide) 3 else MOST
    val scroll = rememberScrollState()
    // 넘칠 때의 놓기는 넘길 수 있게 되기 전에도 같아서, 켜지는 순간에 자리가 바뀌지 않는다.
    var over by remember { mutableStateOf(false) }
    Layout(
        listOf<@Composable () -> Unit>({ AppName() }, { parts.blocks.forEach { it() } }, { parts.head?.invoke() }, { parts.tiles.forEach { (id, tile) -> key(id) { tile() } } }),
        Modifier.fillMaxWidth().then(if (over) Modifier.verticalScroll(scroll) else Modifier).page().padding(bottom = floor),
    ) { (name, blocks, head, tiles), c ->
        val w = c.maxWidth
        val full = Constraints.fixedWidth(w)
        val gap = TILE_GAP.dp.roundToPx()
        val columns = parts.columns
        val each = (w - gap * (columns - 1)) / columns
        val body = blocks.map { it.measure(full) }
        val top = head.firstOrNull()?.measure(full)
        val rows = tiles.map { it.measure(Constraints.fixedWidth(each)) }.chunked(columns)
        val heights = rows.map { row -> row.maxOf { it.height } }
        fun sizes(rows: List<Int>) = HomeSizes(name.first().maxIntrinsicHeight(w), body.map { it.height }, top?.height ?: 0, rows, parts.near, density)
        val s = sizes(heights)
        val fit = homeFit(room, s)
        if (over == fit.fits) over = !fit.fits
        // 아직 없는 타일의 자리까지 셈한다.
        if (heights.isNotEmpty()) seats.count = minOf(most, homeFit(room, sizes(List((most + columns - 1) / columns) { heights.max() })).rows * columns)

        val mark = if (fit.name == 0) null else name.first().measure(Constraints(w, w, s.nameTall(fit), s.nameTall(fit)))
        layout(w, s.tall(fit).coerceAtMost(c.maxHeight)) {
            mark?.placeRelative(0, 0)
            var y = s.nameTall(fit)
            body.forEachIndexed { i, p -> if (i > 0) y += s.px(fit.gap); p.placeRelative(0, y); y += p.height }
            if (fit.rows == 0) return@layout
            y += s.aboveHead(fit)
            top?.let { it.placeRelative(0, y); y += it.height }
            y += s.px(HEAD_GAP)
            for (r in 0 until fit.rows) { rows[r].forEachIndexed { i, p -> p.placeRelative(i * (each + gap), y) }; y += heights[r] + gap }
        }
    }
}

@Composable
private fun HomeBar(first: Boolean) {
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val door = LocalLinkDoor.current
    var more by remember { mutableStateOf(false) }
    PageBar("", root = true, line = false) {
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
private fun FirstHome(start: HomeStart) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    val c = Cv.colors
    val project = LocalAppCopy.current.project
    Text("첫 이야기", Modifier.semantics { heading() }, style = Cv.type.heading, color = c.on, textAlign = TextAlign.Center)
    Spacer(Modifier.height(4.dp))
    Text("이름만 정하면 바로 쓰기", style = Cv.type.input, color = c.sub, textAlign = TextAlign.Center)
    Spacer(Modifier.height(24.dp))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryButton("새 $project", start.newProject, Modifier.fillMaxWidth(), Ic.Plus)
        SecondaryButton("예시로 둘러보기", start.sample, Modifier.fillMaxWidth(), Ic.Book, busy = start.sampling, busyText = "예시 만드는 중")
        QuietButton("가져오기", start.import, Modifier.fillMaxWidth(), Ic.Download)
    }
}

@Composable
private fun fullHome(shelf: Shelf, start: HomeStart): HomeParts {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val door = rememberProjectDoor()
    val page = rememberNewPage(app, start.newProject) { p -> nav.go(if (p.isChapter) ChapterKey(p.projectId, p.id) else PageKey(p.projectId, p.id)) }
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
    fun steps(m: ProjectMeta) = if (m.favorite && stars.size > 1) stepItems(stars.indexOf(m.id), stars.size, "앞으로 이동", "뒤로 이동") { move(m.id, it) } else emptyList()
    val wide = Cv.frame.wide
    val big = LocalDensity.current.fontScale >= BIG_TEXT
    val cards = tiles.take(if (wide) 3 else MOST).map { m -> m.id to @Composable { Tile(m, door, steps(m)) } }
    val none = "none" to @Composable { Text("쓰는 중인 ${copy.project} 없음", style = Cv.type.note, color = Cv.colors.sub) }
    return HomeParts(
        blocks = listOfNotNull<@Composable () -> Unit>(
            { SearchPill("모든 ${copy.project}에서 검색") { nav.go(SearchKey()) } },
            { MakeRow(start, page) },
            if (resume == Resume.None) null else ({
                val h = resume as? Resume.Here
                ResumeCard(h?.title, h?.line.orEmpty()) { if (h != null) { app.projects.open(h.project.id).markOpened(); nav.go(ChapterKey(h.project.id, h.chapterId)) } }
            }),
        ),
        near = resume != Resume.None,
        head = { Section("최근 ${copy.project}", line = false) { QuietButton("모두 보기", { nav.go(LibraryKey) }, edge = EdgeAlign.End) } },
        tiles = cards.ifEmpty { listOf(none) },
        // 접은 화면은 두 줄에 넷, 펼친 화면은 한 줄에 셋. 글자를 크게 하면 한 칸씩 줄인다.
        columns = if (tiles.isEmpty()) 1 else (if (wide) 3 else 2) - (if (big) 1 else 0),
    )
}

/** 누르면 검색 화면으로 이어지는 입력란 모양의 버튼. */
@Composable
private fun SearchPill(hint: String, onClick: () -> Unit) {
    val c = Cv.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).background(c.bg, CircleShape).border(1.dp, c.edge, CircleShape).tap(CircleShape, onClick, label = "검색").padding(start = 17.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(17.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.Search, null, Modifier.size(22.dp), tint = c.on)
        Text(hint, Modifier.weight(1f), style = Cv.type.input, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MakeRow(start: HomeStart, page: NewPageDoor) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val notice = LocalNotice.current
    val locked = webEditing()
    Row(Modifier.fillMaxWidth()) {
        Make("새 ${copy.project}", Ic.Book, Modifier.weight(1f), start.newProject)
        Make("새 페이지", Ic.Page, Modifier.weight(1f)) { if (locked) notice.show(WEB_LOCKED) else page.open(null) }
        // 잇달아 누르면 이미 새 메모로 가는 중이다. 빈 메모를 하나 더 쌓지 않는다.
        Make("새 ${copy.memo}", Ic.Note, Modifier.weight(1f)) { if (nav.current !is NoteKey) nav.go(NoteKey(app.projects.notes.createNote().id, focusEnd = true)) }
        Make("가져오기", Ic.Download, Modifier.weight(1f), start.import)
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

private val TileShape = RoundedCornerShape(20.dp)

/** 최근 프로젝트 하나. [steps] = 손으로 정한 차례를 옮기는 메뉴 줄. */
@Composable
private fun Tile(m: ProjectMeta, door: ProjectDoor, steps: List<MenuItem>) {
    val c = Cv.colors
    val shell = LocalShell.current
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.arriving(m.id, 20.dp).fillMaxWidth().heightIn(min = 72.dp).border(1.dp, c.line, TileShape).tap(TileShape, { shell.openProject(m.id) }, onLongClick = { menu = true }, longLabel = "메뉴").padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            ProjectFace(m)
            Column(Modifier.weight(1f)) {
                Text(m.title, style = Cv.type.strong, color = c.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(dayLabel(lastUsed(m)), style = Cv.type.caption, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        CvMenu(menu, { menu = false }, door.menu(m, steps), MenuPlace.Block, m.title)
    }
}
