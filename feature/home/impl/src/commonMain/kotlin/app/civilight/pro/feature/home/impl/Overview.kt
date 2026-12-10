package app.civilight.pro.feature.home.impl

import app.civilight.pro.core.ui.CvAlertDialog
import app.civilight.pro.core.ui.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvCard
import app.civilight.pro.core.designsystem.CvFab
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.EmptyState
import app.civilight.pro.core.designsystem.Hairline
import app.civilight.pro.core.designsystem.SaveStatus
import app.civilight.pro.core.designsystem.SearchField
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.CategoryIcon
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.ProjectNavButton
import app.civilight.pro.core.ui.eulReul
import app.civilight.pro.core.ui.iGa
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.effects.melt.HomeStageView
import app.civilight.pro.core.model.HomeView
import app.civilight.pro.feature.home.api.ArchiveKey
import app.civilight.pro.feature.home.api.CategoryKey
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import app.civilight.pro.feature.wiki.api.PageKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@Composable
internal fun OverviewContent(key: OverviewKey) {
    val store = rememberProjectStore(key.projectId)
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val scope = rememberCoroutineScope()
    val meta by store.meta.collectAsState()
    val loaded by store.loaded.collectAsState()
    val pages by store.pages.collectAsState()
    val chapters by store.chapters.collectAsState()
    val save by store.saveState.collectAsState()
    val readOnly = remember(store) { store.readOnly }
    val snackbar = remember { SnackbarHostState() }

    var showNew by rememberSaveable { mutableStateOf(false) }
    var addingFromSheet by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<ProjectStore.SearchHit>?>(null) }
    val searchFocus = remember { FocusRequester() }

    // 찾기: 글자를 멈추면 0.2초 뒤에 찾는다.
    LaunchedEffect(query, pages, chapters) {
        if (query.isBlank()) { hits = null; return@LaunchedEffect }
        delay(200)
        hits = runCatching { store.search(query) }.getOrDefault(emptyList())
    }
    // 사이드 패널 「찾기」로 들어오면 찾기 칸에 바로 커서.
    LaunchedEffect(key.focusSearch, loaded) {
        if (key.focusSearch && loaded) { delay(150); runCatching { searchFocus.requestFocus() } }
    }

    // 홈에서 녹음으로 연 이 개요에서 뒤로: 돌아오기 녹음(덮은 순간 홈으로, 다시 굳어 무대). 다른 길로 왔으면 평소대로.
    // 개요 안쪽 BackHandler(찾기 등)가 뒤에 등록되어 먼저 받는다. 예측 뒤로 가기 대신 이 녹음이 돌아오기 모양이다.
    val homeOpen = LocalHomeOpen.current
    val closing = homeOpen != null && homeOpen.canClose(key)
    // 돌아오기 녹음은 지금 값으로: 이 프로젝트의 모래시계 색 · 표지(액자 보기면 그림) · 홈 보기.
    val homeView = LocalAppContainer.current.settings.settings.collectAsState().value.homeView
    val freshCover = if (closing && homeView == HomeView.Frame) rememberCoverImage(meta) else null
    BackHandler(enabled = homeOpen != null && (homeOpen.opening || closing)) {
        val t = homeOpen ?: return@BackHandler
        if (t.opening) t.hurry()
        else t.close(fresh = { s ->
            val m = meta ?: return@close s
            val frame = homeView == HomeView.Frame
            s.copy(
                view = if (frame) HomeStageView.Frame else HomeStageView.Hourglass,
                colors = m.hourglassSet().toStage(),
                cover = if (!frame || m.cover?.let { it.shelf ?: it.image } == null) null else freshCover ?: s.cover,
            )
        }) { nav.back() }
    }

    // 홈 끝 칸에서 막 만든 프로젝트: 서재에만 들어갔다고 한 번 알린다(즐겨찾기를 켜면 홈에 뜬다).
    val container = LocalAppContainer.current
    LaunchedEffect(key.projectId) {
        if (!NewProjectNotice.take(key.projectId)) return@LaunchedEffect
        val r = snackbar.showSnackbar(
            copy.say("서재에 넣었어요 · ${copy.favorites}하면 ${copy.home}에 떠요", "서재에 넣었다 · ${copy.favorites}하면 ${copy.home}에 뜬다."),
            actionLabel = copy.favorites,
            duration = androidx.compose.material3.SnackbarDuration.Long,
        )
        if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) container.projects.setFavorite(key.projectId, true)
    }

    // 다 읽기 전에는(meta만 먼저 올라온 순간 포함) 비었다고 그리거나 만들게 하지 않는다.
    val m = meta.takeIf { loaded }

    Scaffold(
        topBar = {
            CvTopBar(
                title = meta?.title.orEmpty(),
                navigation = ProjectNavButton(root = true),
                actions = { SaveStatus(save.name) },
            )
        },
        floatingActionButton = {
            if (m != null && !readOnly) CvFab(
                onClick = { showNew = true }, label = "새 문서", extended = true,
                modifier = Modifier.navigationBarsPadding().imePadding(),
            )
        },
        snackbarHost = { CvSnackbarHost(snackbar, Modifier.navigationBarsPadding().imePadding()) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Box(
            Modifier
                .padding(inner)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .imePadding(),
        ) {
            if (m == null) {
                if (loaded) EmptyState(
                    copy.say("${copy.project.eulReul()} 열 수 없어요", "${copy.project.eulReul()} 열 수 없군."),
                    copy.say(
                        "파일이 손상되었거나 삭제되었을 수 있어요. 서재로 돌아가 다른 ${copy.project.eulReul()} 선택하세요.",
                        "파일이 손상되었거나 지워졌을지도 모른다. 서재로 돌아가 다른 ${copy.project.eulReul()} 골라 보자.",
                    ),
                )
                return@Box
            }
            val openHit: (ProjectStore.SearchHit) -> Unit = { h ->
                when (h.kind) {
                    ProjectStore.SearchHit.Kind.Page -> nav.go(PageKey(m.id, h.id))
                    ProjectStore.SearchHit.Kind.Chapter -> nav.go(ChapterKey(m.id, h.chapterId ?: h.id))
                    ProjectStore.SearchHit.Kind.Block -> h.chapterId?.let { nav.go(ChapterKey(m.id, it, focusBlockId = h.id)) }
                }
            }
            // 펼친 화면(패널 옆 칸이 넓을 때): 머리 · 찾기 · 이어 쓰기는 넓게 한 줄, 분류 목록은 두 칸.
            PaneWidth(Modifier.fillMaxSize()) { wide ->
                val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp
                val side = if (wide) 28.dp else 16.dp
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = side, end = side, top = 8.dp, bottom = bottom),
                ) {
                    if (readOnly) item(key = "ro") { ReadOnlyNotice(Modifier.padding(bottom = 12.dp)) }
                    item(key = "head") {
                        ProjectHeader(m, store, wide, editable = !readOnly, onSave = { t, l -> store.setLogline(t, l) })
                    }
                    item(key = "find") {
                        SearchField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = "이 ${copy.project} 검색 · 이름 · 본문",
                            modifier = Modifier.padding(top = 16.dp, bottom = 12.dp).focusRequester(searchFocus),
                        )
                    }
                    if (query.isBlank()) item(key = "continue") {
                        OverviewContinue(store, m, chapters, pages, readOnly, wide, Modifier.fillMaxWidth().padding(bottom = 8.dp)) { k -> nav.go(k) }
                    }
                    body(
                        m, hits, query, pages, chapters, store, readOnly, columns = if (wide) 2 else 1, copy = copy, openHit = openHit,
                        onSnack = { scope.launch { snackbar.showSnackbar(it) } },
                    )
                }
            }
        }
    }

    // 기본 분류 「사건」이 생기기 전에 직접 만든 「사건」 분류가 있으면 문서를 옮길지 한 번만 묻는다(시안 16).
    if (loaded && m != null && !readOnly && app.civilight.pro.core.format.ProjectMigration.needsEventMerge(m, pages.map { it.kind })) {
        val legacy = app.civilight.pro.core.format.ProjectMigration.legacyEventCategory(m)
        val n = pages.count { it.kind == legacy?.id }
        CvAlertDialog(
            onDismissRequest = {},
            title = { Text(copy.say("「사건」이 기본 분류가 되었어요", "「사건」이 기본 분류가 되었다.")) },
            text = {
                Text(
                    copy.say(
                        "직접 만든 「사건」 분류에 문서가 ${n}개 있어요. 기본 「사건」으로 옮기면 사건 분류 페이지(${copy.timeline})에 ${copy.time} 순서로 놓이고, 비게 된 분류는 삭제돼요. 문서 내용은 그대로예요. 연도는 옮긴 뒤 문서마다 적어 주세요.",
                        "직접 만든 「사건」 분류에 문서가 ${n}개 있다. 기본 「사건」으로 옮기면 사건 분류 페이지(${copy.timeline})에 ${copy.time} 순서로 놓이고, 비게 된 분류는 삭제된다. 문서 내용은 그대로다. 연도는 옮긴 뒤 문서마다 적어 두자.",
                    ),
                )
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { store.resolveLegacyEvents(move = true) }) { Text("옮기기") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { store.resolveLegacyEvents(move = false) }) { Text("그대로 두기") } },
        )
    }

    if (showNew && m != null) NewDocSheet(
        store = store,
        fixedKind = null,
        onDismiss = { showNew = false },
        onCreated = { k -> showNew = false; nav.go(k) },
        onAddCategory = { showNew = false; addingFromSheet = true },
    )
    // 시트의 「그 밖 ▾ › 분류 추가」: 분류를 만들고 시트를 다시 연다.
    if (addingFromSheet) CategoryDialog(
        initial = null,
        canDelete = false,
        onDismiss = { addingFromSheet = false; showNew = true },
        onSave = { name, icon ->
            addingFromSheet = false
            store.addCategory(name, icon)
            scope.launch { snackbar.showSnackbar(copy.say("「$name」 분류를 만들었어요", "「$name」 분류를 만들었다.")) }
            showNew = true
        },
        onDelete = {},
    )
}

