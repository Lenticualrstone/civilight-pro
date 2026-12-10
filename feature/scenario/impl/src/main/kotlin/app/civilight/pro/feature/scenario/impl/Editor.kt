/*
 * 채팅형 에디터.
 * 블록 목록을 아래부터 쌓는 방식(reverseLayout LazyColumn + 보낸 뒤 맨 아래로 스크롤)은
 * Google Jetchat 샘플의 Conversation.kt를 참고해 각색했다.
 *   출처: https://github.com/android/compose-samples/tree/main/Jetchat
 *   라이선스: Apache License 2.0 (https://www.apache.org/licenses/LICENSE-2.0)
 * 바뀐 점: 좌/우로 나누지 않고 모두 같은 방향, 블록 종류 3가지(대사 · 지침 · 장면), 옆으로 밀거나 길게 눌러 수정.
 */
package app.civilight.pro.feature.scenario.impl

import app.civilight.pro.core.ui.rememberFx
import app.civilight.pro.core.effects.liquid.SaveMoment
import app.civilight.pro.core.effects.liquid.rememberSaveMoment
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
import app.civilight.pro.core.ui.CvAlertDialog
import app.civilight.pro.core.ui.CvDropdownMenu
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.VerticalAlignBottom
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.EmptyState
import app.civilight.pro.core.designsystem.SaveStatus
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.ProjectNavButton
import app.civilight.pro.core.ui.eunNeun
import app.civilight.pro.core.ui.ida
import app.civilight.pro.core.ui.ieyo
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.PageKey
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.gestures.scrollBy
import kotlinx.coroutines.launch

/** 왼쪽 장 목록 칸을 둘 만큼 넓은지(화면이 받은 칸 너비 기준). */
private val PaneBreakpoint = 840.dp
private val PaneWidth = 300.dp

@Composable
internal fun ChapterContent(key: ChapterKey) {
    val store = rememberProjectStore(key.projectId)
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= PaneBreakpoint) {
            val chapters by store.chapters.collectAsState()
            val live = remember(chapters) { chapters.filter { !it.archived }.sortedBy { it.index } }
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(PaneWidth).fillMaxHeight()) {
                    CvTopBar(title = copy.manuscript)
                    ChapterList(
                        store = store, chapters = live, selectedId = key.chapterId, menus = false,
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.weight(1f).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                        onOpen = { if (it.id != key.chapterId) nav.replace(ChapterKey(key.projectId, it.id)) },
                    )
                }
                VerticalDivider(color = Cv.colors.hairline)
                Box(Modifier.weight(1f)) { key(key.chapterId) { ChapterEditor(key, store) } }
            }
        } else key(key.chapterId) { ChapterEditor(key, store) }
    }
}

