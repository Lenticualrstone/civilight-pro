package app.civilight.pro.feature.mindmap.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.text.drawText
import app.civilight.pro.core.designsystem.Cv
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** 줄 하나의 얼굴들이 앉은 곳(카드 id → 자리). */
internal class Seat(var row: Int) { val faces = HashMap<String, LayoutCoordinates>() }

/**
 * 관계도 ↔ 리스트의 진행(시안 anim-GList). 선 하나가 한 줄이 된다: 두 카드의 얼굴과 바깥 카드의 이름이 그 줄로 날아가고,
 * 선은 두 얼굴 사이로 줄어들며 사라진다. 나머지 글은 얼굴이 앉은 뒤에 나타난다. 화면에 보이는 줄만 셈한다.
 */
internal class Flight(val at: State<Float>, val state: GraphState, private val top: () -> Int = { 0 }) {
    /** 판이 놓인 곳. */
    var plate: LayoutCoordinates? = null
    /** 선 id → 그 줄. */
    val seats = HashMap<String, Seat>()
    /** [i]번째 줄의 진행: 보이는 윗줄([top])부터 조금씩 늦게 떠난다. */
    fun of(i: Int): Float { val late = (i - top()).coerceIn(0, 10) * 0.04f; return ((at.value - late) / (1 - 0.4f)).coerceIn(0f, 1f).let { if (at.value >= 0.999f) 1f else it } }

    /** 카드 안의 얼굴(가운데) · 이름(왼쪽 가운데)이 판에서 보이는 자리(px). */
    fun face(n: CardNode) = spot(n, 13f + lead(n) / 2, 0f)
    fun name(n: CardNode, half: Float) = spot(n, 13f + lead(n) + 12f, if (n.info.desc.isEmpty()) 0f else -half)
    private fun spot(n: CardNode, dx: Float, dy: Float) = Offset(state.view.screenX(n.x - n.hw + dx), state.view.screenY(n.y + dy))
    private fun lead(n: CardNode) = if (faced(n.info.page)) 32f else 20f
    /** [to]의 한 점이 판에서 어디인지(px). 아직 놓이지 않았으면 null. */
    fun on(to: LayoutCoordinates?, x: Float, y: Float): Offset? {
        val p = plate?.takeIf { it.isAttached } ?: return null
        val t = to?.takeIf { it.isAttached } ?: return null
        return p.localPositionOf(t, Offset(t.size.width * x, t.size.height * y))
    }
}

