package app.civilight.pro.feature.mindmap.impl

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.AddButton
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvBack
import app.civilight.pro.core.designsystem.CvEmpty
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.CvSwap
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.NoticeRoom
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.rememberCvPresence
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalPaperBottom
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.OnFlush
import app.civilight.pro.core.ui.ReadOnlyStrip
import app.civilight.pro.core.ui.SaveStrip
import app.civilight.pro.core.ui.Tones
import app.civilight.pro.core.ui.rememberNewPage
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberReadOnly
import app.civilight.pro.core.ui.rememberTones
import app.civilight.pro.core.ui.webEditing
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.mindmap.api.NoteMapKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey
import kotlinx.coroutines.delay

/** 프로젝트의 관계도. 페이지 사이의 선은 위키의 관계와 같은 것이다. */
@Composable
fun NodesScreen(key: NodesKey) = GraphScreen(key.projectId, key.focusPageId, null)

/** 메모 관계도: 같은 판, 선은 그냥 선. 글 카드와 메모를 놓는다. */
@Composable
fun NoteMapScreen(key: NoteMapKey) = GraphScreen(ProjectRepository.NOTES_ID, null, key.mapId)

@Composable
private fun GraphScreen(projectId: String, focusPageId: String?, mapId: String?) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val shell = LocalShell.current
    val copy = LocalAppCopy.current
    val store = rememberProjectStore(projectId)
    val loaded by store.loaded.collectAsState()
    val readOnly = rememberReadOnly(store)
    val tones = rememberTones(store)
    val parts = rememberParts(store, mapId)
    val kept = rememberSaveable(projectId, mapId, saver = Kept.Keep) { Kept() }
    val g = rememberGraph(store, mapId, kept)
    g.canEdit = loaded && !readOnly
    g.word = if (mapId != null) copy.noteMap else copy.nodes
    // 사이드 보기를 열어 둔 채 다른 카드를 고르면 따라 바뀐다.
    g.onPick = { c -> if (shell.wide && shell.peek is PageKey) c.page?.let { p -> shell.peek(PageKey(projectId, p.id)) } }
    val acts = remember(projectId, mapId, nav, shell) { CardActs(
        open = { c -> when { c.chapterId != null -> nav.go(ChapterKey(projectId, c.chapterId)); c.page != null -> if (mapId != null) nav.go(NoteKey(c.page.id)) else shell.peek(PageKey(projectId, c.page.id)) } },
        page = { c -> c.page?.let { nav.go(if (mapId != null) NoteKey(it.id) else PageKey(projectId, it.id)) } },
    ) }
    GraphKeeping(g, parts, store, mapId ?: projectId, focusPageId, loaded)
    OnFlush { g.flush() }

    var add by rememberSaveable { mutableStateOf(false) }
    var find by rememberSaveable { mutableStateOf(false) }
    val door = rememberNewPage(app) { p -> add = false; if (p.isChapter) store.chapters.value.firstOrNull { it.id == p.id }?.let { g.put(listOf(Item.Ch(it))) } else store.page(p.id)?.let { g.put(listOf(Item.Page(it))) } }
    val open = { if (mapId != null && kept.list.not() && parts.cards.isNotEmpty()) g.addText() else add = true }
    val empty = loaded && parts.cards.isEmpty()

    CvBack(g.canBack) { g.back() }
    Column(Modifier.fillMaxSize()) {
        GraphTop(g, store, mapId, parts.title(mapId, copy.nodes), empty, readOnly, onAdd = { add = true }, onFind = { find = true })
        val strip = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        if (readOnly && !webEditing()) ReadOnlyStrip(strip) else SaveStrip(store, strip)
        if (!loaded) return@Column
        CvSwap(empty, Modifier.fillMaxSize()) { none ->
            if (none) GraphEmpty(g, store, projectId, mapId, parts, !readOnly, onNew = { door.open(projectId) }, onAdd = { add = true }, onWiki = { nav.switchTo(WikiKey(projectId)) })
            else GraphBody(g, parts, store, tones, acts, onAdd = open)
        }
    }

    JoinSheet(g)
    val all = rememberWhile(add || find, parts) { choicesOf(parts, CardWords(copy.manuscript, copy.memo, copy.archived)) }.orEmpty()
    val what = if (mapId != null) copy.memo else "페이지"
    AddSheet(
        add, { add = false }, if (mapId != null) "$what 불러오기" else "페이지 추가", all, store, tones, "새 페이지", if (mapId != null) null else ({ door.open(projectId) }),
        onText = { add = false; kept.list = false; g.addText() }, onAdd = { add = false; kept.list = false; g.put(it) },
    )
    FindSheet(find, { find = false }, if (mapId != null) "카드 검색" else "페이지 검색", remember(all) { foundOf(all, parts) }, store, tones, !readOnly, g.word,
        onShow = { find = false; kept.list = false; g.show(it) }, onAdd = { find = false; kept.list = false; g.put(listOf(it)) })
}

