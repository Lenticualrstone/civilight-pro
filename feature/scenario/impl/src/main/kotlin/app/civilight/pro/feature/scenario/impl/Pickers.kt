package app.civilight.pro.feature.scenario.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvField
import app.civilight.pro.core.designsystem.CvMenuPanel
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvSearch
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Face
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LabeledField
import app.civilight.pro.core.designsystem.MenuPlace
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.RowCheck
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.checkSeat
import app.civilight.pro.core.designsystem.checkSlide
import app.civilight.pro.core.designsystem.rememberPickSlide
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.format.SearchText
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.PageFace
import app.civilight.pro.core.ui.PageMark
import app.civilight.pro.core.ui.Tones
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.chapterName
import app.civilight.pro.core.ui.koreanCollator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 메뉴의 한 줄(앞자리에 무엇이든). 고른 줄은 열 때 보이는 데까지 넘겨 준다. */
@Composable
internal fun PanelRow(text: String, onClick: () -> Unit, on: Boolean? = null, tall: Boolean = false, modifier: Modifier = Modifier, check: Boolean = true, lead: @Composable () -> Unit) {
    val here = remember { BringIntoViewRequester() }
    if (on == true) LaunchedEffect(Unit) { here.bringIntoView() }
    Row(
        modifier.fillMaxWidth().bringIntoViewRequester(here).tap(RoundedCornerShape(0.dp), onClick).semantics { if (on != null) selected = on }
            .heightIn(min = if (tall) 56.dp else 48.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        lead()
        Text(text, Modifier.weight(1f), style = if (on == true) Cv.type.strong else Cv.type.plain, color = Cv.colors.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (on != null) { if (check) RowCheck(on) else Spacer(Modifier.width(24.dp)) }
    }
}

/** 위 막대의 장 제목 아래: 다른 장으로, 새 장, 순서 변경. */
@Composable
internal fun ChapterMenu(open: Boolean, onDismiss: () -> Unit, chapters: List<Chapter>, now: String, edit: Boolean, onOpen: (Chapter) -> Unit, onNew: () -> Unit, onOrder: () -> Unit) =
    CvMenuPanel(open, onDismiss, title = "장 목록", width = 280.dp) { close ->
        // 다른 장을 누르면 체크가 먼저 그 줄로 옮겨 가고, 메뉴가 접히면서 장이 바뀐다.
        val slide = rememberPickSlide()
        val scope = rememberCoroutineScope()
        val wait = if (Cv.reducedMotion) 0L else 150L
        var pick by remember(now) { mutableStateOf(now) }
        val going = remember { arrayOfNulls<Job>(1) }
        Column(Modifier.checkSlide(slide, pick)) {
            chapters.forEachIndexed { i, x ->
                PanelRow(chapterLabel(i, x.title), {
                    going[0]?.cancel()
                    if (x.id == now) { pick = now; close() } else { pick = x.id; going[0] = scope.launch { delay(wait); close(); onOpen(x) } }
                }, on = x.id == pick, modifier = Modifier.checkSeat(slide, x.id), check = false) { RowIcon(Ic.Pen) }
            }
        }
        if (edit) {
            PanelRow("새 장", { close(); onNew() }) { RowIcon(Ic.Plus) }
            if (chapters.size > 1) PanelRow("순서 변경", { close(); onOrder() }) { RowIcon(Ic.Swap) }
        }
    }

/** 쓴 대사의 화자 바꾸기: 이 장의 화자들과 「다른 인물」. 블록을 덮지 않는다. */
@Composable
internal fun VoiceMenu(open: Boolean, onDismiss: () -> Unit, voices: List<String>, now: String?, cast: Cast, onPick: (String, face: Rect?) -> Unit, onOther: () -> Unit) =
    CvMenuPanel(open, onDismiss, MenuPlace.Block, "화자 변경") { close ->
        for (id in voices) {
            val at = remember(id) { arrayOfNulls<LayoutCoordinates>(1) }
            PanelRow(cast.name(id), { val from = at[0]?.takeIf { it.isAttached }?.boundsInWindow(); close(); onPick(id, from) }, on = id == now, tall = true) { SpeakerFace(cast.of(id, 32.dp), 32.dp, Modifier.onPlaced { at[0] = it }) }
        }
        PanelRow("다른 인물", { close(); onOther() }, tall = true) { Face("", Cv.colors.plain, size = 32.dp) }
    }

/** 전체 화자 목록: 이 장의 화자 먼저, 나머지 인물은 이름 차례. */
@Composable
internal fun SpeakerSheet(
    open: Boolean, onDismiss: () -> Unit, store: ProjectStore, tones: Tones, voices: List<WikiPage>, people: List<WikiPage>, now: String?,
    onPick: (WikiPage) -> Unit, onNew: (name: String) -> Unit,
) = CvSheet(open, onDismiss, "화자", scroll = false) {
    var find by remember { mutableStateOf("") }
    val others = remember(voices, people) { val v = voices.map { it.id }.toSet(); val by = koreanCollator(); people.filter { it.id !in v }.sortedWith { a, b -> by.compare(a.title, b.title) } }
    val q = find.trim()
    val mine = SearchText.pick(voices, q, { it.title })
    val rest = SearchText.pick(others, q, { it.title }, { it.subtitle })
    if (voices.size + people.size > 0) CvSearch(find, { find = it }, "이름으로 검색")
    LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
        fun group(title: String, list: List<WikiPage>) {
            if (list.isEmpty()) return
            item("~$title") { Text(title, Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() }, style = Cv.type.caption, color = Cv.colors.sub) }
            items(list, { it.id }) { p ->
                CvRow(p.title.ifBlank { "이름 없음" }, onClick = { onPick(p) }, lead = { PageFace(p, store, tones, size = 40.dp, ring = p.id == now) }, desc = p.subtitle.ifBlank { null }, end = { RowCheck(p.id == now) }, selected = false, minHeight = 64.dp)
            }
        }
        group("이 장의 화자", mine)
        group(if (voices.isEmpty()) "인물" else "다른 인물", rest)
        if (q.isNotEmpty() && mine.isEmpty() && rest.isEmpty()) item("~없음") { Text("「$q」 없음", Modifier.padding(vertical = 20.dp), style = Cv.type.note, color = Cv.colors.sub) }
        item("~새 인물") { QuietButton(if (q.isNotEmpty() && mine.isEmpty() && rest.isEmpty()) "「$q」 새 인물로 추가" else "새 인물", { onNew(if (mine.isEmpty() && rest.isEmpty()) q else "") }, icon = Ic.Plus, edge = EdgeAlign.Start) }
    }
}