/** [a]에서 [b]까지 부드럽게 0–1. */
internal fun smooth(a: Float, b: Float, v: Float): Float { val t = ((v - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
private fun mix(a: Float, b: Float, v: Float) = a + (b - a) * v

/** 판에 있던 얼굴([node])의 자리에서 제 자리로. */
@Composable
internal fun Modifier.flies(f: Flight, seat: Seat, node: CardNode?): Modifier {
    if (Cv.reducedMotion || node == null) return this
    return onPlaced { seat.faces[node.id] = it }.graphicsLayer {
        val v = f.of(seat.row)
        if (v >= 1f) return@graphicsLayer
        val to = f.on(seat.faces[node.id], 0.5f, 0.5f)
        if (to == null) { alpha = v; return@graphicsLayer }
        val gap = f.face(node) - to
        translationX = gap.x * (1 - v); translationY = gap.y * (1 - v)
        val s = mix(f.state.view.zoom, 1f, v); scaleX = s; scaleY = s
        alpha = smooth(0f, 0.15f, v)
    }
}

/** 카드의 이름이 줄의 이름으로. 얼굴과 나란히 날다가 제 칸으로 갈라져 앉는다. [half] = 설명 줄의 반 높이(dp). */
@Composable
internal fun Modifier.nameFlies(f: Flight, seat: Seat, node: CardNode, half: Float): Modifier {
    var me by remember { mutableStateOf<LayoutCoordinates?>(null) }
    return onPlaced { me = it }.graphicsLayer {
        val v = f.of(seat.row)
        val to = f.on(me, 0f, 0.5f); val face = f.on(seat.faces[node.id], 0.5f, 0.5f)
        if (to == null || face == null) { alpha = 0f; return@graphicsLayer }
        val lead = f.face(node) - face; val gap = f.name(node, half) - to; val j = 1 - smooth(0.3f, 1f, v)
        translationX = lead.x * (1 - v) + (gap.x - lead.x) * j; translationY = lead.y * (1 - v) + (gap.y - lead.y) * j
        transformOrigin = TransformOrigin(0f, 0.5f)
        val s = mix(f.state.view.zoom, 1f, v); scaleX = s; scaleY = s
        alpha = smooth(0f, 0.15f, v)
    }
}

/** 가는 동안의 선들. 줄이 화면에 없으면 그 자리에서 옅어지기만 한다. */
internal fun DrawScope.drawFlight(f: Flight, ink: LineInk, brush: LineBrush) {
    val s = f.state; s.frame
    val view = s.view; val d = density; val k = view.zoom
    if (!view.ready) return
    for (e in s.lines) {
        val seat = f.seats[e.line.id]
        val v = if (seat != null) f.of(seat.row) else f.at.value
        val fade = (1 - smooth(0f, 0.35f, v)) * e.dim
        if (fade <= 0f || e.bend.isNaN()) continue
        fun end(n: CardNode): CardBox {
            val x = view.screenX(n.x) / d; val y = view.screenY(n.y) / d
            val to = f.on(seat?.faces?.get(n.id), 0.5f, 0.5f) ?: return CardBox(x, y, n.hw * k, n.hh * k)
            return CardBox(mix(x, to.x / d, v), mix(y, to.y / d, v), mix(n.hw * k, 16f, v), mix(n.hh * k, 16f, v))
        }
        val c = FlightCurve.apply { set(end(e.a), end(e.b), e.bend * k * (1 - v)) }
        if (!c.open) continue
        val name = e.name
        // 이름 자리는 비워 둔다. 판이 옅어지는 중이라 바탕색으로 가릴 수 없다.
        val gap = if (name == null) 0f else { val ux = max(abs(c.ux(e.at)), 0.001f); val uy = max(abs(c.uy(e.at)), 0.001f); min(e.nameW * k / 2 / ux, e.nameH * k / 2 / uy) / max(c.pace(e.at), 0.001f) }
        val color = lerp(ink.edge, ink.accent, e.hot)
        val p = brush.path.apply { rewind() }
        flightPath(p, c, e, gap, d)
        drawPath(p, color, fade, Stroke((1.5f + 0.5f * e.hot) * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val clear = (1 - smooth(0f, 0.25f, v)) * (labelRoom(c, e.nameW * k) / 12f).coerceIn(0f, 1f) * e.dim
        if (name != null && clear > 0f) {
            val at = Offset(c.x(e.at) * d, c.y(e.at) * d); val z = mix(k, 1f, v)
            withTransform({ scale(z, z, at) }) { drawText(name, color = lerp(ink.on, ink.accent, e.hot), topLeft = at - Offset(name.size.width / 2f, name.size.height / 2f), alpha = clear) }
        }
    }
}

private val FlightCurve = Curve()

private fun flightPath(p: Path, c: Curve, e: LineNode, gap: Float, d: Float) {
    if (gap <= 0f) p.piece(c, c.t0, c.t1, d)
    else { if (c.t0 < e.at - gap) p.piece(c, c.t0, e.at - gap, d); if (e.at + gap < c.t1) p.piece(c, e.at + gap, c.t1, d) }
    if (c.span > 12f) {
        if (e.headB > 0.05f) p.arrow(c, c.t1 - 4f / max(c.pace(c.t1), 0.001f), 1f, e.headB, d)
        if (e.headA > 0.05f) p.arrow(c, c.t0 + 4f / max(c.pace(c.t0), 0.001f), -1f, e.headA, d)
    }
}
