package app.civilight.pro.feature.wiki.impl; import app.civilight.pro.core.jvm.*

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvChip
import app.civilight.pro.core.designsystem.CvField
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvSearch
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LabeledField
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.designsystem.iconSize
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.format.SearchText
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.ui.RichClipboard
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.InfoField
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.PageMark
import app.civilight.pro.core.ui.Tones
import app.civilight.pro.core.ui.comma
import app.civilight.pro.core.ui.filterEventYear
import app.civilight.pro.core.ui.kindIcon
import app.civilight.pro.core.ui.koreanCollator
import app.civilight.pro.core.ui.parseEventYear

/** 여는 것과 동시에 첫 칸에 커서: 시트와 키보드가 함께 올라온다. 칸이 놓인 바로 다음 프레임에 청한다. */
@Composable
internal fun FocusRequester.whenOpen(open: Boolean) = LaunchedEffect(open) { if (open) { withFrameNanos { }; runCatching { requestFocus() } } }

/** 열 때마다 새로 시작하는 열쇠. 닫히는 동안에는 그대로여서, 물러나는 시트의 글이 먼저 비지 않는다. */
@Composable
internal fun openings(open: Boolean): Int {
    val seen = remember { intArrayOf(0, 0) }
    if (open && seen[0] == 0) seen[1]++
    seen[0] = if (open) 1 else 0
    return seen[1]
}

