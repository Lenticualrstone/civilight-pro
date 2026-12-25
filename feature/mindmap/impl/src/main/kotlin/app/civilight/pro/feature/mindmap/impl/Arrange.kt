package app.civilight.pro.feature.mindmap.impl

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/*
 * 자동 정렬(시험: ArrangeTest). 이어진 카드끼리 한 덩어리로 묶어, 한 칸씩 어긋난 격자에 놓는다.
 * 격자의 이웃은 비스듬한 네 자리라 이름이 앉을 틈이 저절로 생긴다. 이어진 카드가 가장 많은 것이 가운데.
 * 순서와 값이 같으면 결과도 늘 같다.
 */

/** 정렬할 카드의 반 폭 · 반 높이. */
internal class Tile(val hw: Float, val hh: Float)

private const val COL = 126f
private const val ROW = 140f
/** 이름 하나가 앉을 폭 · 높이. */
private const val NAME_W = 84f
private const val NAME_H = 76f
/** 덩어리와 덩어리, 홀로 있는 카드 사이. */
private const val APART = 72f
private const val ALONE = 24f

/**
 * [links] = 이어진 두 카드의 번호. [aspect] = 판의 폭 ÷ 높이. 결과는 카드마다의 가운데, 전체의 가운데가 ([cx], [cy]).
 */
internal fun arrange(tiles: List<Tile>, links: List<Pair<Int, Int>>, aspect: Float, cx: Float = 0f, cy: Float = 0f): List<Pair<Float, Float>> {
    if (tiles.isEmpty()) return emptyList()
    val near = Array(tiles.size) { LinkedHashSet<Int>() }
    for ((a, b) in links) if (a != b) { near[a] += b; near[b] += a }
    val x = FloatArray(tiles.size); val y = FloatArray(tiles.size)
    val blocks = ArrayList<List<Int>>()
    val seen = BooleanArray(tiles.size)
    for (s in tiles.indices) {
        if (seen[s] || near[s].isEmpty()) continue
        val group = ArrayList<Int>(); val queue = ArrayDeque(listOf(s)); seen[s] = true
        while (queue.isNotEmpty()) { val n = queue.removeFirst(); group += n; for (m in near[n]) if (!seen[m]) { seen[m] = true; queue += m } }
        blocks += group.sorted()
    }
    blocks.sortByDescending { it.size }
    for (g in blocks) lattice(g, tiles, near, aspect, x, y)
    val alone = tiles.indices.filter { near[it].isEmpty() }
    if (alone.isNotEmpty()) { rows(alone, tiles, aspect, x, y); blocks += alone }
    shelves(blocks, tiles, aspect, x, y)
    val all = boundsOf(tiles.indices.map { CardBox(x[it], y[it], tiles[it].hw, tiles[it].hh) })!!
    return tiles.indices.map { x[it] - all.x + cx to y[it] - all.y + cy }
}

/** 이어지지 않은 카드: 받은 순서대로 줄을 맞춰. */
private fun rows(group: List<Int>, tiles: List<Tile>, aspect: Float, x: FloatArray, y: FloatArray) {
    val w = group.maxOf { tiles[it].hw } * 2 + ALONE; val h = group.maxOf { tiles[it].hh } * 2 + ALONE
    val cols = ceil(sqrt(group.size * aspect * h / w)).toInt().coerceIn(1, group.size)
    group.forEachIndexed { i, n -> x[n] = i % cols * w; y[n] = i / cols * h }
}

/** 덩어리들을 판의 모양에 가깝게 줄지어 놓는다. */
private fun shelves(blocks: List<List<Int>>, tiles: List<Tile>, aspect: Float, x: FloatArray, y: FloatArray) {
    val boxes = blocks.map { g -> boundsOf(g.map { CardBox(x[it], y[it], tiles[it].hw, tiles[it].hh) })!! }
    val area = boxes.fold(0f) { s, b -> s + (b.hw * 2 + APART) * (b.hh * 2 + APART) }
    val width = max(boxes.maxOf { it.hw * 2 }, sqrt(area * aspect))
    var top = 0f; var i = 0
    while (i < blocks.size) {
        var end = i; var w = 0f
        while (end < blocks.size && (end == i || w + APART + boxes[end].hw * 2 <= width)) { w += (if (end == i) 0f else APART) + boxes[end].hw * 2; end++ }
        val tall = (i until end).maxOf { boxes[it].hh }
        var left = -w / 2
        for (b in i until end) {
            val o = boxes[b]
            for (n in blocks[b]) { x[n] += left - o.left; y[n] += top + tall - o.y }
            left += o.hw * 2 + APART
        }
        top += tall * 2 + APART
        i = end
    }
}

