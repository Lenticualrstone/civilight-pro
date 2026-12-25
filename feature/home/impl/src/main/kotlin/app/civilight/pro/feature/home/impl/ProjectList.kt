package app.civilight.pro.feature.home.impl

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.DamagedProject
import app.civilight.pro.core.data.ProjectSummary
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvEmpty
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.MenuPlace
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.RowShape
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.designsystem.iconSize
import app.civilight.pro.core.designsystem.lineAbove
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.effects.light.ScrollLight
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalPaperBottom
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.ProjectFace
import app.civilight.pro.core.ui.dayLabel
import app.civilight.pro.core.ui.risesFrom
import app.civilight.pro.core.ui.sharedText
import app.civilight.pro.feature.home.api.HiddenKey
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.home.api.TrashKey
import kotlinx.coroutines.launch

/** 목록의 한 줄: 쓸 수 있는 프로젝트이거나 열 수 없는 것. 한 목록에 때의 차례로 섞인다. */
private sealed interface Line {
    val id: String
    class Open(val meta: ProjectMeta) : Line { override val id get() = meta.id }
    class Broken(val project: DamagedProject) : Line { override val id get() = project.id }
}

/** 모든 프로젝트. */
@Composable
internal fun ProjectList() {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val wide = Cv.frame.wide
    val shelf = rememberShelf()
    val counts = rememberSummaries()
    val loaded by app.projects.loaded.collectAsState()
    val start = rememberHomeStart { true }
    val door = rememberProjectDoor()
    var broken by remember { mutableStateOf<DamagedProject?>(null) }
    var folded by rememberSaveable { mutableStateOf(true) }
    val lines = rememberStill(remember(shelf) {
        (shelf.live.map { lastUsed(it) to Line.Open(it) } + shelf.damaged.map { it.at to Line.Broken(it) }).sortedByDescending { it.first }.map { it.second }
    }) { it.id }
    val kept = rememberStill(shelf.archived) { it.id }
    val list = rememberLazyListState()
    ScrollLight(list)
    // 새 줄은 맨 위에 앉는다. 아래를 보고 있었으면 그리로 간다. 도중에 줄이 빛나며 잊혀도([Arrived]) 끝까지 간다.
    val scope = rememberCoroutineScope()
    val calm = Cv.reducedMotion
    LaunchedEffect(Arrived.id, lines) { if (lines.any { it.id == Arrived.id }) scope.launch { if (calm) list.scrollToItem(0) else list.animateScrollToItem(0) } }

    Column(Modifier.fillMaxSize()) {
        ListBar(copy.library, start)
        if (!loaded) return@Column
        if (shelf.empty) Column(Modifier.weight(1f).page().padding(top = 8.dp, bottom = LocalPaperBottom.current)) {
            CvEmpty("${copy.project} 없음", "이름만 정하면 바로 쓰기") {
                PrimaryButton("새 ${copy.project}", start.newProject, Modifier.fillMaxWidth().risesFrom(start.rise, "새 ${copy.project}"), Ic.Plus)
                SecondaryButton("가져오기", start.import, Modifier.fillMaxWidth(), Ic.Download)
            }
        }
        else LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(top = 12.dp, bottom = 48.dp + LocalPaperBottom.current)) {
            if (wide) item("title", "title") {
                Text(copy.library, Modifier.page().padding(top = 12.dp, bottom = 12.dp).semantics { heading() }, style = Cv.type.title, color = Cv.colors.on)
            }
            itemsIndexed(lines, { _, x -> x.id }, { _, x -> x is Line.Open }) { i, x ->
                Moving { when (x) {
                    is Line.Open -> ProjectLine(x.meta, counts[x.id], door, i > 0)
                    is Line.Broken -> BrokenLine(x.project, door, i > 0) { broken = x.project }
                } }
            }
            item("new", "new") { Moving { Box(Modifier.padding(top = 8.dp)) { QuietButton("새 ${copy.project}", start.newProject, icon = Ic.Plus, edge = EdgeAlign.Start) } } }
            if (kept.isNotEmpty()) {
                item("kept", "kept") { Moving { FoldHead(copy.archived, kept.size, !folded, Modifier.padding(top = 16.dp)) { folded = !folded } } }
                if (!folded) itemsIndexed(kept, { _, m -> m.id }, { _, _ -> true }) { i, m -> Moving { ProjectLine(m, counts[m.id], door, i > 0) } }
            }
        }
    }
    BrokenSheet(broken, door) { broken = null }
}

