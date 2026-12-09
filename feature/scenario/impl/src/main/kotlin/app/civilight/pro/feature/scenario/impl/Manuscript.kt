package app.civilight.pro.feature.scenario.impl

import app.civilight.pro.core.ui.CvDropdownMenu
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.CvFab
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.EmptyState
import app.civilight.pro.core.designsystem.Hairline
import app.civilight.pro.core.designsystem.SaveStatus
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.ProjectNavButton
import app.civilight.pro.core.ui.eunNeun
import app.civilight.pro.core.ui.ida
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import kotlinx.coroutines.launch

/** 원고 목록 너비(넓은 화면에서 읽기 좋은 폭). */
internal val ReadingWidth = 720.dp

/** 원고: 장 목록. 누르면 에디터, + = 새 장. */
@Composable
internal fun ManuscriptContent(key: ManuscriptKey) {
    val store = rememberProjectStore(key.projectId)
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val loaded by store.loaded.collectAsState()
    val chapters by store.chapters.collectAsState()
    val save by store.saveState.collectAsState()
    val live = remember(chapters) { chapters.filter { !it.archived }.sortedBy { it.index } }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var renaming by remember { mutableStateOf<Chapter?>(null) }
    val readOnly = store.readOnly

    Scaffold(
        topBar = {
            CvTopBar(
                title = copy.manuscript,
                navigation = ProjectNavButton(root = true),
                actions = { SaveStatus(save.name) },
            )
        },
        floatingActionButton = {
            if (loaded && !readOnly) CvFab(
                onClick = {
                    val c = store.createChapter("")
                    nav.go(ChapterKey(key.projectId, c.id))
                },
                modifier = Modifier.navigationBarsPadding(),
                label = "새 장",
            )
        },
        snackbarHost = { CvSnackbarHost(snack, padNavigationBar = true) },
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when {
                !loaded -> Unit
                live.isEmpty() -> EmptyState(
                    title = copy.say("아직 장이 없어요", "아직 장이 없군."),
                    body = if (readOnly) copy.say("이 ${copy.project.eunNeun()} 읽기 전용이에요.", "읽기 전용 ${copy.project.ida()}.")
                    else copy.say("오른쪽 아래 +를 눌러 첫 장을 쓰세요. 장 제목은 나중에 언제든 수정할 수 있어요.", "오른쪽 아래 +를 눌러 첫 장부터 써 보자. 장 제목은 나중에 언제든 바꿀 수 있다."),
                    modifier = Modifier.align(Alignment.TopCenter).widthIn(max = ReadingWidth),
                )
                else -> ChapterList(
                    store = store,
                    chapters = live,
                    selectedId = null,
                    menus = !readOnly,
                    contentPadding = PaddingValues(top = 4.dp, bottom = 112.dp),
                    modifier = Modifier.fillMaxSize(),
                    onOpen = { nav.go(ChapterKey(key.projectId, it.id)) },
                    onRename = { renaming = it },
                    onMove = { c, delta -> moveChapter(store, c.id, delta) },
                    onArchive = { c ->
                        store.setChapterArchived(c.id, true)
                        scope.launch {
                            snack.currentSnackbarData?.dismiss()
                            val r = snack.showSnackbar("「${c.title}」${c.title.particle("을", "를")} " + copy.say("${copy.archive}했어요", "${copy.archive}했다."), actionLabel = "되돌리기", duration = SnackbarDuration.Long)
                            if (r == SnackbarResult.ActionPerformed) store.setChapterArchived(c.id, false)
                        }
                    },
                )
            }
        }
    }

    renaming?.let { c ->
        NameDialog(
            title = "장 제목 수정", initial = c.title, confirmLabel = "저장", label = "제목",
            onDismiss = { renaming = null },
            onConfirm = { store.renameChapter(c.id, it); renaming = null },
        )
    }
}

