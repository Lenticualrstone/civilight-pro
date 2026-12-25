package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.BacklinkChapter
import app.civilight.pro.core.data.BacklinkPage
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.CvChip
import app.civilight.pro.core.designsystem.CvField
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LabeledField
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.designsystem.SectionIcon
import app.civilight.pro.core.format.SearchText
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.PageMark
import app.civilight.pro.core.ui.Tones
import app.civilight.pro.core.ui.displayText
import app.civilight.pro.core.ui.gwaWa

/** 관계: 상대의 얼굴 · 이름 · 관계 이름. 누르면 사이드 보기, 꾹 누르면 고치기. */
internal fun LazyListScope.ties(list: List<Tie>, edit: Boolean, gap: Dp, store: ProjectStore, tones: Tones, onOpen: (String) -> Unit, onAdd: () -> Unit, onEdit: (Tie) -> Unit) {
    if (list.isEmpty() && !edit) return
    item("~관계") { Section("관계", Modifier.animateItem().padding(top = gap), action = if (edit) ({ SectionIcon(Ic.Plus, "관계 추가", onAdd) }) else null) }
    list.forEachIndexed { i, t ->
        item("관계:${t.page.id}:${t.label}") {
            CvRow(
                t.page.title.ifBlank { "이름 없음" }, Modifier.animateItem(), onClick = { onOpen(t.page.id) }, lead = { PageMark(t.page, store, tones, size = 32.dp) }, trail = t.label.ifBlank { null }, line = i > 0,
                onLongClick = if (edit) ({ onEdit(t) }) else null, longLabel = "관계 편집",
            )
        }
    }
}

/** 하위 사건: 때의 차례대로. */
internal fun LazyListScope.children(list: List<WikiPage>, name: String, gap: Dp, onOpen: (String) -> Unit) {
    if (list.isEmpty()) return
    item("~하위") { Section(name, Modifier.animateItem().padding(top = gap)) }
    list.forEachIndexed { i, e -> item("하위:${e.id}") { CvRow(e.title.ifBlank { "이름 없음" }, Modifier.animateItem(), onClick = { onOpen(e.id) }, lead = { RowIcon(Ic.Clock) }, trail = e.time?.displayText(), line = i > 0) } }
}

/** 백링크: 나온 장(대사 · 언급의 수)과 이 페이지를 적어 둔 페이지. */
internal fun LazyListScope.backlinks(chapters: List<BacklinkChapter>, pages: List<BacklinkPage>, gap: Dp, store: ProjectStore, tones: Tones, onChapter: (BacklinkChapter) -> Unit, onOpen: (String) -> Unit) {
    if (chapters.isEmpty() && pages.isEmpty()) return
    item("~백링크") { Section("백링크", Modifier.animateItem().padding(top = gap)) }
    chapters.forEachIndexed { i, x ->
        item("장:${x.chapter.id}") {
            CvRow(
                chapterLabel(x.index, x.chapter.title), Modifier.animateItem(), onClick = { onChapter(x) }, lead = { RowIcon(Ic.Pen) },
                trail = listOfNotNull("대사 ${x.dialogue}".takeIf { x.dialogue > 0 }, "언급 ${x.mentions}".takeIf { x.mentions > 0 }).joinToString(" · ").ifEmpty { null }, line = i > 0,
            )
        }
    }
    pages.forEachIndexed { i, x ->
        item("백:${x.page.id}") { CvRow(x.page.title.ifBlank { "이름 없음" }, Modifier.animateItem(), onClick = { onOpen(x.page.id) }, lead = { PageMark(x.page, store, tones, size = 32.dp) }, trail = x.where, line = i > 0 || chapters.isNotEmpty()) }
    }
}

/** 관계를 잇거나 고치는 중인 것. [old]가 있으면 고치기. */
internal class TieEdit(val other: WikiPage, val old: Tie?)

/** 두 페이지의 관계: 이름과 방향. 관계도에서 잇는 시트와 같은 차례. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TieSheet(now: TieEdit?, p: WikiPage, names: List<String>, onDismiss: () -> Unit, onBack: (() -> Unit)?, onOpen: (String) -> Unit, onCut: (Tie) -> Unit, onDone: (WikiPage, String, Way) -> Unit) {
    val last = remember { arrayOf(now) }
    if (now != null) last[0] = now
    val e = last[0]
    var label by remember(e) { mutableStateOf(e?.old?.label.orEmpty()) }
    var way by remember(e) { mutableStateOf(e?.old?.way ?: Way.Out) }
    val focus = remember { FocusRequester() }
    val a = p.title.ifBlank { "이름 없음" }
    val b = e?.other?.title?.ifBlank { "이름 없음" }.orEmpty()
    fun done() { if (e != null && label.isNotBlank()) onDone(e.other, label.trim(), way) }
    CvSheet(
        now != null, onDismiss, if (e?.old == null) "${a.gwaWa()} ${b}의 관계" else "관계 편집", onBack = onBack.takeIf { e?.old == null },
        footer = { PrimaryButton(if (e?.old == null) "연결" else "저장", { done() }, Modifier.fillMaxWidth(), enabled = label.isNotBlank()) },
    ) {
        if (e?.old == null) focus.whenOpen(now != null)
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            LabeledField("관계 이름") {
                CvField(label, { label = it }, "관계 이름", Modifier.focusRequester(focus), "예: 스승", options = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { done() }))
                val near = SearchText.pick(names, label, { it }).filter { it != label.trim() }.take(6)
                if (near.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { near.forEach { x -> CvChip(x, false, { label = x }) } }
            }
            LabeledField("방향") {
                FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                    CvChip("$a → $b", way == Way.Out, { way = Way.Out })
                    CvChip("$b → $a", way == Way.In, { way = Way.In })
                    CvChip("서로", way == Way.Both, { way = Way.Both })
                }
            }
            e?.old?.let { old ->
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    QuietDanger("연결 끊기", Ic.Trash) { onCut(old) }
                    QuietButton("페이지 보기", { onOpen(old.page.id) }, edge = EdgeAlign.End)
                }
            }
        }
    }
}

/** 이 프로젝트에서 쓰는 관계 이름(많이 쓰는 것 먼저). 아직 없으면 흔한 이름 몇. */
internal fun tieNames(pages: List<WikiPage>): List<String> =
    (pages.flatMap { p -> p.relations.map { it.label.trim() } }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } + listOf("스승", "동료", "가족", "친구")).distinct()
