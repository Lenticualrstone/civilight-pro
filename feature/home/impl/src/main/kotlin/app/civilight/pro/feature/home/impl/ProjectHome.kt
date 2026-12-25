package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvEmpty
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvStrip
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.rememberReorder
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalLinkDoor
import app.civilight.pro.core.ui.LocalPaperBottom
import app.civilight.pro.core.ui.NewChapter
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.ReadOnlyStrip
import app.civilight.pro.core.ui.SaveSlot
import app.civilight.pro.core.ui.SaveStrip
import app.civilight.pro.core.ui.arrives
import app.civilight.pro.core.ui.arriving
import app.civilight.pro.core.ui.rememberArrivals
import app.civilight.pro.core.ui.rememberNewPage
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberReadOnly
import app.civilight.pro.core.ui.rememberTones
import app.civilight.pro.core.ui.webEditing
import app.civilight.pro.feature.home.api.ArchiveKey
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.home.api.ProjectSettingsKey
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.home.api.TrashKey
import app.civilight.pro.feature.home.api.UnreadKey
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey

/** 프로젝트 홈: 이름과 소개 · 이어 쓰기 · 원고 · 위키 · 즐겨찾기. 600부터는 원고와 위키가 두 칸으로 선다. */
@Composable
internal fun ProjectHome(key: OverviewKey) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val store = rememberProjectStore(key.projectId)
    val meta by store.meta.collectAsState()
    val loaded by store.loaded.collectAsState()
    val pages by store.pages.collectAsState()
    val chapters by store.chapters.collectAsState()
    val unread by store.unread.collectAsState()
    val readOnly = rememberReadOnly(store)
    val web = webEditing()
    val maker = rememberNewPage(app) { p -> nav.go(if (p.isChapter) ChapterKey(p.projectId, p.id) else PageKey(p.projectId, p.id)) }
    // 최근 프로젝트의 차례는 연 때를 따른다.
    LaunchedEffect(store, loaded) { if (loaded) store.markOpened() }

    val m = meta.takeIf { loaded }
    Column(Modifier.fillMaxSize()) {
        HomeBar(key.projectId, m, store, readOnly)
        val list = rememberLazyListState()
        SaveStrip(store, Modifier.page().padding(vertical = 8.dp), list)
        if (m == null) {
            if (loaded) Column(Modifier.weight(1f).page().padding(top = 8.dp, bottom = LocalPaperBottom.current)) {
                CvEmpty("${copy.project} 열 수 없음", "정보 파일이 손상됨 · ${copy.library} 목록에서 사본으로 열기") { PrimaryButton(copy.library, { nav.toLibrary() }, Modifier.fillMaxWidth()) }
            }
            return@Column
        }
        val two = !Cv.frame.compact && LocalDensity.current.fontScale < BIG_TEXT
        val gap = if (Cv.frame.compact) 16.dp else 24.dp
        val live = remember(chapters) { chapters.filter { !it.archived }.sortedBy { it.index } }
        val kinds = remember(m.categories, pages) { shownKinds(m.categories, pages) }
        val starred = remember(pages, m.starOrder) { starPages(pages, m.starOrder) }
        val order = rememberStarOrder(app, store, LocalNotice.current, starred)
        val reorder = rememberReorder(list, order::over, order::drop) { order.cancel() }
        LaunchedEffect(reorder.landings) { order.landed(reorder.landed) }
        val stars = order.shown(starred)
        val acts = rememberRowActs(store)
        val tones = rememberTones(store)
        val openPart: (@Composable (Modifier) -> Unit) = { ChapterGroup(live, store, m.lastChapterId, two, it, if (readOnly) null else ({ i, c -> acts.chapter(live, i, c) }), { id -> nav.go(ChapterKey(m.id, id)) }, if (readOnly) null else ({ maker.open(m.id, NewChapter, fixed = true) })) }
        val wikiPart: (@Composable (Modifier) -> Unit) = { KindGroup(kinds, it, { id -> nav.go(WikiKey(m.id, id)) }, if (readOnly) null else ({ maker.open(m.id) })) }

        // 이름이 먼저 닿고, 묶음은 그 뒤에 차례로 올라온다(처음 들어올 때만).
        val rise = rememberArrivals(arriving())
        LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(bottom = 48.dp + LocalPaperBottom.current)) {
            // 띠가 있으면 띠의 위아래가 같도록 8, 없으면 12.
            item("strips", "strips") {
                Column(Modifier.page().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // 웹에서 편집 중인 것은 껍데기의 막대가 알린다.
                    if (readOnly && !web) ReadOnlyStrip()
                    if (unread.isNotEmpty()) CvStrip(Ic.Alert, "읽지 못한 부분 ${unread.size}곳 · 원본 보관됨", action = "보기", onAction = { nav.go(UnreadKey(m.id)) })
                }
            }
            item("head", "head") { ProjectTitle(m, store, readOnly, Modifier.page().padding(top = if (Cv.frame.compact) 4.dp else 12.dp)) }
            item("resume", "resume") { ResumePart(m, live, readOnly, two, Modifier.page().padding(top = gap)) { id -> if (id != null) nav.go(ChapterKey(m.id, id)) else maker.open(m.id, NewChapter, fixed = true) } }
            if (two) item("parts", "parts") {
                Row(Modifier.arrives(rise, 0).page().padding(top = gap), horizontalArrangement = Arrangement.spacedBy(32.dp)) { openPart(Modifier.weight(1f)); wikiPart(Modifier.weight(1f)) }
            } else {
                item("chapters", "chapters") { openPart(Modifier.arrives(rise, 0).page().padding(top = gap)) }
                item("kinds", "kinds") { wikiPart(Modifier.arrives(rise, 1).page().padding(top = gap)) }
            }
            if (stars.isNotEmpty()) {
                item("stars", "stars") { Box(Modifier.arrives(rise, 2).page().padding(top = gap)) { Section(copy.favorites) } }
                itemsIndexed(stars, { _, p -> starKey(p.id) }, { _, _ -> "star" }) { i, p ->
                    StarRow(
                        p, m.categories.firstOrNull { it.id == p.kind }?.name.orEmpty(), i > 0, order, reorder, store, tones, Modifier.arrives(rise, 3 + i), move = !readOnly && stars.size > 1,
                        menu = { acts.star(p, if (stars.size > 1) stepItems(i, stars.size) { order.step(p.id, it) } else emptyList(), readOnly) },
                    ) { nav.go(PageKey(m.id, p.id)) }
                }
            }
        }
    }
    if (m != null && !readOnly) OldEvents(m, pages, store)
}