/** 속성 하나의 이름 · 값 · 차례 · 삭제. 고치는 즉시 저장되고 「완료」는 닫기만 한다. */
@Composable
internal fun PropEditSheet(
    index: Int?, p: WikiPage, byId: Map<String, WikiPage>, categories: List<Category>, ctx: RichCtx, draft: PageDraft, onDismiss: () -> Unit, onMove: (Int) -> Unit, onPick: (replace: String?) -> Unit, onDelete: (Int) -> Unit,
) {
    val last = remember { arrayOfNulls<Pair<Int, InfoField>>(1) }
    index?.let { i -> p.infobox.getOrNull(i)?.let { last[0] = i to it } }
    val now = last[0]
    CvSheet(index != null, onDismiss, "속성 편집", footer = { PrimaryButton("완료", onDismiss, Modifier.fillMaxWidth()) }) {
        if (now != null) PropEdit(now.first, now.second, p, byId, categories, ctx, draft, onMove, onPick, onDelete)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PropEdit(at: Int, f: InfoField, p: WikiPage, byId: Map<String, WikiPage>, categories: List<Category>, ctx: RichCtx, draft: PageDraft, onMove: (Int) -> Unit, onPick: (replace: String?) -> Unit, onDelete: (Int) -> Unit) {
    fun put(typing: String, change: (InfoField) -> InfoField) = draft.edit(typing) { x -> x.copy(infobox = x.infobox.mapIndexed { i, v -> if (i == at) change(v) else v }) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
        LabeledField("이름") { CvField(f.label, { v -> put("@name:$at") { it.copy(label = v) } }, "속성 이름", options = KeyboardOptions(imeAction = ImeAction.Next)) }
        val links = linksOnly(f.raw())
        LabeledField("값") {
            if (links == null) RawField(f.raw(), ctx, p.id, { v -> put("@value:$at") { it.withRaw(v) { id -> byId[id]?.title } } })
            FlowRow(Modifier.padding(top = if (links == null) 4.dp else 0.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                links?.forEach { id ->
                    var menu by remember(id) { mutableStateOf(false) }
                    Box {
                        SecondaryButton(byId[id]?.title ?: "(삭제된 페이지)", { menu = true }, icon = categories.firstOrNull { it.id == byId[id]?.kind }?.let(::kindIcon) ?: Ic.Page)
                        CvMenu(menu, { menu = false }, listOf(
                            MenuItem("다른 페이지로 변경", Ic.Swap) { onPick(id) },
                            MenuItem("링크 삭제", Ic.Trash, danger = true) { put("@link") { it.withRaw((links - id).joinToString(", ") { x -> WikiText.linkToken(x) }) { x -> byId[x]?.title } } },
                        ))
                    }
                }
                QuietButton("페이지 링크", { onPick(null) }, icon = Ic.Plus, edge = if (links == null) EdgeAlign.Start else EdgeAlign.None)
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            QuietDanger("삭제", Ic.Trash) { onDelete(at) }
            Spacer(Modifier.weight(1f))
            val face = Modifier.background(Cv.colors.fill, CircleShape)
            IconBtn(Ic.Up, "위로 이동", { onMove(-1) }, face, enabled = at > 0)
            IconBtn(Ic.Down, "아래로 이동", { onMove(1) }, face, enabled = at < p.infobox.lastIndex)
        }
    }
}

/** 링크와 서식이 든 값을 시트에서 적는 칸: 기호를 숨기고, 링크는 한 덩어리로 지워진다(본문의 칸과 같은 규칙). */
@Composable
private fun RawField(value: String, ctx: RichCtx, page: String, onChange: (String) -> Unit) {
    var held by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val shown = if (held.text == value) held else TextFieldValue(value, TextRange(value.length))
    val look = remember(ctx) { RichTransformation(ctx, null) }
    RichClipboard(page, { ctx.names[it] }, { ctx.notes[it] }) {
        CvField(
            shown, { v ->
                val s = shown.selection
                val next = WikiText.normalizeEdit(shown.text, v.text, s.min, s.max, v.selection.end)?.let { (t, at) -> TextFieldValue(t, TextRange(at)) } ?: v
                held = next
                if (next.text != value) onChange(next.text)
            }, "값", placeholder = "비어 있음", options = KeyboardOptions(imeAction = ImeAction.Default), transform = look,
        )
    }
}

/** 이 프로젝트의 페이지들이 쓰는 속성 이름과 쓰인 수. 많이 쓰인 것 먼저. */
internal class PropName(val label: String, val count: Int, val look: String)

internal fun propNames(pages: List<WikiPage>, self: WikiPage): List<PropName> {
    val own = self.infobox.map { it.label.trim() }.toSet()
    val by = koreanCollator()
    val kinds = pages.associate { it.id to it.kind }
    return pages.filter { !it.archived && it.kind != Category.Note }.flatMap { it.infobox }.filter { it.label.isNotBlank() && it.label.trim() !in own }.groupBy { it.label.trim() }
        .map { (name, all) ->
            val to = all.mapNotNull { it.link?.let(kinds::get) }
            PropName(name, all.size, when {
                to.size * 2 >= all.size && to.count { it == Category.Place } * 2 >= to.size -> "곳"
                to.size * 2 >= all.size -> "링크"
                name.endsWith("일") || name.endsWith("때") || name.contains("시기") || name.contains("연도") || name.contains("날짜") -> "때"
                else -> "글"
            })
        }.sortedWith { a, b -> if (a.count != b.count) b.count - a.count else by.compare(a.label, b.label) }
}

/** 속성 추가: 이름을 적거나 이 프로젝트에서 쓰는 이름을 고른다. 고르면 바로 값을 적는다. */
@Composable
internal fun PropAddSheet(open: Boolean, p: WikiPage, pages: List<WikiPage>, onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var name by remember(openings(open)) { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    CvSheet(open, onDismiss, "속성 추가", scroll = false) {
        focus.whenOpen(open)
        val all = remember(pages, p.infobox) { propNames(pages, p) }
        val q = name.trim()
        val list = SearchText.pick(all, q, { it.label })
        val fresh = q.isNotEmpty() && all.none { it.label.equals(q, ignoreCase = true) } && p.infobox.none { it.label.trim() == q }
        CvField(name, { name = it }, "속성 이름", Modifier.focusRequester(focus), options = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { if (q.isNotEmpty()) onAdd(q) }))
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).padding(top = 12.dp)) {
            if (fresh) item("+") { CvRow("「$q」 추가", onClick = { onAdd(q) }, lead = { RowIcon(Ic.Plus) }, minHeight = 48.dp, clickLabel = "속성 추가") }
            if (list.isNotEmpty()) item("~") { Text("이 프로젝트에서 쓰는 속성", Modifier.padding(vertical = 4.dp).semantics { heading() }, style = Cv.type.caption, color = Cv.colors.sub) }
            // 이름은 사람이 적은 것이라 「~」 「+」일 수도 있다. 위의 열쇠와 겹치면 앱이 닫힌다.
            itemsIndexed(list, { _, x -> "이름:${x.label}" }) { i, x ->
                CvRow(x.label, onClick = { onAdd(x.label) }, lead = { RowIcon(when (x.look) { "곳" -> Ic.Pin; "링크" -> Ic.Link; "때" -> Ic.Clock; else -> Ic.Text }) }, trail = x.count.comma(), line = i > 0, minHeight = 48.dp, clickLabel = "속성 추가")
            }
        }
    }
}

/** 사건의 때: 연도와 「~경」, 대신 보일 글. 고치는 즉시 저장된다. */
@Composable
internal fun TimeSheet(open: Boolean, title: String, now: EventTime?, onDismiss: () -> Unit, onChange: (typing: Boolean, EventTime) -> Unit) = CvSheet(
    open, onDismiss, title, footer = { PrimaryButton("완료", onDismiss, Modifier.fillMaxWidth()) },
) {
    val t = now ?: EventTime()
    val focus = remember { FocusRequester() }
    focus.whenOpen(open)
    var year by remember(open) { mutableStateOf(t.year?.toString().orEmpty()) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
        LabeledField("연도") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CvField(year, { year = filterEventYear(it); onChange(true, t.copy(year = parseEventYear(year))) }, "연도", Modifier.weight(1f).focusRequester(focus), "예: 320", options = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next))
                Row(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
                    CvChip("정확히", !t.approx, { onChange(false, t.copy(approx = false)) })
                    CvChip("~경", t.approx, { onChange(false, t.copy(approx = true)) })
                }
            }
        }
        LabeledField("대신 보일 글 (선택)") {
            CvField(t.text, { onChange(true, t.copy(text = it)) }, "대신 보일 글", placeholder = "예: 제국력 312년 봄", options = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { onDismiss() }))
        }
    }
}

