package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.border
import app.civilight.pro.core.ui.koreanCollator
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvFab
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.EmptyState
import app.civilight.pro.core.designsystem.Hairline
import app.civilight.pro.core.designsystem.SearchField
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.CategoryIcon
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalDetailPane
import app.civilight.pro.core.ui.LocalInPane
import app.civilight.pro.core.ui.ProjectNavButton
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.home.api.CategoryKey
import app.civilight.pro.feature.wiki.api.PageKey

// ─────────────────────────── 소속으로 묶기 ───────────────────────────
/** 2단 묶음: 1단 소속 아래의 세력 하나와 그 세력에 속한 문서. */
internal data class SubGroup(val head: WikiPage, val items: List<WikiPage>)

/**
 * 1단 묶음. [head] = 국가(또는 국가와 같은 역할을 하는 세력) 문서, null이면 「소속 없음」.
 * [direct] = 1단 소속에 바로 속한 문서, [subs] = 그 나라에 속한 세력별 묶음.
 */
internal data class TierGroup(val head: WikiPage?, val direct: List<WikiPage>, val subs: List<SubGroup>) {
    val count get() = direct.size + subs.sumOf { it.items.size }
}

/**
 * 분류 페이지의 소속 묶음.
 * - 소속이 국가 → 1단 = 그 국가.
 * - 소속이 세력이고 그 세력이 국가에 속함 → 1단 = 그 국가, 2단 = 그 세력.
 * - 소속이 세력인데 국가에 속하지 않음 → 그 세력이 1단(국가와 같은 역할).
 * - 소속이 그 밖의 문서 → 그 문서가 1단.
 * - 소속 없음(또는 소속 문서가 지워짐) → 「소속 없음」(맨 뒤).
 * 1단 순서: 국가 → 세력 → 그 밖, 같은 종류 안에서는 가나다.
 */
internal fun groupByAffiliation(items: List<WikiPage>, all: List<WikiPage>): List<TierGroup> {
    val byId = all.associateBy { it.id }
    val collator = koreanCollator()
    // 별을 붙인 문서가 묶음 안에서 맨 앞(시안 12), 그다음 가나다.
    val byTitle = compareByDescending<WikiPage> { it.favorite }.thenBy(collator) { it.title }

    data class Place(val tier1: WikiPage?, val tier2: WikiPage?)
    fun place(p: WikiPage): Place {
        val a = p.affiliation?.let(byId::get) ?: return Place(null, null)
        if (a.kind == Category.Faction) {
            val parent = a.affiliation?.let(byId::get)
            if (parent != null && parent.kind == Category.Nation) return Place(parent, a)
        }
        return Place(a, null)
    }

    val placed = items.map { it to place(it) }
    val tierOrder = { p: WikiPage? ->
        when (p?.kind) {
            null -> 3
            Category.Nation -> 0
            Category.Faction -> 1
            else -> 2
        }
    }
    return placed.groupBy { it.second.tier1?.id }
        .map { (_, list) ->
            val head = list.first().second.tier1
            val direct = list.filter { it.second.tier2 == null }.map { it.first }.sortedWith(byTitle)
            val subs = list.filter { it.second.tier2 != null }
                .groupBy { it.second.tier2!!.id }
                .map { (_, l) -> SubGroup(l.first().second.tier2!!, l.map { it.first }.sortedWith(byTitle)) }
                .sortedWith(compareBy(collator) { it.head.title })
            TierGroup(head, direct, subs)
        }
        .sortedWith(compareBy<TierGroup> { tierOrder(it.head) }.thenBy(collator) { it.head?.title.orEmpty() })
}

