package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.ui.rememberFx
import app.civilight.pro.core.ui.CvAlertDialog
import app.civilight.pro.core.ui.CvModalBottomSheet
import app.civilight.pro.core.ui.CvDropdownMenu
import app.civilight.pro.core.ui.affiliationAllowed
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvCard
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.EmptyState
import app.civilight.pro.core.designsystem.SaveStatus
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.ImageCropDialog
import app.civilight.pro.core.ui.PortraitEditorSheet
import app.civilight.pro.core.ui.PortraitUse
import app.civilight.pro.core.ui.ProjectNavButton
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.eulReul
import app.civilight.pro.core.ui.eunNeun
import app.civilight.pro.core.ui.ro
import app.civilight.pro.core.ui.SendNoteSheet
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.home.api.ProjectSettingsKey
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.core.data.ProjectRepository
import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 넓은 화면 오른쪽 칸(인포박스 · 관계) 최대 너비와 왼쪽 읽기 칸 최대 너비. */
private val SideMax = 320.dp
private val ReadingMax = 680.dp
/** 이 너비부터 두 칸(나무위키 태블릿처럼). 사이드 패널을 뺀, 이 화면이 받은 칸 너비 기준. */
private val TwoPaneMin = 600.dp
/** 블록 넣기 판의 기본 높이(글쇠판 높이를 아직 모를 때). */
private val SheetFallback = 280.dp