/** 이어진 덩어리 하나를 어긋난 격자에. 하나씩 가장 나은 칸에 놓고, 몇 번 더 자리를 바꿔 본다. */
private fun lattice(group: List<Int>, tiles: List<Tile>, near: Array<LinkedHashSet<Int>>, aspect: Float, x: FloatArray, y: FloatArray) {
    val hw = group.maxOf { tiles[it].hw }; val hh = group.maxOf { tiles[it].hh }
    val col = max(COL, hw + NAME_W / 2); val row = max(ROW, hh * 2 + NAME_H + 8f)
    if (group.size == 2) { x[group[0]] = -col; x[group[1]] = col; y[group[0]] = 0f; y[group[1]] = 0f; return }
    val at = Lattice(group, tiles, near, col, row, aspect)
    at.fill()
    var turns = if (group.size <= 60) 6 else 2
    while (turns-- > 0 && at.improve()) Unit
    for (n in group) { x[n] = at.x(n); y[n] = at.y(n) }
}

private class Lattice(private val group: List<Int>, private val tiles: List<Tile>, private val near: Array<LinkedHashSet<Int>>, private val col: Float, private val row: Float, aspect: Float) {
    private val i = IntArray(tiles.size); private val j = IntArray(tiles.size)
    private val put = BooleanArray(tiles.size)
    private val x = FloatArray(tiles.size); private val y = FloatArray(tiles.size)
    private val taken = HashMap<Long, Int>()
    /** 덩어리 안의 선: 두 끝의 번호. */
    private val from: IntArray; private val to: IntArray
    // 넓은 판은 옆으로, 긴 판은 위아래로 조금 더 편하게 뻗는다.
    private val wx = 1f / sqrt(aspect.coerceIn(0.7f, 1.5f)); private val wy = 1f / wx

    init {
        val all = group.flatMap { a -> near[a].filter { it > a }.map { a to it } }
        from = IntArray(all.size) { all[it].first }; to = IntArray(all.size) { all[it].second }
    }

    fun x(n: Int) = x[n]
    fun y(n: Int) = y[n]
    private fun key(a: Int, b: Int) = a.toLong() * 100_000 + b
    private fun seat(n: Int, a: Int, b: Int) { put[n] = true; i[n] = a; j[n] = b; x[n] = a * col; y[n] = b * row; taken[key(a, b)] = n }

    fun fill() {
        val hub = group.maxWithOrNull(compareBy<Int> { near[it].size }.thenByDescending { it })!!
        seat(hub, 0, 0)
        val left = group.toMutableSet().apply { remove(hub) }
        while (left.isNotEmpty()) {
            val n = left.maxWithOrNull(compareBy<Int> { c -> near[c].count { put[it] } }.thenBy { near[it].size }.thenByDescending { it })!!
            left -= n
            var best = 0 to 0; var least = Float.MAX_VALUE
            for ((a, b) in cells(n)) {
                if (key(a, b) in taken) continue
                val c = cost(n, a, b, least)
                if (c < least - 0.01f) { least = c; best = a to b }
            }
            seat(n, best.first, best.second)
        }
    }

    /** 놓인 이웃들 둘레의 칸. 위 왼쪽부터 읽는 순서로. */
    private fun cells(n: Int): List<Pair<Int, Int>> {
        for (r in intArrayOf(3, 6, 12, 24)) {
            val out = LinkedHashSet<Pair<Int, Int>>()
            for (m in near[n]) if (put[m]) for (dj in -r..r) for (di in -r..r) if ((di + dj) % 2 == 0) out += i[m] + di to j[m] + dj
            if (out.any { key(it.first, it.second) !in taken }) return out.toList()
        }
        return listOf(taken.size * 2 to 0)
    }

