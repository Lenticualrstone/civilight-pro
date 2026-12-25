package app.civilight.pro.feature.mindmap.impl

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

// 카드 · 선이 움직이는 셈. 모두 순수하고, [still]이면(동작 줄이기) 바로 끝에 가 있다.

/** 스프링 하나: 감쇠 · 세기. */
internal class Give(val damp: Float, val stiff: Float)
internal val MOVE = Give(0.9f, 700f)
/** 자동 정렬 · 되돌리기: 여러 장이 함께 천천히. */
internal val TIDY = Give(0.9f, 150f)
/** 놓은 카드: 던진 속도로 조금 지나쳤다가 앉는다. */
internal val DROP = Give(0.8f, 420f)

/** 가까울수록 천천히 [to]로. */
internal fun ease(now: Float, to: Float, rate: Float, dt: Float, still: Boolean, near: Float = 0.004f): Float =
    if (still || abs(to - now) < near) to else now + (to - now) * (1 - exp(-rate * dt))
/** 한결같이 [by]씩 [to]로. */
internal fun straight(now: Float, to: Float, by: Float, still: Boolean): Float =
    if (still) to else if (now < to) (now + by).coerceAtMost(to) else (now - by).coerceAtLeast(to)

/** 카드를 갈 곳으로 한 장면만큼. 아직 가는 중이면 true. */
internal fun CardNode.spring(dt: Float, still: Boolean): Boolean {
    if (still) { x = toX; y = toY; vx = 0f; vy = 0f; return false }
    val c = 2 * give.damp * sqrt(give.stiff)
    var left = dt; var px = x; var py = y
    while (left > 0f) {
        val h = minOf(left, 0.004f)
        vx += ((toX - px) * give.stiff - vx * c) * h; vy += ((toY - py) * give.stiff - vy * c) * h
        px += vx * h; py += vy * h; left -= h
    }
    val rest = abs(toX - px) + abs(toY - py) < 0.1f && abs(vx) + abs(vy) < 6f
    x = if (rest) toX else px; y = if (rest) toY else py
    if (rest) { vx = 0f; vy = 0f; give = MOVE }
    return !rest
}

/** 선의 휨 · 강조 · 그어짐 · 화살촉을 한 장면만큼. [grown]은 미리 그은 선이 자라는지 거두는지(진짜 선은 null). */
internal fun LineNode.step(dt: Float, lit: Boolean, grown: Boolean?, still: Boolean): Boolean {
    fun sum() = bend + at * 7 + hot + cut + grow * 3 + headA + headB
    val was = sum()
    bend = ease(bend, route.bend, 14f, dt, still, 0.2f); at = ease(at, route.at, 14f, dt, still)
    hot = ease(hot, if (lit) 1f else 0f, 24f, dt, still)
    grow = straight(grow, if (grown == false) 0f else 1f, dt / 0.16f, still)
    // 끊었다 되돌린 선: 갈라졌던 두 끝이 가운데로 와 만난다.
    cut = ease(cut, 0f, 9f, dt, still, 0.01f)
    headA = ease(headA, if (line.toA && !line.mutual) 1f else 0f, 20f, dt, still)
    headB = ease(headB, if (line.toB && !line.mutual) 1f else 0f, 20f, dt, still)
    return was != sum()
}

/** 붙음: 목표가 바뀌는 순간의 차이만 부드럽게 줄이고, 그 밖에는 손가락과 1:1. */
internal class Glue {
    private var key: Any? = null
    private var lastX = 0f; private var lastY = 0f
    private var restX = 0f; private var restY = 0f
    fun start(x: Float, y: Float) { key = null; lastX = x; lastY = y; restX = 0f; restY = 0f }
    fun aim(x: Float, y: Float, k: Any?) { if (k != key) { restX += lastX - x; restY += lastY - y; key = k }; lastX = x; lastY = y }
    val x get() = lastX + restX
    val y get() = lastY + restY
    fun step(k: Float): Boolean { restX *= 1 - k; restY *= 1 - k; if (abs(restX) + abs(restY) < 0.05f) { restX = 0f; restY = 0f }; return restX != 0f || restY != 0f }
    fun drop() { restX = 0f; restY = 0f }
}

/** 판의 끝 가까이에서 시작한 손가락: 한 번 벗어나거나 그쪽으로 더 간 뒤에야 판을 흐르게 한다(집자마자 판이 달아나지 않게). */
internal class Rim(private val start: Offset) {
    private var x = false; private var y = false
    /** 판이 흐를 방향과 세기(각각 -1–1). */
    fun pace(f: Offset, w: Float, h: Float, density: Float): Pair<Float, Float> {
        val zone = 40f * density; val more = 12f * density
        fun one(at: Float, size: Float) = when { at < zone -> (zone - at) / zone; at > size - zone -> (size - zone - at) / zone; else -> 0f }.coerceIn(-1f, 1f)
        val dx = one(f.x, w); val dy = one(f.y, h)
        if (dx == 0f || (start.x - f.x) * dx > more * abs(dx)) x = true
        if (dy == 0f || (start.y - f.y) * dy > more * abs(dy)) y = true
        return (if (x) dx else 0f) to (if (y) dy else 0f)
    }
}