// ─────────────────────────── 분류 페이지 ───────────────────────────
@Composable
internal fun CategoryContent(key: CategoryKey) {
    val store = rememberProjectStore(key.projectId)
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val meta by store.meta.collectAsState()
    val loaded by store.loaded.collectAsState()
    val pages by store.pages.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var showNew by rememberSaveable { mutableStateOf(false) }

    val readOnly = remember(store) { store.readOnly }
    val category = meta?.categories?.firstOrNull { it.id == key.categoryId }
    val name = category?.name ?: "분류"
    val items = pages.filter { it.kind == key.categoryId && !it.archived }
    val q = query.trim()
    val shown = if (q.isEmpty()) items else items.filter { p ->
        p.title.contains(q, true) || p.subtitle.contains(q, true) || p.tags.any { it.contains(q, true) }
    }
    val groups = remember(shown, pages) { groupByAffiliation(shown, pages) }
    val open: (WikiPage) -> Unit = { nav.go(PageKey(key.projectId, it.id)) }
    // 사건 분류 페이지 = 연표(시안 16 3부). 펼친 화면은 왼쪽 연표 + 오른쪽 사건 문서.
    val isEvent = key.categoryId == Category.Event
    val pane = LocalDetailPane.current
    var selected by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            CvTopBar(
                title = name,
                subtitle = if (category != null && loaded) countLabel(category.id, items.size) else null,
                navigation = ProjectNavButton(root = false),
            )
        },
        floatingActionButton = {
            // 연표는 + 를 연표 칸 안에 둔다(펼친 화면에서 문서 칸을 가리지 않게).
            if (loaded && category != null && !readOnly && !isEvent) CvFab(
                onClick = { showNew = true }, label = "새 $name", extended = true,
                modifier = Modifier.navigationBarsPadding().imePadding(),
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Column(
            Modifier
                .padding(inner)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .imePadding(),
        ) {
            // 다 읽기 전에는 비었다고 그리지 않는다.
            if (!loaded) return@Column
            if (category == null) {
                EmptyState(
                    copy.say("분류를 찾을 수 없어요", "분류가 보이지 않는군."),
                    copy.say("삭제된 분류일 수 있어요. 개요로 돌아가 다른 분류를 선택하세요.", "삭제된 분류일지도 모른다. 개요로 돌아가 다른 분류를 골라 보자."),
                )
                return@Column
            }
            if (isEvent) {
                EventTimelineContent(
                    store = store, items = shown, all = pages, total = items.size, query = query, onQuery = { query = it },
                    name = name, readOnly = readOnly, pane = pane, selected = selected, onSelect = { selected = it },
                    onOpen = open, onNew = { showNew = true },
                )
                return@Column
            }
            PaneWidth(Modifier.fillMaxSize()) { wide ->
                val side = if (wide) 24.dp else 16.dp
                val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp
                // 찾기 칸은 목록 모양이 바뀌어도 그대로 있어야(글쇠판이 내려가지 않게) 목록 밖 위에 둔다.
                Column(Modifier.fillMaxSize()) {
                    SearchField(
                        value = query, onValueChange = { query = it },
                        placeholder = "$name 검색",
                        modifier = Modifier.padding(start = side, end = side, top = 8.dp, bottom = 4.dp),
                    )
                    // 묶음이 「소속 없음」 하나뿐이면 머리 없이 그냥 목록.
                    val flat = groups.size == 1 && groups[0].head == null
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = side, end = side, bottom = bottom),
                    ) {
                        when {
                            shown.isEmpty() -> item(key = "empty") {
                                if (items.isEmpty()) EmptyState(
                                    copy.say("아직 $name 문서가 없어요", "아직 $name 문서가 없군."),
                                    copy.say("오른쪽 아래 + 버튼으로 첫 문서를 만드세요. 이름 한 칸이면 돼요.", "오른쪽 아래 + 로 첫 문서를 만들어 보자. 이름 한 칸이면 된다."),
                                )
                                else EmptyState(
                                    copy.say("「$q」에 맞는 $name 문서가 없어요", "「$q」에 걸리는 $name 문서가 없군."),
                                    copy.say("이름이나 한 줄 설명의 다른 단어로 검색해 보세요.", "이름이나 한 줄 설명의 다른 단어로 다시 찾아보자."),
                                )
                            }
                            flat && wide -> items(groups[0].direct.chunked(2), key = { it.first().id }) { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                                    pair.forEach { p -> Box(Modifier.weight(1f)) { DocRow(p, category, indent = false, store = store) { open(p) } } }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                            flat -> items(groups[0].direct, key = { it.id }) { p -> DocRow(p, category, indent = false, store = store) { open(p) } }
                            wide -> item(key = "columns") {
                                // 펼친 화면: 묶음을 두 칸에 나눠 담는다(개수를 맞춰서).
                                val (left, right) = splitBalanced(groups)
                                Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                                    Column(Modifier.weight(1f)) { left.forEach { TierGroupView(it, category, store, open) } }
                                    Column(Modifier.weight(1f)) { right.forEach { TierGroupView(it, category, store, open) } }
                                }
                            }
                            else -> items(groups, key = { "g-${it.head?.id ?: "none"}" }) { g -> TierGroupView(g, category, store, open) }
                        }
                    }
                }
            }
        }
    }

    if (showNew && category != null) NewDocSheet(
        store = store,
        fixedKind = category.id,
        onDismiss = { showNew = false },
        onCreated = { k -> showNew = false; nav.go(k) },
    )
}

