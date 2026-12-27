package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvField
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LabeledField
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.CategoryIcon
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.kindIcon

/** 종류를 지울 때 남은 페이지가 옮겨 가는 곳. 보통 종류처럼 파일에 적혀 이전 앱과 웹에서도 그대로 보인다. */
internal const val NO_KIND = "none"

/** 지울 수 있는지. 인물은 원고의 화자, 사건은 타임라인이 기대고 있어 지우지 않는다. 「종류 없음」은 비었을 때만. */
internal fun canRemove(c: Category, pages: Int): Boolean = c.id != Category.Character && c.id != Category.Event && (c.id != NO_KIND || pages == 0)

/** 지운 뒤의 종류 목록. 옮길 페이지가 있으면 맨 뒤에 「종류 없음」을 둔다. */
internal fun withoutKind(list: List<Category>, id: String, moved: Boolean): List<Category> {
    val rest = list.filter { it.id != id }
    return if (moved && rest.none { it.id == NO_KIND }) rest + Category(NO_KIND, "종류 없음", CategoryIcon.Generic) else rest
}

/** 되돌린 뒤의 종류 목록: 있던 자리에 다시 넣는다. */
internal fun withKindBack(list: List<Category>, c: Category, at: Int): List<Category> =
    if (list.any { it.id == c.id }) list else list.toMutableList().apply { add(at.coerceIn(0, size), c) }

private const val NEW = ""

/** 페이지 종류: 목록에서 고르면 같은 시트 안에서 이름과 아이콘을 고친다. */
@Composable
internal fun KindsSheet(open: Boolean, m: ProjectMeta, store: ProjectStore, door: ProjectDoor, onDismiss: () -> Unit) {
    val confirm = LocalConfirm.current
    val notice = LocalNotice.current
    val pages by store.pages.collectAsState()
    val counts = remember(pages) { pages.groupingBy { it.kind }.eachCount() }
    // null = 목록, "" = 새 종류, 그 밖 = 고치는 종류의 id
    var at by rememberSaveable { mutableStateOf<String?>(null) }
    // 다시 열 때 목록부터. 닫히는 동안에는 보던 것이 그대로 있다.
    var was by rememberSaveable { mutableStateOf(open) }
    if (was != open) { was = open; if (open) at = null }
    val now = m.categories.firstOrNull { it.id == at }
    val listing = at == null || (at != NEW && now == null)

    fun remove(c: Category) {
        val moved = pages.filter { it.kind == c.id }
        confirm.ask("종류 「${c.name}」 삭제", if (moved.isEmpty()) "페이지 없음" else "페이지 ${moved.size}개는 「종류 없음」으로 이동", "삭제", danger = true) {
            val index = m.categories.indexOfFirst { it.id == c.id }
            val fresh = m.categories.none { it.id == NO_KIND }
            at = null
            door.edit(m.id, {
                move(store, moved, c.id, NO_KIND)
                notice.show("종류 「${c.name}」 삭제됨", "되돌리기") {
                    door.edit(m.id, {
                        // 그 사이 다른 종류로 옮긴 페이지는 그대로 둔다.
                        move(store, moved, NO_KIND, c.id)
                        // 「종류 없음」은 페이지를 다시 옮긴 뒤에 비었으면 뺀다.
                        if (fresh && store.pages.value.none { it.kind == NO_KIND }) door.edit(m.id) { x -> x.copy(categories = x.categories.filter { it.id != NO_KIND }) }
                    }) { x -> x.copy(categories = withKindBack(x.categories, c, index)) }
                }
            }) { x -> x.copy(categories = withoutKind(x.categories, c.id, moved.isNotEmpty())) }
        }
    }

    CvSheet(open, onDismiss, if (listing) "페이지 종류" else if (now == null) "새 종류" else "종류 편집", onBack = if (listing) null else ({ at = null })) {
        val which = if (listing) null else at
        key(which) {
            if (which == null) Column(Modifier.fillMaxWidth()) {
                m.categories.forEachIndexed { i, c -> CvRow(c.name, onClick = { at = c.id }, lead = { RowIcon(kindIcon(c)) }, trail = "${counts[c.id] ?: 0}", line = i > 0, minHeight = 48.dp) }
                QuietButton("새 종류", { at = NEW }, Modifier.padding(top = 8.dp), Ic.Plus, edge = EdgeAlign.Start)
            } else {
                val c = m.categories.firstOrNull { it.id == which }
                KindForm(c, canRemove = c != null && canRemove(c, counts[c.id] ?: 0), onRemove = { if (c != null) remove(c) }) { name, icon ->
                    at = null
                    door.edit(m.id) { x ->
                        if (c == null) x.copy(categories = x.categories + Category(Ids.category(), name, icon))
                        else x.copy(categories = x.categories.map { if (it.id == c.id) it.copy(name = name, icon = icon) else it })
                    }
                }
            }
        }
    }
}

private fun move(store: ProjectStore, pages: List<WikiPage>, from: String, to: String) = pages.forEach { p -> store.page(p.id)?.takeIf { it.kind == from }?.let { store.updatePage(it.copy(kind = to)) } }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KindForm(now: Category?, canRemove: Boolean, onRemove: () -> Unit, onSave: (String, String) -> Unit) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    val c = Cv.colors
    var name by rememberSaveable { mutableStateOf(now?.name.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(now?.icon ?: CategoryIcon.Generic) }
    val ready = name.isNotBlank()
    fun done() { if (ready) onSave(name.trim(), icon) }
    LabeledField("이름") {
        CvField(name, { name = it }, "이름", placeholder = "예: 종족", options = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { done() }))
    }
    LabeledField("아이콘") {
        FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((key, label) in KindIcons) {
                val on = key == icon
                Box(
                    Modifier.size(48.dp).tap(CircleShape, { icon = key }, role = Role.RadioButton).background(c.fill, CircleShape)
                        .then(if (on) Modifier.border(2.dp, c.on, CircleShape) else Modifier).semantics { contentDescription = label; selected = on },
                    contentAlignment = Alignment.Center,
                ) { Icon(Ic.category(key), null, Modifier.size(20.dp), tint = if (on) c.on else c.sub) }
            }
        }
    }
    val save: @Composable (Modifier) -> Unit = { m -> PrimaryButton("저장", { done() }, m, enabled = ready) }
    if (Cv.frame.wide) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        if (canRemove) QuietButton("삭제", onRemove, icon = Ic.Trash, edge = EdgeAlign.Start) else Box(Modifier)
        save(Modifier)
    } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        save(Modifier.fillMaxWidth())
        if (canRemove) QuietButton("삭제", onRemove, Modifier.fillMaxWidth(), Ic.Trash)
    }
}

private val KindIcons = listOf(
    CategoryIcon.Generic to "글줄", CategoryIcon.Person to "사람", CategoryIcon.Flag to "깃발", CategoryIcon.Shield to "방패", CategoryIcon.Pin to "자리",
    CategoryIcon.Book to "책", CategoryIcon.Event to "시계", "star" to "별", "diamond" to "물방울",
)
