package app.civilight.pro.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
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
import app.civilight.pro.core.designsystem.LabeledField
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.PickField
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.WikiPage
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** 새 페이지 시트가 만든 것. [kind]가 null이면 장. */
class NewPage(val projectId: String, val id: String, val kind: String?) {
    val isChapter get() = kind == null
}

/** 새 페이지 시트를 여는 손잡이. 화면마다 [rememberNewPage]로 하나 두고 [open]을 부른다. */
class NewPageDoor internal constructor() {
    internal var ask by mutableStateOf<Ask?>(null)
    /** 연 것 하나. 같은 곳을 다시 열어도 새 물음이다(만든 뒤에 옛 초안을 붙들지 않게). */
    internal class Ask(val projectId: String?, val kind: String?, val fixed: Boolean, val title: String) { val key = listOf(projectId.orEmpty(), kind.orEmpty(), fixed.toString(), title) }
    /** 만들기 전에 닫은 것. 같은 곳을 다시 열면 쓰던 글이 그대로 있다(시안 「취소 · 쓴 글은 남아 있음」). 미리 채운 이름이 다르면 다른 초안이다. */
    private val drafts = LinkedHashMap<List<String>, NewPageDraft>()
    internal fun draft(ask: Ask): NewPageDraft = drafts.getOrPut(ask.key) { NewPageDraft(ask.title, ask.kind ?: Category.Character) }
    internal fun forget(ask: Ask) { drafts.remove(ask.key) }

    /**
     * [projectId]가 null이면 먼저 프로젝트를 고른다. [kind] = 처음 고른 종류([NewChapter]는 장, null이면 인물).
     * [fixed]면 종류 칩을 보이지 않는다(「새 사건」 · 「새 인물」). [title] = 미리 채울 이름(검색 결과가 없을 때).
     */
    fun open(projectId: String?, kind: String? = null, fixed: Boolean = false, title: String = "") { ask = Ask(projectId, kind, fixed, title) }

    internal fun kept(): List<String> = drafts.filterValues { it.written }.flatMap { (key, d) ->
        key + listOf(d.kind, d.name, d.note, d.belongs.orEmpty(), d.year, d.approx.toString())
    }
    internal fun restore(all: List<String>) = all.chunked(10).filter { it.size == 10 }.forEach { k ->
        draft(Ask(k[0].ifEmpty { null }, k[1].ifEmpty { null }, k[2].toBoolean(), k[3])).apply { kind = k[4]; name = k[5]; note = k[6]; belongs = k[7].ifEmpty { null }; year = k[8]; approx = k[9].toBoolean() }
    }
}

/** 화면을 떠났다 오거나 앱이 되살아나도 쓰던 글이 남게. */
internal val DoorKeep = listSaver<NewPageDoor, String>({ d -> d.kept() }, { NewPageDoor().apply { restore(it) } })

/** 시트에서 적는 중인 것. */
internal class NewPageDraft(private val given: String, kind: String) {
    var kind by mutableStateOf(kind)
    var name by mutableStateOf(given)
    var note by mutableStateOf("")
    var belongs by mutableStateOf<String?>(null)
    var year by mutableStateOf("")
    var approx by mutableStateOf(false)
    private var made = false

    /** 사람이 적은 것이 있는지. */
    val written get() = !made && (name != given || note.isNotEmpty() || belongs != null || year.isNotEmpty() || approx)

    fun ready(kind: String) = kind == NewChapter || name.isNotBlank()

    /** 두 번 눌러도 하나만. 만들 수 없으면 null. */
    fun make(store: ProjectStore, kind: String): NewPage? {
        if (!ready(kind) || made || store.readOnly) return null
        made = true
        if (kind == NewChapter) return NewPage(store.projectId, store.createChapter(name.trim()).id.also(Opening::mark), null)
        val time = if (kind == Category.Event) EventTime(parseEventYear(year), approx, "") else null
        return NewPage(store.projectId, store.createPage(kind, name.trim(), belongs.takeIf { b -> affiliationAllowed(kind) && belongOptions(store.pages.value, kind).any { it.id == b } }, note.trim(), time).id.also(Opening::mark), kind)
    }
}

/**
 * 새 장: 이름을 묻지 않고 바로 만든다. 번호는 저절로 붙고, 이름은 장의 제목에서 고친다. 잘못 만들었으면 알림의 「되돌리기」.
 * [onMade] = 만든 장을 연다(그 화면이 커서를 받는다). [onGone] = 되돌려 없어진 장의 화면에 있으면 나온다.
 */
