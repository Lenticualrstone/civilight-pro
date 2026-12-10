package app.civilight.pro.feature.home.impl

import app.civilight.pro.core.ui.rememberFx
import app.civilight.pro.core.ui.NewClues
import app.civilight.pro.core.effects.liquid.ClueMoment
import app.civilight.pro.core.effects.liquid.rememberClueMoment
import app.civilight.pro.feature.home.api.NotesKey
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
import app.civilight.pro.core.ui.CvDropdownMenu
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.EmptyState
import app.civilight.pro.core.designsystem.SearchField
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalDetailPane
import app.civilight.pro.core.ui.eulReul
import app.civilight.pro.core.ui.eunNeun
import app.civilight.pro.core.ui.gwaWa
import app.civilight.pro.core.ui.iGa
import app.civilight.pro.core.ui.ieyo
import app.civilight.pro.core.ui.ro
import app.civilight.pro.core.ui.LocalInPane
import app.civilight.pro.core.ui.SendNoteSheet
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberSentLabel
import app.civilight.pro.feature.mindmap.api.NoteMapKey
import app.civilight.pro.feature.wiki.api.NoteKey
import kotlinx.coroutines.launch

/*
 * 조사 노트(시안 17 1부): 어느 프로젝트에도 속하지 않는 메모 · 노드 노트 목록.
 * 맨 위에 고정한 것 → 최근 고친 순. 메모와 노드 노트가 한 목록에 섞이고 작은 그림으로 가른다.
 * 아래 「메모 적기…」 막대 하나로 바로 쓰기 시작(노드 그림을 누르면 새 노드 노트).
 * 길게 누르면: 맨 위에 고정 · 프로젝트로 보내기(메모만) · 지우기.
 * 넓으면(600dp부터) 왼쪽 목록 + 오른쪽 메모(앱이 넣어 준 칸). 노드 노트는 화면 전체로 연다.
 */

/** 목록 한 줄: 메모 또는 노드 노트. */
private sealed interface NoteItem {
    val id: String
    val title: String
    val pinned: Boolean
    val updatedAt: Long

    class Memo(val page: WikiPage, val preview: String) : NoteItem {
        override val id get() = page.id
        override val title get() = page.title
        override val pinned get() = page.favorite
        override val updatedAt get() = page.updatedAt
    }

    class Nodes(val map: NodeMap) : NoteItem {
        override val id get() = map.id
        override val title get() = map.sidecar.title?.ifBlank { null } ?: "제목 없는 노드"
        override val pinned get() = map.sidecar.pinned == true
        override val updatedAt get() = map.sidecar.updatedAt ?: 0L
        val count get() = map.canvas.nodes.size
    }
}