/** 한 단 안의 줄. 빠지고 들어오는 것만 옅어지고 나머지는 자리를 옮긴다. */
@Composable
internal fun LazyItemScope.Moving(content: @Composable () -> Unit) = Box(
    Modifier.animateItem(CvMotion.appear<Float>().orSnap(), CvMotion.normal<IntOffset>().orSnap(), CvMotion.vanish<Float>().orSnap()).page(),
) { content() }

@Composable
private fun ListBar(title: String, start: HomeStart) {
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val wide = Cv.frame.wide
    var more by remember { mutableStateOf(false) }
    // 펼친 화면은 이름이 본문의 큰 제목과 사이드바에 이미 있다.
    PageBar(if (wide) "" else title, root = wide) {
        if (!wide) IconBtn(Ic.Search, "검색", { nav.go(SearchKey()) })
        Box {
            IconBtn(Ic.More, "더 보기", { more = true })
            CvMenu(more, { more = false }, listOf(
                MenuItem("가져오기", Ic.Download, onClick = start.import),
                MenuItem(copy.hiddenProject, Ic.Lock) { nav.switchTo(HiddenKey) },
                MenuItem("휴지통", Ic.Trash) { nav.go(TrashKey()) },
            ), title = "더 보기")
        }
    }
}

@Composable
private fun ProjectLine(m: ProjectMeta, counts: ProjectSummary?, door: ProjectDoor, line: Boolean) {
    val c = Cv.colors
    val shell = LocalShell.current
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.arriving(m.id, RowShape, DpSize(12.dp, 0.dp))) {
        CvRow(
            m.title, onClick = { shell.openProject(m.id) }, lead = { ProjectFace(m) }, desc = countsLine(counts, LocalAppCopy.current), line = line, onLongClick = { menu = true }, longLabel = "메뉴",
            titleModifier = Modifier.sharedText("name-${m.id}", Cv.type.item, Cv.type.title),
            end = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(dayLabel(lastUsed(m)), style = Cv.type.caption, color = c.sub, maxLines = 1)
                    if (m.favorite) Icon(Ic.StarOn, "즐겨찾기", Modifier.size(iconSize()), tint = c.gold)
                }
            },
        )
        CvMenu(menu, { menu = false }, door.menu(m), MenuPlace.Block, m.title)
    }
}

/** 열 수 없는 프로젝트의 표지 자리. */
@Composable
internal fun BrokenMark() = Box(Modifier.size(36.dp).background(Cv.colors.fill, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { Icon(Ic.Alert, null, Modifier.size(20.dp), tint = Cv.colors.danger) }

/** 정보 파일이 깨져 열 수 없는 프로젝트. */
@Composable
private fun BrokenLine(p: DamagedProject, door: ProjectDoor, line: Boolean, onOpen: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val name = p.title?.takeIf { it.isNotBlank() } ?: "이름 모름"
    Box {
        CvRow(
            name, onClick = onOpen, desc = "열 수 없음 · 파일은 그대로 보관", line = line, onLongClick = { menu = true }, longLabel = "메뉴",
            lead = { BrokenMark() },
        )
        CvMenu(menu, { menu = false }, listOf(
            MenuItem("원본 파일 내보내기", Ic.Download) { door.exporter.raw(p.id, name) },
            MenuItem("삭제", Ic.Trash, danger = true) { door.trasher.project(ProjectMeta(id = p.id, title = name, createdAt = p.at, updatedAt = p.at)) },
        ), MenuPlace.Block, name)
    }
}

/** 접었다 펴는 묶음의 머리. 묶음 제목과 같은 선 · 글자에 수와 화살표. */
@Composable
private fun FoldHead(title: String, count: Int, open: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Cv.colors
    val turn by animateFloatAsState(if (open) 90f else 0f, CvMotion.quick<Float>().orSnap(), label = "펼침")
    Box(modifier.fillMaxWidth().lineAbove(c.edge).padding(top = 8.dp)) {
        Row(
            Modifier.bleed(12.dp).fillMaxWidth().tap(RowShape, onClick, label = if (open) "접기" else "펼치기").semantics { heading(); stateDescription = if (open) "펼쳐짐" else "접힘" }.heightIn(min = 48.dp).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f), style = Cv.type.section, color = c.on)
            Text("$count", style = Cv.type.caption, color = c.sub)
            Icon(Ic.Right, null, Modifier.size(18.dp).rotate(turn), tint = c.sub)
        }
    }
}