@Composable
fun rememberNewChapter(store: ProjectStore, onMade: (String) -> Unit, onGone: (String) -> Unit): () -> Unit {
    val notice = LocalNotice.current
    val session = LocalAppContainer.current.session
    val web by rememberUpdatedState(webEditing())
    val made by rememberUpdatedState(onMade)
    val gone by rememberUpdatedState(onGone)
    return remember(store) {
        var last: TimeMark? = null
        lambda@{
            if (store.readOnly) { notice.show(if (web) "웹에서 편집 중 · 연결을 끊은 뒤 가능" else "읽기 전용 · 바꾸지 않음"); return@lambda }
            // 잇달아 두 번 눌러도 하나만.
            if (last?.let { it.elapsedNow() < 600.milliseconds } == true) return@lambda
            last = TimeSource.Monotonic.markNow()
            val c = store.createChapter("")
            Opening.mark(c.id)
            made(c.id)
            notice.show("새 장 추가됨", "되돌리기") {
                val blank = store.blocks(c.id).value.isEmpty()
                // 아직 보내지 않은 글은 휴지통에 담기지 않는다. 장을 남겨 그 글을 지킨다.
                if (!session.draft(c.id)?.text.isNullOrBlank()) notice.show("되돌리지 않음 · 새 장에 쓰던 글이 있음")
                else if (store.deleteChapter(c.id) == null) notice.show("되돌리지 못함 · 읽기 전용이거나 웹에서 편집 중")
                else { gone(c.id); if (!blank) notice.show("새 장 되돌림 · 쓴 글은 휴지통에") }
            }
        }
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
    val door = rememberSaveable(saver = DoorKeep) { NewPageDoor() }
    // 닫히는 동안에도 속이 남아 있게.
    var last by remember { mutableStateOf<NewPageDoor.Ask?>(null) }
    val now = door.ask
    if (now != null) last = now
    val ask = last
    var picked by remember(ask) { mutableStateOf(ask?.projectId) }
    val draft = remember(door, ask) { if (ask != null) door.draft(ask) else NewPageDraft("", Category.Character) }
    val kind = draft.kind
    val store = picked?.let { remember(it) { app.projects.open(it) } }
    val meta = store?.meta?.collectAsState()?.value
    val title = when {
        ask == null -> ""
        ask.projectId == null && store == null -> "프로젝트 선택"
        !ask.fixed -> "새 페이지"
        kind == NewChapter -> "새 장"
        else -> "새 ${meta?.categories?.firstOrNull { it.id == kind }?.name ?: Category.Defaults.firstOrNull { it.id == kind }?.name ?: "페이지"}"
    }
    val notice = LocalNotice.current
    val web = webEditing()
    val make = {
        // 적는 사이에 웹에서 편집을 시작했으면 적은 글은 그대로 두고 까닭을 말한다.
        if (store?.readOnly == true && draft.ready(kind)) notice.show(if (web) "웹에서 편집 중 · 연결을 끊은 뒤 가능" else "읽기 전용 · 바꾸지 않음")
        store?.let { draft.make(it, kind) }?.let { made ->
            if (ask != null) door.forget(ask)
            door.ask = null; onCreated(made)
        }
        Unit
    }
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
            NewPageForm(store, kind, { draft.kind = it }, ask.fixed, draft, make)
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
    // 시트와 키보드가 한 번에 올라오게 열리는 것과 동시에.
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val chapter = kind == NewChapter
    val event = kind == Category.Event

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (!fixed) {
            val kinds = listOf(NewChapter to "장") + meta?.categories.orEmpty().map { it.id to it.name }
            KindChips(kinds, kind) { if (it != kind) draft.belongs = null; onKind(it) }
        }
        // 같은 이름은 알리기만 한다. 만들기는 막지 않는다.
        val twin = remember(pages, meta, kind, draft.name) {
            val name = draft.name.trim()
            if (chapter || name.isEmpty() || pages.none { it.kind == kind && it.title.trim() == name }) null
            else (meta?.categories?.firstOrNull { it.id == kind }?.name ?: "페이지").let { "같은 이름의 $it 있음" }
        }
        LabeledField("이름") {
            // 저장소가 빈 장 제목에 붙이는 번호와 같게.
            val hint = if (chapter) "비워 두면 「${(chapters.maxOfOrNull { it.index } ?: -1) + 2}장」" else "이름"
            CvField(
                draft.name, { draft.name = it }, "이름", Modifier.focusRequester(focus), hint, error = twin,
                options = KeyboardOptions(imeAction = if (chapter) ImeAction.Done else ImeAction.Next), actions = KeyboardActions(onDone = { make() }),
            )
        }
        if (event) LabeledField("연도") {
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
            if (options.isNotEmpty()) LabeledField(affiliationLabel(kind)) {
                if (event) BelongField(options, draft.belongs, "상위 사건", "선택 안 함") { draft.belongs = it } else BelongField(options, draft.belongs) { draft.belongs = it }
            }
        }
    }
}

/** 종류 칩: 좁으면 같은 폭의 세 칸씩, 넓으면 글 폭대로 한 줄에 되는 만큼. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KindChips(kinds: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    if (maxWidth >= 440.dp) {
        FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { kinds.forEach { (id, label) -> CvChip(label, id == selected, { onPick(id) }) } }
        return@BoxWithConstraints
    }
    val columns = 3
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
fun BelongField(options: List<BelongOption>, selected: String?, name: String = "소속", none: String = "고르지 않음", onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        PickField(options.firstOrNull { it.id == selected }?.label, none, name, { open = true })
        CvMenu(
            open, { open = false },
            listOf(MenuItem(none, checked = selected == null) { onPick(null) }) + options.map { o -> MenuItem(o.label, checked = o.id == selected) { onPick(o.id) } },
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
