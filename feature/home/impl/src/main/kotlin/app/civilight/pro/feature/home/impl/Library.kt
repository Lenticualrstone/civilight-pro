package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.designsystem.CvCard
import app.civilight.pro.core.designsystem.CvFab
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.EmptyState
import app.civilight.pro.core.designsystem.Hairline
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.navigation.Navigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.WidthAware
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.settings.api.SettingsKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * 프로젝트를 연다: 최근에 연 것으로 표시하고 개요로. [chapterId]가 있으면 개요 위에 그 장을 쌓는다
 * (뒤로 가면 개요에 닿는다).
 */
internal fun openProject(app: AppContainer, nav: Navigator, projectId: String, chapterId: String? = null) {
    app.settings.setLastProject(projectId)
    val store = app.projects.open(projectId)
    // 화면이 바뀌어도 끊기지 않게 앱 범위에서.
    app.scope.launch { store.awaitLoaded(); store.markOpened() }
    nav.go(OverviewKey(projectId))
    if (chapterId != null) nav.go(ChapterKey(projectId, chapterId))
}

/** 이어 쓸 장: 마지막 장이 살아 있으면 그것, 아니면 보관하지 않은 첫 장. */
internal fun continueChapter(meta: ProjectMeta?, chapters: List<Chapter>): Chapter? {
    val live = chapters.filter { !it.archived }
    return live.firstOrNull { it.id == meta?.lastChapterId } ?: live.firstOrNull()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryContent() {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val projects by app.projects.projects.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showNew by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ProjectMeta?>(null) }
    var deleting by remember { mutableStateOf<ProjectMeta?>(null) }
    var busy by remember { mutableStateOf(false) }

    // 목록은 뒤에서 디스크를 읽어 채워진다. 그 사이 첫 실행 안내가 번쩍이지 않게 잠깐 기다린다.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(400); settled = true }

    val active = projects.filter { !it.archived }
    val archived = projects.filter { it.archived }
    val recent = active.maxByOrNull { it.openedAt }

    // 파일 열기(.cvlt 가져오기) → 개요로.
    val openLauncher = rememberDocLauncher("library-open") { uri, _ ->
        scope.launch {
            busy = true
            runCatching { app.projects.importCvlt(uri) }
                .onSuccess { meta -> app.settings.setLastProject(meta.id); nav.go(OverviewKey(meta.id)) }
                .onFailure { snackbar.showSnackbar(it.message?.let { m -> "파일을 열지 못했어요: $m" } ?: "파일을 열지 못했어요") }
            busy = false
        }
    }
    // 파일로 내보내기.
    val exportLauncher = rememberDocLauncher("library-export") { uri, projectId ->
        val id = projectId ?: return@rememberDocLauncher
        scope.launch {
            runCatching { app.projects.exportCvlt(id, uri) }
                .onSuccess { snackbar.showSnackbar("파일로 내보냈어요") }
                .onFailure { snackbar.showSnackbar("내보내지 못했어요. 다른 곳에 저장해 보세요.") }
        }
    }

    fun archive(meta: ProjectMeta) {
        scope.launch {
            app.projects.setArchived(meta.id, true)
            val r = snackbar.showSnackbar("「${meta.title}」${objParticle(meta.title)} 보관했어요", actionLabel = "되돌리기", duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) app.projects.setArchived(meta.id, false)
        }
    }

    fun restore(meta: ProjectMeta) {
        scope.launch {
            app.projects.setArchived(meta.id, false)
            snackbar.showSnackbar("「${meta.title}」${objParticle(meta.title)} 진행 중으로 옮겼어요")
        }
    }

    val firstRun = settled && projects.isEmpty()

    Scaffold(
        topBar = {
            CvTopBar(
                title = "서재",
                actions = {
                    IconButton(onClick = { if (!busy) openLauncher.open("*/*") }) { Icon(Icons.Outlined.FileOpen, contentDescription = "파일 열기") }
                    IconButton(onClick = { nav.go(SettingsKey) }) { Icon(Icons.Outlined.Settings, contentDescription = "설정") }
                },
            )
        },
        floatingActionButton = {
            if (projects.isNotEmpty()) CvFab(onClick = { showNew = true }, label = "새 프로젝트", extended = true, modifier = Modifier.navigationBarsPadding())
        },
        snackbarHost = { CvSnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        WidthAware(
            Modifier
                .padding(inner)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) { wide ->
            if (firstRun) {
                FirstRun(
                    busy = busy,
                    onNew = { showNew = true },
                    onSample = {
                        if (!busy) scope.launch {
                            busy = true
                            runCatching { createSampleWorld(app) }
                                .onSuccess { openProject(app, nav, it.id) }
                                .onFailure { snackbar.showSnackbar("예시 세계를 만들지 못했어요") }
                            busy = false
                        }
                    },
                )
                return@WidthAware
            }
            // 아직 목록을 읽는 중: 빈 탭 안내가 번쩍이지 않게 아무것도 그리지 않는다.
            if (projects.isEmpty()) return@WidthAware
            val list = if (tab == 0) active else archived
            val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottom),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                val maxW = Modifier.widthIn(max = 1040.dp).fillMaxWidth()
                if (recent != null) item(key = "continue") {
                    ContinueCard(recent, wide, maxW.padding(bottom = 16.dp)) { chapterId ->
                        openProject(app, nav, recent.id, chapterId)
                    }
                }
                item(key = "tabs") {
                    SingleChoiceSegmentedButtonRow(maxW.padding(bottom = 8.dp)) {
                        listOf("진행 중 ${active.size}", "보관 ${archived.size}").forEachIndexed { i, label ->
                            SegmentedButton(
                                selected = tab == i,
                                onClick = { tab = i },
                                shape = SegmentedButtonDefaults.itemShape(i, 2),
                                icon = {},
                            ) { Text(label) }
                        }
                    }
                }
                if (list.isEmpty()) item(key = "empty-$tab") {
                    if (tab == 0) EmptyState(
                        "진행 중인 프로젝트가 없어요",
                        "오른쪽 아래 「새 프로젝트」로 시작하거나, 보관 탭에서 프로젝트를 되돌리세요.",
                    ) else EmptyState(
                        "보관한 프로젝트가 없어요",
                        "다 쓴 프로젝트는 ⋮ 메뉴의 「보관」으로 이곳에 옮겨 둡니다. 지우지 않고 숨겨 두는 곳이에요.",
                    )
                }
                val menu: @Composable (ProjectMeta) -> Unit = { meta ->
                    ProjectMenu(
                        meta = meta,
                        archivedTab = tab == 1,
                        onRename = { renaming = meta },
                        onExport = { exportLauncher.create(ProjectRepository.FILE_MIME, "${safeFileName(meta.title)}.${ProjectRepository.FILE_EXTENSION}", meta.id) },
                        onArchive = { archive(meta) },
                        onRestore = { restore(meta) },
                        onDelete = { deleting = meta },
                    )
                }
                if (wide) {
                    items(list.chunked(2), key = { row -> row.first().id }) { row ->
                        Row(maxW, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            row.forEach { meta ->
                                Column(Modifier.weight(1f)) {
                                    ProjectRow(meta, onOpen = { openProject(app, nav, meta.id) }, menu = { menu(meta) })
                                    Hairline()
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    items(list, key = { it.id }) { meta ->
                        Column(maxW) {
                            ProjectRow(meta, onOpen = { openProject(app, nav, meta.id) }, menu = { menu(meta) })
                            Hairline()
                        }
                    }
                }
            }
        }
    }

    if (showNew) NewProjectSheet(
        onDismiss = { showNew = false },
        onCreate = { title, logline ->
            showNew = false
            scope.launch {
                runCatching { app.projects.create(title, logline) }
                    .onSuccess { meta -> app.settings.setLastProject(meta.id); nav.go(OverviewKey(meta.id)) }
                    .onFailure { snackbar.showSnackbar("프로젝트를 만들지 못했어요") }
            }
        },
    )

    renaming?.let { meta ->
        RenameProjectDialog(
            meta = meta,
            onDismiss = { renaming = null },
            onSave = { title, logline ->
                renaming = null
                scope.launch { app.projects.rename(meta.id, title, logline) }
            },
        )
    }

    deleting?.let { meta ->
        ConfirmDialog(
            title = "「${meta.title}」${objParticle(meta.title)} 지울까요?",
            body = "프로젝트 안의 원고와 위키 문서가 모두 영구히 지워집니다. 되돌릴 수 없어요.\n남겨 두려면 먼저 ⋮ 메뉴의 「파일로 내보내기」로 저장하세요.",
            confirmLabel = "영구히 지우기",
            onConfirm = {
                scope.launch {
                    if (app.settings.settings.value.lastProjectId == meta.id) app.settings.setLastProject(null)
                    runCatching { app.projects.delete(meta.id) }
                        .onSuccess { snackbar.showSnackbar("지웠어요") }
                        .onFailure { snackbar.showSnackbar("지우지 못했어요") }
                }
            },
            onDismiss = { deleting = null },
        )
    }
}

// ─────────────────────────── 처음 연 서재 ───────────────────────────
@Composable
private fun FirstRun(busy: Boolean, onNew: () -> Unit, onSample: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState(
            title = "첫 세계를 만들어 보세요",
            body = "프로젝트 하나에 원고(장)와 인물 · 국가 · 세력 · 장소 · 용어 문서가 함께 들어갑니다.\n" +
                "처음이라면 예시 세계 「유리등 항로」를 만들어 둘러봐도 좋아요. 다른 기기에서 내보낸 파일은 위의 「파일 열기」로 가져옵니다.",
            modifier = Modifier.widthIn(max = 520.dp),
            action = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onNew, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("새 프로젝트") }
                    OutlinedButton(onClick = onSample, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (busy) "만드는 중…" else "예시 세계 만들기")
                    }
                }
            },
        )
    }
}

