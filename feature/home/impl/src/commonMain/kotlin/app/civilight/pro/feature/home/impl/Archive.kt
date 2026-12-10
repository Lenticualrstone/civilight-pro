package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.EmptyState
import app.civilight.pro.core.designsystem.Hairline
import app.civilight.pro.core.designsystem.SectionLabel
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.ProjectNavButton
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.home.api.ArchiveKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.PageKey
import kotlinx.coroutines.launch

/** 보관 목록의 한 줄(장 또는 위키 문서). */
private data class ArchivedItem(
    val id: String,
    val title: String,
    val sub: String,
    val shape: MonoShape,
    val isChapter: Boolean,
    val key: NavKey,
)

@Composable
internal fun ArchiveContent(key: ArchiveKey) {
    val store = rememberProjectStore(key.projectId)
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val scope = rememberCoroutineScope()
    val meta by store.meta.collectAsState()
    val pages by store.pages.collectAsState()
    val chapters by store.chapters.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var deleting by remember { mutableStateOf<ArchivedItem?>(null) }
    val readOnly = remember(store) { store.readOnly }
    val loaded by store.loaded.collectAsState()

    val catNames = meta?.categories.orEmpty().associate { it.id to it.name }
    val chapterItems = chapters.filter { it.archived }.sortedByDescending { it.updatedAt }.map { c: Chapter ->
        ArchivedItem(c.id, c.title, "${copy.manuscript} · ${formatWhen(c.updatedAt)} ${copy.archive} · 블록 ${c.order.size}", MonoShape.Chapter, true, ChapterKey(key.projectId, c.id))
    }
    val pageItems = pages.filter { it.archived }.sortedByDescending { it.updatedAt }.map { p: WikiPage ->
        val cat = catNames[p.kind] ?: copy.wiki
        ArchivedItem(p.id, p.title, "$cat · ${formatWhen(p.updatedAt)} ${copy.archive}", monoShapeOf(p.kind), false, PageKey(key.projectId, p.id))
    }
    val total = chapterItems.size + pageItems.size

    fun restore(item: ArchivedItem) {
        if (item.isChapter) store.setChapterArchived(item.id, false) else store.setPageArchived(item.id, false)
        scope.launch {
            val r = snackbar.showSnackbar(copy.say("「${item.title}」${objParticle(item.title)} 되돌렸어요", "「${item.title}」${objParticle(item.title)} 되돌려 놓았다."), actionLabel = "열기")
            if (r == SnackbarResult.ActionPerformed) nav.go(item.key)
        }
    }

    Scaffold(
        topBar = {
            CvTopBar(
                title = "${copy.archive}한 문서",
                subtitle = if (total > 0) "장 · ${copy.wiki} 문서 ${total}개" else null,
                navigation = ProjectNavButton(root = false),
            )
        },
        snackbarHost = { CvSnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Box(
            Modifier
                .padding(inner)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            if (!loaded || meta == null) return@Box
            if (total == 0) {
                EmptyState(
                    copy.say("${copy.archive}한 문서가 없어요", "${copy.archive}한 문서가 없군."),
                    copy.say(
                        "장이나 ${copy.wiki} 문서를 ${copy.archive}하면 이곳에 모여요. 삭제하지 않고 치워 두는 곳이라 언제든 되돌릴 수 있어요.",
                        "장이나 ${copy.wiki} 문서를 ${copy.archive}하면 이곳에 모인다. 삭제가 아니라 치워 둔 것이니 언제든 되돌릴 수 있다.",
                    ),
                )
                return@Box
            }
            val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
            val row: @Composable (ArchivedItem) -> Unit = { item ->
                ArchivedRow(item, readOnly, onOpen = { nav.go(item.key) }, onRestore = { restore(item) }, onDelete = { deleting = item })
            }
            // 두 칸은 한 칸에 되돌리기 · 지우기 단추까지 들어갈 만큼 넓을 때만.
            PaneWidth(Modifier.fillMaxSize(), threshold = 680.dp) { wide ->
                if (wide) {
                    // 펼친 화면: 원고 | 위키 두 칸.
                    Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(bottom = bottom)) {
                            section(copy.manuscript, chapterItems, copy.say("${copy.archive}한 장이 없어요", "${copy.archive}한 장이 없군."), row)
                        }
                        LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(bottom = bottom)) {
                            section(copy.wiki, pageItems, copy.say("${copy.archive}한 ${copy.wiki} 문서가 없어요", "${copy.archive}한 ${copy.wiki} 문서가 없군."), row)
                        }
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = bottom)) {
                        if (chapterItems.isNotEmpty()) section(copy.manuscript, chapterItems, null, row)
                        if (pageItems.isNotEmpty()) section(copy.wiki, pageItems, null, row)
                    }
                }
            }
        }
    }

    deleting?.let { item ->
        ConfirmDialog(
            title = copy.say("「${item.title}」${objParticle(item.title)} 영구 삭제할까요?", "「${item.title}」${objParticle(item.title)} 완전히 지울까?"),
            body = if (item.isChapter) copy.say("이 장과 안의 블록이 모두 삭제돼요. 되돌릴 수 없어요.", "이 장과 안의 블록이 모두 사라지고, 되돌릴 수 없다.")
            else copy.say(
                "이 문서가 삭제되고, 다른 문서의 관계 · 소속에서도 빠져요. 되돌릴 수 없어요.",
                "이 문서가 사라지고 다른 문서의 관계 · 소속에서도 빠진다. 되돌릴 수 없다.",
            ),
            confirmLabel = "영구 삭제",
            onConfirm = {
                if (item.isChapter) store.deleteChapter(item.id) else store.deletePage(item.id)
                scope.launch { snackbar.showSnackbar(copy.say("삭제했어요", "지웠다.")) }
            },
            onDismiss = { deleting = null },
        )
    }
}

private fun LazyListScope.section(
    title: String,
    list: List<ArchivedItem>,
    emptyText: String?,
    row: @Composable (ArchivedItem) -> Unit,
) {
    item(key = "label-$title") { SectionLabel("$title ${list.size}") }
    if (list.isEmpty() && emptyText != null) item(key = "empty-$title") {
        Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
    }
    items(list, key = { "${title}-${it.id}" }) { row(it) }
}

@Composable
private fun ArchivedRow(item: ArchivedItem, readOnly: Boolean, onOpen: () -> Unit, onRestore: () -> Unit, onDelete: () -> Unit) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "열어 보기", onClick = onOpen)
                .heightIn(min = 64.dp)
                .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Monogram(item.title, item.shape)
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!readOnly) {
                TextButton(onClick = onRestore, modifier = Modifier.heightIn(min = 48.dp)) { Text("되돌리기") }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteForever, contentDescription = "「${item.title}」 영구 삭제", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Hairline(Modifier.padding(horizontal = 12.dp))
    }
}
