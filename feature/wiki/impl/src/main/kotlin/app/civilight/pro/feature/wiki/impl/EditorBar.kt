package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.CardShape
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.floating
import app.civilight.pro.core.designsystem.iconSize
import app.civilight.pro.core.designsystem.rememberCvPresence
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.format.SearchText
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.format.WikiText.Mark
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.kindIcon
import app.civilight.pro.core.ui.koreanCollator

/** 키보드 위 막대의 가장 낮은 높이(위아래 여백 포함). 큰 글자에서는 [EditorState.barTall]만큼 자란다. */
internal val EditorBarHeight = 64.dp

internal class BarActs(val block: () -> Unit, val link: () -> Unit, val note: () -> Unit, val turn: () -> Unit, val close: () -> Unit)

/**
 * 키보드 위 막대: 블록 · 링크 · 각주 · 전환 · 닫기. 글을 고르면 같은 다섯 칸이 굵게 · 기울임 · 취소선 · 스포일러 · 링크가 된다.
 * 칸의 수 · 폭 · 자리는 늘 같다. 누르면서 입력란의 초점을 빼앗지 않는다. 키보드 위에 서는 일은 [KeyboardDock]이 한다.
 * [live]가 false면(키보드와 함께 내려가는 중) 마지막 모습 그대로 있다.
 */
@Composable
internal fun EditorBar(ed: EditorState, turns: Boolean, acts: BarActs, live: Boolean) {
    val v = ed.handle?.value()
    val marks = remember(v?.text, v?.selection) { if (v == null || v.selection.collapsed) emptySet() else Mark.entries.filter { WikiText.hasMark(v.text, v.selection.min, v.selection.max, it) }.toSet() }
    val last = remember { arrayOfNulls<BarLook>(1) }
    val (picked, canTurn, on) = last[0]?.takeIf { !live } ?: BarLook(v != null && !v.selection.collapsed, turns, marks).also { last[0] = it }
    // 넓은 화면에서도 칸이 본문의 폭보다 벌어지지 않는다.
    Box(Modifier.fillMaxWidth().onSizeChanged { ed.barTall = it.height }.padding(horizontal = 8.dp, vertical = 4.dp).focusProperties { canFocus = false }, contentAlignment = Alignment.Center) { Row(Modifier.widthIn(max = Cv.readable).fillMaxWidth()) {
        Slot(picked, "블록", Ic.Plus, acts.block, "굵게", Mark.Bold in on, LetterBold) { ed.toggle(Mark.Bold) }
        Slot(picked, "링크", Ic.Link, acts.link, "기울임", Mark.Italic in on, LetterItalic) { ed.toggle(Mark.Italic) }
        Slot(picked, "각주", Ic.Note, acts.note, "취소선", Mark.Strike in on, LetterStrike) { ed.toggle(Mark.Strike) }
        Slot(picked, "전환", Ic.Text, acts.turn, "스포일러", Mark.Spoiler in on, null, Ic.Eye, canTurn) { ed.toggle(Mark.Spoiler) }
        Slot(picked, "닫기", Ic.Down, acts.close, "링크", false, null, Ic.Link, onPicked = acts.link)
    } }
}

/** 막대에 보이는 것: 글을 골랐는지 · 전환할 수 있는지 · 켜진 서식. */
private data class BarLook(val picked: Boolean, val turns: Boolean, val on: Set<Mark>)

private val LetterBold = SpanStyle(fontWeight = FontWeight.ExtraBold)
private val LetterItalic = SpanStyle(fontStyle = FontStyle.Italic)
private val LetterStrike = SpanStyle(textDecoration = TextDecoration.LineThrough)

