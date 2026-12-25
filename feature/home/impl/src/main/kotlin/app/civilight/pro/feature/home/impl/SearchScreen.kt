package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.ProjectHits
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.designsystem.ChipRow
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvChip
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvSearch
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.effects.light.ScrollLight
import app.civilight.pro.core.effects.light.searchLight
import app.civilight.pro.core.format.SearchText
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalPaperBottom
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.PageMark
import app.civilight.pro.core.ui.ProjectFace
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.dayLabel
import app.civilight.pro.core.ui.kindIcon
import app.civilight.pro.core.ui.rememberNewPage
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberReadOnly
import app.civilight.pro.core.ui.shared
import app.civilight.pro.core.ui.sharedText
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import kotlinx.coroutines.delay

/** 치는 글자를 모으는 시간. */
private const val PAUSE = 150L
/** 프로젝트마다 싣는 최대 수(페이지와 원고 각각). */
private const val LIMIT = 200
private const val RECENTS = 8
/** 최근 검색을 두는 열쇠(기기에만 남는 세션의 「최근 것」)와 보이는 수. */
private const val ASKED = "searches"
private const val ASKED_SHOWN = 3

/** 마지막으로 찾은 것. 결과를 열었다 돌아오면 다시 찾는 동안에도 보던 줄이 그 자리에 있다. 그 사이 숨긴 프로젝트의 것이 들어 있을 수 있으니 보일 때 거른다. */
private var kept: Found? = null

/** 검색: 제목과 본문을 함께. 프로젝트 안이면 그 프로젝트와 메모, 밖이면 모든 프로젝트와 메모. 숨긴 프로젝트는 풀려 있어도 뺀다. */
@Composable
fun SearchScreen(key: SearchKey) {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val nav = LocalNavigator.current
    val shell = LocalShell.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val wide = Cv.frame.wide
    val scope = key.projectId
    val shelf = rememberShelf()
    val settings by app.settings.settings.collectAsState()
    val hidden = remember(settings.hiddenProjects) { settings.hiddenProjects.toSet() }
    val readOnly = rememberReadOnly(rememberProjectStore(scope ?: ProjectRepository.NOTES_ID))

    var query by rememberSaveable { mutableStateOf(key.query) }
    var tab by rememberSaveable { mutableStateOf(FindTab.All) }
    val asked = query.trim()
    val blank = SearchText.key(asked).isEmpty()
    var found by remember { mutableStateOf(kept?.takeIf { it.scope == scope && it.query == asked }) }
    var recent by remember { mutableStateOf<Found?>(null) }
    // 최근 검색은 모든 프로젝트에서 찾을 때만. 결과를 열거나 자판의 검색을 눌렀을 때 남긴다(치다 만 글자는 남기지 않는다).
    var before by remember { mutableStateOf(app.session.recent(ASKED).map { it.id }) }
    fun keepAsked() { if (scope == null && !blank) { app.session.touchRecent(ASKED, "search", asked); before = app.session.recent(ASKED).map { it.id } } }

    LaunchedEffect(asked, hidden) {
        if (blank) { found = null; kept = null; return@LaunchedEffect }
        // 앞의 결과는 새 결과가 올 때까지 그대로 둔다.
        if (found?.query != asked) delay(PAUSE)
        val hits = if (scope == null) app.projects.searchAll(asked, hidden, LIMIT)
        else listOf(ProjectHits(scope, "", app.projects.open(scope).search(asked, LIMIT)), ProjectHits(ProjectRepository.NOTES_ID, "", app.projects.notes.search(asked, LIMIT)))
        found = foundOf(scope, asked, hits, if (scope == null) shelf.live else emptyList(), LIMIT, copy.manuscript, ::dayLabel).also { kept = it }
    }
    val live = remember(shelf) { shelf.live.map { it.id to it.title } }
    LaunchedEffect(live, scope) { recent = Found(scope, "", recentRows(app, if (scope != null) listOf(scope to "") else live, copy.manuscript)) }
    // 돌아온 화면(앱이 꺼졌다 켜졌을 때)에서는 찾던 말의 결과가 올 때까지 최근 것을 대신 보이지 않는다 — 보던 자리를 잃는다.
    var back by remember { mutableStateOf(!blank) }
    val asRecent = blank || found == null && !back
    // 다시 찾기 전의 줄에 방금 숨긴 프로젝트의 것이 한 번도 그려지지 않게. 프로젝트 안에서 찾을 때는 이미 그 안이라 거르지 않는다.
    val source = if (asRecent) recent else found
    val shown = remember(source, hidden) { if (scope == null) source?.without(hidden) else source }
    fun seek(text: String) { query = text; back = false }

    val door = remember { mutableStateOf(false) }
    NewProjectSheet(door.value, { door.value = false }) { shell.openProject(it) }
    val new = rememberNewPage(app, { door.value = true }) { p -> nav.go(if (p.isChapter) ChapterKey(p.projectId, p.id) else PageKey(p.projectId, p.id)) }
    fun open(r: FindRow) {
        keepAsked()
        when {
            r.project != null -> shell.openProject(r.projectId)
            r.projectId == ProjectRepository.NOTES_ID -> nav.go(NoteKey(r.id))
            r.chapterId != null -> nav.go(ChapterKey(r.projectId, r.chapterId, r.blockId))
            else -> nav.go(PageKey(r.projectId, r.id))
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        PageBar(if (wide) "" else "검색", root = wide) { if (wide) IconBtn(Ic.Close, "검색 닫기", nav::back) }
        SearchBox(query, { seek(it) }, if (scope == null) "모든 ${copy.project}에서 검색" else "제목과 본문 검색") { keepAsked(); keyboard?.hide() }
        val list = rememberLazyListState()
        ScrollLight(list)
        var place by rememberSaveable { mutableStateOf("") }
        val here = "${shown?.query}\n$tab"
        // 찾는 말이나 칩이 바뀌면 맨 위부터. 돌아온 것이면 보던 자리 그대로.
        if (shown != null) SideEffect { if (place != here) { if (place.isNotEmpty()) list.requestScrollToItem(0); place = here } }
        LaunchedEffect(list) { list.interactionSource.interactions.collect { if (it is DragInteraction.Start) keyboard?.hide() } }
        if (shown != null) LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp + LocalPaperBottom.current)) {
            when {
                asRecent -> {
                    val asks = if (scope == null) before.take(ASKED_SHOWN) else emptyList()
                    // 고르면 입력란의 커서를 거두어 자판이 결과를 가리지 않는다.
                    if (asks.isNotEmpty()) askedRows(asks) { seek(it); focus.clearFocus() }
                    if (shown.rows.isNotEmpty()) group("recent", "최근 페이지", shown.rows, first = asks.isEmpty()) { open(it) }
                }
                shown.rows.isEmpty() -> item("none") {
                    Moving { NothingFound(shown.query, scope == null, copy.project, !readOnly) { new.open(scope, title = shown.query) } }
                }
                else -> {
                    item("chips") { Moving { FindChips(shown, tab, memos = scope == null, copy.manuscript, copy.notes) { tab = it } } }
                    val names = mapOf(FindTab.Project to copy.project, FindTab.Page to "페이지", FindTab.Script to copy.manuscript, FindTab.Memo to copy.notes)
                    shown.sections(tab).forEach { t -> group(t.name, names[t].orEmpty(), shown.groups[t].orEmpty(), first = false) { open(it) } }
                }
            }
        }
    }
}

