package app.civilight.pro.feature.mindmap.impl

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import app.civilight.pro.core.data.MapView
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.koreanCollator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

/** 저장소에서 읽어 화면에 쓸 모양으로 바꾼 것. */
@Immutable
internal class Parts(val map: NodeMap?, val cards: List<CardInfo>, val lines: List<Line>, val pages: Map<String, WikiPage>, val chapters: List<Chapter>, val categories: List<Category>) {
    val byId = cards.associateBy { it.id }
    fun title(mapId: String?, word: String) = if (mapId == null) word else map?.sidecar?.title?.ifBlank { "제목 없음" }.orEmpty()
    /** 읽어 주기가 판에 들어설 때 읽는 말. */
    fun describe(word: String) = "$word · 카드 ${cards.size} · 관계 ${lines.size}"
}

@Composable
internal fun rememberParts(store: ProjectStore, mapId: String?): Parts {
    val copy = LocalAppCopy.current
    val pages by store.pages.collectAsState()
    val chapters by store.chapters.collectAsState()
    val meta by store.meta.collectAsState()
    val main by store.map.collectAsState()
    val maps by store.maps.collectAsState()
    val map = if (mapId != null) maps[mapId] else main
    val byId = remember(pages) { pages.associateBy { it.id } }
    val sorts = meta?.categories ?: Category.Defaults
    val words = remember(copy) { CardWords(copy.manuscript, copy.memo, copy.archived) }
    return remember(map, byId, chapters, sorts, words) {
        Parts(map, if (map == null) emptyList() else cardsOf(map, byId, chapters.associateBy { it.id }, sorts, words), if (map == null) emptyList() else linesOf(map), byId, chapters, sorts)
    }
}

@Composable
internal fun rememberGraph(store: ProjectStore, mapId: String?, kept: Kept): Graph {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val notice = LocalNotice.current; val confirm = LocalConfirm.current
    val haptic by rememberUpdatedState(LocalHapticFeedback.current)
    val sizer = rememberCardSizer()
    val desk = remember(store, mapId) { GraphDesk(StoreShelf(store, mapId)) }
    val g = remember(desk, density, kept) {
        Graph(desk, GraphState(density, scope), kept, scope, object : Outside {
            override fun tell(text: String, action: String?, onAction: () -> Unit) = notice.show(text, action, onAction)
            override fun ask(title: String, body: String, action: String, danger: Boolean, onConfirm: () -> Unit) = confirm.ask(title, body, action, danger, onConfirm = onConfirm)
            override fun buzz(strong: Boolean) = haptic.performHapticFeedback(if (strong) HapticFeedbackType.GestureEnd else HapticFeedbackType.SegmentFrequentTick)
        })
    }
    g.sizer = sizer
    val still = Cv.reducedMotion
    g.state.reduced = still; g.view.reduced = still
    return g
}

