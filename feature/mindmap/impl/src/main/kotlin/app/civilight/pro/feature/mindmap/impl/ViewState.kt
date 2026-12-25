package app.civilight.pro.feature.mindmap.impl

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.civilight.pro.core.data.MapView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/**
 * 판의 이동과 배율. 손가락에는 1:1로 붙고, 놓으면 그 빠르기로 조금 더 미끄러진다. 움직이는 도중에 손을 대면 그 자리에서 멈춘다.
 * [boxes] = 지금 카드들의 자리(끝을 정할 때).
 */
@Stable
internal class ViewState(private val density: Float, private val scope: CoroutineScope, private val boxes: () -> List<CardBox>) {
    var w by mutableFloatStateOf(0f); private set
    var h by mutableFloatStateOf(0f); private set
    var x by mutableFloatStateOf(0f); private set
    var y by mutableFloatStateOf(0f); private set
    var zoom by mutableFloatStateOf(1f); private set
    /** 처음 볼 자리를 잡았는지. 그전에는 아무것도 그리지 않는다. */
    var ready by mutableStateOf(false); private set
    var reduced = false
    /** 사람이 옮기지 않은 「맞춤」 그대로인지. 그러면 접고 펼 때 다시 맞춘다. */
    private var fitted = false
    private var job: Job? = null

    val now get() = View(x, y, zoom)
    fun worldX(px: Float) = (px - x) / (zoom * density)
    fun worldY(py: Float) = (py - y) / (zoom * density)
    fun screenX(wx: Float) = x + wx * zoom * density
    fun screenY(wy: Float) = y + wy * zoom * density
    /** 화면에 보이는 곳(dp). 둘레를 [margin]만큼 넓혀 본다. */
    fun seen(margin: Float = 0f): CardBox {
        val k = zoom * density
        return CardBox((w / 2 - x) / k, (h / 2 - y) / k, w / 2 / k + margin, h / 2 / k + margin)
    }
    /** 기억해 둘 자리: 판의 가운데에 보이는 점과 배율. 화면 크기가 달라져도 같은 곳을 본다. */
    val mark get() = MapView(worldX(w / 2), worldY(h / 2), zoom)

    private fun put(v: View) { x = v.x; y = v.y; zoom = v.zoom }

    /** 판의 크기가 정해지거나 바뀌었다(접기 · 펴기). 보던 가운데를 지킨다. */
    fun resize(nw: Float, nh: Float) {
        if (nw == w && nh == h || nw <= 0f || nh <= 0f) return
        val m = if (ready) mark else null
        w = nw; h = nh
        if (m == null) return
        job?.cancel()
        if (fitted) fit(false) else put(centerView(m.x, m.y, m.zoom, w, h, density))
    }

    fun open(saved: MapView?) {
        if (saved != null) { put(centerView(saved.x, saved.y, saved.zoom.coerceIn(MIN_ZOOM, MAX_ZOOM), w, h, density)); bring() } else fit(false)
        ready = true
    }
    /** 카드가 하나도 없게 되면 다음에 처음부터 다시 잡는다. */
    fun close() { stop(); ready = false; lifted = null }

    // ── 키보드에 가리지 않게 ──
    private var lifted: View? = null
    /** 판의 [bottom](dp)이 [room](px)보다 아래에 있으면 그 위로 밀어 올린다. */
    fun lift(bottom: Float, room: Float) {
        val over = screenY(bottom) - (room - 24f * density)
        if (over <= 0f) return
        val base = lifted ?: now
        glide(now.copy(y = y - over)); lifted = base
    }
    /** 밀어 올린 뒤로 사람이 옮기지 않았으면 제자리로. */
    fun unlift() { val v = lifted ?: return; glide(v); lifted = null }

    /** 기억한 자리에 카드가 하나도 없으면(그 사이 옮기거나 지움) 전체를 본다. */
    private fun bring() { val s = seen(); val all = boxes(); if (all.isNotEmpty() && all.none { it.overlaps(s, 0f) }) fit(false) }

    /** 움직이던 것을 멈춘다. 움직이고 있었으면 true. */
    fun stop(): Boolean { val live = job?.isActive == true; job?.cancel(); job = null; return live }