// ─────────────────────────── 이어 쓰기 카드 ───────────────────────────
@Composable
private fun ContinueCard(meta: ProjectMeta, wide: Boolean, modifier: Modifier, onOpen: (chapterId: String?) -> Unit) {
    val app = LocalAppContainer.current
    val store = remember(meta.id) { app.projects.open(meta.id) }
    val storeMeta by store.meta.collectAsState()
    val chapters by store.chapters.collectAsState()
    val pages by store.pages.collectAsState()
    val chapter = continueChapter(storeMeta ?: meta, chapters)
    val blocksFlow: StateFlow<List<Block>> = remember(store, chapter?.id) {
        chapter?.let { store.blocks(it.id) } ?: MutableStateFlow(emptyList())
    }
    val blocks by blocksFlow.collectAsState()
    val names = remember(pages) { pages.associate { it.id to it.title } }
    val lines = blocks.takeLast(2).map { blockSnippet(it) { id -> names[id] } }

    val loaded by store.loaded.collectAsState()

    // 다 읽기 전에는 「장이 없어요」라고 잘못 말하지 않게 비워 둔다.
    val label = "이어 쓰기 · ${meta.title}"
    val heading = when {
        !loaded -> " "
        else -> chapter?.title ?: "장이 없어요"
    }
    val body = when {
        !loaded -> " "
        chapter == null -> "개요에서 새 장을 만드세요."
        lines.isEmpty() -> "아직 비어 있어요. 첫 블록을 써 보세요."
        else -> lines.joinToString("\n")
    }
    // 읽는 중에 누르면 개요만 연다(장 id를 아직 모름).
    val go = { onOpen(if (loaded) chapter?.id else meta.lastChapterId) }

    CvCard(modifier, onClick = go) {
        if (wide) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ContinueText(label, heading, body, maxLines = 3)
                }
                Button(onClick = go, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Outlined.EditNote, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (chapter == null) "개요 열기" else "이어 쓰기")
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ContinueText(label, heading, body, maxLines = 4)
                Spacer(Modifier.height(4.dp))
                Button(onClick = go, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Icon(Icons.Outlined.EditNote, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (chapter == null) "개요 열기" else "이어 쓰기")
                }
            }
        }
    }
}