/** 찾은 결과 또는 분류 목록. */
private fun LazyListScope.body(
    meta: ProjectMeta,
    hits: List<ProjectStore.SearchHit>?,
    query: String,
    pages: List<WikiPage>,
    chapters: List<Chapter>,
    store: ProjectStore,
    readOnly: Boolean,
    columns: Int,
    copy: AppCopy,
    openHit: (ProjectStore.SearchHit) -> Unit,
    onSnack: (String) -> Unit,
) {
    if (query.isNotBlank()) {
        val list = hits
        when {
            list == null -> item(key = "searching") {
                Text("검색 중…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            }
            list.isEmpty() -> item(key = "nohit") {
                EmptyState(
                    copy.say("「${query.trim()}」에 맞는 문서가 없어요", "「${query.trim()}」에 걸리는 문서가 없군."),
                    copy.say(
                        "이름이나 본문의 다른 단어로 검색해 보세요. ${copy.archive}한 문서는 검색하지 않아요.",
                        "이름이나 본문의 다른 단어로 다시 찾아보자. ${copy.archive}한 문서는 검색에서 빠진다.",
                    ),
                )
            }
            else -> items(list, key = { "hit-${it.kind}-${it.id}" }) { h ->
                SearchHitRow(h, pages, meta.categories) { openHit(h) }
                Hairline()
            }
        }
        return
    }
    item(key = "cats") { CategoryList(meta, pages, chapters, store, readOnly, columns, onSnack) }
}

// ─────────────────────────── 머리: 제목 · 한 줄 소개 ───────────────────────────
@Composable
private fun ProjectHeader(meta: ProjectMeta, store: ProjectStore, wide: Boolean, editable: Boolean, onSave: (title: String, logline: String) -> Unit) {
    // 표지(16:9)를 제목 왼쪽에. 누르면 표지 고르기.
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
        OverviewCover(meta, store, editable, Modifier.width(if (wide) 192.dp else 112.dp).padding(top = 6.dp))
        ProjectTitle(meta, editable, onSave, Modifier.weight(1f))
    }
}

@Composable
private fun ProjectTitle(meta: ProjectMeta, editable: Boolean, onSave: (title: String, logline: String) -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        InlineEdit(
            value = meta.title,
            editable = editable,
            style = MaterialTheme.typography.headlineMedium,
            placeholder = "제목",
            editLabel = "제목 수정",
            onCommit = { t -> if (t.isNotBlank() && t.trim() != meta.title) onSave(t, meta.logline) },
        )
        InlineEdit(
            value = meta.logline,
            editable = editable,
            style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            placeholder = "한 줄 소개 쓰기",
            editLabel = "한 줄 소개 수정",
            onCommit = { l -> if (l.trim() != meta.logline) onSave(meta.title, l) },
        )
    }
}