    /** [n]을 (a, b) 칸에 놓았을 때의 값: 선의 길이 + 엇갈림 + 카드 뒤로 지나감. 작을수록 낫다. [enough]를 넘으면 그만 센다. */
    private fun cost(n: Int, a: Int, b: Int, enough: Float = Float.MAX_VALUE): Float {
        val px = a * col; val py = b * row
        var c = hypot(px * wx, py * wy) * 0.02f
        for (m in near[n]) if (put[m]) { val d = hypot((x[m] - px) * wx, (y[m] - py) * wy); c += d + d * d / 600f }
        if (c >= enough) return c
        for (m in near[n]) {
            if (!put[m]) continue
            val qx = x[m]; val qy = y[m]
            for (o in group) if (put[o] && o != n && o != m && hits(px, py, qx, qy, x[o], y[o], tiles[o])) c += 900f
            for (e in from.indices) {
                val o = from[e]; val p = to[e]
                if (put[o] && put[p] && o != n && p != n && o != m && p != m && crosses(px, py, qx, qy, x[o], y[o], x[p], y[p])) c += 300f
            }
            if (c >= enough) return c
        }
        for (e in from.indices) { val o = from[e]; val p = to[e]; if (put[o] && put[p] && o != n && p != n && hits(x[o], y[o], x[p], y[p], px, py, tiles[n])) c += 900f }
        return c
    }

    /** 카드마다 더 나은 칸이 있으면 옮기거나 거기 있던 카드와 맞바꾼다. 하나라도 옮겼으면 true. */
    fun improve(): Boolean {
        var any = false
        for (n in group) {
            val a0 = i[n]; val b0 = j[n]
            val now = cost(n, a0, b0)
            var gain = 1f; var goA = 0; var goB = 0
            val ma = near[n].sumOf { i[it] } / near[n].size; val mb = near[n].sumOf { j[it] } / near[n].size
            for (dj in -2..2) for (di in -2..2) {
                val a = ma + di; val b = mb + dj
                if ((a + b) % 2 != 0 || a == a0 && b == b0) continue
                val o = taken[key(a, b)]
                val better = if (o == null) now - cost(n, a, b, now - gain) else {
                    val before = now + cost(o, a, b)
                    seat(o, a0, b0); seat(n, a, b)
                    val after = cost(n, a, b) + cost(o, a0, b0)
                    seat(o, a, b); seat(n, a0, b0)
                    before - after
                }
                if (better > gain) { gain = better; goA = a; goB = b }
            }
            if (gain <= 1f) continue
            val o = taken[key(goA, goB)]
            if (o != null) seat(o, a0, b0) else taken.remove(key(a0, b0))
            seat(n, goA, goB)
            any = true
        }
        return any
    }
}

/** 선분이 카드([o]의 가운데가 (ox, oy))에 닿는지. */
private fun hits(x0: Float, y0: Float, x1: Float, y1: Float, ox: Float, oy: Float, o: Tile): Boolean {
    if (max(x0, x1) < ox - o.hw - LINE_GAP || min(x0, x1) > ox + o.hw + LINE_GAP || max(y0, y1) < oy - o.hh - LINE_GAP || min(y0, y1) > oy + o.hh + LINE_GAP) return false
    return meets(x0, y0, x1, y1, CardBox(ox, oy, o.hw, o.hh), LINE_GAP)
}

private fun crosses(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float): Boolean {
    fun side(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float) = (qx - px) * (ry - py) - (qy - py) * (rx - px)
    val a = side(ax, ay, bx, by, cx, cy); val b = side(ax, ay, bx, by, dx, dy)
    val c = side(cx, cy, dx, dy, ax, ay); val d = side(cx, cy, dx, dy, bx, by)
    return a * b < 0 && c * d < 0 && abs(a) > 1f && abs(b) > 1f
}