@Composable
private fun ContinueText(label: String, heading: String, body: String, maxLines: Int) {
    Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(heading, style = MaterialTheme.typography.titleLarge.copy(fontFamily = SerifFamily), maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

// ─────────────────────────── 프로젝트 행 ───────────────────────────
@Composable
private fun ProjectRow(meta: ProjectMeta, onOpen: () -> Unit, menu: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "열기", onClick = onOpen)
            .heightIn(min = 72.dp)
            .padding(start = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.AutoStories, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(meta.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (meta.logline.isNotBlank()) Text(
                meta.logline, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(formatWhen(meta.updatedAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        menu()
    }
}

@Composable
private fun ProjectMenu(
    meta: ProjectMeta,
    archivedTab: Boolean,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "「${meta.title}」 메뉴") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("이름 · 소개 바꾸기") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { open = false; onRename() })
            DropdownMenuItem(text = { Text("파일로 내보내기") }, leadingIcon = { Icon(Icons.Outlined.IosShare, null) }, onClick = { open = false; onExport() })
            if (!archivedTab) {
                DropdownMenuItem(text = { Text("보관") }, leadingIcon = { Icon(Icons.Outlined.Archive, null) }, onClick = { open = false; onArchive() })
            } else {
                DropdownMenuItem(text = { Text("되돌리기") }, leadingIcon = { Icon(Icons.Outlined.Unarchive, null) }, onClick = { open = false; onRestore() })
                DropdownMenuItem(
                    text = { Text("지우기", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                    onClick = { open = false; onDelete() },
                )
            }
        }
    }
}

// ─────────────────────────── 새 프로젝트 시트 ───────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewProjectSheet(onDismiss: () -> Unit, onCreate: (title: String, logline: String) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by rememberSaveable { mutableStateOf("") }
    var logline by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val submit = { onCreate(title, logline) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, contentWindowInsets = { WindowInsets(0) }) {
        // 시트는 자기 창에 그려지므로 포커스 · 글쇠판도 시트 안에서.
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(Unit) {
            delay(120)
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("새 프로젝트", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                label = { Text("제목") }, placeholder = { Text("예: 유리등 항로") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            OutlinedTextField(
                value = logline, onValueChange = { logline = it },
                label = { Text("한 줄 소개 (나중에 써도 돼요)") }, placeholder = { Text("이 이야기는…") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("취소") }
                Button(onClick = submit, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("만들기") }
            }
        }
    }
}

// ─────────────────────────── 이름 · 소개 바꾸기 ───────────────────────────
@Composable
private fun RenameProjectDialog(meta: ProjectMeta, onDismiss: () -> Unit, onSave: (title: String, logline: String) -> Unit) {
    var title by rememberSaveable(meta.id) { mutableStateOf(meta.title) }
    var logline by rememberSaveable(meta.id) { mutableStateOf(meta.logline) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("이름 · 소개 바꾸기") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("제목") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(logline, { logline = it }, label = { Text("한 줄 소개") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title, logline) }, enabled = title.isNotBlank()) { Text("저장") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
