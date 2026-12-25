package app.civilight.pro.feature.mindmap.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.RowShape
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.effects.light.ScrollLight
import app.civilight.pro.core.ui.Tones
import app.civilight.pro.core.ui.pagePadding

/**
 * 리스트로 보기: 관계마다 한 줄. 누르면 관계도의 그 자리로 간다. 읽어 주기와 키보드로 관계를 차례로 볼 수 있는 길이기도 하다.
 */
@Composable
internal fun GraphList(g: Graph, lines: List<Line>, cards: Map<String, CardInfo>, store: ProjectStore, tones: Tones, flight: Flight, list: LazyListState) {
    val rows = remember(lines, cards) { lines.filter { it.a in cards && it.b in cards } }
    // 줄이 여럿인 카드의 이름은 나뉘어 갈 수 없으므로 그 반대쪽 이름이 난다.
    val hubs = remember(rows) { rows.flatMap { listOf(it.a, it.b) }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys }
    val alone = remember(rows, cards) { val used = rows.flatMapTo(HashSet()) { listOf(it.a, it.b) }; cards.values.filter { it.id !in used } }
    ScrollLight(list)
    LazyColumn(Modifier.fillMaxSize(), list, pagePadding()) {
        if (rows.isEmpty()) item("~없음") { Text("관계 없음 · 카드를 골라 연결", Modifier.padding(vertical = 20.dp).late(flight, 0), style = Cv.type.note, color = Cv.colors.sub) }
        itemsIndexed(rows, { _, l -> l.id }) { i, l ->
            val a = cards.getValue(l.from); val b = cards.getValue(l.to)
            val read = "${a.name}${if (l.mutual) "," else "에서"} ${b.name}${if (l.label.isEmpty()) "" else ", ${l.label}"}"
            val seat = remember { Seat(i) }.also { it.row = i }
            DisposableEffect(seat, l.id) { flight.seats[l.id] = seat; onDispose { if (flight.seats[l.id] === seat) flight.seats.remove(l.id) } }
            val title = Names("${a.name} · ${b.name}", if (a.id in hubs) b else a, if (a.id in hubs) a.name.length + 3 else 0)
            FlightRow(flight, seat, title, l.label.ifEmpty { "이름 없는 관계" }, i > 0, { g.showLine(l.id) }, moving().semantics {
                contentDescription = read
                // 판의 선은 그림이라 읽어 주기로 누를 수 없다. 선의 메뉴에 있는 일을 줄에서 한다.
                if (g.canEdit) customActions = buildList {
                    add(CustomAccessibilityAction("이름 변경") { g.renameListed(l.id); true })
                    if (!l.mutual) add(CustomAccessibilityAction("방향 전환") { g.flip(l.id); true })
                    add(CustomAccessibilityAction("연결 끊기") { g.askCut(l.id); true })
                }
            }) {
                CardMark(a, store, tones, Modifier.flies(flight, seat, g.state.node(a.id)))
                Icon(if (l.mutual) Ic.Swap else Ic.Right, null, Modifier.size(16.dp).late(flight, i), tint = Cv.colors.sub)
                CardMark(b, store, tones, Modifier.flies(flight, seat, g.state.node(b.id)))
            }
        }
        if (alone.isNotEmpty()) {
            item("~홀로") { Section("이어지지 않은 카드", Modifier.padding(top = if (rows.isEmpty()) 0.dp else 24.dp).late(flight, rows.size)) }
            itemsIndexed(alone, { _, c -> c.id }) { i, c ->
                val seat = remember { Seat(0) }.also { it.row = rows.size + i }
                FlightRow(flight, seat, Names(c.name, c, 0), c.desc, i > 0, { g.showListed(c.id) }, moving()) { CardMark(c, store, tones, Modifier.flies(flight, seat, g.state.node(c.id))) }
            }
        }
    }
}

@Composable
private fun LazyItemScope.moving(): Modifier = if (Cv.reducedMotion) Modifier else Modifier.animateItem()

/** 줄의 제목과, 그 가운데 얼굴과 함께 날아올 이름([card])이 시작하는 글자([start]). */
private class Names(val text: String, val card: CardInfo, val start: Int)

/** `CvRow`와 같은 모양의 줄. 얼굴이 날아와 앉은 뒤에 글과 선이 나타나야 해서 따로 짠다. */
@Composable
private fun FlightRow(f: Flight, seat: Seat, title: Names, desc: String, line: Boolean, onClick: () -> Unit, modifier: Modifier, faces: @Composable RowScope.() -> Unit) {
    val c = Cv.colors; val i = seat.row
    Row(
        modifier.bleed(12.dp).fillMaxWidth()
            .drawBehind { if (line) { val x = 12.dp.toPx(); drawLine(c.line, Offset(x, 0f), Offset(size.width - x, 0f), 1.dp.toPx(), alpha = f.late(i)) } }
            .tap(RowShape, onClick).heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically, content = faces)
        Column(Modifier.weight(1f)) {
            RowTitle(f, seat, title)
            if (desc.isNotEmpty()) Text(desc, Modifier.late(f, i), style = Cv.type.caption, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 날아오는 동안에는 이름 하나가 판의 카드에서 오고, 제목의 나머지는 앉은 뒤에 나타난다. 앉으면 한 줄의 글이다. */
@Composable
private fun RowTitle(f: Flight, seat: Seat, title: Names) {
    val c = Cv.colors
    val node = f.state.node(title.card.id)?.takeIf { !Cv.reducedMotion }
    val flying by remember(f, seat) { derivedStateOf { f.of(seat.row) < 1f } }
    val end = title.start + title.card.name.length
    val on = node != null && flying && end <= title.text.length
    var x by remember(title.text) { mutableStateOf<Float?>(null) }
    Box {
        Text(
            if (on) buildAnnotatedString { append(title.text); addStyle(SpanStyle(color = Color.Transparent), title.start, end) } else AnnotatedString(title.text),
            Modifier.late(f, seat.row), style = Cv.type.item, color = c.on, maxLines = 1, overflow = TextOverflow.Ellipsis,
            // 줄임표 뒤로 넘어간 이름은 날지 않는다.
            onTextLayout = { x = if (title.start < it.getLineEnd(0, visibleEnd = true)) it.getHorizontalPosition(title.start, true) else null },
        )
        val at = x
        if (on && node != null && at != null) {
            val half = with(LocalDensity.current) { Cv.type.caption.lineHeight.toDp().value } / 2
            Text(title.card.name, Modifier.padding(start = with(LocalDensity.current) { at.toDp() }).nameFlies(f, seat, node, half).clearAndSetSemantics {}, style = Cv.type.item, color = c.on, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 얼굴이 앉은 뒤에 나타나는 것의 짙기. */
private fun Flight.late(i: Int) = smooth(0.6f, 1f, of(i))
private fun Modifier.late(f: Flight, i: Int) = graphicsLayer { alpha = f.late(i) }
