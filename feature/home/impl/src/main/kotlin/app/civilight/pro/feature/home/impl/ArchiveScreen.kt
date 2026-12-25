package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.designsystem.CvEmpty
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.MenuPlace
import app.civilight.pro.core.designsystem.RowAction
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.effects.light.ScrollLight
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalPaperBottom
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.PageMark
import app.civilight.pro.core.ui.ReadOnlyStrip
import app.civilight.pro.core.ui.SaveStrip
import app.civilight.pro.core.ui.chapterName
import app.civilight.pro.core.ui.dayLabel
import app.civilight.pro.core.ui.pagePadding
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberReadOnly
import app.civilight.pro.core.ui.rememberTones
import app.civilight.pro.core.ui.rememberTrasher
import app.civilight.pro.core.ui.webEditing
import app.civilight.pro.feature.home.api.ArchiveKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.PageKey

/** 프로젝트의 보관함: 목록과 검색에서 빼 둔 장과 페이지. 지운 것이 아니라 그대로 열린다. */
@Composable
internal fun ArchiveShelf(key: ArchiveKey) {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val store = rememberProjectStore(key.projectId)
    val chapters by store.chapters.collectAsState()
    val pages by store.pages.collectAsState()
    val meta by store.meta.collectAsState()
    val loaded by store.loaded.collectAsState()
    val readOnly = rememberReadOnly(store)
    val web = webEditing()
    val tones = rememberTones(store)
    val trasher = rememberTrasher(app)
    val kinds = remember(meta) { meta?.categories.orEmpty().associate { it.id to it.name } }
    val oldCh = rememberStill(remember(chapters) { chapters.filter { it.archived }.sortedByDescending { it.updatedAt } }) { it.id }
    val oldPg = rememberStill(remember(pages) { pages.filter { it.archived }.sortedByDescending { it.updatedAt } }) { it.id }

    Column(Modifier.fillMaxSize()) {
        PageBar(copy.archived)
        val list = rememberLazyListState()
        SaveStrip(store, Modifier.page().padding(vertical = 8.dp), list)
        if (!loaded) return@Column
        if (oldCh.isEmpty() && oldPg.isEmpty()) Column(Modifier.weight(1f).page().padding(top = 12.dp, bottom = LocalPaperBottom.current)) {
            CvEmpty("보관한 것 없음", "장이나 페이지의 「${copy.toArchive}」으로 목록과 검색에서 빼 두기")
        }
        else LazyColumn(Modifier.weight(1f), list.also { ScrollLight(it) }, contentPadding = pagePadding(top = 12.dp, horizontal = 0.dp)) {
            if (readOnly && !web) item("strip") { Box(Modifier.page().padding(bottom = 12.dp)) { ReadOnlyStrip() } }
            if (oldCh.isNotEmpty()) {
                item("chapters", "head") { Moving { Section(copy.manuscript, line = false) } }
                itemsIndexed(oldCh, { _, c -> c.id }, { _, _ -> true }) { i, c ->
                    val name = chapterName(c.title).ifEmpty { c.title.ifBlank { "이름 없는 장" } }
                    Moving {
                        KeptRow(
                            name, "블록 ${c.order.size} · ${dayLabel(c.updatedAt)}", i > 0, ChapterKey(key.projectId, c.id), "${copy.manuscript} 목록으로", readOnly, web,
                            lead = { Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { RowIcon(Ic.Pen) } },
                            onDelete = { trasher.chapter(store, c, c.order.size) },
                        ) { store.setChapterArchived(c.id, false) }
                    }
                }
            }
            if (oldPg.isNotEmpty()) {
                item("pages", "head") { Moving { Section(copy.wiki, if (oldCh.isEmpty()) Modifier else Modifier.padding(top = 20.dp), line = oldCh.isNotEmpty()) } }
                itemsIndexed(oldPg, { _, p -> p.id }, { _, _ -> true }) { i, p ->
                    val kind = kinds[p.kind] ?: "페이지"
                    Moving {
                        KeptRow(
                            p.title.ifBlank { "제목 없음" }, "$kind · ${dayLabel(p.updatedAt)}", i > 0, PageKey(key.projectId, p.id), "${copy.wiki} › $kind 목록으로", readOnly, web,
                            lead = { PageMark(p, store, tones) }, onDelete = { trasher.page(store, p) },
                        ) { store.setPageArchived(p.id, false) }
                    }
                }
            }
        }
    }
}

/** 보관한 것 한 줄. 누르면 열고, 꾹 누르면 메뉴. [back] = 복원하면 돌아갈 곳. */
@Composable
private fun KeptRow(
    name: String, desc: String, line: Boolean, open: NavKey, back: String, readOnly: Boolean, web: Boolean,
    lead: @Composable () -> Unit, onDelete: () -> Unit, onRestore: () -> Boolean,
) {
    val nav = LocalNavigator.current
    val confirm = LocalConfirm.current
    val notice = LocalNotice.current
    var menu by remember { mutableStateOf(false) }
    val restore = {
        confirm.ask("「$name」 복원", back, "복원") {
            if (onRestore()) notice.show("「$name」 복원됨", "열기") { nav.go(open) } else notice.show(if (web) WEB_LOCKED else READ_ONLY)
        }
    }
    Box {
        CvRow(
            name, onClick = { nav.go(open) }, lead = lead, desc = desc, line = line, onLongClick = { menu = true }, longLabel = "메뉴",
            end = { RowAction("복원", restore, enabled = !readOnly, description = "$name 복원") },
        )
        CvMenu(menu, { menu = false }, listOf(
            MenuItem("열기", Ic.Right) { nav.go(open) },
            MenuItem("복원", Ic.Undo, enabled = !readOnly, onClick = restore),
            MenuItem("삭제", Ic.Trash, danger = true, enabled = !readOnly, onClick = onDelete),
        ), MenuPlace.Block, name)
    }
}