/** 판과 리스트, 그 위의 떠 있는 것들. */
@Composable
private fun GraphBody(g: Graph, parts: Parts, store: ProjectStore, tones: Tones, acts: CardActs, onAdd: () -> Unit) {
    val wide = Cv.frame.wide
    val still = Cv.reducedMotion
    val list = g.kept.list
    val go = animateFloatAsState(if (list) 1f else 0f, if (still) tween(CvMotion.IN) else spring(0.92f, 190f, 0.001f), label = "리스트로 보기")
    val flight = remember(g) { Flight(go, g.state) }
    val away by remember { derivedStateOf { go.value > 0.002f } }
    val focus = remember { FocusRequester() }
    // 시트 · 이름 칸 · 확인 창이 닫히면 키보드는 관계도로 돌아온다. 닫히는 중이면 조금 기다린다.
    val busy = g.kept.to != null || g.writing != null || g.kept.renaming
    LaunchedEffect(busy, list, g.kept.picked, g.kept.line) { if (!busy && !list) for (i in 0..20) { if (focus.requestFocus()) break; delay(40) } }
    Box(Modifier.fillMaxSize()) {
        val plate = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = maxOf(12.dp, LocalPaperBottom.current))
        Box(
            Modifier.fillMaxSize().then(plate).onPlaced { flight.plate = it }.graphicsLayer { alpha = (1 - go.value * 2).coerceIn(0f, 1f) }
                .then(if (list) Modifier.clearAndSetSemantics {} else Modifier),
        ) {
            GraphPlate(
                g.state, g.sizer!!, store, tones, g, g.kept.picked, g.kept.writing, g.kept.writing?.let { Draft(g.kept.draft, g::write) }, parts.describe(g.word),
                { c -> deeds(g, c, acts) }, focus, { graphKey(g, it, acts) }, Modifier.fillMaxSize(),
            )
        }
        if (away) Box(Modifier.fillMaxSize()) { GraphList(g, parts.lines, parts.byId, store, tones, flight) }
        PlateOver(plate) {
            NameField(g); LineMenu(g)
            CardBar(g, wide, acts)
            LinkHint(g)
        }
        if (g.canEdit) AddSpot(g, list, wide, if (g.isNote) "글 카드 추가" else "페이지 추가", onAdd)
    }
    if (!wide && !list && (g.kept.picked != null || g.linking)) NoticeRoom(72.dp)
}

/** 추가 버튼. 접은 화면은 둥근 버튼, 넓어지면 글까지. 잇거나 쓰는 동안과, 알림이 그 자리에 뜬 동안에는 비켜 있다. */
@Composable
private fun AddSpot(g: Graph, list: Boolean, wide: Boolean, label: String, onAdd: () -> Unit) {
    val notice = LocalNotice.current
    val room = maxOf(12.dp, LocalPaperBottom.current) + BAR_GAP.dp
    val on = !list && !g.linking && g.writing == null && !g.kept.renaming && (wide || !notice.shown || g.kept.picked != null)
    val p = rememberCvPresence(on, tween(CvMotion.IN), tween(CvMotion.OUT))
    if (!p.present) return
    Box(Modifier.fillMaxSize().padding(end = 28.dp, bottom = room)) {
        val m = Modifier.align(Alignment.BottomEnd).graphicsLayer { alpha = p.progress.coerceIn(0f, 1f) }
        val act = { if (on) onAdd() }
        if (Cv.frame.compact) AddButton(label, act, m) else PrimaryButton(label, act, m, Ic.Plus)
    }
}

/** 빈 관계도: 있는 페이지로 한 번에 시작하거나 위키로. */
@Composable
private fun GraphEmpty(g: Graph, store: ProjectStore, projectId: String, mapId: String?, parts: Parts, canEdit: Boolean, onNew: () -> Unit, onAdd: () -> Unit, onWiki: () -> Unit) = Column(Modifier.fillMaxSize().padding(horizontal = Cv.gutter)) {
    if (mapId != null && parts.map == null) { CvEmpty("삭제된 ${g.word}", "휴지통에서 복원 가능"); return@Column }
    val pages = parts.pages.values.filter { !it.archived }
    val memo = LocalAppCopy.current.memo
    CvEmpty("빈 ${g.word}", if (!canEdit) "읽기 전용" else if (mapId != null) "글 카드나 ${memo}를 놓고 선으로 잇기" else "페이지를 놓고 선으로 잇기") {
        if (canEdit && mapId != null) {
            PrimaryButton("글 카드로 시작", { g.addText() }, Modifier.fillMaxWidth(), Ic.Text)
            if (pages.isNotEmpty()) SecondaryButton("$memo 불러오기", onAdd, Modifier.fillMaxWidth(), Ic.Note)
        } else if (canEdit) {
            if (pages.isNotEmpty()) PrimaryButton("페이지로 시작", { g.put(pages.sortedBy { it.kind != Category.Character }.map { Item.Page(it) }, all = true) }, Modifier.fillMaxWidth(), Ic.Book)
            else PrimaryButton("새 페이지", onNew, Modifier.fillMaxWidth(), Ic.Plus)
        }
        if (mapId == null) SecondaryButton("${LocalAppCopy.current.wiki}로 이동", onWiki, Modifier.fillMaxWidth(), Ic.Right)
    }
}

private fun deeds(g: Graph, c: CardInfo, acts: CardActs): List<CardDeed> = buildList {
    if (c.page != null || c.chapterId != null) add(CardDeed("열기") { acts.open(c) })
    if (g.canEdit) {
        if (c.isText) add(CardDeed("편집") { g.editText(c.id) })
        if (c.kind != CardInfo.Kind.Lost) add(CardDeed("연결") { g.startLink(c.id) })
        add(CardDeed(if (c.isText) "삭제" else "${g.word}에서 빼기") { g.askRemove(c.id) })
    }
}
