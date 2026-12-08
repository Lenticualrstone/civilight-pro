package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvCard
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.EmptyState
import app.civilight.pro.core.designsystem.SaveStatus
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.PortraitEditorSheet
import app.civilight.pro.core.ui.PortraitUse
import app.civilight.pro.core.ui.ProjectNavButton
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.wiki.api.PageKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 넓은 화면 오른쪽 칸(인포박스 · 관계) 최대 너비와 왼쪽 읽기 칸 최대 너비. */
private val SideMax = 320.dp
private val ReadingMax = 680.dp
/** 이 너비부터 두 칸(나무위키 태블릿처럼). 사이드 패널을 뺀, 이 화면이 받은 칸 너비 기준. */
private val TwoPaneMin = 600.dp

@Composable
internal fun PageDetailScreen(key: PageKey) {
    val store = rememberProjectStore(key.projectId)
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val meta by store.meta.collectAsState()
    val allPages by store.pages.collectAsState()
    val loaded by store.loaded.collectAsState()
    val save by store.saveState.collectAsState()
    val categories = meta?.categories ?: Category.Defaults

    val storePage = allPages.firstOrNull { it.id == key.pageId }
    val draft = remember(key.pageId) { PageDraft(store.page(key.pageId), store, scope) }
    LaunchedEffect(storePage) { storePage?.let(draft::adopt) }
    DisposableEffect(draft) { onDispose { draft.finish() } }

    var editing by rememberSaveable(key.pageId) { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var changingKind by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var noteShown by rememberSaveable { mutableStateOf<String?>(null) }
    var editingPortrait by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val readOnly = store.readOnly

    val page = draft.page
    val missing = loaded && storePage == null && !leaving
    val byId = remember(allPages) { allPages.associateBy { it.id } }
    val open: (String) -> Unit = { id -> if (id != key.pageId) { draft.finish(); nav.go(PageKey(key.projectId, id)) } }

    fun setEditing(on: Boolean) {
        val p = draft.page ?: return
        if (on && p.infobox.isEmpty()) draft.edit { it.copy(infobox = defaultInfobox(it, byId)) }
        if (!on) draft.finish()
        editing = on
    }

    fun archive() {
        val p = draft.page ?: return
        editing = false
        draft.edit { it.copy(archived = true) }
        scope.launch {
            val r = snackbar.showSnackbar("「${p.title}」을(를) 보관했습니다", actionLabel = "되돌리기", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) draft.edit { it.copy(archived = false) }
            else if (draft.page?.archived == true && nav.current == key) nav.back()
        }
    }

    Scaffold(
        topBar = {
            CvTopBar(
                title = page?.title?.ifBlank { "제목 없음" } ?: "문서",
                subtitle = page?.let { "위키 · ${categories.nameOf(it.kind)}" },
                navigation = ProjectNavButton(root = false),
                actions = {
                    SaveStatus(save.name)
                    if (page != null && !missing) {
                        if (!readOnly) IconToggleButton(
                            checked = editing,
                            onCheckedChange = { setEditing(it) },
                            colors = IconButtonDefaults.iconToggleButtonColors(checkedContentColor = MaterialTheme.colorScheme.primary),
                        ) { Icon(Icons.Outlined.Edit, if (editing) "편집 끝내기" else "편집") }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "문서 메뉴") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("노드에서 보기") },
                                    leadingIcon = { Icon(Icons.Outlined.Hub, null) },
                                    onClick = { menu = false; draft.finish(); nav.switchTo(NodesKey(key.projectId, focusPageId = key.pageId)) },
                                )
                                if (!readOnly) {
                                    DropdownMenuItem(
                                        text = { Text("프로필 바꾸기") },
                                        leadingIcon = { Icon(Icons.Outlined.AccountCircle, null) },
                                        onClick = { menu = false; editingPortrait = true },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("분류 바꾸기") },
                                        leadingIcon = { Icon(Icons.Outlined.Category, null) },
                                        onClick = { menu = false; changingKind = true },
                                    )
                                    if (page.archived) DropdownMenuItem(
                                        text = { Text("보관 해제") },
                                        leadingIcon = { Icon(Icons.Outlined.Unarchive, null) },
                                        onClick = { menu = false; draft.edit { it.copy(archived = false) } },
                                    ) else DropdownMenuItem(
                                        text = { Text("보관") },
                                        leadingIcon = { Icon(Icons.Outlined.Archive, null) },
                                        onClick = { menu = false; archive() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("지우기", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = { menu = false; confirmDelete = true },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when {
                missing -> {
                    EmptyState(
                        "문서를 찾을 수 없습니다",
                        "지워졌거나 없는 문서입니다. 잠시 뒤 앞 화면으로 돌아갑니다.",
                        action = { TextButton(onClick = { if (nav.current == key) nav.back() }) { Text("돌아가기") } },
                    )
                    LaunchedEffect(Unit) {
                        draft.kill()
                        delay(1500)
                        if (nav.current == key) nav.back()
                    }
                }
                page == null -> Unit // 아직 읽는 중
                else -> PageBody(
                    env = PageEnv(
                        page, allPages, byId, categories, editing && !readOnly, draft, open,
                        store = store, onEditPortrait = if (readOnly) null else ({ editingPortrait = true }),
                    ),
                    incoming = remember(allPages, key.pageId) { incomingRelations(key.pageId, allPages) },
                    readOnly = readOnly,
                    onStartEdit = { setEditing(true) },
                    onUnarchive = { draft.edit { it.copy(archived = false) } },
                    onNote = { noteShown = it },
                )
            }
        }
    }

    if (editingPortrait && !readOnly) page?.let { p ->
        PortraitEditorSheet(
            current = p.portrait,
            fallbackName = p.title,
            store = store,
            use = PortraitUse.Profile,
            defaultIcon = categories.iconOf(p.kind),
            onDismiss = { editingPortrait = false },
            // 초안을 거쳐 저장한다(기다리던 글자 입력과 함께, 덮어쓰지 않게).
            onSave = { portrait -> editingPortrait = false; draft.edit { it.copy(portrait = portrait) } },
        )
    }

    if (changingKind) page?.let { p ->
        CategoryDialog(categories, p.kind, onDismiss = { changingKind = false }, onPick = { kind ->
            changingKind = false
            draft.edit { it.copy(kind = kind) }
        })
    }

    if (confirmDelete) page?.let { p ->
        ConfirmDialog(
            title = "「${p.title}」을(를) 지울까요?",
            body = "지우면 되돌릴 수 없습니다. 다른 문서의 관계와 소속에서도 빠집니다. 목록에서 숨기기만 하려면 「보관」을 쓰세요.",
            confirm = "지우기",
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                leaving = true
                draft.kill()
                if (nav.current == key) nav.back()
                store.deletePage(key.pageId)
            },
        )
    }

    noteShown?.let { id ->
        val body = page?.footnotes?.firstOrNull { it.id == id }?.body.orEmpty()
        AlertDialog(
            onDismissRequest = { noteShown = null },
            title = { Text("각주 $id") },
            text = { Text(body.ifBlank { "아직 내용이 없는 각주입니다." }, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { TextButton(onClick = { noteShown = null }) { Text("닫기") } },
        )
    }
}

/** 본문 배치: 넓으면 두 칸(왼쪽 섹션 · 오른쪽 인포박스와 관계), 좁으면 한 줄(인포박스 먼저). */
@Composable
private fun PageBody(
    env: PageEnv,
    incoming: List<IncomingRelation>,
    readOnly: Boolean,
    onStartEdit: () -> Unit,
    onUnarchive: () -> Unit,
    onNote: (String) -> Unit,
) {
    val p = env.page
    val empty = !env.editing && p.infobox.all { it.value.isBlank() } && p.sections.all { it.body.isBlank() } &&
        p.relations.isEmpty() && p.footnotes.isEmpty() && incoming.isEmpty()

    val top: @Composable () -> Unit = {
        if (p.archived) ArchivedNote(readOnly, onUnarchive)
        PageHeader(env)
    }
    val emptyHint: @Composable () -> Unit = { if (empty) EmptyHint(readOnly, onStartEdit) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= TwoPaneMin) {
            val side = (maxWidth * 0.4f).coerceAtMost(SideMax)
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        Modifier.widthIn(max = ReadingMax).fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        top()
                        emptyHint()
                        Sections(env, onNote)
                        Footnotes(env)
                        Spacer(Modifier.height(48.dp))
                    }
                }
                VerticalDivider(color = Cv.colors.hairline)
                Column(
                    Modifier.width(side).fillMaxHeight().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Infobox(env)
                    Relations(env, incoming)
                    Spacer(Modifier.height(48.dp))
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                top()
                Infobox(env, showHeader = false)
                emptyHint()
                Sections(env, onNote)
                Footnotes(env)
                Relations(env, incoming)
                Spacer(Modifier.height(48.dp))
            }
        }
    }
}

@Composable
private fun ArchivedNote(readOnly: Boolean, onUnarchive: () -> Unit) {
    CvCard(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Archive, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "보관한 문서입니다. 위키 목록에는 보이지 않습니다.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            )
            if (!readOnly) TextButton(onClick = onUnarchive) { Text("보관 해제") }
        }
    }
}

@Composable
private fun EmptyHint(readOnly: Boolean, onStartEdit: () -> Unit) {
    CvCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("아직 내용이 없습니다", style = MaterialTheme.typography.titleMedium)
            Text(
                if (readOnly) "이 프로젝트는 읽기 전용입니다."
                else "위 막대의 연필을 누르면 인포박스 · 섹션 · 각주 · 관계를 채울 수 있습니다. 쓰는 대로 저장됩니다.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!readOnly) FilledTonalButton(onClick = onStartEdit) {
                Icon(Icons.Outlined.Edit, null)
                Spacer(Modifier.width(8.dp))
                Text("편집 시작")
            }
        }
    }
}