@Composable
private fun SearchBox(query: String, onQuery: (String) -> Unit, hint: String, onSearch: () -> Unit) {
    val focus = remember { FocusRequester() }
    var entered by rememberSaveable { mutableStateOf(false) }
    var lit by remember { mutableStateOf(false) }
    // 처음 들어왔을 때만 커서를 둔다. 결과를 보고 돌아왔을 때 자판이 결과를 가리지 않게.
    LaunchedEffect(Unit) { if (!entered) { entered = true; lit = true; focus.requestFocus() } }
    Box(Modifier.page().padding(top = 12.dp, bottom = 12.dp)) {
        CvSearch(query, onQuery, hint, Modifier.fillMaxWidth().shared("search").searchLight(lit, CircleShape).focusRequester(focus), onSearch = onSearch)
    }
}

@Composable
private fun FindChips(found: Found, tab: FindTab, memos: Boolean, manuscript: String, notes: String, onTab: (FindTab) -> Unit) = ChipRow {
    CvChip("전체 ${found.count(FindTab.All)}", tab == FindTab.All, { onTab(FindTab.All) })
    CvChip("페이지 ${found.count(FindTab.Page)}", tab == FindTab.Page, { onTab(FindTab.Page) })
    CvChip("$manuscript ${found.count(FindTab.Script)}", tab == FindTab.Script, { onTab(FindTab.Script) })
    if (memos || tab == FindTab.Memo) CvChip("$notes ${found.count(FindTab.Memo)}", tab == FindTab.Memo, { onTab(FindTab.Memo) })
}

