package app.civilight.pro.feature.mindmap.impl

import app.civilight.pro.core.ui.rememberFx
import app.civilight.pro.core.effects.liquid.LinkMoment
import app.civilight.pro.core.effects.liquid.rememberLinkMoment
import app.civilight.pro.core.ui.CvDropdownMenu
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Superscript
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvFab
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.EmptyState
import app.civilight.pro.core.designsystem.Hairline
import app.civilight.pro.core.designsystem.SaveStatus
import app.civilight.pro.core.designsystem.SectionLabel
import app.civilight.pro.core.model.CanvasEdge
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.NodeRole
import app.civilight.pro.core.model.Relation
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.ProjectNavButton
import app.civilight.pro.core.ui.eulReul
import app.civilight.pro.core.ui.eunNeun
import app.civilight.pro.core.ui.ieyo
import app.civilight.pro.core.ui.ro
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey
import kotlin.math.max

/** 노드 노트를 처음 만들 때 저장되는 기본 제목(저장 값 — 화면에서는 copy.noteMap으로 바꿔 보인다). */
private const val UntitledMapStored = "제목 없는 노드"

/** 넓은 화면 오른쪽 칸을 둘 화면 폭. */
private val WidePane = 700.dp

/** 글 노드 대화상자 상태. */
private sealed interface TextEdit {
    data class Edit(val nodeId: String, val role: String, val text: String) : TextEdit
    /** [at] = 길게 누른 캔버스 자리, [attachTo] = 각주 · 분기를 붙일 노드. */
    data class New(val role: String, val at: Offset? = null, val attachTo: String? = null) : TextEdit
}

private data class LabelEdit(val edgeId: String, val isNew: Boolean)

/** 고른 노드의 연결 하나. */
private data class Conn(val edge: MapEdge, val other: MapNode, val outgoing: Boolean)

private val DashedRoles = setOf(NodeRole.Footnote, NodeRole.Branch)

/**
 * 노드 화면: 화면보다 큰 캔버스에 문서 · 장 · 메모 · 각주 · 분기를 놓고 관계를 잇는다.
 * 문서 노드 사이 선 = 위키 관계(양쪽이 같은 데이터).
 */
@Composable
internal fun NodesContent(key: NodesKey) = NodesContent(key.projectId, key.focusPageId, mapId = null)

/**
 * [mapId]가 있으면 조사 노트의 노드 노트(시안 17): 같은 캔버스, 그러나
 * 위키 관계와 맞추지 않고(선 = 그냥 선), 문서 노드 = 메모 카드(누르면 메모), 장 노드 없음, 위 막대에 이름 · 이름 바꾸기.
 */
