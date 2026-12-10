package app.civilight.pro.feature.home.impl

import app.civilight.pro.core.ui.CvAlertDialog
import app.civilight.pro.core.ui.CvModalBottomSheet
import app.civilight.pro.core.ui.CvDropdownMenu
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.designsystem.EmptyState
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.navigation.Navigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.eulReul
import app.civilight.pro.core.ui.eunNeun
import app.civilight.pro.core.ui.gwaWa
import app.civilight.pro.core.ui.iGa
import app.civilight.pro.core.ui.ro
import app.civilight.pro.core.ui.WidthAware
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.MenuButton
import app.civilight.pro.core.ui.LocalProjectChrome
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.civilight.pro.core.data.importCvlt
import app.civilight.pro.core.data.exportCvlt

/**
 * 프로젝트를 연다: 최근에 연 것으로 표시하고 개요로. [chapterId]가 있으면 개요 위에 그 장을 쌓는다
 * (뒤로 가면 개요에 닿는다).
 */
internal fun openProject(app: AppContainer, nav: Navigator, projectId: String, chapterId: String? = null): OverviewKey {
    app.settings.setLastProject(projectId)
    val store = app.projects.open(projectId)
    // 화면이 바뀌어도 끊기지 않게 앱 범위에서. 0.3 프로젝트면 표지 사진에서 모래시계 색을 한 번 뽑아 둔다.
    app.scope.launch {
        store.awaitLoaded()
        store.markOpened()
        store.meta.value?.let { runCatching { ensureHourglassPhoto(app, it) } }
    }
    val key = OverviewKey(projectId)
    nav.go(key)
    if (chapterId != null) nav.go(ChapterKey(projectId, chapterId))
    return key
}

/** 이어 쓸 장: 마지막 장이 살아 있으면 그것, 아니면 보관하지 않은 첫 장. */
internal fun continueChapter(meta: ProjectMeta?, chapters: List<Chapter>): Chapter? {
    val live = chapters.filter { !it.archived }
    return live.firstOrNull { it.id == meta?.lastChapterId } ?: live.firstOrNull()
}