/** 막대의 한 칸. [picked]면 서식 쪽을 보인다. */
@Composable
private fun RowScope.Slot(
    picked: Boolean, name: String, icon: ImageVector, onClick: () -> Unit, mark: String, on: Boolean, letter: SpanStyle?, markIcon: ImageVector = icon, enabled: Boolean = true, onPicked: () -> Unit,
) {
    val c = Cv.colors
    val shape = RoundedCornerShape(16.dp)
    val live = picked || enabled
    Box(
        Modifier.weight(1f).heightIn(min = 56.dp).then(if (picked && on) Modifier.background(c.fill, shape) else Modifier).tap(shape, { if (picked) onPicked() else onClick() }, live)
            .semantics { contentDescription = if (picked) mark else name; if (picked) stateDescription = if (on) "켜짐" else "꺼짐" },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.clearAndSetSemantics {}.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val tint = if (live) c.on else c.on.copy(alpha = 0.38f)
            Box(Modifier.heightIn(min = iconSize()), contentAlignment = Alignment.Center) {
                if (picked && letter != null) Text("가", style = Cv.type.strong.merge(TextStyle(fontSize = Cv.type.body.fontSize)).merge(letter), color = tint, maxLines = 1)
                else Icon(if (picked) markIcon else icon, null, Modifier.size(iconSize()), tint = tint)
            }
            Text(if (picked) mark else name, style = Cv.type.caption, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 이름으로 찾은 페이지. 이름이 같은 것 · 그 글로 시작하는 것 · 이름에 든 것 · 치는 중인 글자로 맞은 것 차례. 아무것도 적지 않았으면 최근에 고친 것. */
internal fun findPages(pages: List<WikiPage>, query: String, self: String?): List<WikiPage> {
    val all = pages.filter { !it.archived && it.id != self && it.title.isNotBlank() }
    val key = SearchText.key(query)
    if (key.isEmpty()) return all.sortedByDescending { it.updatedAt }
    val by = koreanCollator()
    return all.mapNotNull { p -> SearchText.rank(p.title, key)?.let { it to p } }
        .sortedWith { a, b -> if (a.first != b.first) a.first - b.first else by.compare(a.second.title, b.second.title) }.map { it.second }
}

/** 후보 카드에 보이는 것: 물은 자리, 찾은 페이지, 새로 만들 이름(같은 이름이 없을 때). */
private data class Offer(val ask: Asking, val pages: List<WikiPage>, val fresh: String?)

/**
 * `[[` 뒤에 이름을 적는 동안 커서 줄 바로 아래에 뜨는 후보. 자리가 없으면 위에. 본문을 밀지 않는다.
 * [onNew]가 있으면 마지막 줄에 「새 페이지 만들기」.
 */
@Composable
internal fun AskCard(ed: EditorState, pages: List<WikiPage>, categories: List<Category>, self: String, onPick: (Asking, WikiPage) -> Unit, onNew: ((Asking) -> Unit)?) {
    val ask = ed.asking
    var origin by remember { mutableStateOf(Offset.Zero) }
    val found = remember(pages, ask?.query, self) { ask?.let { findPages(pages, it.query, self).take(20) }.orEmpty() }
    val typed = ask?.query?.trim().orEmpty()
    val lacks = onNew != null && typed.isNotEmpty() && found.none { it.title.equals(typed, ignoreCase = true) }
    val open = ask != null && ed.caret.height > 0f && (found.isNotEmpty() || lacks)
    // 사라지는 동안에는 마지막에 보이던 목록 그대로 옅어진다.
    var last by remember { mutableStateOf<Offer?>(null) }
    if (open && ask != null) last = Offer(ask, found, typed.takeIf { lacks })
    // Enter는 첫 후보. 이름을 한 글자도 적지 않았으면 줄바꿈 그대로다.
    SideEffect { ed.choose = { val first = found.firstOrNull(); if (open && ask != null && typed.isNotEmpty() && first != null && ed.asking?.let { it.start == ask.start && it.end == ask.end && it.query == ask.query } == true) { onPick(ask, first); true } else false } }
    DisposableEffect(ed) { onDispose { ed.choose = { false } } }
    val presence = rememberCvPresence(open)
    if (!presence.present) { ed.askAt = Rect.Zero; return }
    val (shown, list, name) = last ?: return
    val c = Cv.colors
    Layout(
        content = {
            Column(
                Modifier.onGloballyPositioned { ed.askAt = it.boundsInWindow() }.graphicsLayer { alpha = presence.progress.coerceIn(0f, 1f) }.floating(CardShape, c.menu).focusProperties { canFocus = false }.verticalScroll(rememberScrollState()).padding(vertical = 4.dp),
            ) {
                for (p in list) AskRow(p.title, categories.firstOrNull { it.id == p.kind }?.name, { RowIcon(categories.firstOrNull { it.id == p.kind }?.let(::kindIcon) ?: Ic.Page) }) { onPick(shown, p) }
                if (name != null) AskRow("「$name」 새 페이지 만들기", null, { RowIcon(Ic.Plus) }) { onNew?.invoke(shown) }
            }
        },
        modifier = Modifier.fillMaxWidth().onGloballyPositioned { origin = it.positionInWindow() },
    ) { ms, cons ->
        val caret = ed.caret.translate(-origin)
        val gap = 8.dp.roundToPx()
        val side = 24.dp.roundToPx()
        val below = cons.maxHeight - caret.bottom.toInt() - gap * 2
        // 각주를 적을 때는 커서가 이 칸의 아래(막대)에 있다: 카드는 막대 바로 위에 선다.
        val top = caret.top.toInt().coerceAtMost(cons.maxHeight)
        val above = top - gap * 2
        val room = 260.dp.roundToPx()
        val w = (cons.maxWidth - side * 2).coerceAtMost(480.dp.roundToPx()).coerceAtLeast(0)
        val need = ms.first().maxIntrinsicHeight(w).coerceAtMost(room)
        val down = below >= need || below >= above
        val m = ms.first().measure(Constraints(w, w, 0, (if (down) below else above).coerceIn(0, room)))
        val x = if (cons.maxWidth - side * 2 <= w) side else (caret.left.toInt() - w / 4).coerceIn(side, cons.maxWidth - side - w)
        layout(cons.maxWidth, cons.maxHeight) { m.place(x, if (down) caret.bottom.toInt() + gap else top - gap - m.height) }
    }
}

@Composable
private fun AskRow(title: String, kind: String?, lead: @Composable () -> Unit, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().tap(RoundedCornerShape(0.dp), onClick).heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    lead()
    Text(title, Modifier.weight(1f), style = Cv.type.item, color = Cv.colors.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (kind != null) Text(kind, style = Cv.type.caption, color = Cv.colors.sub, maxLines = 1)
}