/** 보관하지 않은 장 사이에서 한 칸 옮긴다. 보관한 장의 자리는 그대로 둔다. */
internal fun moveChapter(store: ProjectStore, id: String, delta: Int) {
    val all = store.chapters.value.sortedBy { it.index }
    val live = all.filter { !it.archived }.toMutableList()
    val i = live.indexOfFirst { it.id == id }
    val j = i + delta
    if (i < 0 || j !in live.indices) return
    live.add(j, live.removeAt(i))
    val it = live.iterator()
    val ids = all.map { c -> if (c.archived) c.id else it.next().id }
    store.reorderChapters(ids)
}

/**
 * 장 목록(원고 화면 · 넓은 에디터 왼쪽 칸이 함께 쓴다).
 * 행 = 제목 · 블록 수 · 마지막 줄. [menus]면 행마다 ⋮(이름 바꾸기 · 위로/아래로 · 보관).
 */
@Composable
internal fun ChapterList(
    store: ProjectStore,
    chapters: List<Chapter>,
    selectedId: String?,
    menus: Boolean,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onOpen: (Chapter) -> Unit,
    onRename: (Chapter) -> Unit = {},
    onMove: (Chapter, Int) -> Unit = { _, _ -> },
    onArchive: (Chapter) -> Unit = {},
) {
    val pages by store.pages.collectAsState()
    val names = remember(pages) { pages.associate { it.id to it.title } }
    LazyColumn(modifier, contentPadding = contentPadding) {
        itemsIndexed(chapters, key = { _, c -> c.id }) { i, c ->
            Column(Modifier.fillMaxWidth().wrapContentWidth().widthIn(max = ReadingWidth)) {
                ChapterRow(
                    store = store, chapter = c, names = names,
                    selected = c.id == selectedId, menus = menus,
                    canUp = i > 0, canDown = i < chapters.lastIndex,
                    onOpen = { onOpen(c) }, onRename = { onRename(c) },
                    onMove = { onMove(c, it) }, onArchive = { onArchive(c) },
                )
                Hairline(Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}

@Composable
private fun ChapterRow(
    store: ProjectStore,
    chapter: Chapter,
    names: Map<String, String>,
    selected: Boolean,
    menus: Boolean,
    canUp: Boolean,
    canDown: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onMove: (Int) -> Unit,
    onArchive: () -> Unit,
) {
    val flow = remember(chapter.id) { store.blocks(chapter.id) }
    val blocks by flow.collectAsState()
    val last = blocks.lastOrNull()
    val count = chapter.order.size
    val supporting = buildString {
        append(if (count == 0) "비어 있음" else "블록 $count")
        if (last != null) append(" · ").append(lastLine(last, names))
    }
    var menu by remember { mutableStateOf(false) }
    val copy = LocalAppCopy.current
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (selected) Modifier.background(cs.primaryContainer) else Modifier)
            .semantics { this.selected = selected }
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 64.dp)
            .padding(start = 16.dp, end = if (menus) 4.dp else 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                chapter.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (selected) cs.onPrimaryContainer else cs.onSurface,
            )
            Text(
                supporting, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
            )
        }
        if (menus) Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "「${chapter.title}」 메뉴") }
            CvDropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = cs.surface) {
                DropdownMenuItem(text = { Text("제목 수정") }, leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) }, onClick = { menu = false; onRename() })
                DropdownMenuItem(text = { Text("위로 옮기기") }, leadingIcon = { Icon(Icons.Outlined.ArrowUpward, null) }, enabled = canUp, onClick = { menu = false; onMove(-1) })
                DropdownMenuItem(text = { Text("아래로 옮기기") }, leadingIcon = { Icon(Icons.Outlined.ArrowDownward, null) }, enabled = canDown, onClick = { menu = false; onMove(1) })
                DropdownMenuItem(text = { Text(copy.archive) }, leadingIcon = { Icon(Icons.Outlined.Inventory2, null) }, onClick = { menu = false; onArchive() })
            }
        }
    }
}

/** 목록에 보일 마지막 줄: 대사면 「이름 · 대사」. */
internal fun lastLine(b: Block, names: Map<String, String>): String {
    val text = b.text.replace('\n', ' ').trim()
    return when (b.type) {
        BlockType.Dialogue -> "${b.speaker?.let { names[it] } ?: NoName}: $text"
        else -> text
    }
}