/**
 * 눌러서 그 자리에서 고치는 글. 완료 글쇠, 다른 입력 칸으로 옮기기, 화면을 떠나기(다른 행 · + · 뒤로) 모두 저장한다.
 */
@Composable
private fun InlineEdit(
    value: String,
    editable: Boolean,
    style: TextStyle,
    placeholder: String,
    editLabel: String,
    onCommit: (String) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    val hairline = Cv.colors.hairline

    if (!editing) {
        val empty = value.isBlank()
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .then(if (editable) Modifier.clickable(role = Role.Button, onClickLabel = editLabel) { editing = true } else Modifier)
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (empty && editable) {
                // 빈 소개: 점선 밑줄 「한 줄 소개 쓰기」.
                Text(
                    placeholder,
                    style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    modifier = Modifier.drawBehind {
                        val y = size.height
                        drawLine(hairline, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    },
                )
            } else if (!empty) {
                Text(value, style = style)
            }
        }
        return
    }
    InlineEditField(value, style, placeholder, onCommit, onDone = { editing = false })
}

/** 고치는 중인 칸. 한 번만 저장한다: 완료 · 포커스를 잃음 · 칸이 사라짐(화면을 떠남) 가운데 먼저 일어난 것. */
@Composable
private fun InlineEditField(
    initial: String,
    style: TextStyle,
    placeholder: String,
    onCommit: (String) -> Unit,
    onDone: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    var hadFocus by remember { mutableStateOf(false) }
    val committed = remember { booleanArrayOf(false) }
    val latestText by rememberUpdatedState(text)
    val latestCommit by rememberUpdatedState(onCommit)

    fun commit() {
        if (committed[0]) return
        committed[0] = true
        latestCommit(latestText)
        onDone()
    }
    DisposableEffect(Unit) {
        onDispose { if (!committed[0]) { committed[0] = true; latestCommit(latestText) } }
    }
    TextField(
        value = text,
        onValueChange = { text = it },
        textStyle = style,
        placeholder = { Text(placeholder, style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { commit() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .onFocusChanged { f ->
                if (f.isFocused) hadFocus = true else if (hadFocus) commit()
            },
    )
    LaunchedEffect(Unit) { delay(50); runCatching { focus.requestFocus() } }
}

@Composable
private fun ReadOnlyNotice(modifier: Modifier = Modifier) {
    val copy = LocalAppCopy.current
    CvCard(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                copy.say(
                    "이 앱보다 새 형식으로 만든 파일이라 읽기만 할 수 있어요. 앱을 업데이트하면 편집할 수 있어요.",
                    "이 앱보다 새 형식으로 만든 파일이라 읽기만 할 수 있다. 앱을 업데이트하면 편집할 수 있다.",
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

// ─────────────────────────── 이어 쓰기 ───────────────────────────
@Composable
private fun OverviewContinue(
    store: ProjectStore,
    meta: ProjectMeta,
    chapters: List<Chapter>,
    pages: List<WikiPage>,
    readOnly: Boolean,
    wide: Boolean,
    modifier: Modifier,
    go: (androidx.navigation3.runtime.NavKey) -> Unit,
) {
    val copy = LocalAppCopy.current
    val chapter = continueChapter(meta, chapters)
    val flow: StateFlow<List<Block>> = remember(store, chapter?.id) {
        chapter?.let { store.blocks(it.id) } ?: MutableStateFlow(emptyList())
    }
    val blocks by flow.collectAsState()
    val names = remember(pages) { pages.associate { it.id to it.title } }

    // 무엇을 보여 줄지: (윗줄, 본문, 단추 글, 누르면 할 일). 장이 없고 읽기 전용이면 단추 없음.
    val label: String
    val body: String?
    val action: String?
    val onAction: () -> Unit
    when {
        chapter == null -> {
            label = copy.say("${copy.manuscript.iGa()} 비어 있어요", "${copy.manuscript.iGa()} 비어 있군.")
            body = null
            action = if (readOnly) null else "첫 장 쓰기"
            onAction = { go(ChapterKey(meta.id, store.createChapter("").id)) }
        }
        blocks.isEmpty() -> {
            label = "시작하기 · ${chapter.title}"
            body = "인물 · 국가 · 세력 · 장소 · 용어 · 사건은 오른쪽 아래 「+ 새 문서」"
            action = "첫 장 쓰기"
            onAction = { go(ChapterKey(meta.id, chapter.id)) }
        }
        else -> {
            label = "이어 쓰기 · ${chapter.title}"
            body = blocks.takeLast(if (wide) 2 else 1).joinToString("\n") { b -> blockSnippet(b) { names[it] } }
            action = "이어 쓰기"
            onAction = { go(ChapterKey(meta.id, chapter.id)) }
        }
    }
    val button: @Composable (Modifier) -> Unit = { mod ->
        if (action != null) Button(onClick = onAction, modifier = mod.heightIn(min = 48.dp)) {
            Icon(Icons.Outlined.EditNote, null); Spacer(Modifier.width(8.dp)); Text(action)
        }
    }
    CvCard(modifier) {
        if (wide) {
            // 펼친 화면: 글은 왼쪽, 단추는 오른쪽.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                button(Modifier)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                button(Modifier.fillMaxWidth())
            }
        }
    }
}

// ─────────────────────────── 찾은 결과 ───────────────────────────
@Composable
private fun SearchHitRow(h: ProjectStore.SearchHit, pages: List<WikiPage>, categories: List<Category>, onClick: () -> Unit) {
    val copy = LocalAppCopy.current
    val page = if (h.kind == ProjectStore.SearchHit.Kind.Page) pages.firstOrNull { it.id == h.id } else null
    val catName = page?.let { p -> categories.firstOrNull { it.id == p.kind }?.name } ?: copy.wiki
    val sub = when (h.kind) {
        ProjectStore.SearchHit.Kind.Page -> listOf("${copy.wiki} · $catName", h.snippet).filter { it.isNotBlank() }.joinToString(" · ")
        ProjectStore.SearchHit.Kind.Chapter -> "${copy.manuscript} · 장 제목"
        ProjectStore.SearchHit.Kind.Block -> "${copy.manuscript} · ${h.snippet}"
    }
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Monogram(h.title, if (page != null) monoShapeOf(page.kind) else MonoShape.Chapter)
        Column(Modifier.weight(1f)) {
            Text(h.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ─────────────────────────── 분류 목록 ───────────────────────────
@Composable
private fun CategoryList(
    meta: ProjectMeta,
    pages: List<WikiPage>,
    chapters: List<Chapter>,
    store: ProjectStore,
    readOnly: Boolean,
    columns: Int,
    onSnack: (String) -> Unit,
) {
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val map by store.map.collectAsState()
    var adding by rememberSaveable { mutableStateOf(false) }
    var managing by remember { mutableStateOf<Category?>(null) }
    var removing by remember { mutableStateOf<Category?>(null) }

    val live = pages.filter { !it.archived }
    val liveChapters = chapters.filter { !it.archived }
    val archivedCount = pages.count { it.archived } + chapters.count { it.archived }
    val nodes = map?.canvas?.nodes?.size ?: 0
    val edges = map?.canvas?.edges?.size ?: 0

    // 행 목록: 원고 · 분류마다 · 노드 · 분류 추가. 넓으면 두 칸 격자로 놓는다.
    val rows = buildList<@Composable () -> Unit> {
        add {
            CatRow(
                title = copy.manuscript,
                supporting = if (liveChapters.isEmpty()) "아직 없음" else "장 ${liveChapters.size} · 블록 ${liveChapters.sumOf { it.order.size }}",
                icon = Icons.Outlined.EditNote,
                onClick = { nav.switchTo(ManuscriptKey(meta.id)) },
            )
        }
        meta.categories.forEach { c ->
            val inCat = live.filter { it.kind == c.id }
            add {
                CatRow(
                    title = c.name,
                    supporting = categorySummary(c.id, inCat),
                    icon = CvIcons.category(c.icon),
                    onClick = { nav.go(CategoryKey(meta.id, c.id)) },
                    onLongClick = if (!c.builtin && !readOnly) ({ managing = c }) else null,
                )
            }
        }
        add {
            CatRow(
                title = copy.nodes,
                supporting = if (nodes == 0) copy.say("문서 사이의 관계를 한눈에 봐요", "문서 사이의 관계를 한눈에 엮어 보자.") else "노드 $nodes · 연결 $edges",
                icon = Icons.Outlined.AccountTree,
                onClick = { nav.switchTo(NodesKey(meta.id)) },
            )
        }
        if (!readOnly) add {
            CatRow(
                title = "분류 추가",
                supporting = "종족 · 물건 · 마법처럼 이 세계에 필요한 분류",
                icon = Icons.Outlined.Add,
                chevron = false,
                onClick = { adding = true },
            )
        }
    }

    Column(Modifier.fillMaxWidth()) {
        rows.chunked(columns).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                line.forEach { r -> Box(Modifier.weight(1f)) { r() } }
                repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Box(Modifier.weight(1f)) {
                CatRow(
                    title = "${copy.archive}한 문서",
                    supporting = if (archivedCount == 0) copy.say("없음 · ${copy.archive}한 장 · ${copy.wiki} 문서가 여기 모여요", "없음 · ${copy.archive}한 장 · ${copy.wiki} 문서가 여기 모인다")
                    else "${archivedCount}개 · 장 · ${copy.wiki} 문서",
                    icon = Icons.Outlined.Inventory2,
                    onClick = { nav.go(ArchiveKey(meta.id)) },
                )
            }
            repeat(columns - 1) { Spacer(Modifier.weight(1f)) }
        }
    }

    if (adding) CategoryDialog(
        initial = null,
        canDelete = false,
        onDismiss = { adding = false },
        onSave = { name, icon -> adding = false; store.addCategory(name, icon); onSnack(copy.say("「$name」 분류를 만들었어요", "「$name」 분류를 만들었다.")) },
        onDelete = {},
    )
    managing?.let { c ->
        val used = pages.any { it.kind == c.id }
        CategoryDialog(
            initial = c,
            canDelete = !used,
            onDismiss = { managing = null },
            onSave = { name, icon -> managing = null; store.updateCategory(c.copy(name = name.trim(), icon = icon)) },
            onDelete = { managing = null; removing = c },
        )
    }
    removing?.let { c ->
        ConfirmDialog(
            title = copy.say("「${c.name}」 분류를 삭제할까요?", "「${c.name}」 분류를 지울까?"),
            body = copy.say("비어 있는 분류라 이름과 아이콘만 삭제돼요.", "비어 있는 분류라 이름과 아이콘만 사라진다."),
            confirmLabel = "삭제",
            onConfirm = { if (!store.removeCategory(c.id)) onSnack(copy.say("문서가 있는 분류는 삭제할 수 없어요", "문서가 있는 분류는 지울 수 없다.")) },
            onDismiss = { removing = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CatRow(
    title: String,
    supporting: String,
    icon: ImageVector,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    chevron: Boolean = true,
) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = if (onLongClick != null) "분류 이름 변경 · 삭제" else null,
                )
                .heightIn(min = 60.dp)
                .padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(supporting, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (chevron) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Hairline()
    }
}

// ─────────────────────────── 분류 추가 · 고치기 ───────────────────────────
private val IconNames = mapOf(
    CategoryIcon.Person to "사람", CategoryIcon.Flag to "깃발", CategoryIcon.Shield to "방패", CategoryIcon.Pin to "장소 핀",
    CategoryIcon.Book to "책", CategoryIcon.Generic to "태그", "star" to "별", "event" to "달력", "pets" to "발자국", "diamond" to "보석",
)

@Composable
internal fun CategoryDialog(
    initial: Category?,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, icon: String) -> Unit,
    onDelete: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(initial?.icon ?: CategoryIcon.Generic) }
    val focus = remember { FocusRequester() }
    val copy = LocalAppCopy.current
    CvAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "분류 추가" else "분류 편집") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("이름") }, placeholder = { Text("예: 종족") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onSave(name.trim(), icon) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                Text("아이콘", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                CategoryIcon.All.chunked(5).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { k -> IconChoice(k, selected = icon == k) { icon = k } }
                    }
                }
                if (initial != null && !canDelete) Text(
                    copy.say(
                        "문서가 있는 분류는 삭제할 수 없어요(${copy.archive}한 문서 포함). 문서를 먼저 삭제하면 분류도 삭제할 수 있어요.",
                        "문서가 있는 분류는 지울 수 없다(${copy.archive}한 문서 포함). 문서를 먼저 지우면 분류도 지울 수 있다.",
                    ),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (initial != null && canDelete) TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("분류 삭제", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim(), icon) }, enabled = name.isNotBlank()) { Text(if (initial == null) "만들기" else "저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
    LaunchedEffect(Unit) { if (initial == null) { delay(100); runCatching { focus.requestFocus() } } }
}

@Composable
private fun IconChoice(key: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .size(48.dp)
            .clip(shape)
            .then(if (selected) Modifier.border(BorderStroke(2.dp, cs.primary), shape) else Modifier)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = IconNames[key] ?: key; this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Icon(CvIcons.category(key), null, tint = if (selected) cs.primary else cs.onSurfaceVariant)
    }
}