/**
 * 사건 분류 페이지 = 연표. 넓으면(600dp부터) 왼쪽 연표 + 오른쪽 사건 문서(앱이 넣어 준 [pane]),
 * 좁으면 연표 한 칸(누르면 문서로 넘어감).
 */
@Composable
private fun EventTimelineContent(
    store: ProjectStore,
    items: List<WikiPage>,
    all: List<WikiPage>,
    total: Int,
    query: String,
    onQuery: (String) -> Unit,
    name: String,
    readOnly: Boolean,
    pane: (@Composable (androidx.navigation3.runtime.NavKey) -> Unit)?,
    selected: String?,
    onSelect: (String?) -> Unit,
    onOpen: (WikiPage) -> Unit,
    onNew: () -> Unit,
) {
    val copy = LocalAppCopy.current
    PaneWidth(Modifier.fillMaxSize(), threshold = 600.dp) { wide ->
        val split = wide && pane != null
        val side = if (wide) 24.dp else 16.dp
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp
        val sel = if (split) (selected?.takeIf { id -> items.any { it.id == id } } ?: items.sortedWith(app.civilight.pro.core.ui.eventComparator()).firstOrNull()?.id) else null
        val list: @Composable (Modifier) -> Unit = { m ->
            Box(m) {
                Column(Modifier.fillMaxSize()) {
                    SearchField(
                        value = query, onValueChange = onQuery,
                        placeholder = "$name 검색",
                        modifier = Modifier.padding(start = side, end = side, top = 8.dp, bottom = 4.dp),
                    )
                    if (items.isEmpty()) {
                        if (total == 0) EmptyState(
                            copy.say("아직 $name 문서가 없어요", "아직 $name 문서가 없군."),
                            copy.say(
                                "오른쪽 아래 + 버튼으로 첫 사건을 만드세요. 연도를 적으면 여기에 ${copy.time} 순서로 놓여요.",
                                "오른쪽 아래 + 로 첫 사건을 만들어 보자. 연도를 적으면 여기에 ${copy.time} 순서로 놓인다.",
                            ),
                        )
                        else EmptyState(
                            copy.say("「${query.trim()}」에 맞는 $name 문서가 없어요", "「${query.trim()}」에 걸리는 $name 문서가 없군."),
                            copy.say("이름이나 한 줄 설명의 다른 단어로 검색해 보세요.", "이름이나 한 줄 설명의 다른 단어로 다시 찾아보자."),
                        )
                    } else Timeline(
                        items = items, all = all, selectedId = sel,
                        // 찾는 중에는 일부만 보여 순서를 바꾸지 않는다.
                        canReorder = !readOnly && query.isBlank(),
                        contentPadding = PaddingValues(start = side, end = side, bottom = bottom),
                        onOpen = { if (split) onSelect(it.id) else onOpen(it) },
                        onReorder = { ids -> store.reorderEvents(ids) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (!readOnly) CvFab(
                    onClick = onNew, label = "새 $name", extended = true,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).navigationBarsPadding().imePadding(),
                )
            }
        }
        if (split && pane != null) {
            Row(Modifier.fillMaxSize()) {
                list(Modifier.weight(0.42f).fillMaxHeight())
                androidx.compose.material3.VerticalDivider(color = Cv.colors.hairline)
                Box(Modifier.weight(0.58f).fillMaxHeight()) {
                    if (sel != null) androidx.compose.runtime.key(sel) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalInPane provides true) { pane(PageKey(store.projectId, sel)) }
                    } else EmptyState(
                        copy.say("사건을 선택하세요", "사건을 하나 골라 보자."),
                        copy.say("왼쪽 ${copy.timeline}에서 사건을 누르면 여기에 문서가 열려요.", "왼쪽 ${copy.timeline}에서 사건을 누르면 여기에 문서가 열린다."),
                    )
                }
            }
        } else list(Modifier.fillMaxSize())
    }
}