@Composable
private fun HomeBar(id: String, m: ProjectMeta?, store: ProjectStore, readOnly: Boolean) {
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val link = LocalLinkDoor.current
    val door = rememberProjectDoor()
    val wide = Cv.frame.wide
    var more by remember { mutableStateOf(false) }
    // 이름은 본문의 제목(과 펼친 화면의 사이드바)에만. 막대에 또 적지 않는다.
    PageBar("", root = true) {
        if (wide) SaveSlot(store) else IconBtn(Ic.Search, "검색", { nav.go(SearchKey(id)) })
        if (m == null) return@PageBar
        if (!readOnly) IconBtn(if (m.favorite) Ic.StarOn else Ic.Star, if (m.favorite) copy.favoriteRemove else copy.favoriteAdd, { door.favorite(m) }, tint = if (m.favorite) Cv.colors.gold else Cv.colors.on)
        Box {
            IconBtn(Ic.More, "더 보기", { more = true })
            CvMenu(more, { more = false }, buildList {
                if (link != null) add(MenuItem(link.title, Ic.Globe) { link.start() })
                add(MenuItem("${copy.project} 설정", Ic.Gear) { nav.go(ProjectSettingsKey(id)) })
                add(MenuItem(copy.nodes, Ic.Board) { nav.go(NodesKey(id)) })
                add(MenuItem(copy.timeline, Ic.Clock) { nav.go(WikiKey(id, Category.Event)) })
                add(MenuItem(copy.archived, Ic.Book) { nav.go(ArchiveKey(id)) })
                add(MenuItem("휴지통", Ic.Trash) { nav.go(TrashKey(id)) })
                add(MenuItem("내보내기", Ic.Download, enabled = !door.exporter.busy) { door.exporter.project(m) })
            }, title = "더 보기")
        }
    }
}