/** 글 한 줄을 고치는 시트(한 줄 설명 · 태그 · 링크 주소). [open]은 여는 순간의 글. */
@Composable
internal fun LineSheet(open: String?, title: String, name: String, hint: String, onDismiss: () -> Unit, keyboard: KeyboardType = KeyboardType.Text, onSave: (String) -> Unit) {
    var text by remember(openings(open != null)) { mutableStateOf(open.orEmpty()) }
    val focus = remember { FocusRequester() }
    fun save() { onSave(text.trim()); onDismiss() }
    CvSheet(open != null, onDismiss, title, footer = { PrimaryButton("저장", { save() }, Modifier.fillMaxWidth()) }) {
        focus.whenOpen(open != null)
        CvField(text, { text = it }, name, Modifier.focusRequester(focus), hint, options = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { save() }))
    }
}

/** 페이지 고르기: 본문의 링크 · 속성의 값 · 관계의 상대. [seek] = 열자마자 검색란에 초점. [onNew]가 있으면 찾는 이름으로 새 페이지. */
@Composable
internal fun PagePickSheet(
    open: Boolean, title: String, pages: List<WikiPage>, categories: List<Category>, self: String, store: ProjectStore, tones: Tones, onDismiss: () -> Unit, onNew: ((String) -> Unit)?, empty: String = "아직 페이지 없음", onPick: (WikiPage) -> Unit, seek: Boolean = false,
) {
    // 쓰던 중에 열었으면 초점을 검색란으로 옮긴다. 본문의 칸이 쥐고 있으면 시트를 보며 친 글이 뒤의 본문에 들어간다.
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val typing = remember(openings(open)) { Snapshot.withoutReadObservation { ime.getBottom(density) > 0 } }
    val focus = remember { FocusRequester() }
    var find by remember(openings(open)) { mutableStateOf("") }
    CvSheet(open, onDismiss, title, scroll = false) {
        val q = find.trim()
        val list = remember(pages, q, self) { findPages(pages, q, self) }
        focus.whenOpen(open && (seek || typing))
        CvSearch(find, { find = it }, "이름으로 검색", Modifier.focusRequester(focus))
        Spacer(Modifier.height(4.dp))
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            itemsIndexed(list, { _, x -> x.id }) { i, x ->
                CvRow(x.title, onClick = { onPick(x) }, lead = { PageMark(x, store, tones, size = 32.dp) }, trail = categories.firstOrNull { it.id == x.kind }?.name, line = i > 0)
            }
            if (list.isEmpty() && (q.isEmpty() || onNew == null)) item("~없음") { Text(if (q.isEmpty()) empty else "「$q」 없음", Modifier.padding(vertical = 16.dp), style = Cv.type.note, color = Cv.colors.sub) }
            if (onNew != null && q.isNotEmpty() && list.none { it.title.equals(q, ignoreCase = true) }) item("+") { CvRow("「$q」 새 페이지 만들기", onClick = { onNew(q) }, lead = { RowIcon(Ic.Plus) }, line = list.isNotEmpty(), clickLabel = "만들기") }
        }
    }
}

/** 시트 안의 조용한 삭제: 면 없이 빨간 아이콘과 글. 글은 칸의 왼끝에 맞는다. */
@Composable
internal fun QuietDanger(text: String, icon: ImageVector, onClick: () -> Unit) {
    val c = Cv.colors.danger
    Row(
        Modifier.bleed(16.dp, 0.dp).tap(CircleShape, onClick).heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.size(iconSize()), tint = c)
        Text(text, style = Cv.type.plain, color = c)
    }
}