@Composable
private fun ChapterEditor(key: ChapterKey, store: ProjectStore) {
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val cid = key.chapterId
    val loaded by store.loaded.collectAsState()
    val chapters by store.chapters.collectAsState()
    val pages by store.pages.collectAsState()
    val meta by store.meta.collectAsState()
    val save by store.saveState.collectAsState()
    val saveCount by store.saves.collectAsState()
    val blocksFlow = remember(store, cid) { store.blocks(cid) }
    val blocks by blocksFlow.collectAsState()
    val chapter = chapters.firstOrNull { it.id == cid }
    val readOnly = store.readOnly
    // 블록을 디스크에서 다 읽기 전에 쓰면 장을 덮어쓴다. 읽은 뒤에만 보내기 · 수정을 연다.
    val ready = loaded && chapter != null && (blocks.isNotEmpty() || chapter.order.isEmpty())

    val pageById = remember(pages) { pages.associateBy { it.id } }
    val characters = remember(pages) { pages.characters() }
    fun nameOf(id: String?): String? = id?.let { pageById[it]?.title }

    val state = remember(cid) {
        val m = ComposerMemory.get(cid)
        ComposerState(cid, m?.mode ?: BlockType.Dialogue, m?.speaker, m?.draft ?: "", m?.speakerChosen ?: false)
    }

    // 기본 화자: 사용자가 고른 화자 → 마지막 대사의 화자 → 이 장의 최근 화자 → 인물이 하나뿐이면 그 인물.
    LaunchedEffect(ready, characters, chapter?.speakers) {
        if (!ready) return@LaunchedEffect
        val live = { id: String? -> id?.takeIf { pageById[it]?.let { p -> !p.archived && p.kind == Category.Character } == true } }
        val def = live(blocks.lastOrNull { it.type == BlockType.Dialogue }?.speaker)
            ?: chapter?.speakers?.firstNotNullOfOrNull { live(it) }
            ?: characters.singleOrNull()?.id
        state.adoptDefaultSpeaker(def)
    }

    val listState = rememberLazyListState()
    val reversed = remember(blocks) { blocks.asReversed() }
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val reduced = Cv.reducedMotion

    var menuFor by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf<Block?>(null) }
    // 끌어 옮기기: 끄는 블록 id, 손가락이 움직인 거리, 끌기 시작 때 블록 위치(화면 기준), 보이는 블록들의 위치 · 높이.
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    var dragStartTop by remember { mutableFloatStateOf(0f) }
    val tops = remember { mutableStateMapOf<String, Float>() }
    val heights = remember { mutableStateMapOf<String, Int>() }
    var listTop by remember { mutableFloatStateOf(0f) }
    var listHeight by remember { mutableIntStateOf(0) }
    val dropLine = Cv.colors.accent
    val edgePx = with(LocalDensity.current) { 64.dp.toPx() }
    // 끌어서 화면 끝에 가까이 가면 원고가 따라 넘어간다(가까울수록 빠르게).
    LaunchedEffect(dragId) {
        val id = dragId ?: return@LaunchedEffect
        while (dragId == id) {
            withFrameNanos { }
            val h = heights[id] ?: continue
            val center = dragStartTop + dragDy + h / 2f
            val top = listTop + edgePx
            val bottom = listTop + listHeight - edgePx
            // 뒤집힌 목록: 앞으로(+) 넘기면 위쪽(앞 블록)이 보인다.
            val delta = when {
                center < top -> ((top - center) / edgePx).coerceIn(0f, 1f) * 22f
                center > bottom -> -((center - bottom) / edgePx).coerceIn(0f, 1f) * 22f
                else -> 0f
            }
            if (delta != 0f) listState.scrollBy(delta)
        }
    }
    var momentId by remember { mutableStateOf<String?>(null) }
    var momentCount by remember { mutableIntStateOf(0) }
    var scrollTo by remember { mutableStateOf<String?>(null) }
    var speakerMenu by remember { mutableStateOf(false) }
    var newCharacter by remember { mutableStateOf(false) }
    var attach by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var refocus by remember { mutableIntStateOf(0) }
    var focusDone by rememberSaveable(key) { mutableStateOf(false) }

    fun flash(id: String) { momentId = id; momentCount++ }
    fun focusField() { refocus++ }

    // 순간 효과는 한 번만: 끝나면 표시를 지워, 스크롤로 다시 그려져도 또 뜨지 않게.
    LaunchedEffect(momentCount) {
        if (momentCount == 0) return@LaunchedEffect
        kotlinx.coroutines.delay(app.civilight.pro.core.designsystem.CvMotion.Moment + 100L)
        momentId = null
    }

    LaunchedEffect(refocus) {
        if (refocus == 0) return@LaunchedEffect
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }

    // 보낸 블록이 보이도록. 맨 끝에 붙였으면 맨 아래로, 끼워 넣었으면 안 보일 때만.
    LaunchedEffect(reversed) {
        val id = scrollTo ?: return@LaunchedEffect
        val idx = reversed.indexOfFirst { it.id == id }
        if (idx < 0) return@LaunchedEffect
        scrollTo = null
        val visible = listState.layoutInfo.visibleItemsInfo.any { it.key == id }
        if (idx == 0 || !visible) {
            if (reduced) listState.scrollToItem(idx) else listState.animateScrollToItem(idx)
        }
    }

    // 찾기에서 온 블록: 그 블록으로 스크롤하고 한 번 표시.
    LaunchedEffect(ready, key.focusBlockId) {
        val target = key.focusBlockId ?: return@LaunchedEffect
        if (!ready || focusDone) return@LaunchedEffect
        val idx = reversed.indexOfFirst { it.id == target }
        focusDone = true
        if (idx < 0) return@LaunchedEffect
        listState.scrollToItem(idx)
        flash(target)
    }

    // 지운 블록을 가리키는 수정 · 끼워 넣기는 푼다.
    LaunchedEffect(blocks) {
        state.editing?.let { e -> if (blocks.none { it.id == e.id }) state.endEdit() }
        state.insertAfter?.let { a -> if (blocks.none { it.id == a }) state.moveInsertAnchor(null) }
    }

    fun bumpSpeaker(speaker: String) {
        val c = store.chapter(cid) ?: return
        if (c.speakers.firstOrNull() != speaker) store.updateChapter(c.copy(speakers = listOf(speaker) + c.speakers.filter { it != speaker }))
    }

    fun liveSpeaker(id: String?): String? = id?.takeIf { pageById.containsKey(it) }

    fun send() {
        val text = state.input.text.trim()
        if (text.isEmpty() || !ready || readOnly) return
        val speaker = if (state.mode == BlockType.Dialogue) liveSpeaker(state.speaker) else null
        val editing = state.editing
        if (editing != null) {
            val current = store.blocks(cid).value.firstOrNull { it.id == editing.id }
            if (current == null) { state.endEdit(); return }
            store.updateBlock(cid, current.copy(type = state.mode, speaker = speaker, text = text))
            speaker?.let { bumpSpeaker(it) }
            state.endEdit()
            flash(current.id)
        } else {
            val after = state.insertAfter?.takeIf { a -> blocks.any { it.id == a } }
            val b = store.addBlock(cid, state.mode, text, speaker, afterId = after)
            state.clearText()
            if (after != null) state.moveInsertAnchor(b.id)
            scrollTo = b.id
        }
    }

    fun startEdit(b: Block) {
        if (!ready || readOnly) return
        menuFor = null
        state.beginEdit(b)
        focusField()
    }

    fun changeType(b: Block, t: BlockType) {
        val speaker = if (t == BlockType.Dialogue) liveSpeaker(b.speaker) ?: liveSpeaker(state.speaker) else null
        store.updateBlock(cid, b.copy(type = t, speaker = speaker))
        speaker?.let { bumpSpeaker(it) }
        flash(b.id)
    }

    fun move(b: Block, delta: Int) {
        val list = store.blocks(cid).value
        val i = list.indexOfFirst { it.id == b.id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        store.moveBlock(cid, b.id, j)
        flash(b.id)
    }

    /** 끄는 블록 가운데와 가장 가까운 놓을 자리(0..n, 그 블록 앞)와 그 선의 화면 높이. 제자리면 null. */
    fun dropTarget(): Pair<Int, Float>? {
        val id = dragId ?: return null
        val list = blocks
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return null
        val h = heights[id] ?: return null
        val center = dragStartTop + dragDy + h / 2f
        val slots = (0..list.size).mapNotNull { s ->
            val y = if (s < list.size) tops[list[s].id] else list.lastOrNull()?.let { l -> tops[l.id]?.plus(heights[l.id] ?: 0) }
            y?.let { s to it }
        }
        val best = slots.minByOrNull { kotlin.math.abs(it.second - center) } ?: return null
        return if (best.first == i || best.first == i + 1) null else best
    }

    fun endDrag(dragged: Boolean) {
        val id = dragId
        val t = if (dragged) dropTarget() else null
        dragId = null
        dragDy = 0f
        if (id == null || t == null) return
        val i = blocks.indexOfFirst { it.id == id }
        if (i < 0) return
        store.moveBlock(cid, id, if (t.first > i) t.first - 1 else t.first)
        flash(id)
    }

    fun delete(b: Block) {
        val list = store.blocks(cid).value
        val i = list.indexOfFirst { it.id == b.id }
        if (i < 0) return
        val prevId = list.getOrNull(i - 1)?.id
        if (state.editing?.id == b.id) state.endEdit()
        if (state.insertAfter == b.id) state.moveInsertAnchor(prevId)
        store.deleteBlock(cid, b.id)
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            val r = snack.showSnackbar(copy.say("블록을 삭제했어요", "블록을 지웠다."), actionLabel = "되돌리기", duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) {
                val now = store.blocks(cid).value
                val anchor = prevId?.takeIf { p -> now.any { it.id == p } }
                val nb = store.addBlock(cid, b.type, b.text, b.speaker, afterId = anchor)
                if (anchor == null) store.moveBlock(cid, nb.id, 0)
                flash(nb.id)
            }
        }
    }

    val resolveLink = remember(pages, chapters) {
        val byTitle = pages.filter { !it.archived }.associateBy { it.title.trim() }
        val chByTitle = chapters.filter { !it.archived }.associateBy { it.title.trim() }
        val f: (String) -> LinkTarget? = { name ->
            byTitle[name]?.let { LinkTarget.Page(it.id) } ?: chByTitle[name]?.let { LinkTarget.Chapter(it.id) }
        }
        f
    }
    val openLink: (LinkTarget) -> Unit = remember(key.projectId) {
        { t ->
            when (t) {
                is LinkTarget.Page -> nav.go(PageKey(key.projectId, t.id))
                is LinkTarget.Chapter -> nav.go(ChapterKey(key.projectId, t.id))
            }
        }
    }

    val insertLabel = state.insertAfter?.let { a ->
        blocks.firstOrNull { it.id == a }?.let { "「${preview(it, pageById)}」 아래에 삽입 중" }
    }

    // 화자 아바타가 인물 문서의 프로필(사진 · 아이콘)과 대표색(「인물 대표색 보이기」가 켜졌을 때만)을 찾도록 깔아 둔다.
    val showAccent = meta?.showAccent == true
    val speakerPortraits = remember(store, pageById, showAccent) { SpeakerPortraits(store, pageById, showAccent) }
    CompositionLocalProvider(LocalSpeakerPortraits provides speakerPortraits) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val side: Dp = max(16.dp, (maxWidth - ReadingWidth) / 2)
        Scaffold(
            topBar = {
                EditorTopBar(
                    title = chapter?.title ?: "",
                    navigation = ProjectNavButton(root = false),
                    canRename = chapter != null && !readOnly,
                    onRename = { renaming = true },
                    save = save.name,
                    saves = saveCount,
                )
            },
            bottomBar = {
                when {
                    !loaded || chapter == null -> Unit
                    readOnly -> ReadOnlyBar()
                    else -> Composer(
                        state = state,
                        speakerName = nameOf(state.speaker),
                        focusRequester = focus,
                        maxContentWidth = ReadingWidth + 32.dp,
                        ready = ready,
                        onSend = ::send,
                        onSpeakerClick = { speakerMenu = true },
                        onAttachClick = { attach = true },
                        onCancelEdit = { state.endEdit() },
                        onEndInsert = { state.moveInsertAnchor(null) },
                        insertLabel = insertLabel,
                        speakerMenu = {
                            val c = chapter
                            val recent = remember(c.speakers, pages) {
                                c.speakers.mapNotNull { id -> pageById[id]?.takeIf { !it.archived && it.kind == Category.Character } }.distinctBy { it.id }
                            }
                            val others = remember(recent, characters) {
                                val ids = recent.map { it.id }.toSet()
                                characters.filter { it.id !in ids }.sortedBy { it.title }
                            }
                            SpeakerMenu(
                                expanded = speakerMenu,
                                onDismiss = { speakerMenu = false },
                                recent = recent, others = others, current = liveSpeaker(state.speaker),
                                onPick = { state.setSpeakerTo(it); speakerMenu = false },
                                onNew = { speakerMenu = false; newCharacter = true },
                            )
                        },
                    )
                }
            },
            snackbarHost = { CvSnackbarHost(snack) },
            contentWindowInsets = WindowInsets(0),
            containerColor = MaterialTheme.colorScheme.background,
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                when {
                    !loaded -> Unit
                    chapter == null -> EmptyState(
                        title = copy.say("장을 찾을 수 없어요", "장을 찾을 수 없군."),
                        body = copy.say("삭제됐을 수 있어요. 뒤로 가서 ${copy.manuscript} 목록을 확인하세요.", "지워졌을지도 모른다. 뒤로 가서 ${copy.manuscript} 목록을 확인해 보자."),
                        modifier = Modifier.align(Alignment.TopCenter).widthIn(max = ReadingWidth),
                    )
                    ready && blocks.isEmpty() -> EmptyEditor(characters, readOnly, Modifier.align(Alignment.Center).widthIn(max = ReadingWidth))
                    else -> LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { listTop = it.positionInRoot().y; listHeight = it.size.height }
                            .drawWithContent {
                                drawContent()
                                // 놓을 자리 = 보라 선.
                                if (dragId != null) dropTarget()?.let { (_, y) ->
                                    val ly = y - listTop - 4.dp.toPx()
                                    drawLine(dropLine, Offset(0f, ly), Offset(size.width, ly), strokeWidth = 3.dp.toPx())
                                }
                            },
                        contentPadding = PaddingValues(start = side, end = side, top = 16.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
                    ) {
                        items(reversed, key = { it.id }, contentType = { it.type }) { b ->
                            // 끄는 블록은 화면 밖으로 넘어가도 붙잡아 둔다(끌기가 끊기지 않게).
                            val pinnable = androidx.compose.ui.layout.LocalPinnableContainer.current
                            DisposableEffect(dragId == b.id) {
                                val handle = if (dragId == b.id) pinnable?.pin() else null
                                onDispose { handle?.release() }
                            }
                            DisposableEffect(b.id) { onDispose { tops.remove(b.id); heights.remove(b.id) } }
                            BlockItem(
                                block = b,
                                speakerName = if (b.type == BlockType.Dialogue) nameOf(b.speaker) else null,
                                selected = state.editing?.id == b.id || state.insertAfter == b.id,
                                momentToken = if (momentId == b.id) momentCount else 0,
                                enabled = ready && !readOnly,
                                resolveLink = resolveLink,
                                onOpenLink = openLink,
                                onEdit = { startEdit(b) },
                                onMenu = { menuFor = b.id },
                                lifted = menuFor == b.id || dragId == b.id,
                                dragDy = if (dragId == b.id) dragStartTop + dragDy - (tops[b.id] ?: dragStartTop) else 0f,
                                onDragStart = {
                                    menuFor = null
                                    dragStartTop = tops[b.id] ?: 0f
                                    dragDy = 0f
                                    dragId = b.id
                                },
                                onDrag = { dy -> if (dragId == b.id) dragDy += dy },
                                onDragEnd = { dragged -> if (dragId == b.id) endDrag(dragged) },
                                modifier = (if (reduced || dragId == b.id) Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null) else Modifier.animateItem())
                                    .onGloballyPositioned { tops[b.id] = it.positionInRoot().y; heights[b.id] = it.size.height },
                                menu = {
                                    if (menuFor == b.id) BlockMenu(
                                        block = b,
                                        onDismiss = { menuFor = null },
                                        onEdit = { startEdit(b) },
                                        onType = { t -> menuFor = null; changeType(b, t) },
                                        onUp = { menuFor = null; move(b, -1) },
                                        onDown = { menuFor = null; move(b, 1) },
                                        onInsertBelow = { menuFor = null; state.beginInsertAfter(b.id); focusField() },
                                        onDelete = { menuFor = null; confirmDelete = b },
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
    }

    confirmDelete?.let { b ->
        val p = preview(b, pageById)
        CvAlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(copy.say("블록을 삭제할까요?", "이 블록을 지울까?")) },
            text = { Text("「$p」\n" + copy.say("삭제한 뒤 잠깐 「되돌리기」로 되살릴 수 있어요.", "지운 뒤 잠깐은 「되돌리기」로 되살릴 수 있다.")) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = null; delete(b) }) { Text("삭제", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("취소") } },
        )
    }

    if (attach) DocumentPickerSheet(
        pages = pages,
        chapters = chapters,
        categories = meta?.categories ?: Category.Defaults,
        currentChapterId = cid,
        onDismiss = { attach = false; focusField() },
        onPick = { title -> state.insertAtCursor("[[${title.trim()}]]"); attach = false; focusField() },
    )

    if (newCharacter) NameDialog(
        title = "새 인물", initial = "", confirmLabel = "만들고 선택", label = "이름",
        onDismiss = { newCharacter = false },
        onConfirm = { name ->
            val p = store.createPage(Category.Character, name)
            state.setSpeakerTo(p.id)
            newCharacter = false
            focusField()
        },
    )

    if (renaming && chapter != null) NameDialog(
        title = "장 제목 수정", initial = chapter.title, confirmLabel = "저장", label = "제목",
        onDismiss = { renaming = false },
        onConfirm = { store.renameChapter(cid, it); renaming = false },
    )
}

/**
 * 위 막대: 제목(누르면 이름 바꾸기) · 저장 상태.
 * CvTopBar와 같은 모양(면 색 · 높이 · 명조 제목 · 상태 막대 여백)에 제목 칸만 누를 수 있게 했다.
 */
@Composable
private fun EditorTopBar(
    title: String,
    navigation: (@Composable () -> Unit)?,
    canRename: Boolean,
    onRename: () -> Unit,
    save: String,
    /** 저장이 끝난 횟수(ProjectStore.saves) — 바뀌면 저장 순간. */
    saves: Int = 0,
) {
    val copy = LocalAppCopy.current
    val (bg, fg) = Cv.surfaceColors("topBar")
    // 저장 순간(탐정 시안 순간 효과 「저장」 900ms): 저장이 끝난 순간(이 화면을 연 뒤), 은 방울이 「저장됨」 밑선에 떨어져 퍼진다.
    // 큰 연출을 끄거나 동작 줄이기면 「저장됨」 글자만(지금과 같음).
    val fx = rememberFx()
    val moment = rememberSaveMoment()
    val first = remember { mutableStateOf(saves) }
    LaunchedEffect(saves) {
        if (saves != first.value && save != "Failed" && fx.live && !moment.playing) moment.play()
    }
    val barOrigin = remember { mutableStateOf(Offset.Zero) }
    val statusBox = remember { mutableStateOf(Rect.Zero) }
    Box(Modifier.fillMaxWidth().onGloballyPositioned { barOrigin.value = it.positionInRoot() }) {
    Surface(color = bg, contentColor = fg, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .heightIn(min = 64.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (navigation != null) navigation() else Spacer(Modifier.width(12.dp))
            Column(
                Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .then(if (canRename) Modifier.clickable(role = Role.Button, onClickLabel = "장 제목 수정", onClick = onRename) else Modifier)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(copy.manuscript, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            SaveStatus(save, Modifier.onGloballyPositioned { statusBox.value = it.boundsInRoot() })
        }
    }
    if (moment.playing) {
        val b = statusBox.value.translate(-barOrigin.value)
        // 밑선 = 「저장됨」 글자 아래 2dp(아이콘 · 글자 폭).
        val gap = with(LocalDensity.current) { 2.dp.toPx() }
        SaveMoment(
            line = Rect(b.left + gap * 4, b.bottom + gap, b.right - gap * 4, b.bottom + gap * 2),
            modifier = Modifier.matchParentSize(),
            state = moment,
            dark = bg.luminance() < 0.5f,
            quality = fx.quality,
            reducedMotion = fx.reduced,
        )
    }
    }
}

@Composable
private fun BlockMenu(
    block: Block,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onType: (BlockType) -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onInsertBelow: () -> Unit,
    onDelete: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    CvDropdownMenu(expanded = true, onDismissRequest = onDismiss, containerColor = cs.surface, shape = MaterialTheme.shapes.large) {
        DropdownMenuItem(text = { Text("수정") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = onEdit)
        BlockType.entries.filter { it != block.type }.forEach { t ->
            DropdownMenuItem(text = { Text("${t.label()}${t.label().particle("으로", "로")} 변경") }, leadingIcon = { Icon(Icons.Outlined.SwapHoriz, null) }, onClick = { onType(t) })
        }
        DropdownMenuItem(text = { Text("위로 옮기기") }, leadingIcon = { Icon(Icons.Outlined.ArrowUpward, null) }, onClick = onUp)
        DropdownMenuItem(text = { Text("아래로 옮기기") }, leadingIcon = { Icon(Icons.Outlined.ArrowDownward, null) }, onClick = onDown)
        DropdownMenuItem(text = { Text("아래에 삽입") }, leadingIcon = { Icon(Icons.Outlined.VerticalAlignBottom, null) }, onClick = onInsertBelow)
        HorizontalDivider(color = Cv.colors.hairline)
        DropdownMenuItem(
            text = { Text("삭제", color = cs.error) },
            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = cs.error) },
            onClick = onDelete,
        )
    }
}

/** 빈 장: 무엇부터 하면 되는지. */
@Composable
private fun EmptyEditor(characters: List<WikiPage>, readOnly: Boolean, modifier: Modifier) {
    val copy = LocalAppCopy.current
    val only = characters.singleOrNull()?.title
    val body = when {
        readOnly -> copy.say("이 ${copy.project.eunNeun()} 읽기 전용이라 쓸 수 없어요.", "읽기 전용이라 쓸 수 없다.")
        only != null -> copy.say(
            "인물이 $only 한 명이라 화자는 ${only.josa("으로", "로")} 정해져 있어요.\n장면으로 시작하려면 아래의 「장면」을 누르세요.",
            "인물이 $only 한 명뿐이라 화자는 ${only.josa("으로", "로")} 정해져 있다.\n장면으로 시작하려면 아래 「장면」을 누르자.",
        )
        characters.isEmpty() -> copy.say(
            "아래 입력란에 쓰고 보내기를 누르세요.\n화자는 프로필을 눌러 「새 인물…」로 바로 만들 수 있어요.",
            "아래 입력란에 쓰고 보내기를 누르자.\n화자는 프로필을 눌러 「새 인물…」로 바로 만들 수 있다.",
        )
        else -> copy.say(
            "아래 입력란에 쓰고 보내기를 누르세요.\n프로필을 누르면 화자를 변경할 수 있어요.",
            "아래 입력란에 쓰고 보내기를 누르자.\n프로필을 누르면 화자를 바꿀 수 있다.",
        )
    }
    Column(modifier.padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(copy.say("첫 블록을 써 보세요", "첫 블록부터 써 보자."), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.heightIn(min = 8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ReadOnlyBar() {
    val copy = LocalAppCopy.current
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Text(
            copy.say("읽기 전용 ${copy.project.ieyo()}. 이 버전에서는 편집할 수 없어요.", "읽기 전용 ${copy.project.ida()}. 이 버전에서는 편집할 수 없다."),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
        )
    }
}

/** 삽입 막대에 보일 짧은 글. */
private fun preview(b: Block, pages: Map<String, WikiPage>): String {
    val t = lastLine(b, pages.mapValues { it.value.title })
    return if (t.length > 18) t.take(18) + "…" else t
}

