package app.civilight.pro.feature.mindmap.impl

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.exp

// 손가락이 끄는 동안의 셈. 모두 순수하고, [still]이면(동작 줄이기) 바로 끝에 가 있다.

/** 가까울수록 천천히 [to]로. */
internal fun ease(now: Float, to: Float, rate: Float, dt: Float, still: Boolean, near: Float = 0.004f): Float =
    if (still || abs(to - now) < near) to else now + (to - now) * (1 - exp(-rate * dt))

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