/** 메모의 두 번째 줄: 제목(첫 블록) 다음의 첫 글. */
private fun memoPreview(p: WikiPage, store: ProjectStore): String =
    p.blocks.drop(1).firstNotNullOfOrNull { b ->
        when {
            b.type == PageBlock.Link -> (b.text.ifBlank { b.target.orEmpty() }).takeIf { it.isNotBlank() }
            b.type == PageBlock.Image -> "사진"
            else -> store.plainText(b.text).lineSequence().firstOrNull { it.isNotBlank() }?.trim()
        }
    }.orEmpty()

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NotesContent() {
    val store = rememberProjectStore(ProjectRepository.NOTES_ID)
    val nav = LocalNavigator.current
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val scope = rememberCoroutineScope()
    val pages by store.pages.collectAsState()
    val maps by store.maps.collectAsState()
    val loaded by store.loaded.collectAsState()
    val pane = LocalDetailPane.current

    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var fresh by rememberSaveable { mutableStateOf<String?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var sending by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }

    val all: List<NoteItem> = remember(pages, maps) {
        val memos = pages.filter { it.kind == Category.Note && !it.archived }.map { NoteItem.Memo(it, memoPreview(it, store)) }
        (memos + maps.values.map { NoteItem.Nodes(it) }).sortedByDescending { it.updatedAt }
    }
    // 새 단서(공유받은 · 새로 적은 메모)가 목록에 처음 보이면 「새 단서」 순간 효과(700ms)를 그 메모 아이콘 자리에 한 번.
    // 이 화면이 맨 위일 때만(새 메모 편집기로 넘어가는 동안 목록에서 먼저 소모하지 않게).
    val fx = rememberFx()
    val clue = rememberClueMoment()
    var clueAt by remember { mutableStateOf<Offset?>(null) }
    var listOrigin by remember { mutableStateOf(Offset.Zero) }
    fun clueModifier(id: String): Modifier =
        if (id !in NewClues.ids) Modifier
        else Modifier.onGloballyPositioned { c ->
            if (nav.current != NotesKey || clue.playing || id !in NewClues.ids) return@onGloballyPositioned
            NewClues.seen(id)
            if (!fx.live) return@onGloballyPositioned
            val b = c.boundsInRoot()
            clueAt = b.center - listOrigin
            clue.play()
        }
    val q = query.trim()
    val shown = remember(all, q) {
        if (q.isEmpty()) all else all.filter { it.title.contains(q, true) || (it as? NoteItem.Memo)?.preview?.contains(q, true) == true }
    }
    val pinned = shown.filter { it.pinned }
    val rest = shown.filter { !it.pinned }

    fun newMemo(split: Boolean) {
        val p = store.createNote()
        NewClues.add(p.id)
        if (split) { fresh = p.id; selected = p.id } else nav.go(NoteKey(p.id, focusEnd = true))
    }

    fun newMap() {
        val m = store.createMap("제목 없는 노드")
        nav.go(NoteMapKey(m.id))
    }

    Scaffold(
        topBar = {
            CvTopBar(
                title = copy.notes,
                subtitle = "${copy.project} 밖 · ${copy.memo} · 자료",
                navigation = panelButton(),
                actions = {
                    IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                        Icon(if (searching) Icons.Outlined.Close else Icons.Outlined.Search, if (searching) "검색 닫기" else "${copy.notes} 검색")
                    }
                },
            )
        },
        snackbarHost = { CvSnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        PaneWidth(Modifier.padding(inner).fillMaxSize(), threshold = 600.dp) { wide ->
            val split = wide && pane != null
            // 넓을 때 고른 것이 없으면 맨 위 메모를 연다.
            val sel = if (split) (selected?.takeIf { id -> all.any { it.id == id && it is NoteItem.Memo } }
                ?: shown.firstOrNull { it is NoteItem.Memo }?.id) else null

            val list: @Composable (Modifier) -> Unit = { m ->
                Column(m) {
                    if (searching) SearchField(
                        value = query, onValueChange = { query = it },
                        placeholder = "${copy.memo} · ${copy.noteMap} 이름 검색",
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    )
                    Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { listOrigin = it.positionInRoot() }) {
                        when {
                            !loaded -> Unit
                            all.isEmpty() -> EmptyState(
                                copy.say("아직 모아 둔 ${copy.memo.iGa()} 없어요", "${copy.notes.iGa()} 아직 비어 있군."),
                                copy.say(
                                    "${copy.project}에 넣기 전 흩어진 ${copy.memo.gwaWa()} 자료를 적어 두는 ${copy.notes.ieyo()}. 아래 「${copy.memo} 적기」를 누르거나 다른 앱에서 글 · 링크 · 사진을 공유해 보세요.",
                                    "정리되기 전 ${copy.memo.gwaWa()} 자료를 임시로 적어 두는 곳. 아래 「${copy.memo} 적기」를 누르거나 다른 앱에서 바로 넘겨 보자.",
                                ),
                            )
                            shown.isEmpty() -> EmptyState(
                                copy.say("「$q」에 맞는 ${copy.memo.iGa()} 없어요", "「$q」에 걸리는 ${copy.memo.iGa()} 없군."),
                                copy.say("다른 단어로 검색해 보세요.", "다른 단어로 다시 찾아보자."),
                            )
                            else -> LazyColumn(
                                Modifier.fillMaxSize().widthIn(max = 720.dp).align(Alignment.TopCenter),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            ) {
                                if (pinned.isNotEmpty()) {
                                    item(key = "h-pin") { NotesHeading("상단 고정") }
                                    items(pinned, key = { it.id }) { item ->
                                        NoteRow(item, selected = item.id == sel, menuOpen = menuFor == item.id,
                                            onOpen = { openNote(item, split, nav) { selected = it } },
                                            onLongPress = { menuFor = item.id },
                                            onDismissMenu = { menuFor = null },
                                            onPin = { togglePin(store, item); menuFor = null },
                                            onSend = { menuFor = null; sending = item.id },
                                            onDelete = { menuFor = null; confirmDelete = item.id },
                                            iconModifier = clueModifier(item.id),
                                        )
                                    }
                                }
                                if (rest.isNotEmpty()) {
                                    item(key = "h-recent") { NotesHeading("최근 수정순") }
                                    items(rest, key = { it.id }) { item ->
                                        NoteRow(item, selected = item.id == sel, menuOpen = menuFor == item.id,
                                            onOpen = { openNote(item, split, nav) { selected = it } },
                                            onLongPress = { menuFor = item.id },
                                            onDismissMenu = { menuFor = null },
                                            onPin = { togglePin(store, item); menuFor = null },
                                            onSend = { menuFor = null; sending = item.id },
                                            onDelete = { menuFor = null; confirmDelete = item.id },
                                            iconModifier = clueModifier(item.id),
                                        )
                                    }
                                }
                            }
                        }
                        val at = clueAt
                        if (at != null && clue.playing) ClueMoment(
                            badge = at, modifier = Modifier.matchParentSize(), state = clue,
                            dark = fx.dark, quality = fx.quality, reducedMotion = fx.reduced,
                        )
                    }
                    WriteBar(copy.memo, copy.noteMap, onMemo = { newMemo(split) }, onMap = { newMap() })
                }
            }

            if (split && pane != null) {
                Row(Modifier.fillMaxSize()) {
                    list(Modifier.weight(0.42f).fillMaxHeight())
                    VerticalDivider(color = Cv.colors.hairline)
                    Box(Modifier.weight(0.58f).fillMaxHeight()) {
                        if (sel != null) key(sel) {
                            CompositionLocalProvider(LocalInPane provides true) { pane(NoteKey(sel, focusEnd = sel == fresh)) }
                        } else EmptyState(
                            copy.say("${copy.memo.eulReul()} 선택하세요", "${copy.memo.eulReul()} 하나 골라 보자."),
                            copy.say("왼쪽 목록에서 ${copy.memo.eulReul()} 누르면 여기에 열려요.", "왼쪽 목록에서 ${copy.memo.eulReul()} 누르면 여기에 열린다."),
                        )
                    }
                }
            } else list(Modifier.fillMaxSize())
        }
    }

    sending?.let { id ->
        val memo = pages.firstOrNull { it.id == id }
        if (memo == null) { sending = null; return@let }
        SendNoteSheet(
            noteId = id, noteTitle = memo.title,
            onDismiss = { sending = null },
            onSent = { projectId, _ ->
                sending = null
                val title = app.projects.projects.value.firstOrNull { it.id == projectId }?.title
                val to = if (title.isNullOrBlank()) copy.project.ro() else "「$title」".ro()
                val left = "${copy.notes}의 ${copy.memo.eunNeun()}"
                scope.launch {
                    snackbar.showSnackbar(
                        copy.say("$to 보냈어요. $left 그대로 남아요.", "$to 넘겼다. $left 그대로 남는다."),
                        duration = SnackbarDuration.Short,
                    )
                }
            },
        )
    }

    confirmDelete?.let { id ->
        val item = all.firstOrNull { it.id == id }
        if (item == null) { confirmDelete = null; return@let }
        ConfirmDialog(
            title = copy.say("「${shown(item, copy)}」${objParticle(shown(item, copy))} 삭제할까요?", "「${shown(item, copy)}」${objParticle(shown(item, copy))} 지울까?"),
            body = if (item is NoteItem.Nodes) copy.say(
                "${copy.noteMap.gwaWa()} 그 안의 글 상자 · 선이 삭제돼요. 카드로 추가한 ${copy.memo.eunNeun()} 그대로 남아요. 되돌릴 수 없어요.",
                "${copy.noteMap.gwaWa()} 그 안의 글 상자 · 선이 사라진다. 카드로 올린 ${copy.memo.eunNeun()} 그대로 남는다. 되돌릴 수 없다.",
            )
            else copy.say(
                "삭제하면 되돌릴 수 없어요. ${copy.project.ro()} 보낸 문서는 그대로 남아요.",
                "한번 지우면 되돌릴 수 없다. ${copy.project.ro()} 보낸 문서는 그대로 남는다.",
            ),
            confirmLabel = "삭제",
            onDismiss = { confirmDelete = null },
            onConfirm = {
                if (selected == id) selected = null
                when (item) {
                    is NoteItem.Nodes -> store.deleteMap(id)
                    is NoteItem.Memo -> store.deletePage(id)
                }
            },
        )
    }
}

