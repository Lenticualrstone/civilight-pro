package app.civilight.pro.feature.scenario.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import app.civilight.pro.core.designsystem.seekInMenu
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

/** 메뉴의 한 줄(앞자리에 무엇이든). 고른 줄은 열 때 보이는 데까지 넘겨 준다. */
@Composable
internal fun PanelRow(text: String, onClick: () -> Unit, on: Boolean? = null, tall: Boolean = false, lead: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().seekInMenu(on == true).tap(RoundedCornerShape(0.dp), onClick).semantics { if (on != null) selected = on }
            .heightIn(min = if (tall) 56.dp else 48.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        lead()
        Text(text, Modifier.weight(1f), style = if (on == true) Cv.type.strong else Cv.type.plain, color = Cv.colors.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (on != null) RowCheck(on)
    }
}

/** 위 막대의 장 제목 아래: 다른 장으로, 새 장, 순서 변경. */
@Composable
internal fun ChapterMenu(open: Boolean, onDismiss: () -> Unit, chapters: List<Chapter>, now: String, edit: Boolean, onOpen: (Chapter) -> Unit, onNew: () -> Unit, onOrder: () -> Unit) =
    CvMenuPanel(open, onDismiss, title = "장 목록", width = 280.dp) { close ->
        chapters.forEachIndexed { i, x -> PanelRow(chapterLabel(i, x.title), { close(); if (x.id != now) onOpen(x) }, on = x.id == now) { RowIcon(Ic.Pen) } }
        if (edit) {
            PanelRow("새 장", { close(); onNew() }) { RowIcon(Ic.Plus) }
            if (chapters.size > 1) PanelRow("순서 변경", { close(); onOrder() }) { RowIcon(Ic.Swap) }
        }
    }

/** 쓴 대사의 화자 바꾸기: 이 장의 화자들과 「다른 인물」, 지금 화자의 페이지([onPage]). 블록을 덮지 않는다. */
@Composable
internal fun VoiceMenu(open: Boolean, onDismiss: () -> Unit, voices: List<String>, now: String?, cast: Cast, onPick: (String) -> Unit, onPage: (() -> Unit)?, onOther: () -> Unit) =
    CvMenuPanel(open, onDismiss, MenuPlace.Block, "화자 변경") { close ->
        for (id in voices) PanelRow(cast.name(id), { close(); onPick(id) }, on = id == now, tall = true) { SpeakerFace(cast.of(id, 32.dp), 32.dp) }
        PanelRow("다른 인물", { close(); onOther() }, tall = true) { Face("", Cv.colors.plain, size = 32.dp) }
        if (onPage != null) PanelRow("페이지 보기", { close(); onPage() }, tall = true) { Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { RowIcon(Ic.Book) } }
    }

/** [on]이면 시트가 열리는 것과 동시에 검색란이 초점을 받는다 — 쓰던 중에 연 시트에서 키보드가 뜬 채로 이어지게. */
@Composable
private fun Modifier.findsNow(on: Boolean): Modifier {
    val focus = remember { FocusRequester() }
    LaunchedEffect(on) { if (on) runCatching { focus.requestFocus() } }
    return focusRequester(focus)
}

/** 전체 화자 목록: 이 장의 화자 먼저, 나머지 인물은 이름 차례. */
@Composable
internal fun SpeakerSheet(
    open: Boolean, onDismiss: () -> Unit, store: ProjectStore, tones: Tones, voices: List<WikiPage>, people: List<WikiPage>, now: String?, find: Boolean,
    onPick: (WikiPage) -> Unit, onNew: (name: String) -> Unit,
) = CvSheet(open, onDismiss, "화자", scroll = false) {
    var text by remember { mutableStateOf("") }
    val others = remember(voices, people) { val v = voices.map { it.id }.toSet(); val by = koreanCollator(); people.filter { it.id !in v }.sortedWith { a, b -> by.compare(a.title, b.title) } }
    val q = text.trim()
    val mine = SearchText.pick(voices, q, { it.title })
    val rest = SearchText.pick(others, q, { it.title }, { it.subtitle })
    if (voices.size + people.size > 0) CvSearch(text, { text = it }, "이름으로 검색", Modifier.findsNow(find))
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
internal fun PageSheet(open: Boolean, onDismiss: () -> Unit, title: String, store: ProjectStore, tones: Tones, pages: List<WikiPage>, find: Boolean, onPick: (WikiPage) -> Unit) = CvSheet(open, onDismiss, title, scroll = false) {
    var text by remember { mutableStateOf("") }
    val all = remember(pages) { val by = koreanCollator(); pages.filter { !it.archived && it.title.isNotBlank() }.sortedWith { a, b -> by.compare(a.title, b.title) } }
    val q = text.trim()
    val shown = SearchText.pick(all, q, { it.title })
    CvSearch(text, { text = it }, "페이지 이름으로 검색", Modifier.findsNow(find))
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
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LabeledField("이름") {
        CvField(text, onText, "장 이름", Modifier.focusRequester(focus), placeholder = "비우면 번호만", options = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { onDone() }))
    }
}