/** 페이지 고르기: 지침의 링크, 넓은 화면의 사이드 보기. */
@Composable
internal fun PageSheet(open: Boolean, onDismiss: () -> Unit, title: String, store: ProjectStore, tones: Tones, pages: List<WikiPage>, onPick: (WikiPage) -> Unit) = CvSheet(open, onDismiss, title, scroll = false) {
    var find by remember { mutableStateOf("") }
    val all = remember(pages) { val by = koreanCollator(); pages.filter { !it.archived && it.title.isNotBlank() }.sortedWith { a, b -> by.compare(a.title, b.title) } }
    val q = find.trim()
    val shown = SearchText.pick(all, q, { it.title })
    CvSearch(find, { find = it }, "페이지 이름으로 검색")
    LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
        if (shown.isEmpty()) item { Text(if (all.isEmpty()) "아직 페이지 없음" else "「$q」 없음", Modifier.padding(vertical = 20.dp), style = Cv.type.note, color = Cv.colors.sub) }
        items(shown, { it.id }) { p -> CvRow(p.title, onClick = { onPick(p) }, lead = { PageMark(p, store, tones) }, desc = p.subtitle.ifBlank { null }) }
    }
}

/** 블록을 보낼 장 고르기. 지금 장([now])은 없다. 받은 장의 맨 끝에 놓인다. */
@Composable
internal fun SendSheet(open: Boolean, onDismiss: () -> Unit, live: List<Chapter>, now: String, onPick: (Chapter) -> Unit) = CvSheet(open, onDismiss, "다른 장으로 옮기기", scroll = false) {
    LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
        items(live.withIndex().filter { it.value.id != now }, { it.value.id }) { (i, c) -> CvRow(chapterLabel(i, c.title), onClick = { onPick(c) }, lead = { RowIcon(Ic.Pen) }, clickLabel = "이 장의 끝으로 옮기기") }
    }
}

/** 장 이름 변경. 번호는 순서에서 나오므로 이름만 고친다. */
@Composable
internal fun RenameSheet(chapter: Chapter?, onDismiss: () -> Unit, onSave: (Chapter, String) -> Unit) {
    // 열 때만 새로 채운다 — 닫히는 동안 쓴 이름이 먼저 지워져 보이지 않게.
    var kept by remember { mutableStateOf<Chapter?>(null) }
    var text by remember { mutableStateOf("") }
    val was = remember { booleanArrayOf(false) }
    if (chapter != null && !was[0]) { kept = chapter; text = chapterName(chapter.title) }
    was[0] = chapter != null
    fun save() { kept?.let { onSave(it, text.trim()) }; onDismiss() }
    CvSheet(chapter != null, onDismiss, "장 이름 변경", footer = { PrimaryButton("저장", { save() }, Modifier.fillMaxWidth()) }) { RenameField(text, { text = it }, { save() }) }
}

@Composable
private fun ColumnScope.RenameField(text: String, onText: (String) -> Unit, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    // 시트가 올라오기 시작한 뒤에 키보드를 부른다(「새 페이지」 시트와 같은 때).
    LaunchedEffect(Unit) { delay(180); runCatching { focus.requestFocus() } }
    LabeledField("이름") {
        CvField(text, onText, "장 이름", Modifier.focusRequester(focus), placeholder = "비우면 번호만", options = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { onDone() }))
    }
}
