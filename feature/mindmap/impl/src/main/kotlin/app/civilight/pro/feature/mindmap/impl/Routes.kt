package app.civilight.pro.feature.mindmap.impl

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/*
 * 선의 길. 두 카드의 가운데를 잇는 곧은 선이 바탕이고, 다른 카드 뒤로 지나가게 되면 가운데를 옆으로 밀어 돌아간다.
 * 화면과 상관없는 순수 셈(시험: RoutesTest). 단위는 dp.
 */

/** 선이 지나는 길. [bend] = 곧은 선에서 가운데를 민 만큼, [at] = 이름이 앉는 곳(곡선의 0–1, 0.5면 두 카드의 한가운데). */
internal data class Route(val bend: Float, val at: Float)

/** 한 번에 미는 폭과 많아야 몇 번. */
private const val STEP = 30f
private const val TRIES = 11
/** 다른 카드와 선 · 이름 사이에 비울 틈. */
internal const val LINE_GAP = 10f
internal const val LABEL_GAP = 4f
internal const val LABEL_HH = 12f
private val SEATS = floatArrayOf(0f, -0.08f, 0.08f, -0.16f, 0.16f, -0.24f, 0.24f, -0.32f, 0.32f)

/** 선 하나의 모양: 두 카드의 가운데를 잇는 2차 곡선. 그릴 때마다 새로 만들지 않게 값을 바꿔 가며 쓴다. */
internal class Curve {
    var ax = 0f; var ay = 0f; var cx = 0f; var cy = 0f; var bx = 0f; var by = 0f
    /** 두 카드의 테두리를 지나는 곳(0–1). 카드가 붙어 있어 선이 보일 틈이 없으면 [open]이 false. */
    var t0 = 0f; var t1 = 1f; var open = true

    fun x(t: Float): Float { val s = 1 - t; return s * s * ax + 2 * s * t * cx + t * t * bx }
    fun y(t: Float): Float { val s = 1 - t; return s * s * ay + 2 * s * t * cy + t * t * by }
    /** 나아가는 쪽(길이 1). */
    fun ux(t: Float): Float { val dx = dx(t); val dy = dy(t); return dx / max(hypot(dx, dy), 0.001f) }
    fun uy(t: Float): Float { val dx = dx(t); val dy = dy(t); return dy / max(hypot(dx, dy), 0.001f) }
    /** t가 1만큼 갈 때의 길이. */
    fun pace(t: Float) = hypot(dx(t), dy(t))
    val straight get() = abs((ax + bx) / 2 - cx) + abs((ay + by) / 2 - cy) < 0.5f
    private fun dx(t: Float) = 2 * (1 - t) * (cx - ax) + 2 * t * (bx - cx)
    private fun dy(t: Float) = 2 * (1 - t) * (cy - ay) + 2 * t * (by - cy)

    fun set(a: CardBox, b: CardBox, bend: Float) = set(a.x, a.y, a.hw, a.hh, b.x, b.y, b.hw, b.hh, bend)

    fun set(x0: Float, y0: Float, hw0: Float, hh0: Float, x1: Float, y1: Float, hw1: Float, hh1: Float, bend: Float) {
        ax = x0; ay = y0; bx = x1; by = y1
        val len = max(hypot(bx - ax, by - ay), 0.001f)
        // 가운데가 bend만큼 밀리려면 조절점은 그 두 배.
        cx = (ax + bx) / 2 + (by - ay) / len * bend * 2
        cy = (ay + by) / 2 - (bx - ax) / len * bend * 2
        val a = CardBox(x0, y0, hw0, hh0)
        val b = CardBox(x1, y1, hw1, hh1)
        open = !a.holds(x(0.5f), y(0.5f)) && !b.holds(x(0.5f), y(0.5f)) && !b.holds(ax, ay)
        t0 = if (open) rim(a, 0f, 0.5f) else 0f
        t1 = if (open) rim(b, 1f, 0.5f) else 1f
    }

    /** 안([from])에서 밖([to])으로 가며 테두리를 만나는 곳. */
    private fun rim(box: CardBox, from: Float, to: Float): Float {
        var i = from; var o = to
        repeat(14) { val m = (i + o) / 2; if (box.holds(x(m), y(m))) i = m else o = m }
        return o
    }

    /** 보이는 선의 어림 길이. */
    val span: Float get() = if (open) hypot(x(t1) - x(t0), y(t1) - y(t0)) else 0f

    /** 다른 카드([o]) 뒤로 지나가는지. */
    fun crosses(o: CardBox, gap: Float = LINE_GAP): Boolean {
        // 곡선은 세 점이 이루는 세모를 벗어나지 않는다.
        if (max(max(ax, bx), cx) < o.left - gap || min(min(ax, bx), cx) > o.right + gap || max(max(ay, by), cy) < o.top - gap || min(min(ay, by), cy) > o.bottom + gap) return false
        val n = if (straight) 1 else ceil(span / 14f).toInt().coerceIn(6, 40)
        var px = x(t0); var py = y(t0)
        for (i in 1..n) {
            val t = t0 + (t1 - t0) * i / n
            val qx = x(t); val qy = y(t)
            if (meets(px, py, qx, qy, o, gap)) return true
            px = qx; py = qy
        }
        return false
    }

