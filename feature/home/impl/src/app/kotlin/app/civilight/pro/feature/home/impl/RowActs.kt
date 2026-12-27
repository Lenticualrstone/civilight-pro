package app.civilight.pro.feature.home.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.CvNotice
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.navigation.Navigator
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.Trasher
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.chapterName
import app.civilight.pro.core.ui.rememberTrasher
import app.civilight.pro.core.ui.webEditing
import app.civilight.pro.feature.mindmap.api.NodesKey

/** 프로젝트 홈의 장과 즐겨찾기를 꾹 누르면 나오는 일. 원고 목록 · 위키 페이지의 「더 보기」와 같은 일을 같은 말로 한다. */
@Stable
internal class RowActs(private val store: ProjectStore, private val nav: Navigator, private val notice: CvNotice, private val trasher: Trasher, private val copy: () -> AppCopy, private val web: () -> Boolean) {
    /** 이름을 바꾸는 중인 장과 그 차례. */
    var renaming by mutableStateOf<Pair<Int, Chapter>?>(null)

    fun chapter(live: List<Chapter>, i: Int, c: Chapter): List<MenuItem> = buildList {
        add(MenuItem("이름 변경", Ic.Pen) { renaming = i to c })
        if (live.size > 1) addAll(stepItems(i, live.size) { step(live.map { it.id }, c.id, i + it) })
        add(MenuItem(copy().toArchive, Ic.Book) {
            tell(store.setChapterArchived(c.id, true)) { notice.show("${copy().toArchive}됨", "되돌리기") { tell(store.setChapterArchived(c.id, false)) {} } }
        })
        add(MenuItem("삭제", Ic.Trash, danger = true) { trasher.chapter(store, c.copy(index = i), store.chapterStats.value[c.id]?.blocks ?: c.order.size) })
    }

    /** [steps] = 차례를 옮기는 줄. 하나뿐이면 비어 있다. */
    fun star(p: WikiPage, steps: List<MenuItem>, readOnly: Boolean): List<MenuItem> = buildList {
        add(MenuItem("${copy().nodes}에서 보기", Ic.Board) { nav.switchTo(NodesKey(store.projectId, focusPageId = p.id)) })
        if (readOnly || store.pageReadOnly(p.id)) return@buildList
        add(MenuItem(copy().favoriteRemove, Ic.StarOn) { tell(store.page(p.id)?.let { store.updatePage(it.copy(favorite = false)) } == true) {} })
        addAll(steps)
        add(MenuItem(copy().toArchive, Ic.Book) {
            tell(store.setPageArchived(p.id, true)) { notice.show("「${p.title.ifBlank { "제목 없음" }}」 ${copy().toArchive}됨", "되돌리기") { tell(store.setPageArchived(p.id, false)) {} } }
        })
        add(MenuItem("삭제", Ic.Trash, danger = true) { trasher.page(store, p) })
    }

    fun rename(i: Int, c: Chapter, name: String) = tell(store.renameChapter(c.id, name.ifEmpty { chapterLabel(i, "") })) {}

    private fun step(before: List<String>, id: String, to: Int) {
        val next = movedTo(before, id, to) ?: return
        tell(store.reorderChapters(next)) { notice.show("순서 변경됨", "되돌리기") { tell(store.reorderChapters(before)) {} } }
    }

    private fun tell(ok: Boolean, done: () -> Unit) { if (ok) done() else notice.show(if (web()) WEB_LOCKED else READ_ONLY) }
}

@Composable
internal fun rememberRowActs(store: ProjectStore): RowActs {
    val nav = LocalNavigator.current
    val notice = LocalNotice.current
    val trasher = rememberTrasher(LocalAppContainer.current)
    val copy = rememberUpdatedState(LocalAppCopy.current)
    val web = rememberUpdatedState(webEditing())
    val acts = remember(store, nav, notice, trasher) { RowActs(store, nav, notice, trasher, { copy.value }) { web.value } }
    // 닫히는 동안에도 속이 남아 있게.
    var last by remember { mutableStateOf<Pair<Int, Chapter>?>(null) }
    val now = acts.renaming
    if (now != null) last = now
    RenameSheet(now != null, chapterName(last?.second?.title.orEmpty()), null, { acts.renaming = null }, "장 이름 변경", required = false) { t, _ -> last?.let { (i, c) -> acts.rename(i, c, t) } }
    return acts
}
