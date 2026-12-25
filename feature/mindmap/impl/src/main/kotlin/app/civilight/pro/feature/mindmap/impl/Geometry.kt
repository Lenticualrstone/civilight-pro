package app.civilight.pro.feature.mindmap.impl

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/*
 * 관계도의 자리 셈. 화면과 상관없는 순수 함수만 둔다(시험: GeometryTest).
 * 길이의 단위는 dp(= JSON Canvas 한 칸), 판 위의 보기([View])만 픽셀이다.
 */

/** 카드 모서리의 둥글기. 높이 56이면 양 끝이 반원이 된다. */
internal const val CARD_R = 28f
internal const val CARD_H = 56f
/** 저장할 때 적는 카드 크기(예전부터의 값). 화면의 폭은 글에 맞추고, 이 상자의 가운데만 맞춘다. */
internal const val STORED_W = 168
internal const val STORED_H = 56

/** 카드 한 장의 자리: 가운데와 반 폭 · 반 높이. */
internal data class CardBox(val x: Float, val y: Float, val hw: Float, val hh: Float) {
    val left get() = x - hw
    val right get() = x + hw
    val top get() = y - hh
    val bottom get() = y + hh

    /** 둥근 모서리까지 따진 안쪽인지. [grow]만큼 부풀려 본다. */
    fun holds(px: Float, py: Float, grow: Float = 0f): Boolean {
        val r = min(CARD_R, min(hw, hh)) + grow
        val dx = max(abs(px - x) - (hw + grow - r), 0f)
        val dy = max(abs(py - y) - (hh + grow - r), 0f)
        return dx * dx + dy * dy <= r * r
    }

    fun overlaps(o: CardBox, gap: Float): Boolean = abs(x - o.x) < hw + o.hw + gap && abs(y - o.y) < hh + o.hh + gap
}

/** 모든 카드를 감싸는 네모. 카드가 없으면 null. */
internal fun boundsOf(boxes: List<CardBox>): CardBox? {
    if (boxes.isEmpty()) return null
    val l = boxes.minOf { it.left }; val r = boxes.maxOf { it.right }
    val t = boxes.minOf { it.top }; val b = boxes.maxOf { it.bottom }
    return CardBox((l + r) / 2, (t + b) / 2, (r - l) / 2, (b - t) / 2)
}

// ── 보기: 판의 이동과 배율 ──

internal const val MIN_ZOOM = 0.25f
internal const val MAX_ZOOM = 2f

/** 판의 한 점(dp) w는 화면의 [x] + w × [zoom] × 화면 밀도(px)에 보인다. */
internal data class View(val x: Float, val y: Float, val zoom: Float)

/** ([fx], [fy])(px)에 보이는 점이 그 자리에 머물도록 배율만 바꾼다. */
internal fun View.zoomTo(next: Float, fx: Float, fy: Float): View {
    val z = next.coerceIn(MIN_ZOOM, MAX_ZOOM)
    val k = z / zoom
    return View(fx - (fx - x) * k, fy - (fy - y) * k, z)
}

/** [bounds]가 [w] × [h](px) 판에 다 들어오는 보기. 사방 [margin]을 비우고, 100%보다 키우지 않는다. */
internal fun fitView(bounds: CardBox, w: Float, h: Float, density: Float, margin: Float = 32f): View {
    val z = min((w / density - margin * 2) / max(bounds.hw * 2, 1f), (h / density - margin * 2) / max(bounds.hh * 2, 1f)).coerceIn(MIN_ZOOM, 1f)
    return centerView(bounds.x, bounds.y, z, w, h, density)
}

/** 판의 한 점을 가운데에 놓는 보기. */
internal fun centerView(wx: Float, wy: Float, zoom: Float, w: Float, h: Float, density: Float) =
    View(w / 2 - wx * zoom * density, h / 2 - wy * zoom * density, zoom)

/** 판을 밀 수 있는 끝: 마지막 카드가 판의 가운데에 올 때까지. [View.x] · [View.y]의 범위. */
internal class PanRange(val minX: Float, val maxX: Float, val minY: Float, val maxY: Float) {
    fun clamp(v: View) = v.copy(x = v.x.coerceIn(minX, maxX), y = v.y.coerceIn(minY, maxY))
}

internal fun panRange(bounds: CardBox, zoom: Float, w: Float, h: Float, density: Float): PanRange {
    val k = zoom * density
    return PanRange(w / 2 - bounds.right * k, w / 2 - bounds.left * k, h / 2 - bounds.bottom * k, h / 2 - bounds.top * k)
}

