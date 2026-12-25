package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ChapterStats
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.data.ProjectSummary
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvField
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.MenuPlace
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.designsystem.SectionIcon
import app.civilight.pro.core.format.ProjectMigration
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.OnFlush
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.comma
import app.civilight.pro.core.ui.dayLabel
import app.civilight.pro.core.ui.kindIcon
import app.civilight.pro.core.ui.shared
import app.civilight.pro.core.ui.sharedText
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import kotlinx.coroutines.delay

// ── 순수한 셈 ──

/** 위키 묶음에 보일 종류와 수. 페이지가 없는 기본 종류는 빼되, 직접 만든 종류는 비어 있어도 보인다. */
internal fun shownKinds(categories: List<Category>, pages: List<WikiPage>): List<Pair<Category, Int>> {
    val n = pages.filter { !it.archived }.groupingBy { it.kind }.eachCount()
    return categories.map { it to (n[it.id] ?: 0) }.filter { (c, k) -> k > 0 || !c.builtin }
}

/** 장이 많으면 마지막으로 쓴 장이 든 [size]개만. 순서와 번호는 원고 그대로. */
internal fun chapterWindow(count: Int, last: Int, size: Int = 10, slack: Int = 2): IntRange {
    if (count <= size + slack) return 0 until count
    val start = ((if (last < 0) 0 else last) - size + 3).coerceIn(0, count - size)
    return start until start + size
}

/** 장 줄의 끝: 비었으면 「비어 있음」, 아니면 날짜. 아직 세지 않았으면 날짜. */
internal fun chapterEnd(c: Chapter, s: ChapterStats?, now: Long = System.currentTimeMillis()): String = if (s != null && s.blocks == 0) "비어 있음" else dayLabel(c.updatedAt, now)

/** 이어 쓰기 카드의 둘째 줄: 「유리등 항로 · 하늬 「이건… 제 발자국이 아니에요.」」. 아직 세지 않았으면 빈 글. */
internal fun lastWords(title: String, s: ProjectSummary?): String = when {
    s == null -> ""
    s.lastLine.isNullOrBlank() -> "$title · 아직 비어 있음"
    s.lastSpeaker.isNullOrBlank() -> "$title · ${s.lastLine!!.oneLine()}"
    else -> "$title · ${s.lastSpeaker} 「${s.lastLine!!.oneLine()}」"
}

private fun String.oneLine() = replace('\n', ' ').trim()

// ── 이름과 소개 ──

/** 이름과 소개. 누른 자리에서 바로 고치고, 멈추거나 떠날 때 저장한다. */
@Composable
internal fun ProjectTitle(m: ProjectMeta, store: ProjectStore, readOnly: Boolean, modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val c = Cv.colors
    val note = if (Cv.frame.compact) Cv.type.note else Cv.type.input
    if (readOnly) {
        Text(m.title, Modifier.sharedText("name-${m.id}", Cv.type.title, Cv.type.strong).semantics { heading() }, style = Cv.type.title, color = c.on, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (m.logline.isNotBlank()) Text(m.logline, style = note, color = c.sub)
    } else {
        // 이름은 비울 수 없다: 비운 채 떠나면 앞 이름으로 돌아온다.
        InPlace(m.title, "이름", Cv.type.title, required = true, Modifier.sharedText("name-${m.id}", Cv.type.title, Cv.type.strong)) { store.setLogline(it, store.meta.value?.logline ?: m.logline) }
        // 비어 있으면 자리를 두지 않는다. 다시 적는 곳은 프로젝트 설정.
        InPlace(m.logline, "한 줄 소개", note.copy(color = c.sub), required = false) { store.setLogline(store.meta.value?.title ?: m.title, it) }
    }
}

@Composable
private fun InPlace(saved: String, name: String, style: TextStyle, required: Boolean, modifier: Modifier = Modifier, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(saved) }
    var writing by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    fun save() { val t = text.trim(); if (t != saved && !(required && t.isEmpty())) onSave(t) }
    fun finish() { save(); text = text.trim().ifEmpty { if (required) saved else "" } }
    // 다른 길(설정 · 메뉴)에서 바뀐 이름은 쓰는 중이 아닐 때만 따라간다.
    LaunchedEffect(saved) { if (!writing) text = saved }
    LaunchedEffect(text) { if (writing) { delay(600); save() } }
    OnFlush { if (writing) save() }
    if (text.isEmpty() && !writing && !required) return
    // 긴 이름은 두 줄까지만 보이고, 쓰는 동안에는 다 펼친다.
    var long by remember { mutableStateOf(false) }
    val folded = required && !writing
    Box(modifier) { if (folded) Text(
        text, Modifier.matchParentSize().graphicsLayer { alpha = if (long) 1f else 0f }.clearAndSetSemantics {}, style = style, color = Cv.colors.on, maxLines = 2, overflow = TextOverflow.Ellipsis,
        onTextLayout = { long = it.hasVisualOverflow },
    )
    CvField(
        text, { text = it.replace('\n', ' ') }, name, Modifier.fillMaxWidth().graphicsLayer { alpha = if (folded && long) 0f else 1f }.onFocusChanged { if (writing && !it.hasFocus) finish(); writing = it.hasFocus },
        singleLine = false, maxLines = if (folded) 2 else 6, bare = true, style = style, options = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { focus.clearFocus() }),
    ) }
}