/** 두 줄에 묶음을 나눈다. 항목 수가 비슷해지게 차례로 짧은 쪽에 넣는다. */
private fun splitBalanced(groups: List<TierGroup>): Pair<List<TierGroup>, List<TierGroup>> {
    val left = mutableListOf<TierGroup>()
    val right = mutableListOf<TierGroup>()
    var l = 0
    var r = 0
    groups.forEach { g ->
        val w = g.count + 2 + g.subs.size
        if (l <= r) { left += g; l += w } else { right += g; r += w }
    }
    return left to right
}

@Composable
private fun TierGroupView(g: TierGroup, category: Category, store: ProjectStore, open: (WikiPage) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        TierHeader(g.head, g.count, onClick = g.head?.let { h -> { open(h) } })
        g.direct.forEach { DocRow(it, category, indent = false, store = store) { open(it) } }
        g.subs.forEach { s ->
            SubHeader(s.head, s.items.size) { open(s.head) }
            s.items.forEach { DocRow(it, category, indent = true, store = store) { open(it) } }
        }
    }
}

/** 1단 머리: 국가(깃발) 또는 국가 역할의 세력(방패 + 「세력」 꼬리표). 누르면 그 문서. */
@Composable
private fun TierHeader(head: WikiPage?, count: Int, onClick: (() -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "소속 문서 열기", onClick = onClick) else Modifier)
                .heightIn(min = 48.dp)
                .padding(top = 12.dp, bottom = 4.dp, start = 2.dp, end = 2.dp)
                .semantics { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val icon = when (head?.kind) {
                null -> CategoryIcon.Generic
                Category.Nation -> CategoryIcon.Flag
                Category.Faction -> CategoryIcon.Shield
                else -> CategoryIcon.Pin
            }
            Icon(CvIcons.category(icon), null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
            Text(
                head?.title ?: "소속 없음",
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (head?.kind == Category.Faction) {
                Text(
                    "세력",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier
                        .border(1.dp, Cv.colors.hairline, RoundedCornerShape(999.dp))
                        .padding(horizontal = 7.dp, vertical = 1.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Text("$count", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        HorizontalDivider(thickness = 1.5.dp, color = cs.onSurface)
    }
}

/** 2단 머리: 그 나라에 속한 세력. */
@Composable
private fun SubHeader(head: WikiPage, count: Int, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.padding(start = 14.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "소속 문서 열기", onClick = onClick)
                .heightIn(min = 48.dp)
                .padding(top = 8.dp, bottom = 2.dp, start = 2.dp, end = 2.dp)
                .semantics { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(CvIcons.category(CategoryIcon.Shield), null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
            Text(head.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("$count", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Hairline()
    }
}

/** 문서 한 줄: 첫 글자 표 · 이름 · 한 줄 설명. */
@Composable
internal fun DocRow(page: WikiPage, category: Category, indent: Boolean, store: ProjectStore? = null, onClick: () -> Unit) {
    val copy = LocalAppCopy.current
    Column(Modifier.padding(start = if (indent) 14.dp else 0.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(vertical = 6.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PageThumb(page, category, store)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(page.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (page.favorite) Icon(Icons.Filled.Star, copy.favorites, Modifier.padding(start = 4.dp).size(14.dp), tint = app.civilight.pro.core.designsystem.Cv.colors.mark)
                }
                if (page.subtitle.isNotBlank()) Text(
                    page.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Hairline()
    }
}