/** 끝을 넘으면 늘어날수록 무거워진다. [room] = 다 늘어났을 때의 길이. */
internal fun rubber(v: Float, lo: Float, hi: Float, room: Float): Float = when {
    v < lo -> lo - room * (1 - 1 / ((lo - v) * 0.55f / room + 1))
    v > hi -> hi + room * (1 - 1 / ((v - hi) * 0.55f / room + 1))
    else -> v
}

// ── 붙음과 정렬선 ──

/** 정렬선 하나. [vertical]이면 x = [at]에서 [from]–[to]까지 세로로. */
internal data class Guide(val vertical: Boolean, val at: Float, val from: Float, val to: Float)

/** 붙을 만큼 옮길 길이와 그때 보일 정렬선. */
internal data class Snap(val dx: Float, val dy: Float, val guides: List<Guide>)

/** 다른 카드의 가운데 · 끝과 [reach] 안에서 맞으면 붙는다. 같은 거리면 가운데가 먼저. */
internal fun snapTo(me: CardBox, others: List<CardBox>, reach: Float): Snap {
    val dx = nearest(me.x, me.hw, others, reach) { it.x to it.hw }
    val dy = nearest(me.y, me.hh, others, reach) { it.y to it.hh }
    if (dx == null && dy == null) return Snap(0f, 0f, emptyList())
    val now = me.copy(x = me.x + (dx?.first ?: 0f), y = me.y + (dy?.first ?: 0f))
    val guides = ArrayList<Guide>(2)
    if (dx != null) {
        val at = now.x + now.hw * dx.second
        val mates = others.filter { abs(it.x + it.hw * dx.second - at) < 0.5f } + now
        guides += Guide(true, at, mates.minOf { it.top } - 12, mates.maxOf { it.bottom } + 12)
    }
    if (dy != null) {
        val at = now.y + now.hh * dy.second
        val mates = others.filter { abs(it.y + it.hh * dy.second - at) < 0.5f } + now
        guides += Guide(false, at, mates.minOf { it.left } - 12, mates.maxOf { it.right } + 12)
    }
    return Snap(dx?.first ?: 0f, dy?.first ?: 0f, guides)
}

/** 옮길 길이와 맞은 곳(-1 앞 끝, 0 가운데, 1 뒤 끝). */
private inline fun nearest(at: Float, half: Float, others: List<CardBox>, reach: Float, of: (CardBox) -> Pair<Float, Float>): Pair<Float, Int>? {
    var best: Pair<Float, Int>? = null
    for (side in intArrayOf(0, -1, 1)) for (o in others) {
        val (c, h) = of(o)
        val d = c + h * side - (at + half * side)
        if (abs(d) <= reach && (best == null || abs(d) < abs(best.first) - 0.01f)) best = d to side
    }
    return best
}

// ── 빈자리 · 이웃 ──

/** ([x], [y]) 가까이에서 다른 카드와 [gap] 이상 떨어진 자리의 가운데. 고리 모양으로 넓혀 가며 찾는다. */
internal fun freeSpot(taken: List<CardBox>, x: Float, y: Float, hw: Float, hh: Float, gap: Float = 24f): Pair<Float, Float> {
    val step = 32
    for (ring in 0..60) {
        var best: Pair<Float, Float>? = null
        var least = Int.MAX_VALUE
        for (i in -ring..ring) for (j in -ring..ring) {
            if (max(abs(i), abs(j)) != ring || i * i + j * j >= least) continue
            val b = CardBox(x + i * step, y + j * step, hw, hh)
            if (taken.none { it.overlaps(b, gap) }) { least = i * i + j * j; best = b.x to b.y }
        }
        if (best != null) return best
    }
    return x to y
}

/** 화살표로 옮겨 갈 카드. ([ux], [uy]) = 누른 쪽. 그쪽에 카드가 없으면 null. */
internal fun nextCard(from: CardBox, all: List<CardBox>, ux: Int, uy: Int): Int? = all.indices.filter { i ->
    val a = (all[i].x - from.x) * ux + (all[i].y - from.y) * uy
    a > 1f && abs((all[i].x - from.x) * uy) + abs((all[i].y - from.y) * ux) <= a * 2.5f
}.minByOrNull { i ->
    val dx = all[i].x - from.x; val dy = all[i].y - from.y
    abs(dx * ux + dy * uy) + 2f * (abs(dx * uy) + abs(dy * ux))
}

/** 점과 카드 사이의 거리(안이면 0). */
internal fun gapTo(b: CardBox, px: Float, py: Float): Float = hypot(max(abs(px - b.x) - b.hw, 0f), max(abs(py - b.y) - b.hh, 0f))