private fun openNote(item: NoteItem, split: Boolean, nav: app.civilight.pro.core.navigation.Navigator, select: (String) -> Unit) {
    when (item) {
        is NoteItem.Memo -> if (split) select(item.id) else nav.go(NoteKey(item.id))
        is NoteItem.Nodes -> nav.go(NoteMapKey(item.id))
    }
}

private fun togglePin(store: ProjectStore, item: NoteItem) {
    when (item) {
        is NoteItem.Memo -> store.updatePage(item.page.copy(favorite = !item.page.favorite))
        is NoteItem.Nodes -> store.setMapMeta(item.id, pinned = !item.pinned)
    }
}

@Composable
private fun NotesHeading(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp, start = 4.dp).semantics { heading() },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteRow(
    item: NoteItem,
    selected: Boolean,
    menuOpen: Boolean,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onDismissMenu: () -> Unit,
    onPin: () -> Unit,
    onSend: () -> Unit,
    onDelete: () -> Unit,
    /** 앞 아이콘 자리(새 단서 순간 효과가 내려앉는 곳). */
    iconModifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    val haptic = LocalHapticFeedback.current
    val sent = rememberSentLabel((item as? NoteItem.Memo)?.page?.sentTo)
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (selected) Modifier.background(Cv.colors.accentContainer, RoundedCornerShape(12.dp)) else Modifier)
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = if (item is NoteItem.Nodes) "${shown(item, copy)} ${copy.noteMap} 열기" else "${shown(item, copy)} ${copy.memo} 열기",
                    onLongClickLabel = "메뉴",
                    onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLongPress() },
                    onClick = onOpen,
                )
                .heightIn(min = 56.dp)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                if (item is NoteItem.Nodes) Icons.Outlined.Hub else Icons.Outlined.StickyNote2,
                contentDescription = if (item is NoteItem.Nodes) copy.noteMap else copy.memo,
                tint = cs.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp).size(20.dp).then(iconModifier),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(shown(item, copy), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val second = when (item) {
                    is NoteItem.Memo -> item.preview
                    is NoteItem.Nodes -> "노드 ${item.count}"
                }
                if (second.isNotBlank()) Text(second, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sent != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Outlined.Send, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(sent.text, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.pinned) Icon(Icons.Filled.PushPin, "고정됨", tint = Cv.colors.mark, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(formatWhen(item.updatedAt), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
            }
        }
        CvDropdownMenu(expanded = menuOpen, onDismissRequest = onDismissMenu) {
            DropdownMenuItem(
                text = { Text(if (item.pinned) "고정 해제" else "상단 고정") },
                leadingIcon = { Icon(Icons.Outlined.PushPin, null) },
                onClick = onPin,
            )
            if (item is NoteItem.Memo) DropdownMenuItem(
                text = { Text("${copy.project.ro()} 보내기") },
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Send, null) },
                onClick = onSend,
            )
            DropdownMenuItem(
                text = { Text("삭제", color = cs.error) },
                leadingIcon = { Icon(Icons.Outlined.DeleteForever, null, tint = cs.error) },
                onClick = onDelete,
            )
        }
    }
    HorizontalDivider(color = Cv.colors.hairline)
}

/** 아래 「메모 적기…」 막대: 누르면 새 메모(커서가 바로), 오른쪽 노드 그림 = 새 노드 노트. */
@Composable
private fun WriteBar(memo: String, noteMap: String, onMemo: () -> Unit, onMap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(color = cs.surface, modifier = Modifier.fillMaxWidth()) {
        Column {
            HorizontalDivider(color = Cv.colors.hairline)
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .background(cs.surfaceContainer, RoundedCornerShape(24.dp))
                        .combinedClickable(role = Role.Button, onClickLabel = "새 $memo 적기", onClick = onMemo)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("$memo 적기…", style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
                }
                IconButton(onClick = onMap) { Icon(Icons.Outlined.Hub, "새 $noteMap") }
            }
        }
    }
}

/** 저장 값(「제목 없는 노드」 · 「제목 없는 메모」)은 그대로 두고, 화면에서만 고른 용어로 보인다. */
private fun shown(item: NoteItem, copy: AppCopy): String = when {
    item is NoteItem.Nodes && item.title == "제목 없는 노드" -> "제목 없는 ${copy.noteMap}"
    item is NoteItem.Memo && item.title == "제목 없는 메모" -> "제목 없는 ${copy.memo}"
    else -> item.title
}