    fun fit(smooth: Boolean = true) {
        val b = boundsOf(boxes())
        val to = if (b == null) centerView(0f, 0f, 1f, w, h, density) else fitView(b, w, h, density)
        if (smooth) glide(to) else { stop(); put(to) }
        fitted = true
    }

    /** ([wx], [wy])가 화면 높이의 [at]쯤에 오게. 배율은 너무 작을 때만 [least]까지 키운다. */
    fun center(wx: Float, wy: Float, least: Float = 0.8f, at: Float = 0.5f) {
        val z = maxOf(zoom, least)
        val v = centerView(wx, wy, z, w, h, density)
        glide(v.copy(y = v.y + (at - 0.5f) * h))
    }

    /** 두 배율 사이를 고르게 지나며, 도착할 화면 한가운데의 점이 곧게 옮겨 온다. */
    private fun glide(to: View) {
        stop(); fitted = false; lifted = null
        if (reduced || w == 0f) { put(to); return }
        val from = now
        val wx = (w / 2 - to.x) / to.zoom; val wy = (h / 2 - to.y) / to.zoom
        val ax = from.x + wx * from.zoom; val ay = from.y + wy * from.zoom
        run(spring(1f, 240f, 0.0005f)) { p ->
            val z = exp(ln(from.zoom) + (ln(to.zoom) - ln(from.zoom)) * p)
            put(View(ax + (w / 2 - ax) * p - wx * z, ay + (h / 2 - ay) * p - wy * z, z))
        }
    }
    private fun run(spec: AnimationSpec<Float>, step: (Float) -> Unit) { job = scope.launch { animate(0f, 1f, animationSpec = spec) { p, _ -> step(p) } } }

    // ── 손가락 ──
    private fun range(z: Float = zoom): PanRange? = boundsOf(boxes())?.let { panRange(it, z, w, h, density) }

    /** 손가락이 옮긴 만큼. [raw] = 늘어나기 전의 자리(끝에서는 무거워진다). */
    fun pan(raw: View) {
        fitted = false; lifted = null
        val r = range(raw.zoom) ?: return put(raw)
        val room = 160f * density
        put(View(rubber(raw.x, r.minX, r.maxX, room), rubber(raw.y, r.minY, r.maxY, room), raw.zoom))
    }

    /** 휠: 가리킨 곳을 붙들고 배율만. */
    fun wheel(factor: Float, fx: Float, fy: Float) { stop(); fitted = false; val v = now.zoomTo(zoom * factor, fx, fy); put(range(v.zoom)?.clamp(v) ?: v) }

    /** 끄는 손가락이 가장자리에 있을 때 흐르는 만큼. */
    fun shift(dx: Float, dy: Float): Boolean {
        val v = now.copy(x = x + dx, y = y + dy)
        val to = range()?.clamp(v) ?: v
        if (abs(to.x - x) < 0.01f && abs(to.y - y) < 0.01f) return false
        fitted = false; put(to); return true
    }

    /** 손을 뗀 뒤: 던진 빠르기(px/s)로 미끄러지다 멈추고, 끝을 넘었으면 돌아온다. */
    fun settle(vx: Float = 0f, vy: Float = 0f) {
        stop()
        val r = range() ?: return
        fun goal(at: Float, v: Float, lo: Float, hi: Float) = (if (at < lo || at > hi) at else at + v * 0.124f).coerceIn(lo, hi)
        val gx = goal(x, vx, r.minX, r.maxX); val gy = goal(y, vy, r.minY, r.maxY)
        if (abs(gx - x) < 1f && abs(gy - y) < 1f) return
        if (reduced) { put(View(gx, gy, zoom)); return }
        job = scope.launch {
            coroutineScope {
                launch { animate(x, gx, if (x < r.minX || x > r.maxX) 0f else vx, spring(1f, 110f, 0.5f)) { p, _ -> x = p } }
                launch { animate(y, gy, if (y < r.minY || y > r.maxY) 0f else vy, spring(1f, 110f, 0.5f)) { p, _ -> y = p } }
            }
        }
    }
}
