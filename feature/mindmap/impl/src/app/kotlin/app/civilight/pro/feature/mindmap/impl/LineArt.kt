package app.civilight.pro.feature.mindmap.impl

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.drawText
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** 선을 그릴 색. [card] = 카드의 바탕(점의 띠). */
internal class LineInk(val edge: Color, val accent: Color, val on: Color, val plate: Color, val card: Color)

/** 그릴 때마다 새로 만들지 않고 돌려 쓰는 붓. */
internal class LineBrush { val path = Path() }

/** 카드 아래에 깔리는 것: 선 · 관계 이름 · 잇는 점선 · 정렬선. 보이는 것만 그린다. */
internal fun DrawScope.drawLines(state: GraphState, ink: LineInk, brush: LineBrush) {
    state.frame
    val view = state.view
    if (!view.ready) return
    val d = density
    val seen = view.seen(24f)
    withTransform({ translate(view.x, view.y); scale(view.zoom, view.zoom, Offset.Zero) }) {
        for (e in state.lines) line(e, ink, brush, seen, d, hot = e.line.id == state.hot, bare = e.line.id == state.hushed)
        state.tie.pending?.let { line(it, ink, brush, seen, d, hot = true) }
        state.tie.pull?.takeIf { it.out }?.let { p ->
            val c = p.from.now()
            val len = hypot(p.x - c.x, p.y - c.y)
            val rim = CurveOnce.apply { set(c.x, c.y, c.hw, c.hh, p.x, p.y, 0.1f, 0.1f, 0f) }
            if (!c.holds(p.x, p.y) && len > 0f) {
                val a = Offset(rim.x(rim.t0) * d, rim.y(rim.t0) * d); val b = Offset(p.x * d, p.y * d)
                // 점선의 마디를 끝점에 묶는다: 끝을 끌면 카드에서 풀려 나온다.
                drawLine(ink.accent, b, a, 2f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * d, 6f * d)))
            }
        }
        for (g in state.guides) {
            val w = 1f / view.zoom * d
            if (g.vertical) drawLine(ink.accent, Offset(g.at * d, g.from * d), Offset(g.at * d, g.to * d), w)
            else drawLine(ink.accent, Offset(g.from * d, g.at * d), Offset(g.to * d, g.at * d), w)
        }
    }
}

private val CurveOnce = Curve()

/** 고른 카드 양 끝의 점: 지름 12와 카드 색의 띠 2. 확대해도 크기는 같다. 카드보다 위에 그린다. */
internal fun DrawScope.drawDots(state: GraphState, ink: LineInk) {
    state.frame
    val view = state.view; val tie = state.tie
    if (!view.ready) return
    for (side in tie.sides) {
        if (!tie.shown(side)) continue
        val at = Offset(view.screenX(tie.dotX(side)), view.screenY(tie.dotY(side)))
        val s = (if (tie.held(side) != null) 1.2f else 1f) * density
        drawCircle(ink.card, 8f * s, at)
        drawCircle(ink.accent, 6f * s, at)
    }
}

/** [hot]이면 강조하고, [bare]면 이름은 그리지 않는다(그 자리에 입력란이 있다). */
private fun DrawScope.line(e: LineNode, ink: LineInk, brush: LineBrush, seen: CardBox, d: Float, hot: Boolean, bare: Boolean = false) {
    val c = e.shape()
    if (!c.open || e.bend.isNaN()) return
    val pad = e.nameW / 2 + 12f
    if (max(max(c.ax, c.bx), c.cx) < seen.left - pad || min(min(c.ax, c.bx), c.cx) > seen.right + pad || max(max(c.ay, c.by), c.cy) < seen.top - pad || min(min(c.ay, c.by), c.cy) > seen.bottom + pad) return
    val color = if (hot) ink.accent else ink.edge
    val width = (if (hot) 2f else 1.5f) * d
    val stroke = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val p = brush.path.apply { rewind() }
    // 카드 밑으로 조금 들어가 테두리와 틈 없이 만난다.
    val tuck = 2f / max(c.span, 1f)
    val from = max(c.t0 - tuck, 0f); val to = min(c.t1 + tuck, 1f)
    p.piece(c, from, to, d)
    if (c.span > 12f) {
        if (e.headB) p.arrow(c, c.t1 - 4f / max(c.pace(c.t1), 0.001f), 1f, d)
        if (e.headA) p.arrow(c, c.t0 + 4f / max(c.pace(c.t0), 0.001f), -1f, d)
    }
    // 화살촉까지 한 획으로 그린다. 따로 그으면 옅어진 선에서 겹친 자리만 짙다.
    drawPath(p, color, e.dim, stroke)
    val name = e.name?.takeIf { !bare } ?: return
    val alpha = (labelRoom(c, e.nameW) / 12f).coerceIn(0f, 1f)
    if (alpha <= 0f) return
    val x = c.x(e.at) * d; val y = c.y(e.at) * d
    val w = e.nameW * d; val hh = e.nameH * d
    // 이름의 바탕은 옅어지지 않는다. 그러지 않으면 선이 글자 사이로 비친다.
    drawRect(ink.plate, Offset(x - w / 2, y - hh / 2), Size(w, hh), alpha = alpha)
    val text = if (hot) e.strong?.invoke() ?: name else name
    drawText(text, if (hot) ink.accent else ink.on, Offset(x - text.size.width / 2f, y - text.size.height / 2f), alpha * e.dim)
}

/** 곡선의 한 토막([a]–[b]). */
internal fun Path.piece(c: Curve, a: Float, b: Float, d: Float) {
    moveTo(c.x(a) * d, c.y(a) * d)
    if (c.straight) lineTo(c.x(b) * d, c.y(b) * d)
    else quadraticTo(((1 - a) * (1 - b) * c.ax + ((1 - a) * b + a * (1 - b)) * c.cx + a * b * c.bx) * d, ((1 - a) * (1 - b) * c.ay + ((1 - a) * b + a * (1 - b)) * c.cy + a * b * c.by) * d, c.x(b) * d, c.y(b) * d)
}

/** 끝에서 4 떨어진 열린 화살촉(뒤로 9, 옆으로 5). [way] = 나아가는 쪽이면 1. */
internal fun Path.arrow(c: Curve, t: Float, way: Float, d: Float) {
    val x = c.x(t) * d; val y = c.y(t) * d
    val u = c.ux(t) * way * d; val v = c.uy(t) * way * d
    moveTo(x - 9 * u + 5 * v, y - 9 * v - 5 * u); lineTo(x, y); lineTo(x - 9 * u - 5 * v, y - 9 * v + 5 * u)
}