/** 저장소 ↔ 판을 잇고, 보던 자리를 기억하고, 부른 화면이 가리킨 카드로 간다. */
@Composable
internal fun GraphKeeping(g: Graph, parts: Parts, store: ProjectStore, place: String, focusPageId: String?, loaded: Boolean) {
    val app = LocalAppContainer.current
    val notice = LocalNotice.current
    val state = g.state; val view = g.view
    val sizer = g.sizer!!
    // 앱의 기억에서 지워졌을 때를 위한 여벌(이름 · 배율까지 화면과 함께 남는다).
    var spare by rememberSaveable(place) { mutableStateOf<List<Float>?>(null) }

    DisposableEffect(state, parts, sizer, loaded) {
        if (loaded) {
            state.sync(parts.cards, sizer::of, parts.lines, { s, strong -> Label(sizer.label(s, strong)) }, g.takeGive(), jump = !view.ready)
            g.settle()
            // 다 비우면 보던 자리도 잊는다. 다음에 놓는 카드는 처음부터 다 보이게.
            if (parts.cards.isEmpty()) { if (view.ready) { app.session.setMapView(place, null); spare = null }; view.close() }
        }
        onDispose {}
    }
    // 웹 편집이 시작되면 쓰던 자리를 거둔다. 남겨 두면 적히지 않을 글을 계속 쓰게 된다.
    LaunchedEffect(state, loaded, g.canEdit) { if (loaded && !g.canEdit) g.halt() }
    // 떠날 때는 이름 · 글을 끝맺는다(아무것도 쓰지 않은 글 카드는 남지 않는다).
    val last by rememberUpdatedState(g)
    DisposableEffect(Unit) { onDispose { last.endText() } }
    LaunchedEffect(state) { state.run() }
    // 고른 카드와 이어진 것만 또렷하게, 양 끝에는 점.
    LaunchedEffect(state) { snapshotFlow { g.kept.picked to g.grips }.collect { (id, grips) -> state.focusOn(id, grips) } }
    // 위키에서 바뀐 관계를 선에 맞춘다.
    if (!g.isNote) LaunchedEffect(parts.pages, parts.map, g.canEdit) { if (g.canEdit) g.follow() }

    LaunchedEffect(state, parts.cards.isEmpty()) {
        if (parts.cards.isEmpty()) return@LaunchedEffect
        snapshotFlow { view.w > 0f && state.order.isNotEmpty() }.first { it }
        if (!view.ready) { view.open(app.session.mapView(place) ?: spare?.let { MapView(it[0], it[1], it[2]) }); g.resume() }
        snapshotFlow { view.mark }.collectLatest { delay(300); app.session.setMapView(place, it); spare = listOf(it.x, it.y, it.zoom) }
    }
    DisposableEffect(state) { onDispose { if (view.ready) app.session.setMapView(place, view.mark) } }

    if (focusPageId != null) LaunchedEffect(loaded, focusPageId) {
        if (!loaded || g.kept.focused) return@LaunchedEffect
        val page = store.page(focusPageId) ?: return@LaunchedEffect
        g.kept.focused = true
        val node = parts.cards.firstOrNull { it.page?.id == focusPageId }
        if (node == null) {
            val what = "「${page.title.ifBlank { "제목 없음" }.cut()}」 ${g.word}에 없음"
            if (g.canEdit) notice.show(what, "추가") { store.page(focusPageId)?.let { g.put(listOf(Item.Page(it))) } } else notice.show(what)
            return@LaunchedEffect
        }
        snapshotFlow { view.ready }.first { it }
        g.kept.list = false
        g.show(node.id)
    }

    // 쓰는 카드나 이름표가 키보드에 가리면 판을 밀어 올리고, 다 쓰면 돌아온다.
    val ime = WindowInsets.ime; val density = LocalDensity.current
    LaunchedEffect(state) {
        // 쓰는 동안 카드가 자라면 그만큼 더 올린다.
        snapshotFlow { Triple(ime.getBottom(density), (g.kept.writing ?: g.kept.line.takeIf { g.kept.renaming })?.let { it to state.node(it)?.hh }, view.h) }.collectLatest { (key, who, h) ->
            val what = who?.first
            if (what == null || key == 0) { view.unlift(); return@collectLatest }
            delay(80)
            val n = state.node(what); val e = if (n == null) state.line(what) else null
            val y = if (n != null) n.toY + n.hh else e?.let { val c = it.shape(); c.y(it.at) + 24f } ?: return@collectLatest
            view.lift(y, h - key)
        }
    }
}

/** [on]인 동안만 셈하고, 꺼지면 마지막 것을 그대로 든다(시트가 닫히는 동안 속이 비지 않게). */
@Composable
internal fun <T : Any> rememberWhile(on: Boolean, key: Any, make: () -> T): T? {
    val held = remember { arrayOfNulls<Any>(2) }
    if (on && held[0] !== key) { held[1] = make(); held[0] = key }
    @Suppress("UNCHECKED_CAST")
    return held[1] as T?
}

/** 페이지 추가 · 검색에 늘어놓을 것: 종류의 차례대로, 그 안에서는 이름 차례. */
internal fun choicesOf(parts: Parts, words: CardWords): List<Choice> {
    val at = HashMap<String, String>()
    for (c in parts.cards) (c.page?.id ?: c.chapterId)?.let { if (it !in at) at[it] = c.id }
    val order = parts.categories.withIndex().associate { it.value.id to it.index }
    val sorts = parts.categories.associateBy { it.id }
    val by = koreanCollator()
    val pages = parts.pages.values.filter { !it.archived || it.id in at }.sortedWith { a, b -> compareValues(order[a.kind] ?: 99, order[b.kind] ?: 99).takeIf { it != 0 } ?: by.compare(a.title, b.title) }
    val names = chapterNames(parts.chapters)
    return pages.map { p -> Choice(pageInfo(p, sorts[p.kind], words), Item.Page(p), at[p.id]) } +
        parts.chapters.filter { !it.archived || it.id in at }.map { c -> Choice(CardInfo("", CardInfo.Kind.Chapter, 0f, 0f, names.getValue(c.id), words.manuscript, chapterId = c.id), Item.Ch(c), at[c.id]) }
}

/** 검색에는 관계도 안의 글 카드도 나온다. */
internal fun foundOf(all: List<Choice>, parts: Parts): List<Choice> = all + parts.cards.filter { it.isText }.map { Choice(it, Item.Text(it.title), it.id) }
