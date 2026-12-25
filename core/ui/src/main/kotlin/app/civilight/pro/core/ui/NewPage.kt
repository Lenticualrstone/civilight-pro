package app.civilight.pro.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvChip
import app.civilight.pro.core.designsystem.CvField
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LabeledField
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.PickField
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.delay

/** 새 페이지 시트가 만든 것. [kind]가 null이면 장. */
class NewPage(val projectId: String, val id: String, val kind: String?) {
    val isChapter get() = kind == null
}

/** 새 페이지 시트를 여는 손잡이. 화면마다 [rememberNewPage]로 하나 두고 [open]을 부른다. */
class NewPageDoor internal constructor() {
    internal var ask by mutableStateOf<Ask?>(null)
    internal class Ask(val projectId: String?, val kind: String?, val fixed: Boolean, val title: String)

    /**
     * [projectId]가 null이면 먼저 프로젝트를 고른다. [kind] = 처음 고른 종류([NewChapter]는 장, null이면 인물).
     * [fixed]면 종류 칩을 보이지 않는다(「새 사건」 · 「새 인물」). [title] = 미리 채울 이름(검색 결과가 없을 때).
     */
    fun open(projectId: String?, kind: String? = null, fixed: Boolean = false, title: String = "") { ask = Ask(projectId, kind, fixed, title) }
}

/** 시트에서 적는 중인 것. */
private class NewPageDraft(title: String) {
    var name by mutableStateOf(title)
    var note by mutableStateOf("")
    var belongs by mutableStateOf<String?>(null)
    var year by mutableStateOf("")
    var approx by mutableStateOf(false)
    private var made = false

    fun ready(kind: String) = kind == NewChapter || name.isNotBlank()

    /** 두 번 눌러도 하나만. 만들 수 없으면 null. */
    fun make(store: ProjectStore, kind: String): NewPage? {
        if (!ready(kind) || made || store.readOnly) return null
        made = true
        if (kind == NewChapter) return NewPage(store.projectId, store.createChapter(name.trim()).id, null)
        val time = if (kind == Category.Event) EventTime(parseEventYear(year), approx, "") else null
        return NewPage(store.projectId, store.createPage(kind, name.trim(), belongs.takeIf { affiliationAllowed(kind) }, note.trim(), time).id, kind)
    }
}

/** 장을 뜻하는 종류 값(페이지 종류 id와 겹치지 않는다). */
const val NewChapter = "~chapter"

/**
 * 새 페이지: 종류 → 이름 → 한 줄 설명(선택) → 소속이나 때(선택) → 만들기. 접은 화면은 시트, 펼친 화면은 대화상자.
 * [onNewProject] = 프로젝트가 하나도 없을 때 누를 「새 프로젝트」.
 */
@Composable
fun rememberNewPage(app: AppContainer, onNewProject: () -> Unit = {}, onCreated: (NewPage) -> Unit): NewPageDoor {
    val door = remember { NewPageDoor() }
    // 닫히는 동안에도 속이 남아 있게.
    var last by remember { mutableStateOf<NewPageDoor.Ask?>(null) }
    val now = door.ask
    if (now != null) last = now
    val ask = last
    var picked by remember(ask) { mutableStateOf(ask?.projectId) }
    var kind by remember(ask) { mutableStateOf(ask?.kind ?: Category.Character) }
    val store = picked?.let { remember(it) { app.projects.open(it) } }
    val meta = store?.meta?.collectAsState()?.value
    val title = when {
        ask == null -> ""
        ask.projectId == null && store == null -> "프로젝트 선택"
        !ask.fixed -> "새 페이지"
        kind == NewChapter -> "새 장"
        else -> "새 ${meta?.categories?.firstOrNull { it.id == kind }?.name ?: Category.Defaults.firstOrNull { it.id == kind }?.name ?: "페이지"}"
    }
    val draft = remember(ask) { NewPageDraft(ask?.title.orEmpty()) }
    val make = { store?.let { draft.make(it, kind) }?.let { door.ask = null; onCreated(it) }; Unit }
    val button: (@Composable ColumnScope.() -> Unit)? = if (store == null) null else ({
        if (Cv.frame.wide) PrimaryButton("만들기", make, Modifier.align(Alignment.End), enabled = draft.ready(kind))
        else PrimaryButton("만들기", make, Modifier.fillMaxWidth(), enabled = draft.ready(kind))
    })
    // 자판이 올라와도 「만들기」가 보이게 아래에 붙인다. 낮은 창에서는 칸이 보일 자리가 먼저라 속에 둔다.
    val pinned = !Cv.frame.short
    CvSheet(now != null, { door.ask = null }, title, onBack = if (ask?.projectId == null && store != null) ({ picked = null }) else null, footer = button.takeIf { pinned }) {
        if (ask == null) return@CvSheet
        if (store == null) ProjectPick(app, { picked = it; draft.belongs = null }) { door.ask = null; onNewProject() }
        else {
            NewPageForm(store, kind, { kind = it }, ask.fixed, draft, make)
            if (!pinned) { Spacer(Modifier.padding(top = 16.dp)); button?.invoke(this) }
        }
    }
    return door
}