/**
 * 서재(시안 11 「가 · 표지 책장」, 2026-12-08 확정).
 * - 폰(< 600dp, 또는 높이 < 480dp): 위 줄(글자표 · 파일 열기 · 설정) 고정, 그 아래 「서재」 · 이어 쓰기 카드 · 「진행 중」 머리 · 가로 책장이 위아래로 넘어간다.
 * - 펼친 화면(≥ 600dp 이고 높이 ≥ 480dp, 시안 a_wide2): 왼쪽 기둥(840dp 이상 300dp, 아래 260dp) = 글자표 · 「서재」 · 이어 쓰기(높이를 다 씀),
 *   오른쪽 = 도구 단추 · 「진행 중」 머리 · 표지 격자(Adaptive 112dp: 600dp에서 2열, 840dp에서 3열, 오른쪽만 넘어감).
 * 「보관 N ›」을 누르면 같은 자리에 보관한 프로젝트가 나오고, 머리의 「진행 중 N ›」으로 돌아온다.
 * 프로젝트 메뉴는 표지를 길게 누르면 열린다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryContent() {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val scope = rememberCoroutineScope()
    val allProjects by app.projects.projects.collectAsState()
    val settings by app.settings.settings.collectAsState()
    // 가린 프로젝트는 서재에 나오지 않는다(서재 패널 › 가린 항목에서만).
    val projects = remember(allProjects, settings.hiddenProjects) {
        val hidden = settings.hiddenProjects.toSet()
        allProjects.filter { it.id !in hidden }
    }
    val chrome = LocalProjectChrome.current
    val snackbar = remember { SnackbarHostState() }

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showNew by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ProjectMeta?>(null) }
    var deleting by remember { mutableStateOf<ProjectMeta?>(null) }
    var busy by remember { mutableStateOf(false) }

    // 목록은 뒤에서 디스크를 읽어 채워진다. 그 사이 첫 실행 안내가 번쩍이지 않게 잠깐 기다린다.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(400); settled = true }

    // 즐겨찾기한 것이 책장 맨 앞(시안 12) — 차례는 홈 순서(홈 정리)와 같다.
    val active = favoritesFirst(projects.filter { !it.archived }, settings)
    val archived = projects.filter { it.archived }
    val recent = active.maxByOrNull { it.openedAt }

    val dataContext = androidx.compose.ui.platform.LocalContext.current
    // 파일 열기(.cvlt 가져오기) → 개요로.
    val openLauncher = rememberDocLauncher("library-open") { uri, _ ->
        scope.launch {
            busy = true
            runCatching { app.projects.importCvlt(dataContext, uri) }
                .onSuccess { meta -> app.settings.setLastProject(meta.id); nav.go(OverviewKey(meta.id)) }
                .onFailure {
                    val fail = copy.say("파일을 열지 못했어요", "파일을 열지 못했다")
                    snackbar.showSnackbar(it.message?.let { m -> "$fail: $m" } ?: copy.say("파일을 열지 못했어요", "파일을 열지 못했다."))
                }
            busy = false
        }
    }
    // 파일로 내보내기.
    val exportLauncher = rememberDocLauncher("library-export") { uri, projectId ->
        val id = projectId ?: return@rememberDocLauncher
        scope.launch {
            runCatching { app.projects.exportCvlt(dataContext, id, uri) }
                .onSuccess { snackbar.showSnackbar(copy.say("파일로 내보냈어요", "파일로 내보냈다.")) }
                .onFailure { snackbar.showSnackbar(copy.say("내보내지 못했어요. 다른 곳에 저장해 보세요.", "내보내지 못했다. 다른 곳에 저장해 보자.")) }
        }
    }

    fun archive(meta: ProjectMeta) {
        scope.launch {
            app.projects.setArchived(meta.id, true)
            val r = snackbar.showSnackbar(copy.say("「${meta.title}」${objParticle(meta.title)} ${copy.archive}했어요", "「${meta.title}」${objParticle(meta.title)} ${copy.archive}했다."), actionLabel = "되돌리기", duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) app.projects.setArchived(meta.id, false)
        }
    }

    fun restore(meta: ProjectMeta) {
        scope.launch {
            app.projects.setArchived(meta.id, false)
            snackbar.showSnackbar(copy.say("「${meta.title}」${objParticle(meta.title)} 진행 중으로 옮겼어요", "「${meta.title}」${objParticle(meta.title)} 진행 중으로 옮겼다."))
        }
    }

    // 보관 책장에서 뒤로 = 진행 중 책장으로(앱을 닫지 않게).
    BackHandler(enabled = tab == 1) { tab = 0 }

    val firstRun = settled && projects.isEmpty()
    val onOpenFile = { if (!busy) openLauncher.open("*/*") }
    val onPanel: (() -> Unit)? = chrome?.let { c -> { c.openPanel() } }

    // 지금 보이는 책장(진행 중 또는 보관)과 머리.
    val list = if (tab == 0) active else archived
    val sectionTitle = if (tab == 0) "진행 중" else copy.archive
    val sectionAction = if (tab == 0) "${copy.archive} ${archived.size}" else "진행 중 ${active.size}"
    val toggleTab = { tab = 1 - tab }
    val shelfItem: @Composable (ProjectMeta, Modifier, Dp?) -> Unit = { meta, mod, w ->
        ShelfItem(
            meta = meta,
            writing = !meta.archived && meta.id == recent?.id,
            onOpen = { openProject(app, nav, meta.id) },
            modifier = mod,
            width = w,
        ) { expanded, dismiss ->
            ProjectMenu(
                meta = meta,
                expanded = expanded,
                onDismiss = dismiss,
                onFavorite = { scope.launch { if (!app.projects.setFavorite(meta.id, !meta.favorite)) snackbar.showSnackbar(copy.readOnlyFavorite()) } },
                onRename = { renaming = meta },
                onExport = { exportLauncher.create(ProjectRepository.FILE_MIME, "${safeFileName(meta.title)}.${ProjectRepository.FILE_EXTENSION}", meta.id) },
                onArchive = { archive(meta) },
                onRestore = { restore(meta) },
                onDelete = { deleting = meta },
            )
        }
    }
    val emptyShelf: @Composable () -> Unit = {
        val newLabel = "「새 ${copy.project}」".ro()
        val archiveLabel = "「${copy.archive}」"
        if (tab == 0) EmptyState(
            copy.say("진행 중인 ${copy.project.iGa()} 없어요", "열어 둔 ${copy.project.iGa()} 없네."),
            copy.say(
                "오른쪽 아래 $newLabel 시작하거나, ${archiveLabel}에서 되돌려요.",
                "오른쪽 아래 $newLabel 시작하거나, ${archiveLabel}에서 다시 꺼내 보자.",
            ),
        ) else EmptyState(
            copy.say("${copy.archive}한 ${copy.project.iGa()} 없어요", "${copy.archive}한 ${copy.project.iGa()} 없군."),
            copy.say(
                "다 쓴 ${copy.project.eunNeun()} 표지를 길게 눌러 ${archiveLabel.ro()} 옮겨 둬요. 삭제하지 않고 치워 두는 곳이에요.",
                "다 쓴 ${copy.project.eunNeun()} 표지를 길게 눌러 ${archiveLabel.ro()} 옮겨 두자. 삭제가 아니라 치워 두는 곳이다.",
            ),
        )
    }
    val openRecent: (String?) -> Unit = { chapterId -> recent?.let { openProject(app, nav, it.id, chapterId) } }

    Scaffold(
        floatingActionButton = {
            if (projects.isNotEmpty()) InkFab("새 ${copy.project}", { showNew = true }, Modifier.navigationBarsPadding())
        },
        snackbarHost = { CvSnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        WidthAware(
            Modifier
                .padding(inner)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) { wideWidth ->
            // 가로로 눕힌 폰처럼 넓어도 낮으면 기둥이 들어가지 않으므로 폰 배치.
            val wide = wideWidth && maxHeight >= 480.dp
            val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp

            if (!wide || firstRun || projects.isEmpty()) {
                Column(Modifier.fillMaxSize()) {
                    // 위 줄은 늘 보인다(첫 실행 · 읽는 중에도 파일 열기 · 설정).
                    // 위 줄: ☰(서재 패널) · 글자표 · 파일 열기. 설정은 패널로 옮겼다(시안 13).
                    Row(
                        Modifier.fillMaxWidth().padding(start = if (onPanel != null) 4.dp else 20.dp, end = 4.dp, top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onPanel != null) MenuButton(onPanel)
                        Wordmark(Modifier.weight(1f).padding(start = if (onPanel != null) 4.dp else 0.dp))
                        LibraryTools(onOpenFile)
                    }
                    if (firstRun) {
                        FirstRun(
                            busy = busy,
                            onNew = { showNew = true },
                            onSample = {
                                if (!busy) scope.launch {
                                    busy = true
                                    runCatching { createSampleWorld(app) }
                                        .onSuccess { openProject(app, nav, it.id) }
                                        .onFailure { snackbar.showSnackbar(copy.say("예시 세계를 만들지 못했어요", "예시 세계를 만들지 못했다.")) }
                                    busy = false
                                }
                            },
                        )
                        return@Column
                    }
                    // 아직 목록을 읽는 중: 빈 안내가 번쩍이지 않게 머리만.
                    if (projects.isEmpty()) return@Column
                    val maxW = Modifier.widthIn(max = 640.dp).fillMaxWidth()
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottom),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        item(key = "title") {
                            LibraryTitle(active.size, archived.size, maxW.padding(start = 20.dp, end = 20.dp, bottom = 12.dp))
                        }
                        if (recent != null) item(key = "continue") {
                            ContinueHero(recent, pillar = false, modifier = maxW.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), onOpen = openRecent)
                        }
                        item(key = "section") {
                            ShelfSectionHead(sectionTitle, sectionAction, toggleTab, maxW.padding(start = 16.dp, end = 8.dp))
                        }
                        item(key = "shelf-$tab") {
                            // 폰 선반은 위 이어 쓰기 카드의 작품을 빼고 보여 준다(시안 11 「가」). 그 하나뿐이면 그대로 둔다.
                            val shelf = if (tab == 0 && recent != null && list.size > 1) list.filter { it.id != recent.id } else list
                            if (shelf.isEmpty()) emptyShelf()
                            else LazyRow(
                                maxW,
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(shelf, key = { it.id }) { meta -> shelfItem(meta, Modifier, 104.dp) }
                            }
                        }
                    }
                }
            } else {
                // 펼친 화면: 왼쪽 기둥 + 오른쪽 책장. 오른쪽만 넘어간다.
                val pillarW = if (maxWidth >= 840.dp) 300.dp else 260.dp
                val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                Row(Modifier.fillMaxSize().padding(start = 28.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(
                        Modifier.width(pillarW).fillMaxHeight().padding(top = 20.dp, bottom = navBottom + 24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (onPanel != null) Box(Modifier.padding(end = 4.dp)) { MenuButton(onPanel) }
                                Wordmark()
                            }
                            LibraryTitle(active.size, archived.size)
                        }
                        if (recent != null) ContinueHero(recent, pillar = true, modifier = Modifier.weight(1f).fillMaxWidth(), onOpen = openRecent)
                        else EmptyHero(Modifier.weight(1f).fillMaxWidth())
                    }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 4.dp), horizontalArrangement = Arrangement.End) {
                            LibraryTools(onOpenFile)
                        }
                        ShelfSectionHead(sectionTitle, sectionAction, toggleTab, Modifier.padding(end = 20.dp))
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 112.dp),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 10.dp, end = 28.dp, bottom = bottom),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            if (list.isEmpty()) item(key = "empty-$tab", span = { GridItemSpan(maxLineSpan) }) { emptyShelf() }
                            items(list, key = { it.id }) { meta -> shelfItem(meta, Modifier, null) }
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
                    .onFailure { snackbar.showSnackbar(copy.say("${copy.project.eulReul()} 만들지 못했어요", "${copy.project.eulReul()} 만들지 못했다.")) }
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
            title = copy.say("「${meta.title}」${objParticle(meta.title)} 삭제할까요?", "「${meta.title}」${objParticle(meta.title)} 완전히 지울까?"),
            body = copy.say(
                "${copy.project} 안의 ${copy.manuscript.gwaWa()} ${copy.wiki} 문서가 모두 영구 삭제돼요. 되돌릴 수 없어요.\n남겨 두려면 먼저 표지를 길게 눌러 「파일로 내보내기」로 저장하세요.",
                "안의 ${copy.manuscript.gwaWa()} ${copy.wiki} 문서가 모두 사라지고, 다시 되돌릴 수 없다.\n남겨 두려면 먼저 표지를 길게 눌러 「파일로 내보내기」로 저장해 두자.",
            ),
            confirmLabel = "영구 삭제",
            onConfirm = {
                scope.launch {
                    if (app.settings.settings.value.lastProjectId == meta.id) app.settings.setLastProject(null)
                    runCatching { app.projects.delete(meta.id) }
                        .onSuccess { snackbar.showSnackbar(copy.say("삭제했어요", "지웠다.")) }
                        .onFailure { snackbar.showSnackbar(copy.say("삭제하지 못했어요", "지우지 못했다.")) }
                }
            },
            onDismiss = { deleting = null },
        )
    }
}