/** 최근 검색. 누르면 그 말로 다시 찾는다. */
private fun LazyListScope.askedRows(words: List<String>, onPick: (String) -> Unit) {
    item("h:asked", "head") { Moving { Section("최근 검색") } }
    itemsIndexed(words, { _, w -> "ask:$w" }, { _, _ -> "ask" }) { i, w ->
        Moving { CvRow(w, onClick = { onPick(w) }, lead = { RowIcon(Ic.Clock) }, line = i > 0, minHeight = 48.dp, clickLabel = "검색") }
    }
}

/** [id] = 줄 열쇠에 쓰는 이름(보이는 이름은 설정에서 바꿀 수 있어 서로 같을 수 있다). [first] = 입력란 바로 아래의 묶음(입력란의 아래 여백이 이미 있다). */
private fun LazyListScope.group(id: String, name: String, rows: List<FindRow>, first: Boolean, open: (FindRow) -> Unit) {
    item("h:$id", "head") { Moving { Section(name, if (first) Modifier else Modifier.padding(top = 20.dp)) } }
    if (rows.isEmpty()) item("n:$id", "none") { Moving { Text("결과 없음", Modifier.padding(vertical = 8.dp), style = Cv.type.caption, color = Cv.colors.sub) } }
    itemsIndexed(rows, { _, r -> r.key }, { _, _ -> "row" }) { i, r ->
        Moving {
            val desc = if (r.project != null) countsLine(rememberSummaries()[r.projectId], LocalAppCopy.current) else r.desc
            CvRow(r.title.ifBlank { "제목 없음" }, onClick = { open(r) }, lead = { FindMark(r) }, desc = desc, line = i > 0, minHeight = 64.dp, marks = r.marks, descMarks = r.descMarks, titleModifier = (r.project?.id ?: r.page?.id)?.let { Modifier.sharedText("name-$it", Cv.type.item, Cv.type.title) } ?: Modifier)
        }
    }
}

/** 줄 앞의 표시: 얼굴이 있으면 얼굴, 없으면 종류의 아이콘. */
@Composable
private fun FindMark(r: FindRow) {
    val page = r.page
    when {
        r.project != null -> ProjectFace(r.project, size = 32.dp)
        r.projectId == ProjectRepository.NOTES_ID -> RowIcon(Ic.Note)
        page == null -> RowIcon(Ic.Pen)
        else -> {
            // 줄 하나를 그리려고 그 프로젝트를 통째로 열지 않는다.
            val metas by LocalAppContainer.current.projects.projects.collectAsState()
            val meta = metas.firstOrNull { it.id == r.projectId }
            if (meta != null && (page.kind == Category.Character || page.portrait != null)) PageMark(page, meta, r.nth, Modifier.shared("face-${page.id}"), 32.dp)
            else RowIcon(meta?.categories?.firstOrNull { it.id == page.kind }?.let(::kindIcon) ?: Ic.category(page.kind))
        }
    }
}

@Composable
private fun NothingFound(query: String, everywhere: Boolean, project: String, canMake: Boolean, onMake: () -> Unit) = Column(Modifier.fillMaxWidth()) {
    Text("결과 없음", Modifier.semantics { heading() }, style = Cv.type.heading, color = Cv.colors.on)
    Spacer(Modifier.height(8.dp))
    Text(if (everywhere) "모든 ${project}의 제목과 본문 어디에도 「$query」 없음" else "제목과 본문 어디에도 「$query」 없음", style = Cv.type.input, color = Cv.colors.sub)
    Spacer(Modifier.height(20.dp))
    SecondaryButton("「$query」 페이지 만들기", onMake, icon = Ic.Plus, enabled = canMake)
}

/** 최근에 연 페이지와 장. 지운 것 · 보관한 것은 뺀다. [projects] = (id, 줄에 덧붙일 이름). */
private suspend fun recentRows(app: AppContainer, projects: List<Pair<String, String>>, manuscript: String): List<FindRow> {
    val names = projects.toMap()
    val metas = app.projects.projects.value.associateBy { it.id }
    val rows = mutableListOf<FindRow>()
    for ((id, ref) in recentRefs(names.mapValues { app.session.recent(it.key) })) {
        if (rows.size == RECENTS) break
        val item = app.projects.recentItem(id, ref) ?: continue
        fun join(what: String) = listOf(what, names[id].orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
        item.page?.let { p -> rows += FindRow(FindTab.Page, id, p.id, p.title, join(metas[id]?.categories?.firstOrNull { it.id == p.kind }?.name.orEmpty()), page = p, nth = item.nth) }
        item.chapter?.let { c -> rows += FindRow(FindTab.Script, id, c.id, chapterLabel(item.nth, c.title), join(manuscript), chapterId = c.id) }
    }
    return rows
}