    /** 점에서 이 선까지의 거리. */
    fun away(px: Float, py: Float): Float {
        if (!open) return Float.MAX_VALUE
        var best = Float.MAX_VALUE
        var sx = x(t0); var sy = y(t0)
        for (i in 1..16) {
            val t = t0 + (t1 - t0) * i / 16
            val ex = x(t); val ey = y(t)
            val lx = ex - sx; val ly = ey - sy
            val k = (((px - sx) * lx + (py - sy) * ly) / max(lx * lx + ly * ly, 0.001f)).coerceIn(0f, 1f)
            best = min(best, hypot(sx + lx * k - px, sy + ly * k - py))
            sx = ex; sy = ey
        }
        return best
    }
}

/** 선분이 [o]를 [gap]만큼 부풀린 네모와 만나는지. */
internal fun meets(x0: Float, y0: Float, x1: Float, y1: Float, o: CardBox, gap: Float): Boolean {
    var lo = 0f; var hi = 1f
    val dx = x1 - x0; val dy = y1 - y0
    fun cut(p: Float, q: Float): Boolean {
        if (p == 0f) return q >= 0f
        val r = q / p
        if (p < 0) { if (r > hi) return false; if (r > lo) lo = r } else { if (r < lo) return false; if (r < hi) hi = r }
        return true
    }
    return cut(-dx, x0 - (o.left - gap)) && cut(dx, o.right + gap - x0) && cut(-dy, y0 - (o.top - gap)) && cut(dy, o.bottom + gap - y0)
}

/** 이름이 두 카드 사이에 들어갈 틈이 있는지. 없으면 이름을 그리지 않는다. */
internal fun labelRoom(c: Curve, labelW: Float): Float {
    if (!c.open) return -1f
    return c.span - abs(c.ux(0.5f)) * labelW - abs(c.uy(0.5f)) * LABEL_HH * 2
}

/**
 * [a]와 [b]를 잇는 길. 같은 두 카드 사이의 선이 여럿이면 [lane]으로 벌려 놓고 시작한다.
 * 다른 카드에 걸리면 조금씩 더 밀어 보고, 이름([labelW])이 걸리면 선을 따라 비켜 앉힌다.
 * [others]에 두 카드가 섞여 있어도 된다. [prefer]는 지금 휘어 있는 쪽 — 끄는 동안 길이 이리저리 튀지 않게 그쪽부터 본다.
 */
internal fun routeOf(a: CardBox, b: CardBox, lane: Float, labelW: Float, others: List<CardBox>, prefer: Float = 0f, curve: Curve = Curve()): Route {
    val reach = STEP * TRIES + abs(lane)
    val near = others.filter { it !== a && it !== b && it.right > min(a.x, b.x) - reach && it.left < max(a.x, b.x) + reach && it.bottom > min(a.y, b.y) - reach && it.top < max(a.y, b.y) + reach }
    curve.set(a, b, lane)
    val label = if (labelW > 0f && labelRoom(curve, labelW) > 0f) labelW else 0f
    if (!curve.open || near.isEmpty() && (label == 0f || seat(curve, label, a, b, near) == 0.5f)) return Route(lane, 0.5f)
    val first = if (prefer < lane) -1f else 1f
    var clear: Route? = null
    // 틈을 다 비우고 갈 길이 없으면, 닿지만 않는 길이라도 찾는다.
    for (gap in floatArrayOf(LINE_GAP, 2f)) {
        for (n in 0..TRIES * 2) {
            val k = (n + 1) / 2
            val bend = lane + STEP * k * if (n % 2 == 1) first else -first
            curve.set(a, b, bend)
            if (!curve.open || near.any { curve.crosses(it, gap) }) continue
            val at = seat(curve, label, a, b, near)
            if (at != null) return Route(bend, at)
            if (clear == null) clear = Route(bend, 0.5f)
        }
        if (clear != null) return clear
    }
    return Route(lane, 0.5f)
}

/** 이름이 어느 카드도 가리지 않는 곳. 없으면 null. */
private fun seat(c: Curve, labelW: Float, a: CardBox, b: CardBox, near: List<CardBox>): Float? {
    if (labelW == 0f) return 0.5f
    for (s in SEATS) {
        val t = 0.5f + (c.t1 - c.t0) * s
        val box = CardBox(c.x(t), c.y(t), labelW / 2, LABEL_HH)
        if (!box.overlaps(a, 0f) && !box.overlaps(b, 0f) && near.none { it.overlaps(box, LABEL_GAP) }) return t
    }
    return null
}
