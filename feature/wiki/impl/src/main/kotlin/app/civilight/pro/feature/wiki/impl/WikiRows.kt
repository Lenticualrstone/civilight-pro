package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvNotice
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.MenuPlace
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalLinkDoor
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.PageMark
import app.civilight.pro.core.ui.Shell
import app.civilight.pro.core.ui.Tones
import app.civilight.pro.core.ui.Trasher
import app.civilight.pro.core.ui.rememberTrasher
import app.civilight.pro.core.ui.shared
import app.civilight.pro.core.ui.sharedText
import app.civilight.pro.feature.home.api.ArchiveKey
import app.civilight.pro.feature.home.api.ProjectSettingsKey
import app.civilight.pro.feature.wiki.api.PageKey

/** 화면의 큰 제목. */
@Composable
internal fun PageTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = Cv.type.title, color = Cv.colors.on)

/** 목록의 줄에서 할 수 있는 일(꾹 누르면 나오는 메뉴). 위키 첫 화면 · 종류 목록 · 타임라인이 함께 쓴다. */
internal class PageActions(
    private val store: ProjectStore,
    private val readOnly: Boolean,
    private val copy: AppCopy,
    private val shell: Shell,
    private val trasher: Trasher,
    private val notice: CvNotice,
    private val open: (WikiPage) -> Unit,
) {
    /** [more] = 이 목록에만 있는 일(타임라인의 위로 · 아래로). */
    fun items(p: WikiPage, more: List<MenuItem> = emptyList()): List<MenuItem> = buildList {
        add(MenuItem("열기", Ic.Page) { open(p) })
        add(MenuItem("옆에서 보기", Ic.Panel) { shell.peek(PageKey(store.projectId, p.id)) })
        if (readOnly) return@buildList
        addAll(more)
        add(MenuItem(if (p.favorite) copy.favoriteRemove else copy.favoriteAdd, if (p.favorite) Ic.StarOn else Ic.Star) { edit(p.id) { it.copy(favorite = !p.favorite) } })
        add(MenuItem("${copy.archived}으로 이동", Ic.Book) { archive(p) })
        add(MenuItem("삭제", Ic.Trash, danger = true) { trasher.page(store, p) })
    }

    // 메뉴가 떠 있는 동안 바뀐 것을 옛 모습으로 덮지 않게, 고치는 순간의 페이지에서 시작한다.
    private fun edit(id: String, change: (WikiPage) -> WikiPage) { store.page(id)?.let { store.updatePage(change(it)) } }

    private fun archive(p: WikiPage) {
        if (!store.setPageArchived(p.id, true)) { notice.show("보관하지 못함 · 읽기 전용이거나 저장할 수 없음"); return }
        notice.show("「${p.title}」 보관함으로 이동됨", "되돌리기") { store.setPageArchived(p.id, false) }
    }
}

@Composable
internal fun rememberPageActions(store: ProjectStore, readOnly: Boolean): PageActions {
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val shell = LocalShell.current
    val notice = LocalNotice.current
    val trasher = rememberTrasher(LocalAppContainer.current)
    return remember(store, readOnly, copy, shell, trasher, notice, nav) {
        PageActions(store, readOnly, copy, shell, trasher, notice) { nav.go(PageKey(store.projectId, it.id)) }
    }
}

/** 페이지 한 줄: 얼굴이나 아이콘 · 이름 · 한 줄 설명. 즐겨찾기는 줄 끝의 별. */
@Composable
internal fun PageRow(
    page: WikiPage, store: ProjectStore, tones: Tones, actions: PageActions, onClick: () -> Unit, modifier: Modifier = Modifier,
    desc: String = page.subtitle, trail: String? = null, line: Boolean = false, selected: Boolean = false,
) {
    var menu by remember { mutableStateOf(false) }
    val face = if (Cv.frame.wide) 36.dp else 40.dp
    Box(modifier) {
        CvRow(
            page.title, onClick = onClick, onLongClick = { menu = true }, longLabel = "메뉴 열기",
            lead = { PageMark(page, store, tones, Modifier.shared("face-${page.id}"), face) },
            desc = desc.ifBlank { null }, trail = trail, end = favoriteMark(page), selected = selected, line = line, minHeight = 64.dp,
            titleModifier = Modifier.sharedText("name-${page.id}", Cv.type.item, Cv.type.title),
        )
        CvMenu(menu, { menu = false }, actions.items(page), MenuPlace.Block, page.title)
    }
}

/** 줄 끝의 별. 누르는 것이 아니라 표시라서 줄의 폭만 차지한다. */
internal fun favoriteMark(page: WikiPage): (@Composable RowScope.() -> Unit)? =
    if (page.favorite) ({ RowIcon(Ic.StarOn, Cv.colors.gold) }) else null

/** 위 막대의 「더 보기」: 웹 연결, 이 목록의 정렬([sorts]) 뒤에 페이지 종류 편집 · 보관함. */
@Composable
internal fun WikiMore(projectId: String, readOnly: Boolean, sorts: List<MenuItem> = emptyList()) {
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val link = LocalLinkDoor.current
    var open by remember { mutableStateOf(false) }
    Box {
        IconBtn(Ic.More, "더 보기", { open = true })
        CvMenu(
            open, { open = false },
            listOfNotNull(link?.let { MenuItem(it.title, Ic.Globe) { it.start() } }) + sorts + listOfNotNull(
                if (readOnly) null else MenuItem("페이지 종류 편집") { nav.go(ProjectSettingsKey(projectId)) },
                MenuItem(copy.archived) { nav.go(ArchiveKey(projectId)) },
            ),
            title = "더 보기",
        )
    }
}
