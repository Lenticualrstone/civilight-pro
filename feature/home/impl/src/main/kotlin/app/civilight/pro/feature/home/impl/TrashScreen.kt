package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.TrashEntry
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvEmpty
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.RowAction
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.effects.light.ScrollLight
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.TrashKind
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalInPane
import app.civilight.pro.core.ui.LocalPaperBottom
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.kindIcon
import app.civilight.pro.core.ui.listName
import app.civilight.pro.core.ui.listPlace
import app.civilight.pro.core.ui.pagePadding
import app.civilight.pro.core.ui.rememberTrasher
import app.civilight.pro.core.ui.trashOf
import app.civilight.pro.core.ui.webEditing
import app.civilight.pro.feature.home.api.TrashKey

/** 숨긴 채 통째로 지운 프로젝트. 휴지통에는 보이지 않으므로 숨긴 프로젝트 목록이 보인다(되살릴 길이 여기뿐이다). */
internal fun hiddenTrash(all: List<TrashEntry>, hidden: Collection<String>): List<TrashEntry> =
    all.filter { it.kind == TrashKind.Project && it.projectId in hidden }.sortedByDescending { it.deletedAt }

/** 줄마다 프로젝트 이름을 적을지: 둘 이상의 프로젝트에서 지운 것이 섞여 있을 때. */
internal fun mixed(list: List<TrashEntry>): Boolean = list.filter { it.kind != TrashKind.Project }.mapNotNull { it.projectId }.distinct().size > 1

/** 둘째 줄: 「인물 · 28일 남음」, 프로젝트가 섞였으면 뒤에 프로젝트 이름. */
internal fun trashLine(e: TrashEntry, manuscript: String, now: Long, project: Boolean): String {
    val left = e.daysLeft(now)
    return listOfNotNull(
        e.listPlace(manuscript), if (left > 0) "${left}일 남음" else "곧 영구 삭제",
        e.projectTitle.takeIf { project && e.kind != TrashKind.Project && e.projectId != null && it.isNotBlank() },
    ).joinToString(" · ")
}

/** 휴지통: 지운 지 30일이 지나면 영구 삭제. 줄을 누르면 지금 영구 삭제(확인 창). */
@Composable
fun TrashScreen(key: TrashKey) {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val notice = LocalNotice.current
    val all by app.projects.trash.collectAsState()
    val metas by app.projects.projects.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val loaded by app.projects.loaded.collectAsState()
    val web = webEditing()
    val trasher = rememberTrasher(app)
    val list = remember(all, settings.hiddenProjects, key) { trashOf(all, settings.hiddenProjects, key.projectId) }
    val project = key.projectId == null && mixed(list)
    val now = remember(list) { System.currentTimeMillis() }
    // 새 버전에서 만든 프로젝트의 것은 되돌릴 수도 지울 수도 없다(통째로 지운 프로젝트는 된다).
    fun locked(e: TrashEntry) = web || e.kind != TrashKind.Project && e.projectId?.let(app.projects::isReadOnly) == true
    var more by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        val menu: @Composable RowScope.() -> Unit = {
            if (list.isNotEmpty()) Box {
                IconBtn(Ic.More, "더 보기", { more = true })
                CvMenu(more, { more = false }, listOf(MenuItem("휴지통 비우기", Ic.Trash, danger = true, enabled = list.any { !locked(it) }) { trasher.empty(list.filter { !locked(it) }) }), title = "더 보기")
            }
        }
        // 펼친 설정의 옆 칸에서는 위 막대가 제목을 그리지 않는다.
        if (LocalInPane.current) Box(Modifier.page().padding(top = 8.dp)) { Section("휴지통", line = false, action = menu) } else PageBar("휴지통", actions = menu)
        if (!loaded) return@Column
        if (list.isEmpty()) Column(Modifier.weight(1f).page().padding(top = 12.dp, bottom = LocalPaperBottom.current)) {
            CvEmpty("휴지통 비어 있음", "삭제한 것은 30일 동안 여기에 보관")
        }
        else LazyColumn(Modifier.weight(1f), rememberLazyListState().also { ScrollLight(it) }, contentPadding = pagePadding(top = 12.dp, horizontal = 0.dp)) {
            item("note", "note") { Moving { Text("30일 뒤 영구 삭제", Modifier.padding(bottom = 12.dp), style = Cv.type.plain, color = Cv.colors.sub) } }
            itemsIndexed(list, { _, e -> e.id }, { _, _ -> true }) { i, e ->
                val stuck = locked(e)
                Moving {
                    CvRow(
                        e.listName(), onClick = { if (stuck) notice.show(if (web) WEB_LOCKED else READ_ONLY) else trasher.purge(e) },
                        lead = { RowIcon(trashIcon(e, metas)) }, desc = trashLine(e, copy.manuscript, now, project), line = i > 0, clickLabel = "영구 삭제",
                        end = { RowAction("복원", { trasher.restore(e) }, enabled = !stuck, description = "${e.listName(24)} 복원") },
                    )
                }
            }
        }
    }
}

/** 지운 것의 종류 그림. 항목에는 종류의 이름만 적혀 있어 그 프로젝트의 종류에서 찾는다. */
private fun trashIcon(e: TrashEntry, metas: List<ProjectMeta>): ImageVector = when (e.kind) {
    TrashKind.Block, TrashKind.Chapter -> Ic.Pen
    TrashKind.Note -> Ic.Note
    TrashKind.Map -> Ic.Board
    TrashKind.Project -> Ic.Book
    else -> (metas.firstOrNull { it.id == e.projectId }?.categories ?: Category.Defaults).firstOrNull { it.name == e.place }?.let(::kindIcon) ?: Ic.Page
}
