package app.civilight.pro.feature.mindmap.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import kotlin.math.min

/** 관계도 ↔ 리스트의 진행. 판의 카드에 있던 얼굴이 줄의 얼굴 자리로 날아간다. */
internal class Flight(val at: State<Float>, val state: GraphState) {
    /** 판이 놓인 곳. */
    var plate: LayoutCoordinates? = null
    /** [i]번째 줄의 진행: 윗줄부터 조금씩 늦게 떠난다. */
    fun of(i: Int): Float { val late = min(i, 10) * 0.04f; return ((at.value - late) / (1 - 0.4f)).coerceIn(0f, 1f).let { if (at.value >= 0.999f) 1f else it } }
}

private fun ease(a: Float, b: Float, v: Float): Float { val t = ((v - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

/** 판에 있던 얼굴([node])의 자리에서 제 자리로. */
@Composable
private fun Modifier.flies(f: Flight, i: Int, node: CardNode?): Modifier {
    if (Cv.reducedMotion || node == null) return this
    var me by remember { mutableStateOf<LayoutCoordinates?>(null) }
    return onPlaced { me = it }.graphicsLayer {
        val v = f.of(i)
        if (v >= 1f) return@graphicsLayer
        val here = me?.takeIf { it.isAttached }; val plate = f.plate?.takeIf { it.isAttached }
        if (here == null || plate == null) { alpha = v; return@graphicsLayer }
        val view = f.state.view; val k = view.zoom * density
        val lead = node.now().left + 1 + 12 + size.width / density / 2
        val from = Offset(view.screenX(lead), view.screenY(node.y))
        val to = plate.localPositionOf(here, Offset(size.width / 2, size.height / 2))
        translationX = (from.x - to.x) * (1 - v); translationY = (from.y - to.y) * (1 - v)
        val s = view.zoom + (1 - view.zoom) * v; scaleX = s; scaleY = s
        alpha = ease(0f, 0.15f, v)
    }
}

/**
 * 리스트로 보기: 관계마다 한 줄. 누르면 관계도의 그 자리로 간다. 읽어 주기와 키보드로 관계를 차례로 볼 수 있는 길이기도 하다.
 */
@Composable
internal fun GraphList(g: Graph, lines: List<Line>, cards: Map<String, CardInfo>, store: ProjectStore, tones: Tones, flight: Flight) {
    val list = rememberLazyListState()
    val rows = remember(lines, cards) { lines.filter { it.a in cards && it.b in cards } }
    val alone = remember(rows, cards) { val used = rows.flatMapTo(HashSet()) { listOf(it.a, it.b) }; cards.values.filter { it.id !in used } }
    ScrollLight(list)
    LazyColumn(Modifier.fillMaxSize(), list, pagePadding()) {
        if (rows.isEmpty()) item("~없음") { Text("관계 없음 · 카드를 골라 연결", Modifier.padding(vertical = 20.dp).late(flight, 0), style = Cv.type.note, color = Cv.colors.sub) }
        itemsIndexed(rows, { _, l -> l.id }) { i, l ->
            val a = cards.getValue(l.from); val b = cards.getValue(l.to)
            val read = "${a.name}${if (l.mutual) "," else "에서"} ${b.name}${if (l.label.isEmpty()) "" else ", ${l.label}"}"
            FlightRow(flight, i, "${a.name} · ${b.name}", l.label.ifEmpty { "이름 없는 관계" }, i > 0, { g.showLine(l.id) }, Modifier.animateItem().semantics { contentDescription = read }) {
                CardMark(a, store, tones, Modifier.flies(flight, i, g.state.node(a.id)))
                Icon(if (l.mutual) Ic.Swap else Ic.Right, null, Modifier.size(16.dp).late(flight, i), tint = Cv.colors.sub)
                CardMark(b, store, tones, Modifier.flies(flight, i, g.state.node(b.id)))
            }
        }
        if (alone.isNotEmpty()) {
            item("~홀로") { Section("이어지지 않은 카드", Modifier.padding(top = if (rows.isEmpty()) 0.dp else 24.dp).late(flight, rows.size)) }
            itemsIndexed(alone, { _, c -> c.id }) { i, c ->
                FlightRow(flight, rows.size + i, c.name, c.desc, i > 0, { g.kept.list = false; g.show(c.id) }, Modifier.animateItem()) { CardMark(c, store, tones, Modifier.flies(flight, rows.size + i, g.state.node(c.id))) }
            }
        }
    }
}

/** `CvRow`와 같은 모양의 줄. 얼굴이 날아와 앉은 뒤에 글과 선이 나타나야 해서 따로 짠다. */
@Composable
private fun FlightRow(f: Flight, i: Int, title: String, desc: String, line: Boolean, onClick: () -> Unit, modifier: Modifier, faces: @Composable RowScope.() -> Unit) {
    val c = Cv.colors
    Row(
        modifier.bleed(12.dp).fillMaxWidth()
            .drawBehind { if (line) { val x = 12.dp.toPx(); drawLine(c.line, Offset(x, 0f), Offset(size.width - x, 0f), 1.dp.toPx(), alpha = f.late(i)) } }
            .tap(RowShape, onClick).heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically, content = faces)
        Column(Modifier.weight(1f).late(f, i)) {
            Text(title, style = Cv.type.item, color = c.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (desc.isNotEmpty()) Text(desc, style = Cv.type.caption, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 얼굴이 앉은 뒤에 나타나는 것의 짙기. */
private fun Flight.late(i: Int) = ease(0.6f, 1f, of(i))
private fun Modifier.late(f: Flight, i: Int) = graphicsLayer { alpha = f.late(i) }