/** 어느 프로젝트에 만들지. 숨긴 것 · 보관한 것 · 읽기 전용인 것은 나오지 않는다. */
@Composable
private fun ColumnScope.ProjectPick(app: AppContainer, onPick: (String) -> Unit, onNew: () -> Unit) {
    val all by app.projects.projects.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val list = all.filter { it.id !in settings.hiddenProjects && !it.archived && !app.projects.isReadOnly(it.id) }.sortedByDescending { maxOf(it.openedAt, it.updatedAt) }
    if (list.isEmpty()) {
        Text("프로젝트 없음", style = Cv.type.note, color = Cv.colors.sub)
        Spacer(Modifier.padding(top = 16.dp))
        PrimaryButton("새 프로젝트", onNew, Modifier.fillMaxWidth())
    } else list.forEachIndexed { i, m ->
        CvRow(m.title, onClick = { onPick(m.id) }, lead = { ProjectFace(m) }, line = i > 0)
    }
}

@Composable
private fun NewPageForm(store: ProjectStore, kind: String, onKind: (String) -> Unit, fixed: Boolean, draft: NewPageDraft, make: () -> Unit) {
    val meta by store.meta.collectAsState()
    val pages by store.pages.collectAsState()
    val chapters by store.chapters.collectAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(180); runCatching { focus.requestFocus() } }

    val chapter = kind == NewChapter
    val event = kind == Category.Event

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (!fixed) {
            val kinds = listOf(NewChapter to "장") + meta?.categories.orEmpty().map { it.id to it.name }
            KindChips(kinds, kind) { if (it != kind) draft.belongs = null; onKind(it) }
        }
        LabeledField("이름") {
            // 저장소가 빈 장 제목에 붙이는 번호와 같게.
            val hint = if (chapter) "비워 두면 「${(chapters.maxOfOrNull { it.index } ?: -1) + 2}장」" else "이름"
            CvField(
                draft.name, { draft.name = it }, "이름", Modifier.focusRequester(focus), hint,
                options = KeyboardOptions(imeAction = if (chapter) ImeAction.Done else ImeAction.Next), actions = KeyboardActions(onDone = { make() }),
            )
        }
        if (event) LabeledField("연도 (선택)") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CvField(draft.year, { draft.year = filterEventYear(it) }, "연도", Modifier.weight(1f), "예: 320", options = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { make() }))
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CvChip("정확히", !draft.approx, { draft.approx = false })
                    CvChip("~경", draft.approx, { draft.approx = true })
                }
            }
        }
        else if (!chapter) LabeledField("한 줄 설명 (선택)") {
            CvField(draft.note, { draft.note = it }, "한 줄 설명", placeholder = noteHint(kind), options = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { make() }))
        }
        if (affiliationAllowed(kind)) {
            val options = remember(pages, kind) { belongOptions(pages, kind) }
            if (options.isNotEmpty()) LabeledField(affiliationLabel(kind)) { BelongField(options, draft.belongs) { draft.belongs = it } }
        }
    }
}

/** 종류 칩: 접은 화면은 석 줄 칸, 넓으면 한 줄에 되는 만큼. 칸의 폭은 모두 같다. */
@Composable
private fun KindChips(kinds: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val columns = if (maxWidth < 440.dp) 3 else 4
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        kinds.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (id, label) -> CvChip(label, id == selected, { onPick(id) }, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** 소속 후보 한 줄: 「등불조합」, 나라에 속한 세력이면 「북쪽 섬나라 › 등불조합」. */
class BelongOption(val id: String, val title: String, val label: String)

/** 소속(국가 › 세력)이나 상위 사건으로 고를 수 있는 것. 새 페이지 시트와 페이지의 속성이 같은 목록을 쓴다. */
fun belongOptions(pages: List<WikiPage>, kind: String, selfId: String? = null): List<BelongOption> =
    if (kind == Category.Event) eventParentOptions(pages, selfId).map { BelongOption(it.id, it.title, it.title) }
    else affiliationOptions(pages, kind, selfId).map { o -> BelongOption(o.page.id, o.page.title, o.parent?.let { "${it.title} › ${o.page.title}" } ?: o.page.title) }

/** 소속 고르는 칸(메뉴로 고름). */
@Composable
fun BelongField(options: List<BelongOption>, selected: String?, name: String = "소속", onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        PickField(options.firstOrNull { it.id == selected }?.label, "고르지 않음", name, { open = true })
        CvMenu(
            open, { open = false },
            listOf(MenuItem("고르지 않음", checked = selected == null) { onPick(null) }) + options.map { o -> MenuItem(o.label, checked = o.id == selected) { onPick(o.id) } },
            title = name, width = 320.dp,
        )
    }
}

private fun noteHint(kind: String) = when (kind) {
    Category.Character -> "예: 북항의 등지기"
    Category.Nation -> "예: 북쪽 섬나라"
    Category.Faction -> "예: 안개 속 항로를 파는 조합"
    Category.Place -> "예: 북해의 큰 항구"
    Category.Term -> "예: 안개 속에서 들리는 목소리"
    else -> "예: 짧은 소개"
}