// ─────────────────────────── 처음 연 서재 ───────────────────────────
@Composable
private fun FirstRun(busy: Boolean, onNew: () -> Unit, onSample: () -> Unit) {
    val copy = LocalAppCopy.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState(
            title = copy.say("첫 세계를 만들어 보세요", "첫 세계를 만들어 보자."),
            body = copy.say(
                "${copy.project} 하나에 ${copy.manuscript}(장) · 인물 · 국가 · 세력 · 장소 · 용어 · 사건 문서가 함께 들어가요.\n" +
                    "처음이라면 예시 세계 「유리등 항로」를 만들어 둘러봐도 좋아요. 다른 기기에서 내보낸 파일은 위의 「파일 열기」로 가져와요.",
                "${copy.project} 하나에 ${copy.manuscript}(장) · 인물 · 국가 · 세력 · 장소 · 용어 · 사건 문서가 함께 들어간다.\n" +
                    "처음이라면 예시 세계 「유리등 항로」를 만들어 둘러보자. 다른 기기에서 내보낸 파일은 위의 「파일 열기」로 가져온다.",
            ),
            modifier = Modifier.widthIn(max = 520.dp),
            action = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onNew, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("새 ${copy.project}") }
                    OutlinedButton(onClick = onSample, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (busy) "만드는 중…" else "예시 세계 만들기")
                    }
                }
            },
        )
    }
}