@Composable
internal fun NodesContent(projectId: String, focusPageId: String?, mapId: String?) {
    val noteMode = mapId != null
    val copy = LocalAppCopy.current
    /** 이 화면의 자리 이름: 프로젝트 캔버스 = copy.nodes, 조사 노트 = copy.noteMap. */
    val board = if (noteMode) copy.noteMap else copy.nodes
    val untitled = "제목 없는 $board"
    val store = rememberProjectStore(projectId)
    val nav = LocalNavigator.current
    val density = LocalDensity.current.density
    val loaded by store.loaded.collectAsState()
    val mainMap by store.map.collectAsState()
    val namedMaps by store.maps.collectAsState()
    val mapState = if (mapId != null) namedMaps[mapId] else mainMap
    val pages by store.pages.collectAsState()
    val chapters by store.chapters.collectAsState()
    val meta by store.meta.collectAsState()
    val save by store.saveState.collectAsState()
    val readOnly = store.readOnly
    val editable = !readOnly
    val fallback = remember(mapId) { blankMap().let { b -> if (mapId != null) b.copy(id = mapId) else b } }
    val map = mapState ?: fallback
    val categories = meta?.categories ?: Category.Defaults

    val pageById = remember(pages) { pages.associateBy { it.id } }
    val chapterById = remember(chapters) { chapters.associateBy { it.id } }
    val showAccent = meta?.showAccent == true
    val nodes = remember(map, pageById, chapterById, categories, copy, showAccent) {
        resolveNodes(map, pageById, chapterById, categories, copy.manuscript, copy.archive, copy.memo, showAccent)
    }
    val nodeById = remember(nodes) { nodes.associateBy { it.id } }
    val edges = remember(map, nodeById) {
        val bends = edgeBends(map.canvas.edges)
        map.canvas.edges.mapNotNull { e ->
            val a = nodeById[e.fromNode] ?: return@mapNotNull null
            val b = nodeById[e.toNode] ?: return@mapNotNull null
            if (a.id == b.id) return@mapNotNull null
            MapEdge(e.id, a.id, b.id, e.label?.takeIf { it.isNotBlank() }, a.role in DashedRoles || b.role in DashedRoles, e.fromSide, e.toSide, bends[e.id] ?: 0f)
        }
    }

    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var linkFrom by rememberSaveable { mutableStateOf<String?>(null) }
    var listMode by rememberSaveable { mutableStateOf(false) }
    val vp = rememberSaveable(saver = Viewport.Saver) { Viewport() }
    var initialized by rememberSaveable { mutableStateOf(false) }
    var focusDone by rememberSaveable { mutableStateOf(false) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }

    var textEdit by remember { mutableStateOf<TextEdit?>(null) }
    var labelEdit by remember { mutableStateOf<LabelEdit?>(null) }
    val fx = rememberFx()
    val linkMoment = rememberLinkMoment()
    var linkFx by remember { mutableStateOf<LinkFx?>(null) }
    // 순간 효과가 끝 상태에 닿으면 선을 그리고 이름 창을 연다.
    LaunchedEffect(linkMoment.done, linkFx) {
        val l = linkFx ?: return@LaunchedEffect
        if (linkMoment.done && labelEdit == null) labelEdit = LabelEdit(l.edgeId, isNew = true)
    }
    LaunchedEffect(linkMoment.playing) { if (!linkMoment.playing && linkMoment.done) linkFx = null }
    var confirmNode by remember { mutableStateOf<String?>(null) }
    var confirmEdge by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var cleanup by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var topMenu by remember { mutableStateOf(false) }

    val selected = selectedId?.let { nodeById[it] }
    val linkNode = linkFrom?.let { nodeById[it] }

    // ── 바꾸기: 늘 저장소의 지금 값에서 시작하고, 바뀐 것이 없으면 쓰지 않는다 ──
    fun current(): NodeMap = (if (mapId != null) store.maps.value[mapId] else store.map.value) ?: fallback
    fun commit(change: (NodeMap) -> NodeMap) {
        if (readOnly) return
        // 노드 노트가 지워졌으면 되살리지 않는다.
        if (mapId != null && store.maps.value[mapId] == null) return
        val cur = current()
        val next = change(cur)
        if (next != cur) store.updateMap(next)
    }

    fun fit() {
        if (viewSize == IntSize.Zero) return
        val b = boundsOf(current().boxes())
        if (b == null) { vp.set(1f, viewSize.width / 2f, viewSize.height / 2f); return }
        val (s, x, y) = fitTransform(b, viewSize.width.toFloat(), viewSize.height.toFloat(), density)
        vp.set(s, x, y)
    }

    fun centerOnNode(id: String) {
        val n = current().canvas.nodes.firstOrNull { it.id == id } ?: return
        if (viewSize == IntSize.Zero) return
        vp.centerOn(n.x + n.width / 2f, n.y + n.height / 2f, viewSize, density, max(vp.scale, 0.8f))
    }

    /** 새 노드를 놓을 기준점: 보이는 화면 가운데(아직 화면이 없으면 노드들 가운데). */
    fun anchor(): Offset {
        if (viewSize != IntSize.Zero && initialized) return vp.toWorld(viewSize.width / 2f, viewSize.height / 2f, density)
        val b = boundsOf(current().boxes()) ?: return Offset.Zero
        return Offset(b.cx, b.cy)
    }

    fun addDocs(docs: List<Doc>, at: Offset = anchor()): List<String> {
        if (readOnly || docs.isEmpty()) return emptyList()
        var m = current()
        val ids = mutableListOf<String>()
        for (d in docs) {
            val (x, y) = freeSpot(m.boxes(), at.x, at.y, DocW, DocH)
            val (n, i) = docNode(d, x, y)
            m = m.withNode(n, i)
            ids += n.id
        }
        val next = if (noteMode) m else syncRelations(m, store.pages.value)
        commit { next }
        return ids
    }

    fun addText(role: String, text: String, at: Offset?, attachTo: String?) {
        if (readOnly) return
        val m = current()
        val (w, h) = sizeFor(role, text)
        val host = attachTo?.let { id -> m.canvas.nodes.firstOrNull { it.id == id } }
        val (cx, cy) = when {
            host != null && role == NodeRole.Footnote -> (host.x + host.width + 32 + w / 2f) to (host.y + host.height / 2f)
            host != null -> (host.x + host.width / 2f) to (host.y + host.height + 48 + h / 2f)
            at != null -> at.x to at.y
            else -> anchor().let { it.x to it.y }
        }
        val (x, y) = freeSpot(m.boxes(), cx, cy, w, h)
        val (n, i) = textNode(role, text, x, y)
        commit {
            var r = it.withNode(n, i)
            if (host != null) r = r.withEdge(CanvasEdge(Ids.edge(), host.id, n.id))
            r
        }
        selectedId = n.id
    }

    fun editText(nodeId: String, text: String) = commit { m ->
        val role = m.canvas.nodes.firstOrNull { it.id == nodeId }?.let { m.infoOf(it).role }
        m.mapNode(nodeId) { n -> n.copy(text = text, height = if (role == NodeRole.Note) noteHeight(text) else n.height) }
    }

    fun link(from: String, to: String) {
        linkFrom = null
        if (from == to || readOnly) return
        val m = current()
        val dup = m.canvas.edges.firstOrNull { it.fromNode == from && it.toNode == to && it.label.isNullOrBlank() }
        if (dup != null) { labelEdit = LabelEdit(dup.id, isNew = false); return }
        val a = m.pageIdOf(from)
        val b = m.pageIdOf(to)
        if (a != null && a == b) return // 같은 문서의 두 노드: 관계가 될 수 없다.
        val e = CanvasEdge(Ids.edge(), from, to)
        // 노드 노트의 선은 그냥 선: 메모에 관계를 적지 않는다.
        if (!noteMode && a != null && b != null && store.page(b) != null) {
            store.page(a)?.let { p -> store.updatePage(p.copy(relations = p.relations + Relation(b, ""))) }
        }
        commit { it.withEdge(e) }
        // 연결 성공 순간(900ms): 앞 노드에서 은 줄이 뻗어 뒤 노드에 닿는다. 선 이름 창은 끝 상태(선)가 보인 뒤에 연다.
        val na = nodeById[from]; val nb = nodeById[to]
        if (fx.live && na != null && nb != null) {
            val c = curveBetween(na.rect, nb.rect)
            val k = density * vp.scale
            linkFx = LinkFx(e.id, Offset(c.p0.x * k + vp.tx, c.p0.y * k + vp.ty), Offset(c.p3.x * k + vp.tx, c.p3.y * k + vp.ty))
            linkMoment.play()
        } else labelEdit = LabelEdit(e.id, isNew = true)
    }

    /** 선 삭제. 문서 노드 사이면 위키 관계 하나도 같이 지운다(안 지우면 다시 열 때 되살아난다). */
    fun deleteEdge(edgeId: String) {
        val m = current()
        val e = m.canvas.edges.firstOrNull { it.id == edgeId } ?: return
        val a = m.pageIdOf(e.fromNode)
        val b = m.pageIdOf(e.toNode)
        if (!noteMode && a != null && b != null) store.page(a)?.let { p ->
            val label = e.label.orEmpty().trim()
            val i = p.relations.indexOfFirst { it.to == b && it.label.trim() == label }
            if (i >= 0) store.updatePage(p.copy(relations = p.relations.filterIndexed { j, _ -> j != i }))
        }
        commit { mm -> mm.copy(canvas = mm.canvas.copy(edges = mm.canvas.edges.filter { it.id != edgeId })) }
    }

    /** 선 이름 바꾸기. 문서 노드 사이면 위키 관계 하나를 같이 바꾼다(없으면 더한다). */
    fun relabel(edgeId: String, raw: String) {
        val m = current()
        val e = m.canvas.edges.firstOrNull { it.id == edgeId } ?: return
        val new = raw.trim()
        val old = e.label.orEmpty().trim()
        if (new == old) return
        // 같은 방향 · 같은 이름의 선이 이미 있으면 합친다(이 선과 그 관계를 지움). 같은 관계가 두 번 생기지 않게.
        if (m.canvas.edges.any { it.id != edgeId && it.fromNode == e.fromNode && it.toNode == e.toNode && it.label.orEmpty().trim() == new }) {
            deleteEdge(edgeId)
            return
        }
        val a = m.pageIdOf(e.fromNode)
        val b = m.pageIdOf(e.toNode)
        if (!noteMode && a != null && b != null && store.page(b) != null) store.page(a)?.let { p ->
            val i = p.relations.indexOfFirst { it.to == b && it.label.trim() == old }
            val rel = if (i >= 0) p.relations.mapIndexed { j, r -> if (j == i) r.copy(label = new) else r } else p.relations + Relation(b, new)
            store.updatePage(p.copy(relations = rel))
        }
        commit { it.mapEdge(edgeId) { x -> x.copy(label = new.ifEmpty { null }) } }
    }

    /** 노드 제거. 문서 노드를 빼도 문서와 위키 관계는 그대로(캔버스는 보기일 뿐). */
    fun removeNodes(ids: Set<String>) {
        commit { it.withoutNodes(ids) }
        if (selectedId in ids) selectedId = null
        if (linkFrom in ids) linkFrom = null
    }

    fun open(n: MapNode) {
        when {
            n.missing -> Unit
            n.role == NodeRole.Page && n.pageId != null -> nav.go(if (noteMode) NoteKey(n.pageId) else PageKey(projectId, n.pageId))
            n.role == NodeRole.Chapter && n.chapterId != null && !noteMode -> nav.go(ChapterKey(projectId, n.chapterId))
            n.isText && editable -> textEdit = TextEdit.Edit(n.id, n.role, n.title)
        }
    }

    fun startWithDocs() {
        val widthDp = if (viewSize == IntSize.Zero) null else viewSize.width / density
        commit { startLayout(it, store.pages.value, store.chapters.value, categories, widthDp) }
        selectedId = null
        fit()
    }

    // ── 위키 관계와 맞추기: 열 때 · 문서가 바뀔 때. 같으면 쓰지 않는다 ──
    LaunchedEffect(loaded, pages) {
        if (loaded && !readOnly && !noteMode) commit { syncRelations(it, pages) }
    }

    // ── 처음 보기: focusPageId가 있으면 그 노드, 없으면 전체 맞추기(저장된 보기가 없을 때만) ──
    LaunchedEffect(loaded, viewSize) {
        if (!loaded || viewSize == IntSize.Zero) return@LaunchedEffect
        val fid = focusPageId
        if (fid != null && !focusDone) {
            focusDone = true
            if (!initialized) fit()
            initialized = true
            var nid = current().nodeOfPage(fid)
            if (nid == null && editable) store.page(fid)?.let { p -> nid = addDocs(listOf(Doc.Page(p))).firstOrNull() }
            nid?.let { selectedId = it; centerOnNode(it) }
            return@LaunchedEffect
        }
        if (!initialized) { initialized = true; fit() }
    }

    // 지운 노드를 고른 채로 두지 않는다.
    LaunchedEffect(nodeById) {
        if (selectedId != null && selectedId !in nodeById) selectedId = null
        if (linkFrom != null && linkFrom !in nodeById) linkFrom = null
    }

    BackHandler(enabled = linkFrom != null || selectedId != null) {
        if (linkFrom != null) linkFrom = null else selectedId = null
    }

    val stale = remember(nodes) { nodes.filter { it.missing }.map { it.id }.toSet() }
    val livePages = remember(pages) { pages.filter { !it.archived } }
    // 노드 노트에는 장이 없다(조사 노트에는 원고가 없음).
    val liveChapters = remember(chapters) { if (noteMode) emptyList() else chapters.filter { !it.archived } }
    val onMapPages = remember(nodes) { nodes.mapNotNullTo(HashSet()) { it.pageId } }
    val onMapChapters = remember(nodes) { nodes.mapNotNullTo(HashSet()) { it.chapterId } }
    val availPages = remember(livePages, onMapPages) { livePages.filter { it.id !in onMapPages } }
    val availChapters = remember(liveChapters, onMapChapters) { liveChapters.filter { it.id !in onMapChapters }.sortedBy { it.index } }

    fun connsOf(id: String): List<Conn> = edges.mapNotNull { e ->
        when (id) {
            e.from -> nodeById[e.to]?.let { Conn(e, it, true) }
            e.to -> nodeById[e.from]?.let { Conn(e, it, false) }
            else -> null
        }
    }

    // 고른 노드에 할 수 있는 일(아래 막대 · 오른쪽 칸 공통).
    val actions: List<NodeAction> = selected?.let { n ->
        buildList {
            add(NodeAction(if (n.isText) "편집" else "열기", if (n.isText) Icons.Outlined.Edit else Icons.AutoMirrored.Outlined.OpenInNew, enabled = !n.missing && (!n.isText || editable)) { open(n) })
            if (editable) {
                add(NodeAction("연결", Icons.Outlined.Link, primary = true, enabled = !n.missing) { linkFrom = n.id })
                add(NodeAction("각주 달기", Icons.Outlined.Superscript, enabled = !n.missing) { textEdit = TextEdit.New(NodeRole.Footnote, attachTo = n.id) })
                add(NodeAction("분기 추가", Icons.Outlined.AccountTree, enabled = !n.missing) { textEdit = TextEdit.New(NodeRole.Branch, attachTo = n.id) })
                add(NodeAction("삭제", Icons.Outlined.DeleteOutline) { confirmNode = n.id })
            }
        }
    }.orEmpty()

    BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = maxWidth >= WidePane
    Scaffold(
        topBar = {
            CvTopBar(
                title = if (noteMode) mapState?.sidecar?.title?.takeIf { it.isNotBlank() && it != UntitledMapStored } ?: untitled else board,
                subtitle = if (noteMode) "${copy.notes} · $board" else null,
                navigation = ProjectNavButton(root = !noteMode),
                actions = {
                    SaveStatus(save.name)
                    if (noteMode && editable && mapState != null) Box {
                        IconButton(onClick = { topMenu = true }) { Icon(Icons.Outlined.MoreVert, "$board 메뉴") }
                        CvDropdownMenu(expanded = topMenu, onDismissRequest = { topMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("이름 변경") },
                                leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                onClick = { topMenu = false; renaming = true },
                            )
                        }
                    }
                    IconButton(onClick = { listMode = !listMode; linkFrom = null }) {
                        Icon(
                            if (listMode) Icons.Outlined.Hub else Icons.AutoMirrored.Outlined.ViewList,
                            contentDescription = if (listMode) "캔버스로 보기" else "목록으로 보기",
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            // 좁은 화면에서 노드를 고르면 아래 막대에 자리를 내준다.
            if (editable && loaded && linkFrom == null && (wide || listMode || selected == null)) {
                CvFab(onClick = { adding = true }, label = "노드 추가", modifier = Modifier.navigationBarsPadding())
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when {
                !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                listMode -> NodeList(
                    nodes = nodes, edges = edges, nodeById = nodeById, categories = categories, editable = editable,
                    onOpen = ::open,
                    onEditEdge = { labelEdit = LabelEdit(it, false) },
                    emptyHint = { EmptyHint(livePages.size + liveChapters.size, editable, onStart = ::startWithDocs, onWiki = { nav.switchTo(WikiKey(projectId)) }, noteMode = noteMode) },
                )
                else -> Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        MapCanvas(
                            nodes = nodes, edges = edges, viewport = vp,
                            selectedId = linkFrom ?: selectedId,
                            linking = linkFrom != null, canEdit = editable,
                            onViewSize = { viewSize = it },
                            onTapNode = { id ->
                                val from = linkFrom
                                if (from != null) { if (nodeById[id]?.missing != true) link(from, id) } else selectedId = id
                            },
                            onTapEdge = { id -> if (linkFrom == null && editable) labelEdit = LabelEdit(id, false) },
                            onTapEmpty = { if (linkFrom != null) linkFrom = null else selectedId = null },
                            onLongPressEmpty = { x, y -> textEdit = TextEdit.New(NodeRole.Note, at = Offset(x, y)) },
                            onMoveNode = { id, x, y -> commit { it.mapNode(id) { n -> n.copy(x = x, y = y) } } },
                            boardName = board,
                            edgeScale = fx.edgeScale,
                            hiddenEdgeId = linkFx?.edgeId?.takeIf { !linkMoment.done },
                            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                        )
                        linkFx?.let { l ->
                            if (linkMoment.playing) LinkMoment(
                                from = l.from, to = l.to,
                                modifier = Modifier.matchParentSize(),
                                state = linkMoment,
                                thickness = fx.link,
                                dark = fx.dark,
                                quality = fx.quality,
                                reducedMotion = fx.reduced,
                            )
                        }
                        // 위쪽 떠 있는 것: 연결 안내 또는 없는 문서 정리 · 맞추기.
                        if (linkNode != null) {
                            LinkBanner(linkNode.title.ifBlank { roleName(linkNode.role) }, Modifier.align(Alignment.TopCenter).padding(12.dp)) { linkFrom = null }
                        } else if (nodes.isNotEmpty()) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (stale.isNotEmpty() && editable) {
                                    OutlinedButton(
                                        onClick = { cleanup = true },
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                    ) {
                                        Icon(Icons.Outlined.LinkOff, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("없는 문서 ${stale.size} · 정리")
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                OutlinedButton(
                                    onClick = ::fit,
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                ) {
                                    Icon(Icons.Outlined.FitScreen, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("맞추기")
                                }
                            }
                        }
                        if (nodes.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                EmptyHint(livePages.size + liveChapters.size, editable, onStart = ::startWithDocs, onWiki = { nav.switchTo(WikiKey(projectId)) }, noteMode = noteMode)
                            }
                        }
                        if (!wide && selected != null && linkFrom == null) {
                            SelectionBar(selected, actions, Modifier.align(Alignment.BottomCenter))
                        }
                    }
                    if (wide) {
                        VerticalDivider(color = Cv.colors.hairline)
                        SidePane(
                            selected = selected,
                            linking = linkNode,
                            actions = actions,
                            conns = selected?.let { connsOf(it.id) }.orEmpty(),
                            counts = nodes.size to edges.size,
                            boardName = board,
                            editable = editable,
                            onPickConn = { c -> selectedId = c.other.id; centerOnNode(c.other.id) },
                            onEditConn = { c -> labelEdit = LabelEdit(c.edge.id, false) },
                            onCancelLink = { linkFrom = null },
                            modifier = Modifier.width(300.dp).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
    }

    // ── 대화상자 · 시트 ──
    textEdit?.let { t ->
        when (t) {
            is TextEdit.Edit -> TextNodeDialog(t.role, t.text, editing = true, onDismiss = { textEdit = null }) { text ->
                editText(t.nodeId, text); textEdit = null
            }
            is TextEdit.New -> TextNodeDialog(t.role, "", editing = false, onDismiss = { textEdit = null }) { text ->
                addText(t.role, text, t.at, t.attachTo); textEdit = null
            }
        }
    }

    labelEdit?.let { le ->
        val e = map.canvas.edges.firstOrNull { it.id == le.edgeId }
        val a = e?.let { nodeById[it.fromNode] }
        val b = e?.let { nodeById[it.toNode] }
        if (e == null || a == null || b == null || !editable) {
            LaunchedEffect(le) { labelEdit = null }
        } else {
            LabelSheet(
                fromTitle = a.title.ifBlank { roleName(a.role) },
                toTitle = b.title.ifBlank { roleName(b.role) },
                initial = e.label.orEmpty(),
                isNew = le.isNew,
                isRelation = !noteMode && a.role == NodeRole.Page && b.role == NodeRole.Page && !a.missing && !b.missing,
                onDismiss = { labelEdit = null },
                onSave = { relabel(e.id, it); labelEdit = null },
                onDelete = { labelEdit = null; confirmEdge = e.id },
            )
        }
    }

    confirmEdge?.let { id ->
        val e = map.canvas.edges.firstOrNull { it.id == id }
        val a = e?.let { nodeById[it.fromNode] }
        val b = e?.let { nodeById[it.toNode] }
        val rel = !noteMode && a?.role == NodeRole.Page && b?.role == NodeRole.Page && a?.missing == false && b?.missing == false
        ConfirmDialog(
            title = copy.say("선을 삭제할까요?", "이 선을 지울까?"),
            body = if (rel) "「${a?.title}」 문서의 관계" + (e?.label?.takeIf { it.isNotBlank() }?.let { " 「$it」" } ?: "") +
                copy.say("도 함께 삭제돼요.", "도 함께 지워진다.")
            else copy.say("선만 삭제되고 노드는 그대로예요.", "선만 지워지고 노드는 그대로 남는다."),
            confirm = "삭제",
            onDismiss = { confirmEdge = null },
        ) { deleteEdge(id); confirmEdge = null }
    }

    confirmNode?.let { id ->
        val n = nodeById[id]
        if (n == null) LaunchedEffect(id) { confirmNode = null }
        else ConfirmDialog(
            title = if (n.isText) roleName(n.role).eulReul().let { copy.say("이 $it 삭제할까요?", "이 $it 지울까?") }
            else copy.say("「${n.title}」 노드를 제거할까요?", "「${n.title}」 노드를 뺄까?"),
            body = when {
                n.isText -> copy.say("적은 글과 붙은 선이 삭제돼요. 되돌릴 수 없어요.", "적은 글과 붙은 선이 지워지고, 되돌릴 수 없다.")
                n.missing -> copy.say("가리키던 문서가 이미 없어요. 노드와 붙은 선을 삭제해요.", "가리키던 문서는 이미 없다. 노드와 붙은 선을 지운다.")
                noteMode -> copy.say(
                    "${board}에서만 제거돼요. ${copy.memo.eunNeun()} ${copy.notes}에 그대로 남아요.",
                    "${board}에서만 빠진다. ${copy.memo.eunNeun()} ${copy.notes}에 그대로 남는다.",
                )
                else -> copy.say(
                    "${board}에서만 제거돼요. 문서와 ${copy.wiki} 관계는 그대로 남고, 다시 추가하면 관계 선도 돌아와요.",
                    "${board}에서만 빠진다. 문서와 ${copy.wiki} 관계는 그대로 남고, 다시 올리면 관계 선도 돌아온다.",
                )
            },
            confirm = if (n.isText || n.missing) "삭제" else "제거",
            onDismiss = { confirmNode = null },
        ) { removeNodes(setOf(id)); confirmNode = null }
    }

    if (cleanup) ConfirmDialog(
        title = copy.say("없는 문서 ${stale.size}개를 정리할까요?", "없는 문서 ${stale.size}개를 정리할까?"),
        body = copy.say("삭제된 문서를 가리키는 노드와 붙은 선을 삭제해요.", "지워진 문서를 가리키던 노드와 선을 걷어 낸다."),
        confirm = "정리",
        onDismiss = { cleanup = false },
    ) { removeNodes(stale); cleanup = false }

    if (adding) AddSheet(
        available = availPages.size + availChapters.size,
        onDismiss = { adding = false },
        onDocs = { adding = false; picking = true },
        onNote = { adding = false; textEdit = TextEdit.New(NodeRole.Note) },
        onBranch = { adding = false; textEdit = TextEdit.New(NodeRole.Branch) },
        noteMode = noteMode,
    )

    if (picking) DocPickerSheet(
        pages = availPages, chapters = availChapters, categories = categories,
        onDismiss = { picking = false },
        title = if (noteMode) "${copy.memo} 카드" else "문서 노드",
        noteMode = noteMode,
    ) { docs ->
        picking = false
        val ids = addDocs(docs)
        if (ids.size == 1) selectedId = ids.first()
    }

    if (renaming && mapId != null) RenameMapDialog(
        initial = mapState?.sidecar?.title?.takeIf { it != UntitledMapStored }.orEmpty(),
        onDismiss = { renaming = false },
    ) { title -> renaming = false; store.setMapMeta(mapId, title = title.ifBlank { UntitledMapStored }) }
}

/** 고른 노드에 할 수 있는 일. */
private class NodeAction(
    val label: String,
    val icon: ImageVector,
    val primary: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/** 빈 캔버스 안내. 문서가 있으면 「문서로 시작」, 없으면 위키로 안내. */
@Composable
private fun EmptyHint(docCount: Int, editable: Boolean, onStart: () -> Unit, onWiki: () -> Unit, noteMode: Boolean = false) {
    val copy = LocalAppCopy.current
    val board = if (noteMode) copy.noteMap else copy.nodes
    val title = copy.say("빈 ${board.ieyo()}", "${board.eunNeun()} 아직 비어 있군.")
    when {
        noteMode -> EmptyState(
            title = title,
            body = copy.say(
                "빈 곳을 길게 누르면 메모를 붙일 수 있어요. 오른쪽 아래 + 로 ${copy.notes}의 ${copy.memo.eulReul()} 카드로 올려 연결해 보세요.",
                "빈 곳을 길게 눌러 메모를 붙이거나, + 로 ${copy.notes}의 ${copy.memo.eulReul()} 올려 실로 엮어 보자.",
            ),
        )
        docCount > 0 && editable -> EmptyState(
            title = title,
            body = copy.say(
                "문서 ${docCount}개를 분류별로 늘어놓고, ${copy.wiki}에 적어 둔 관계를 선으로 연결해 드려요. 빈 곳을 길게 누르면 메모를 붙일 수 있어요.",
                "문서 ${docCount}개를 분류별로 늘어놓고, ${copy.wiki}에 적어 둔 관계를 선으로 엮어 보자. 빈 곳을 길게 누르면 메모를 붙일 수 있다.",
            ),
            action = { Button(onClick = onStart) { Text("문서로 시작") } },
        )
        editable -> EmptyState(
            title = title,
            body = copy.say(
                "${copy.wiki}에서 인물 · 장소 같은 문서를 만들면 여기서 관계로 연결할 수 있어요. 오른쪽 아래 + 로 메모 · 분기를 먼저 추가해도 돼요.",
                "${copy.wiki}에서 인물 · 장소 같은 문서를 만들면 여기서 관계로 엮을 수 있다. 우선 + 로 메모나 분기부터 붙여 두자.",
            ),
            action = { OutlinedButton(onClick = onWiki) { Text("${copy.wiki.ro()} 가기") } },
        )
        else -> EmptyState(
            title = title,
            body = copy.say("이 ${copy.project.eunNeun()} 읽기 전용이라 노드를 추가할 수 없어요.", "읽기 전용이라 노드를 올릴 수 없다."),
        )
    }
}

/** 연결 안내 띠. */
@Composable
private fun LinkBanner(fromTitle: String, modifier: Modifier = Modifier, onCancel: () -> Unit) {
    val copy = LocalAppCopy.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        // 잇기 = 「지금 · 나의 동작」이라 보라 테.
        border = BorderStroke(1.dp, Cv.colors.accent),
    ) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("「$fromTitle」" + josa(fromTitle, "과", "와", wordOnly = false) + copy.say(" 연결할 노드를 누르세요", " 이을 노드를 골라 보자"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            TextButton(onClick = onCancel) { Text("취소") }
        }
    }
}

/** 좁은 화면: 고른 노드의 아래 막대. */
@Composable
private fun SelectionBar(n: MapNode, actions: List<NodeAction>, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Cv.colors.hairline),
        shadowElevation = 2.dp,
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                listOf(n.title.ifBlank { roleName(n.role) }, n.sub).distinct().joinToString(" · "),
                style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp, top = 2.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                actions.forEach { a -> ActionCell(a, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ActionCell(a: NodeAction, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    val bg = if (a.primary) cs.primary else cs.surfaceContainer
    val fg = when {
        !a.enabled -> cs.onSurfaceVariant.copy(alpha = 0.38f)
        a.primary -> cs.onPrimary
        else -> cs.onSurface
    }
    Column(
        modifier
            .clip(shape)
            .background(if (a.enabled) bg else cs.surfaceContainer)
            .clickable(enabled = a.enabled, role = Role.Button, onClick = a.onClick)
            .heightIn(min = 56.dp)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(a.icon, null, Modifier.size(20.dp), tint = fg)
        Text(a.label, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1, textAlign = TextAlign.Center)
    }
}

/** 넓은 화면: 오른쪽 칸(고른 노드의 제목 · 할 일 · 연결). */
@Composable
private fun SidePane(
    selected: MapNode?,
    linking: MapNode?,
    actions: List<NodeAction>,
    conns: List<Conn>,
    counts: Pair<Int, Int>,
    boardName: String,
    editable: Boolean,
    onPickConn: (Conn) -> Unit,
    onEditConn: (Conn) -> Unit,
    onCancelLink: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(modifier.background(cs.surface).verticalScroll(rememberScrollState()).padding(bottom = navBottom + 88.dp)) {
        when {
            linking != null -> {
                Text("연결 중", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(16.dp))
                Text(
                    linking.title.ifBlank { roleName(linking.role) }.let { "「$it」" + josa(it, "과", "와", wordOnly = false) + copy.say(" 연결할 노드를 캔버스에서 누르세요.", " 이을 노드를 캔버스에서 골라 보자.") },
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp),
                )
                TextButton(onClick = onCancelLink, modifier = Modifier.padding(8.dp)) { Text("취소") }
            }
            selected == null -> {
                Text(boardName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(16.dp))
                Text(
                    copy.say("노드를 누르면 여기에 제목과 연결이 보여요.", "노드를 누르면 여기에 제목과 연결이 보인다.") +
                        "\n노드 ${counts.first} · 연결 ${counts.second}",
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            else -> {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(nodeIcon(selected), null, Modifier.size(28.dp), tint = cs.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text(
                            selected.title.ifBlank { roleName(selected.role) },
                            style = if (selected.isText) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.headlineSmall,
                            maxLines = if (selected.isText) 6 else 2, overflow = TextOverflow.Ellipsis,
                        )
                        Text(selected.sub, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
                Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    actions.forEach { a ->
                        if (a.primary) Button(onClick = a.onClick, enabled = a.enabled, modifier = Modifier.fillMaxWidth()) { PaneLabel(a) }
                        else OutlinedButton(onClick = a.onClick, enabled = a.enabled, modifier = Modifier.fillMaxWidth()) { PaneLabel(a) }
                    }
                }
                SectionLabel("연결 ${conns.size}")
                if (conns.isEmpty()) Text(
                    copy.say("아직 연결된 노드가 없어요.", "아직 이어진 노드가 없다."), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                conns.forEach { c ->
                    Hairline(Modifier.padding(horizontal = 16.dp))
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { onPickConn(c) }.heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (c.outgoing) "→" else "←", color = cs.onSurfaceVariant, modifier = Modifier.width(20.dp))
                        Text(c.other.title.ifBlank { roleName(c.other.role) }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(c.edge.label.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Cv.colors.link, maxLines = 1)
                        if (editable) IconButton(onClick = { onEditConn(c) }) { Icon(Icons.Outlined.Edit, "관계 이름 수정", Modifier.size(18.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaneLabel(a: NodeAction) {
    Icon(a.icon, null, Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(a.label)
}

private fun nodeIcon(n: MapNode): ImageVector = when {
    n.missing -> Icons.Outlined.LinkOff
    n.role == NodeRole.Page -> CvIcons.category(n.iconKey.orEmpty())
    n.role == NodeRole.Chapter -> Icons.Outlined.HistoryEdu
    n.role == NodeRole.Footnote -> Icons.Outlined.Superscript
    n.role == NodeRole.Branch -> Icons.Outlined.AccountTree
    else -> Icons.AutoMirrored.Outlined.Notes
}

/**
 * 목록으로 보기(TalkBack용): 노드를 묶음별로 늘어놓고, 각 노드 아래에 나가는 연결(노드 → 관계 → 노드).
 * 노드 · 연결을 누르면 연다.
 */
@Composable
private fun NodeList(
    nodes: List<MapNode>,
    edges: List<MapEdge>,
    nodeById: Map<String, MapNode>,
    categories: List<Category>,
    editable: Boolean,
    onOpen: (MapNode) -> Unit,
    onEditEdge: (String) -> Unit,
    emptyHint: @Composable () -> Unit,
) {
    if (nodes.isEmpty()) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { emptyHint() }; return }
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    val groups = remember(nodes, categories, copy) {
        // 묶음 이름 = 화면 이름(n.sub와 같은 값). 순서도 같은 이름으로 맞춘다.
        fun groupOf(n: MapNode): String = when {
            n.missing -> "없는 문서"
            n.role == NodeRole.Chapter -> copy.manuscript
            n.role == NodeRole.Page -> n.sub.substringBefore(" · ")
            else -> roleName(n.role)
        }
        val order = listOf(copy.manuscript) + categories.map { if (it.id == Category.Note) copy.memo else it.name } +
            listOf("문서", "메모", "분기", "각주", "없는 문서")
        nodes.groupBy(::groupOf).toList().sortedBy { (g, _) -> order.indexOf(g).let { if (it < 0) order.size else it } }
            .map { (g, list) -> g to list.sortedBy { it.title } }
    }
    val outOf = remember(edges) { edges.groupBy { it.from } }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = navBottom + 96.dp)) {
        groups.forEach { (g, list) ->
            item(key = "h-$g") { SectionLabel("$g ${list.size}") }
            list.forEach { n ->
                item(key = n.id) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable(enabled = !n.missing && (!n.isText || editable), role = Role.Button) { onOpen(n) }
                            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp)
                            .semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(nodeIcon(n), null, tint = cs.onSurfaceVariant)
                        Column(Modifier.weight(1f)) {
                            Text(n.title.ifBlank { roleName(n.role) }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(n.sub, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                    }
                }
                outOf[n.id].orEmpty().forEach { e ->
                    val to = nodeById[e.to] ?: return@forEach
                    item(key = "e-" + e.id) {
                        val from = n.title.ifBlank { roleName(n.role) }
                        val target = to.title.ifBlank { roleName(to.role) }
                        val rel = e.label ?: "연결됨"
                        Row(
                            Modifier.fillMaxWidth().padding(start = 54.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                Modifier.weight(1f)
                                    .clickable(enabled = !to.missing && (!to.isText || editable), role = Role.Button) { onOpen(to) }
                                    .heightIn(min = 48.dp)
                                    .clearAndSetSemantics { contentDescription = "$from, $rel, $target. 누르면 $target 열기" },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("→", color = cs.onSurfaceVariant)
                                Text(rel, style = MaterialTheme.typography.bodySmall, color = Cv.colors.link, maxLines = 1)
                                Text("→", color = cs.onSurfaceVariant)
                                Text(target, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (editable) IconButton(onClick = { onEditEdge(e.id) }) { Icon(Icons.Outlined.Edit, "$from → $target 관계 이름 수정", Modifier.size(18.dp)) }
                        }
                    }
                }
            }
            item(key = "d-$g") { Hairline(Modifier.padding(horizontal = 16.dp)) }
        }
    }
}

/** 연결 성공 순간 효과 한 번: 새 선 id와 두 끝(캔버스 칸 안 px). */
private data class LinkFx(val edgeId: String, val from: Offset, val to: Offset)