/** 사진 자르기 요청: 새 이미지 블록 · 사진 바꾸기 · 다시 자르기. */
private sealed interface CropReq {
    data class Insert(val after: String?) : CropReq
    data class Replace(val blockId: String) : CropReq
    data class Recrop(val blockId: String) : CropReq
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun PageDetailScreen(key: PageKey) = PageEditor(key.projectId, key.pageId, self = key, note = false)

/** 조사 노트의 메모(시안 17): 같은 편집기, 메모 모드. */
@Composable
internal fun NoteDetailScreen(key: NoteKey) = PageEditor(ProjectRepository.NOTES_ID, key.noteId, self = key, note = true, focusEnd = key.focusEnd)

/**
 * 위키 문서 · 메모 편집기 하나. [note]면 메모 모드:
 * 머리 · 인포박스 · 소속 · 관계 · 자물쇠 · 즐겨찾기 · 분류 · 보관이 없고, 첫 줄이 제목, 한 칸 본문.
 * 위 막대에는 고정(핀)과 ⋮(프로젝트로 보내기 · 지우기)만. 빈 메모는 떠날 때 버린다.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun PageEditor(projectId: String, pageId: String, self: NavKey, note: Boolean, focusEnd: Boolean = false) {
    val store = rememberProjectStore(projectId)
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val meta by store.meta.collectAsState()
    val allPages by store.pages.collectAsState()
    val loaded by store.loaded.collectAsState()
    val save by store.saveState.collectAsState()
    val map by store.map.collectAsState()
    val categories = meta?.categories ?: Category.Defaults

    val storePage = allPages.firstOrNull { it.id == pageId }
    val draft = remember(pageId) { PageDraft(store.page(pageId), store, scope) }
    LaunchedEffect(storePage) { storePage?.let(draft::adopt) }

    val editor = remember(pageId) { EditorState() }
    var leaving by remember { mutableStateOf(false) }
    DisposableEffect(draft) {
        onDispose {
            draft.finish()
            // 아무것도 적지 않은 메모는 떠날 때 버린다(「메모 적기」만 누르고 나온 경우).
            if (note && !leaving && store.isBlankNote(pageId)) { draft.kill(); store.deletePage(pageId) }
        }
    }
    var menu by remember { mutableStateOf(false) }
    var changingKind by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var sending by rememberSaveable { mutableStateOf(false) }
    var noteShown by rememberSaveable { mutableStateOf<String?>(null) }
    var editingPortrait by rememberSaveable { mutableStateOf(false) }
    var headSheet by rememberSaveable { mutableStateOf(false) }
    val fx = rememberFx()
    var solving by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf<CropReq?>(null) }
    var deleteBlock by rememberSaveable { mutableStateOf<String?>(null) }
    var scopeFor by rememberSaveable { mutableStateOf<String?>(null) }
    var enlarge by rememberSaveable { mutableStateOf<String?>(null) }
    // 시안지 색 고르기(연 때의 색은 한 번만 잡는다) · 움직이는 동안의 미리보기.
    var swatchPick by remember { mutableStateOf<SwatchPick?>(null) }
    var swatchPreview by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var revealed by remember { mutableStateOf(setOf<String>()) }
    val snackbar = remember { SnackbarHostState() }
    val readOnly = store.readOnly
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current

    val page = draft.page
    val missing = loaded && storePage == null && !leaving
    val byId = remember(allPages) { allPages.associateBy { it.id } }
    val open: (String) -> Unit = { id ->
        if (id != pageId) { draft.finish(); nav.go(if (note) NoteKey(id) else PageKey(projectId, id)) }
    }
    // 메모에는 자물쇠가 없다(늘 바로 고침).
    val locked = !note && page?.locked == true
    val canEdit = !readOnly
    // 「메모 적기」 · 공유로 받기: 열자마자 마지막 글 블록 끝에 커서(한 번만).
    var focusedEnd by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(page != null) {
        val p = page ?: return@LaunchedEffect
        if (!focusEnd || focusedEnd || !canEdit) return@LaunchedEffect
        focusedEnd = true
        val last = p.blocks.lastOrNull { it.shownType == PageBlock.Paragraph } ?: return@LaunchedEffect
        editor.focus(last.id, last.text.length)
    }

    // ── 글쇠판 · 막대 ─────────────────────────────────
    // 글쇠판 여백은 이 화면 맨 바깥 한 곳에서만 준다(아래 windowInsetsPadding). adjustPan은 쓰지 않는다.
    val imeVisible = WindowInsets.isImeVisible
    val imeBottom = WindowInsets.ime.getBottom(density)
    val imeTarget = WindowInsets.imeAnimationTarget.getBottom(density)
    val navBottom = WindowInsets.navigationBars.getBottom(density)
    LaunchedEffect(imeBottom, imeTarget) {
        // 다 올라온 글쇠판 높이를 기억해 둔다(블록 넣기 판을 같은 높이로).
        if (imeBottom == imeTarget && imeBottom > navBottom + 80) editor.sheetHeightPx = imeBottom - navBottom
    }
    // 글쇠판 애니메이션이 끝난 뒤 한 번만 커서를 띠 안으로.
    val imeSettled = imeBottom == imeTarget
    LaunchedEffect(imeSettled, imeTarget) { if (imeSettled && imeTarget > 0) editor.handle()?.bringCursor?.invoke() }
    // 글쇠판이 내려가면(뒤로 · 내리기) 떠 있던 후보 · 「열기」도 닫고, 잠긴 문서의 「이 블록 고치기」도 끝낸다.
    LaunchedEffect(imeVisible) {
        if (!imeVisible) {
            if (editor.popup is Popup.Links || editor.popup is Popup.OpenLink || editor.popup is Popup.Change) editor.popup = null
            if (!editor.sheet && editor.popup == null && editor.lockedEdit != null) {
                editor.lockedEdit = null
                editor.activeField = null
                focusManager.clearFocus()
            }
        }
    }
    val chrome = canEdit && page != null && (editor.sheet || (editor.activeField != null && (imeVisible || editor.popup != null)))

    fun hideKeyboard() {
        editor.popup = null
        editor.lockedEdit = null
        editor.activeField = null
        focusManager.clearFocus()
        keyboard?.hide()
    }

    fun openSheet(after: String?) {
        editor.insertAfter = after ?: editor.activeBlockId
        editor.popup = null
        keyboard?.hide()
        editor.sheet = true
    }

    fun openSwatch(id: String, isNew: Boolean = false) {
        val b = draft.page?.blocks?.firstOrNull { it.id == id } ?: return
        editor.popup = null
        keyboard?.hide()
        swatchPick = SwatchPick(id, b.color ?: SwatchFirstColor, isNew)
    }

    fun insertBlock(type: String, nodeScope: String?, target: String?) {
        val anchor = editor.insertAfter ?: editor.activeBlockId
        editor.sheet = false
        editor.insertAfter = null
        if (type == PageBlock.Image) { crop = CropReq.Insert(anchor); return }
        val nb = PageBlock(
            Ids.pageBlock(), type,
            kind = if (type == PageBlock.Callout) PageBlock.Memo else null,
            scope = if (type == PageBlock.Node) nodeScope ?: PageBlock.ScopePage else null,
            target = target,
            color = if (type == PageBlock.Swatch) SwatchFirstColor else null,
        )
        draft.editBlocks { l ->
            val i = anchor?.let { id -> l.indexOfFirst { it.id == id } } ?: -1
            l.toMutableList().apply { add(if (i >= 0) i + 1 else size, nb) }
        }
        // 새 시안지는 색 고르기부터(완료하면 이름 칸에 커서).
        if (type == PageBlock.Swatch) {
            editor.activeField = null
            focusManager.clearFocus()
            if (locked) editor.lockedEdit = nb.id
            openSwatch(nb.id, isNew = true)
            return
        }
        if (type != PageBlock.Node) {
            if (locked) editor.lockedEdit = nb.id
            editor.focus(nb.id, 0)
        }
    }

    fun toggleLock() {
        hideKeyboard()
        draft.edit { it.copy(locked = !it.locked) }
    }

    fun archive() {
        val p = draft.page ?: return
        hideKeyboard()
        draft.edit { it.copy(archived = true) }
        if (p.kind == Category.Event && fx.live) solving = true
        scope.launch {
            val t = "「${p.title}」".eulReul()
            val r = snackbar.showSnackbar(copy.say("$t ${copy.archive}했어요", "$t ${copy.archive}했다."), actionLabel = "되돌리기", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) draft.edit { it.copy(archived = false) }
            else if (draft.page?.archived == true && nav.current == self) nav.back()
        }
    }

    // 대표색: 정하기 · 해제. 스위치가 꺼져 있으면 이 실행에서 처음 한 번만 「설정」 단추(프로젝트 설정으로).
    fun setAccent(id: String?) {
        draft.edit { it.copy(accent = id) }
        if (id == null) return
        val offer = meta?.showAccent != true && AccentHint.offered.add(projectId)
        scope.launch {
            val r = snackbar.showSnackbar(
                copy.say("대표색으로 정했어요", "대표색으로 정했다."),
                actionLabel = if (offer) "설정" else null,
                duration = SnackbarDuration.Short,
            )
            if (r == SnackbarResult.ActionPerformed) { draft.finish(); nav.go(ProjectSettingsKey(projectId)) }
        }
    }

    val onCommand: (BlockCommand) -> Unit = { cmd ->
        when (cmd) {
            is BlockCommand.InsertBelow -> openSheet(cmd.blockId)
            is BlockCommand.ReplacePhoto -> crop = CropReq.Replace(cmd.blockId)
            is BlockCommand.Recrop -> crop = CropReq.Recrop(cmd.blockId)
            is BlockCommand.ChangeScope -> scopeFor = cmd.blockId
            is BlockCommand.Delete -> deleteBlock = cmd.blockId
            is BlockCommand.ChangeColor -> openSwatch(cmd.blockId)
            is BlockCommand.SetAccent -> setAccent(cmd.blockId)
        }
    }

    BackHandler(enabled = editor.sheet || editor.popup != null) {
        if (editor.sheet) editor.sheet = false else editor.popup = null
    }

    Scaffold(
        topBar = {
            if (note) CvTopBar(
                // 메모: 제목은 본문 첫 줄에 있으므로 상단 바에는 쓰지 않는다.
                title = "",
                navigation = ProjectNavButton(root = false),
                actions = {
                    SaveStatus(save.name)
                    if (page != null && !missing) {
                        IconButton(onClick = { draft.edit { it.copy(favorite = !it.favorite) } }) {
                            if (page.favorite) Icon(Icons.Filled.PushPin, "고정 해제", tint = Cv.colors.mark)
                            else Icon(Icons.Outlined.PushPin, "상단 고정")
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "${copy.memo} 메뉴") }
                            CvDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("${copy.project.ro()} 보내기") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Send, null) },
                                    onClick = { menu = false; hideKeyboard(); draft.finish(); sending = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("삭제", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { menu = false; confirmDelete = true },
                                )
                            }
                        }
                    }
                },
            ) else CvTopBar(
                title = page?.title?.ifBlank { "제목 없음" } ?: "문서",
                subtitle = page?.let { "${copy.wiki} · ${categories.nameOf(it.kind)}" },
                navigation = ProjectNavButton(root = false),
                actions = {
                    SaveStatus(save.name)
                    if (page != null && !missing) {
                        if (!readOnly) {
                            // 즐겨찾기: 켜지면 금으로 채운 별.
                            IconButton(onClick = { draft.edit { it.copy(favorite = !it.favorite) } }) {
                                if (page.favorite) Icon(Icons.Filled.Star, copy.favoriteRemove, tint = Cv.colors.mark)
                                else Icon(Icons.Outlined.StarOutline, copy.favoriteAdd)
                            }
                            // 자물쇠: 풀림(기본) = 누르면 바로 고침, 잠김 = 보기 모드.
                            IconButton(onClick = { toggleLock() }) {
                                if (locked) Icon(Icons.Outlined.Lock, "잠김 · 보기 모드 — 누르면 잠금 해제", tint = Cv.colors.accent)
                                else Icon(Icons.Outlined.LockOpen, "잠금 해제됨 · 누르면 잠금(보기 모드)")
                            }
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "문서 메뉴") }
                            CvDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("${copy.nodes}에서 보기") },
                                    leadingIcon = { Icon(Icons.Outlined.Hub, null) },
                                    onClick = { menu = false; draft.finish(); nav.switchTo(NodesKey(projectId, focusPageId = pageId)) },
                                )
                                if (!readOnly) {
                                    DropdownMenuItem(
                                        text = { Text("프로필 변경") },
                                        leadingIcon = { Icon(Icons.Outlined.AccountCircle, null) },
                                        onClick = { menu = false; editingPortrait = true },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("분류 변경") },
                                        leadingIcon = { Icon(Icons.Outlined.Category, null) },
                                        onClick = { menu = false; changingKind = true },
                                    )
                                    if (page.archived) DropdownMenuItem(
                                        text = { Text("${copy.archive} 해제") },
                                        leadingIcon = { Icon(Icons.Outlined.Unarchive, null) },
                                        onClick = { menu = false; draft.edit { it.copy(archived = false) } },
                                    ) else DropdownMenuItem(
                                        text = { Text(copy.archive) },
                                        leadingIcon = { Icon(Icons.Outlined.Archive, null) },
                                        onClick = { menu = false; archive() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("삭제", color = MaterialTheme.colorScheme.error) },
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
        Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .consumeWindowInsets(inner)
                // 글쇠판 · 내비게이션 막대 여백: 이 한 곳에서만.
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom)),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    missing -> {
                        EmptyState(
                            copy.say("문서를 찾을 수 없어요", "문서가 보이지 않는군."),
                            copy.say("삭제됐거나 없는 문서예요. 잠시 뒤 앞 화면으로 돌아가요.", "삭제됐거나 처음부터 없던 문서다. 곧 앞 화면으로 돌아간다."),
                            action = { TextButton(onClick = { if (nav.current == self) nav.back() }) { Text("돌아가기") } },
                        )
                        LaunchedEffect(Unit) {
                            draft.kill()
                            delay(1500)
                            if (nav.current == self) nav.back()
                        }
                    }
                    page == null -> Unit // 아직 읽는 중
                    else -> {
                        val env = PageEnv(
                            page, allPages, byId, categories, false, draft, open,
                            store = store, onEditPortrait = if (readOnly || note) null else ({ editingPortrait = true }),
                            inline = canEdit && !locked,
                            onEditHead = if (canEdit && !locked && !note) ({ hideKeyboard(); headSheet = true }) else null,
                            note = note,
                        )
                        val cs = MaterialTheme.colorScheme
                        val rich = RichCtx(
                            byId = byId, pages = allPages,
                            noteIds = remember(page.footnotes) { page.footnotes.map { it.id }.toSet() },
                            link = Cv.colors.link, linkPress = Cv.colors.linkContainer, muted = cs.onSurfaceVariant,
                            ink = cs.onSurface, spoilerOpen = Cv.colors.subtleContainer,
                        )
                        val all = page.blocks
                        val ctx = BlockCtx(
                            env = env, editor = editor, rich = rich,
                            editable = { b -> canEdit && (!locked || editor.lockedEdit == b.id) },
                            numbers = remember(all) { headingNumbers(all) },
                            revealed = revealed, onReveal = { revealed = revealed + it },
                            onNote = { noteShown = it },
                            onEnlarge = { enlarge = it },
                            onOpenNodes = { draft.finish(); nav.switchTo(NodesKey(projectId, focusPageId = pageId)) },
                            map = map,
                            hasContent = { i -> i >= 0 && headingRange(all, i).let { it.last > it.first } },
                            indexOf = { id -> all.indexOfFirst { it.id == id } },
                            hidden = remember(all, locked, page.kind) { emptyEventSections(page, locked) },
                            hints = remember(all, page.kind) { templateHintsFor(page, store.templateHints(page.kind)) },
                            noteMode = note,
                            swatchPreview = swatchPreview,
                            onSwatchColor = { id -> openSwatch(id) },
                        )
                        if (note) NoteBody(
                            env = env, ctx = ctx, canEdit = canEdit,
                            onOpenSent = { s -> draft.finish(); nav.go(PageKey(s.projectId, s.pageId)) },
                            onCommand = onCommand,
                        ) else PageBody(
                            env = env, ctx = ctx, canEdit = canEdit, locked = locked,
                            incoming = remember(allPages, pageId) { incomingRelations(pageId, allPages) },
                            appearsIn = remember(allPages, pageId) { eventsMentioning(pageId, allPages) },
                            readOnly = readOnly,
                            onUnarchive = { draft.edit { it.copy(archived = false) } },
                            onCommand = onCommand,
                        )
                    }
                }
            }
            if (chrome && page != null) {
                val env = PageEnv(page, allPages, byId, categories, false, draft, open, store, null, inline = !locked, note = note)
                val cs = MaterialTheme.colorScheme
                val rich = RichCtx(byId, allPages, page.footnotes.map { it.id }.toSet(), Cv.colors.link, Cv.colors.linkContainer, cs.onSurfaceVariant, cs.onSurface, Cv.colors.subtleContainer)
                if (!editor.sheet) EditorPopup(editor, env, rich)
                if (editor.sheet) {
                    val h = if (editor.sheetHeightPx > 0) pxToDp(editor.sheetHeightPx) else SheetFallback
                    BlockSheet(
                        height = h.coerceAtLeast(220.dp), env = env,
                        belowCursor = editor.activeField != null && editor.insertAfter == editor.activeBlockId,
                        onClose = { editor.sheet = false; editor.insertAfter = null; editor.handle()?.focus?.invoke() },
                        onPick = { t, s, tg -> insertBlock(t, s, tg) },
                    )
                } else EditorToolbar(editor, env, onBlocks = { openSheet(null) }, onHideKeyboard = { hideKeyboard() })
            }
        }
        // 사건 해결(사건 문서를 보관 · 종결한 순간 한 번): 가운데 띠에 금 리본 + 은 줄기 둘이 맞붙음. 화면 읽기에는 알림 문구만.
        if (solving) CaseSolvedBand(fx, onDone = { solving = false }, modifier = Modifier.align(Alignment.Center))
        }
    }

    // ── 대화상자 · 시트 ─────────────────────────────────
    if (headSheet && !readOnly) page?.let { p ->
        CvModalBottomSheet(onDismissRequest = { headSheet = false; draft.flush() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            val env = PageEnv(p, allPages, byId, categories, true, draft, open, store, onEditPortrait = { editingPortrait = true })
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 16.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text("기본 정보 · 인포박스", style = MaterialTheme.typography.titleMedium)
                PageHeader(env)
                Infobox(env)
            }
        }
    }

    crop?.let { req ->
        val target = when (req) {
            is CropReq.Replace -> page?.blocks?.firstOrNull { it.id == req.blockId }
            is CropReq.Recrop -> page?.blocks?.firstOrNull { it.id == req.blockId }
            is CropReq.Insert -> null
        }
        ImageCropDialog(
            store = store, outW = 1600, outH = 1200,
            recropPath = (req as? CropReq.Recrop)?.let { target?.image },
            onDismiss = { crop = null },
            onSaved = { path ->
                crop = null
                when (req) {
                    is CropReq.Insert -> {
                        val nb = PageBlock(Ids.pageBlock(), PageBlock.Image, image = path)
                        draft.editBlocks { l ->
                            val i = req.after?.let { id -> l.indexOfFirst { it.id == id } } ?: -1
                            l.toMutableList().apply { add(if (i >= 0) i + 1 else size, nb) }
                        }
                        // 자른 뒤 바로 한 줄 캡션.
                        if (locked) editor.lockedEdit = nb.id
                        editor.focus(nb.id, 0)
                    }
                    is CropReq.Replace, is CropReq.Recrop -> {
                        val id = target?.id ?: return@ImageCropDialog
                        val old = target.image
                        draft.editBlock(id) { it.copy(image = path) }
                        if (old != null && old != path) store.deleteImageIfUnused(old)
                    }
                }
            },
        )
    }

    deleteBlock?.let { id ->
        val b = page?.blocks?.firstOrNull { it.id == id }
        if (b == null) { deleteBlock = null; return@let }
        if (b.shownType == PageBlock.Swatch) {
            // 시안지: 이름으로 묻고, 대표색이면 원고 · 노드 표시도 사라진다고 알린다. 지우면 대표색도 풀린다.
            val isAccent = page?.accent == id
            val who = page?.title?.ifBlank { null } ?: "이 문서"
            ConfirmDialog(
                title = if (isAccent) copy.say("대표색 시안지를 삭제할까요?", "대표색 시안지를 지울까?") else copy.say("시안지를 삭제할까요?", "이 시안지를 지울까?"),
                body = "「${swatchName(b)}」\n" + if (isAccent) copy.say(
                    "${who}의 대표색이에요. 삭제하면 ${copy.manuscript} · ${copy.nodes}의 대표색 표시도 사라지고, 되돌릴 수 없어요.",
                    "${who}의 대표색이다. 지우면 ${copy.manuscript} · ${copy.nodes}의 대표색 표시도 사라지고, 되돌릴 수 없다.",
                ) else copy.say("삭제하면 되돌릴 수 없어요.", "한번 지우면 되돌릴 수 없다."),
                confirm = "삭제",
                onDismiss = { deleteBlock = null },
                onConfirm = {
                    deleteBlock = null
                    if (editor.activeBlockId == id) hideKeyboard()
                    draft.edit { p -> p.copy(blocks = p.blocks.filter { it.id != id }, accent = p.accent.takeIf { it != id }) }
                },
            )
            return@let
        }
        val name = blockTypeName(b.shownType, copy)
        val preview = store.plainText(b.text).trim().take(24)
        ConfirmDialog(
            title = copy.say("$name 블록을 삭제할까요?", "이 $name 블록을 지울까?"),
            body = buildString {
                if (preview.isNotEmpty()) append("「$preview${if (b.text.length > 24) "…" else ""}」\n")
                when (b.shownType) {
                    PageBlock.Section, PageBlock.Subsection -> append(copy.say("제목만 삭제되고 아래 글은 앞 섹션에 붙어요. ", "제목만 지워지고 아래 글은 앞 섹션에 붙는다. "))
                    PageBlock.Image -> append(copy.say("다른 곳에서 쓰지 않는 이미지 파일도 함께 삭제돼요. ", "다른 곳에서 쓰지 않는 이미지 파일도 함께 지워진다. "))
                }
                append(copy.say("삭제하면 되돌릴 수 없어요.", "한번 지우면 되돌릴 수 없다."))
            },
            confirm = "삭제",
            onDismiss = { deleteBlock = null },
            onConfirm = {
                deleteBlock = null
                if (editor.activeBlockId == id) hideKeyboard()
                draft.editBlocks { l -> l.filter { it.id != id } }
                if (b.shownType == PageBlock.Image) b.image?.let(store::deleteImageIfUnused)
            },
        )
    }

    scopeFor?.let { id ->
        val b = page?.blocks?.firstOrNull { it.id == id }
        if (b == null) { scopeFor = null; return@let }
        CvAlertDialog(
            onDismissRequest = { scopeFor = null },
            title = { Text("${copy.nodes} 창 범위") },
            text = {
                page?.let { p ->
                    NodeScopePicker(
                        env = PageEnv(p, allPages, byId, categories, false, draft, open, store, null, note = note),
                        current = b.scope,
                        onPick = { s, t -> scopeFor = null; draft.editBlock(id) { it.copy(scope = s, target = t) } },
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { scopeFor = null }) { Text("취소") } },
        )
    }

    enlarge?.let { path -> ImageViewer(path, store) { enlarge = null } }

    swatchPick?.let { req ->
        val p = page
        if (p == null || p.blocks.none { it.id == req.blockId }) { swatchPick = null; swatchPreview = null; return@let }
        SwatchColorHost(
            pick = req, page = p, store = store, note = note,
            onPreview = { c -> swatchPreview = c?.let { req.blockId to it } },
            onCancel = {
                swatchPick = null
                // 넣자마자 취소한 새 시안지(이름 · 메모 없음)는 넣지 않은 것으로.
                if (req.isNew) {
                    val b = draft.page?.blocks?.firstOrNull { it.id == req.blockId }
                    if (b != null && b.title.isNullOrBlank() && b.text.isBlank()) {
                        draft.editBlocks { l -> l.filter { it.id != req.blockId } }
                        if (editor.lockedEdit == req.blockId) editor.lockedEdit = null
                    }
                }
            },
            onDone = { color ->
                swatchPick = null
                draft.editBlock(req.blockId) { it.copy(color = color) }
                if (req.isNew && canEdit) {
                    // 잠긴 문서: 글쇠판을 여닫는 사이 「이 블록 편집」이 끝났을 수 있어 다시 연다.
                    if (locked) editor.lockedEdit = req.blockId
                    editor.focus("${req.blockId}:title", 0)
                }
            },
        )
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
            // 사건 ↔ 다른 분류: 소속(속한 사건 / 국가 · 세력)은 후보가 달라 비우고, 때는 사건일 때만 둔다.
            val toEvent = kind == Category.Event
            draft.edit {
                val sameFamily = (it.kind == Category.Event) == toEvent
                it.copy(
                    kind = kind,
                    affiliation = if (affiliationAllowed(kind) && sameFamily) it.affiliation else null,
                    time = if (toEvent) it.time ?: EventTime() else null,
                    order = if (toEvent) it.order else null,
                    // 대표색은 인물 · 국가 · 세력 문서에만.
                    accent = it.accent.takeIf { kind in Category.AccentKinds },
                )
            }
        })
    }

    if (sending && note) page?.let { p ->
        SendNoteSheet(
            noteId = p.id, noteTitle = p.title,
            onDismiss = { sending = false },
            onSent = { pid, _ ->
                sending = false
                val name = app.projects.projects.value.firstOrNull { it.id == pid }?.title ?: copy.project
                val to = "「$name」".ro()
                val kept = "${copy.notes}의 ${copy.memo.eunNeun()}"
                scope.launch {
                    snackbar.showSnackbar(copy.say("$to 보냈어요. $kept 그대로 남아요.", "$to 넘겼다. $kept 그대로 남는다."), duration = SnackbarDuration.Short)
                }
            },
        )
    }

    if (confirmDelete) page?.let { p ->
        ConfirmDialog(
            title = "「${p.title}」".eulReul().let { t -> copy.say("$t 삭제할까요?", "$t 지울까?") },
            body = if (note) copy.say(
                "삭제하면 되돌릴 수 없어요. ${copy.project.ro()} 보낸 문서는 그대로 남아요.",
                "지우면 되돌릴 수 없다. ${copy.project.ro()} 보낸 문서는 그대로 남는다.",
            ) else "「${copy.archive}」".eulReul().let { a ->
                copy.say(
                    "삭제하면 되돌릴 수 없어요. 다른 문서의 관계와 소속에서도 빠져요. 목록에서 치워 두기만 하려면 $a 쓰세요.",
                    "지우면 되돌릴 수 없다. 다른 문서의 관계와 소속에서도 빠진다. 목록에서 치워 두기만 할 거라면 $a 쓰자.",
                )
            },
            confirm = "삭제",
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                leaving = true
                draft.kill()
                if (nav.current == self) nav.back()
                store.deletePage(pageId)
            },
        )
    }

    noteShown?.let { id ->
        val body = page?.footnotes?.firstOrNull { it.id == id }?.body.orEmpty()
        CvAlertDialog(
            onDismissRequest = { noteShown = null },
            title = { Text("각주 $id") },
            text = { Text(body.ifBlank { copy.say("아직 내용이 없는 각주예요.", "아직 비어 있는 각주다.") }, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { TextButton(onClick = { noteShown = null }) { Text("닫기") } },
        )
    }
}

/**
 * 본문 배치: 넓으면 두 칸(왼쪽 본문 · 오른쪽 인포박스와 관계), 좁으면 한 줄(인포박스 먼저).
 * 글을 쓰는 스크롤은 본문 하나뿐이고, 커서 띠 규칙([CursorBandSpec])을 그 스크롤에 건다.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PageBody(
    env: PageEnv,
    ctx: BlockCtx,
    canEdit: Boolean,
    locked: Boolean,
    incoming: List<IncomingRelation>,
    appearsIn: List<app.civilight.pro.core.model.WikiPage>,
    readOnly: Boolean,
    onUnarchive: () -> Unit,
    onCommand: (BlockCommand) -> Unit,
) {
    val p = env.page
    val lineMargin = with(LocalDensity.current) { 32.dp.toPx() }
    val band = remember(lineMargin) { CursorBandSpec(lineMargin) }

    val top: @Composable () -> Unit = {
        if (p.archived) ArchivedNote(readOnly, onUnarchive)
        PageHeader(env)
    }
    val headChip: @Composable () -> Unit = {
        env.onEditHead?.let { edit ->
            AssistChip(
                onClick = edit,
                label = { Text("기본 정보 · 인포박스") },
                leadingIcon = { Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp)) },
            )
        }
    }
    val blocks: @Composable () -> Unit = { BlockList(ctx, canEdit = canEdit, locked = locked, onCommand = onCommand) }

    CompositionLocalProvider(LocalBringIntoViewSpec provides band) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth >= TwoPaneMin) {
                val side = (maxWidth * 0.4f).coerceAtMost(SideMax)
                Row(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            Modifier.widthIn(max = ReadingMax).fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            top()
                            headChip()
                            blocks()
                            EventChildren(env)
                            Footnotes(env)
                            Spacer(Modifier.height(48.dp))
                        }
                    }
                    VerticalDivider(color = Cv.colors.hairline)
                    Column(
                        Modifier.width(side).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        Box(Modifier.then(env.onEditHead?.let { Modifier.clickable(onClickLabel = "인포박스 편집", onClick = it) } ?: Modifier)) { Infobox(env) }
                        Relations(env, incoming)
                        EventAppearances(env, appearsIn)
                        Spacer(Modifier.height(48.dp))
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    top()
                    Infobox(env, showHeader = false)
                    headChip()
                    blocks()
                    EventChildren(env)
                    Footnotes(env)
                    Relations(env, incoming)
                    EventAppearances(env, appearsIn)
                    Spacer(Modifier.height(48.dp))
                }
            }
        }
    }
}

@Composable
private fun ArchivedNote(readOnly: Boolean, onUnarchive: () -> Unit) {
    val copy = LocalAppCopy.current
    CvCard(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Archive, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                copy.say("${copy.archive}한 문서예요. ${copy.wiki} 목록에는 보이지 않아요.", "${copy.archive}한 문서다. ${copy.wiki} 목록에는 나오지 않는다."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            )
            if (!readOnly) TextButton(onClick = onUnarchive) { Text("${copy.archive} 해제") }
        }
    }
}

/** 「대표색으로 정했어요」의 「설정」 단추를 이 실행에서 이미 보인 프로젝트(처음 한 번만 — 저장하지 않음). */
private object AccentHint {
    val offered: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())
}