// ─────────────────────────── 프로젝트 메뉴(표지를 길게 누르면) ───────────────────────────
/** 진행 중: 즐겨찾기 / 이름 · 소개 / 내보내기 / 보관. 보관한 것: 이름 · 소개 / 내보내기 / 되돌리기 / 지우기. 표지 아래 ⋮ 또는 길게 누르면. */
@Composable
private fun ProjectMenu(
    meta: ProjectMeta,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onFavorite: () -> Unit,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val copy = LocalAppCopy.current
    CvDropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (!meta.archived) DropdownMenuItem(
            text = { Text(if (meta.favorite) copy.favoriteRemove else copy.favoriteAdd) },
            leadingIcon = {
                if (meta.favorite) Icon(Icons.Filled.Star, null, tint = Cv.colors.mark)
                else Icon(Icons.Outlined.StarOutline, null, tint = Cv.colors.mark)
            },
            onClick = { onDismiss(); onFavorite() },
        )
        DropdownMenuItem(text = { Text("이름 · 소개 수정") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { onDismiss(); onRename() })
        DropdownMenuItem(text = { Text("파일로 내보내기") }, leadingIcon = { Icon(Icons.Outlined.IosShare, null) }, onClick = { onDismiss(); onExport() })
        if (!meta.archived) {
            DropdownMenuItem(text = { Text(copy.archive) }, leadingIcon = { Icon(Icons.Outlined.Archive, null) }, onClick = { onDismiss(); onArchive() })
        } else {
            DropdownMenuItem(text = { Text("되돌리기") }, leadingIcon = { Icon(Icons.Outlined.Unarchive, null) }, onClick = { onDismiss(); onRestore() })
            DropdownMenuItem(
                text = { Text("삭제", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                onClick = { onDismiss(); onDelete() },
            )
        }
    }
}

// ─────────────────────────── 새 프로젝트 시트 ───────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NewProjectSheet(onDismiss: () -> Unit, onCreate: (title: String, logline: String) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by rememberSaveable { mutableStateOf("") }
    var logline by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val submit = { onCreate(title, logline) }
    val copy = LocalAppCopy.current
    CvModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, contentWindowInsets = { WindowInsets(0) }) {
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
            Text("새 ${copy.project}", style = MaterialTheme.typography.titleLarge)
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
internal fun RenameProjectDialog(meta: ProjectMeta, onDismiss: () -> Unit, onSave: (title: String, logline: String) -> Unit) {
    var title by rememberSaveable(meta.id) { mutableStateOf(meta.title) }
    var logline by rememberSaveable(meta.id) { mutableStateOf(meta.logline) }
    CvAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("이름 · 소개 수정") },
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