// ── 이어 쓰기 ──

/** 접은 화면은 버튼 하나, 600부터는 카드. [onOpen]에 null이면 쓸 장이 없어 새로 만든다. */
@Composable
internal fun ResumePart(m: ProjectMeta, live: List<Chapter>, readOnly: Boolean, card: Boolean, modifier: Modifier, onOpen: (chapterId: String?) -> Unit) {
    val at = live.indexOfFirst { it.id == m.lastChapterId }.let { if (it < 0 && live.isNotEmpty()) 0 else it }
    if (at < 0) {
        if (!readOnly) PrimaryButton("새 장", { onOpen(null) }, if (card) modifier else modifier.fillMaxWidth(), Ic.Plus)
        return
    }
    val chapter = live[at]
    val summary = rememberSummaries()[m.id]?.takeIf { it.lastChapterId == chapter.id }
    // 메인 홈의 이어 쓰기 카드가 여기로 온다.
    val seat = modifier.shared("resume-${chapter.id}")
    if (card) ResumeCard(chapterLabel(at, chapter.title), lastWords(m.title, summary), seat, roomy = true, action = if (readOnly) "읽기" else "이어 쓰기") { onOpen(chapter.id) }
    else PrimaryButton("${at + 1}장 ${if (readOnly) "읽기" else "이어 쓰기"}", { onOpen(chapter.id) }, seat.fillMaxWidth())
}

// ── 묶음 ──

@Composable
internal fun ChapterGroup(live: List<Chapter>, store: ProjectStore, last: String?, two: Boolean, modifier: Modifier, menu: ((Int, Chapter) -> List<MenuItem>)?, onOpen: (String) -> Unit, onNew: (() -> Unit)?) = Column(modifier) {
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val stats by store.chapterStats.collectAsState()
    Section(copy.manuscript) { if (onNew != null) SectionIcon(Ic.Plus, "새 장", onNew) }
    val shown = chapterWindow(live.size, live.indexOfFirst { it.id == last })
    var up by remember { mutableStateOf<String?>(null) }
    for (i in shown) {
        val c = live[i]
        val s = stats[c.id]
        val name = chapterLabel(i, c.title)
        key(c.id) { Box {
            if (two) CvRow(name, onClick = { onOpen(c.id) }, desc = if (s == null) "" else if (s.blocks == 0) "아직 비어 있음" else "${s.chars.comma()}자", trail = if (s?.blocks == 0) "" else dayLabel(c.updatedAt), line = i > shown.first, minHeight = 56.dp, onLongClick = if (menu == null) null else ({ up = c.id }), longLabel = "장 메뉴")
            else CvRow(name, onClick = { onOpen(c.id) }, trail = chapterEnd(c, s), line = i > shown.first, minHeight = 48.dp, onLongClick = if (menu == null) null else ({ up = c.id }), longLabel = "장 메뉴")
            if (menu != null) CvMenu(up == c.id, { if (up == c.id) up = null }, menu(i, c), MenuPlace.Block, "장 메뉴")
        } }
    }
    if (live.isEmpty()) Text("장 없음", style = Cv.type.note, color = Cv.colors.sub)
    if (shown.count() < live.size) QuietButton("${live.size}장 모두 보기", { nav.go(ManuscriptKey(store.projectId)) }, edge = EdgeAlign.Start)
}

@Composable
internal fun KindGroup(kinds: List<Pair<Category, Int>>, modifier: Modifier, onOpen: (String) -> Unit, onNew: (() -> Unit)?) = Column(modifier) {
    Section(LocalAppCopy.current.wiki) { if (onNew != null) SectionIcon(Ic.Plus, "새 페이지", onNew) }
    kinds.forEachIndexed { i, (k, n) -> CvRow(k.name, onClick = { onOpen(k.id) }, lead = { RowIcon(kindIcon(k)) }, trail = "$n", line = i > 0, minHeight = 48.dp) }
    if (kinds.isEmpty()) Text("페이지 없음", style = Cv.type.note, color = Cv.colors.sub)
}

// ── 옛 「사건」 종류 ──

/** 기본 종류 「사건」이 생기기 전에 직접 만든 「사건」이 있으면, 그 페이지를 옮길지 한 번 묻는다. */
@Composable
internal fun OldEvents(m: ProjectMeta, pages: List<WikiPage>, store: ProjectStore) {
    val copy = LocalAppCopy.current
    val ask = remember(m, pages) { ProjectMigration.needsEventMerge(m, pages.map { it.kind }) }
    var later by rememberSaveable { mutableStateOf(false) }
    var count by remember { mutableStateOf(0) }
    if (ask) count = ProjectMigration.legacyEventCategory(m).let { k -> pages.count { it.kind == k?.id } }
    CvSheet(ask && !later, { later = true }, "「사건」 페이지 ${count}개 옮기기") {
        Text("직접 만든 「사건」 종류에서 기본 「사건」으로 · ${copy.timeline}에 연도 순으로 놓임 · 내용은 그대로", style = Cv.type.note, color = Cv.colors.sub)
        Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("옮기기", { store.resolveLegacyEvents(move = true) }, Modifier.fillMaxWidth())
            SecondaryButton("그대로 두기", { store.resolveLegacyEvents(move = false) }, Modifier.fillMaxWidth())
        }
    }
}
