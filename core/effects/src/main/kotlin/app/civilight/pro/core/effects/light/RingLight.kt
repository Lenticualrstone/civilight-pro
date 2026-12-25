package app.civilight.pro.core.effects.light

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.LocalCvColors
import app.civilight.pro.core.designsystem.LocalReducedMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** 검색 입력란을 연 순간 테두리를 한 바퀴 도는 빛. [on]이 false→true가 될 때 한 번. 글과 배경의 뒤에 그린다. */
fun Modifier.searchLight(on: Boolean, shape: Shape): Modifier = this then RingElement(on, shape, null, DpSize.Zero, .9f, 10f, search = true)

/**
 * 끌어 놓은 것이 내려앉은 자리: 테두리를 타고 한 번. [key]가 바뀔 때마다(처음 값에서는 안 함, null로 바뀔 때도 안 함). [from] = 부품 안의 닿은 자리(null이면 아래 가운데).
 * [pad] = 면이 없는 부품(대사 · 줄)에서 빛을 바깥으로 띄우는 폭(가로 · 세로). [power] = 세기 0–1(던진 빠르기: .55 + 초당 dp / 2400).
 */
fun Modifier.landingLight(key: Any?, shape: Shape, from: Offset? = null, pad: DpSize = DpSize.Zero, power: Float = 1f): Modifier =
    this then RingElement(key, shape, from, pad, power, 8f, search = false)

private data class RingElement(val key: Any?, val shape: Shape, val from: Offset?, val pad: DpSize, val power: Float, val out: Float, val search: Boolean) : ModifierNodeElement<RingNode>() {
    override fun create() = RingNode(this)
    override fun update(node: RingNode) = node.change(this)
    override fun InspectorInfo.inspectableProperties() { name = if (search) "searchLight" else "landingLight"; properties["key"] = key }
}

/** 놓은 자리에 가까운 변에서 불이 붙어 양쪽으로 돌고, 만나는 순간 같은 모양으로 한 번 바깥으로 튕기며 꺼진다(시안 kit.js의 K.ring). */
private class RingNode(private var e: RingElement) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private var t = -1f
    private var job: Job? = null
    private var ring: Ring? = null
    /** 번짐의 모양을 한 번 그려 두는 층. 도는 동안 색과 짙기만 바뀐다. */
    private var halo: GraphicsLayer? = null
    private val group = Paint()

    /** 목록이 이 부품을 다른 줄에 다시 쓰는 중. 그때 오는 [change]는 놓은 것이 아니라 그 줄의 처음 값이다. */
    private var reused = false

    override fun onReset() { reused = true }

    fun change(n: RingElement) {
        val go = !reused && n.key != e.key && (if (n.search) n.key == true else n.key != null)
        reused = false
        e = n
        if (!go || !isAttached || !shown()) return
        job?.cancel()
        ring = null
        t = 0f
        job = coroutineScope.launch {
            var last = 0L
            while (t < RING) withFrameNanos { now -> if (last != 0L) t += (now - last) / 1e6f; last = now; invalidateDraw() }
            t = -1f
            free()
            invalidateDraw()
        }
    }

    private fun free() {
        ring = null
        halo?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        halo = null
    }

    override fun onDetach() { t = -1f; job = null; free() }

    private fun calm() = currentValueOf(LocalReducedMotion) || LightDebug.calm || LightDebug.plain || !movingLight

    /** 그릴 것이 있는가: 빛을 껐거나, 동작 줄이기에서 검색을 열 때는 없다. */
    private fun shown() = currentValueOf(LocalLightPalette) != null && !(e.search && calm())

    override fun ContentDrawScope.draw() {
        reused = false
        val now = LightDebug.ring ?: t
        if (now >= 0 && now < RING) light(now)
        drawContent()
    }

    private fun DrawScope.light(t: Float) {
        val palette = currentValueOf(LocalLightPalette) ?: return
        val dark = currentValueOf(LocalCvColors).dark
        if (!shown()) return
        val calm = calm()
        val layer = halo ?: requireGraphicsContext().createGraphicsLayer().also { it.compositingStrategy = CompositingStrategy.Offscreen; halo = it }
        val r = ring?.takeIf { it.fits(size, palette, dark, e) } ?: Ring(this, e, palette, dark, layer).also { ring = it }
        val limit = if (dark) .9f else if (palette == LightPalette.Book) .41f else .4f   // 1초 안에 꺼지는 빛: 가장 짙은 순간에도 모든 글자 3:1 이상
        val far = (e.out + 32).dp.toPx() + max(e.pad.width.toPx(), e.pad.height.toPx())
        drawIntoCanvas { canvas ->
            group.alpha = limit
            canvas.saveLayer(size.toRect().inflate(far), group)
            r.draw(this, t, calm, e.power, e.out)
            canvas.restore()
        }
    }
}

private const val RUN = 240f
private const val RING = 720f
private const val N = 96
/** 도는 빠르기 · 튕기는 빠르기. */
private val Std = CubicBezierEasing(.2f, 0f, 0f, 1f)
private val Out = CubicBezierEasing(.16f, 1f, .3f, 1f)
/** 번짐의 폭(dp) · 가장 짙은 자리 · 겹. 시안은 굵기가 다른 획 다섯이라 어두운 화면에서 층이 보인다. 같은 짙기의 곡선을 잘게 나눠 매끈하게 잇는다. */
private const val GLOW = 13f
private const val DEEP = .42f
private const val PLY = 14
/** 튕기는 줄의 번짐은 모양이 장면마다 달라 겹을 적게 쓴다. */
private const val THIN = 6

/** 테두리 한 바퀴. 둘레의 자리마다 밝기와 색을 재서 가운데를 도는 색띠로 옮긴다. */
private class Ring(s: DrawScope, e: RingElement, private val palette: LightPalette, private val dark: Boolean, private val halo: GraphicsLayer) {
    private val size = s.size
    private val shape = e.shape
    private val from = e.from
    private val outline = e.shape.createOutline(size, s.layoutDirection, s)
    private val px = with(s) { e.pad.width.toPx() }
    private val py = with(s) { e.pad.height.toPx() }
    private val center = Offset(size.width / 2, size.height / 2)
    private val home = path(0f)
    /** 마디마다: 도는 자리(0–1) · 닿은 자리에서 먼 만큼(0–1) · 색. 도는 자리의 순서대로. */
    private val turn = FloatArray(N)
    private val far = FloatArray(N)
    private val tint = arrayOfNulls<Color>(N)
    private val area = home.getBounds().inflate(with(s) { (GLOW + 1).dp.toPx() })
    private val mask = Paint()
    private var steady: Brush? = null
    private var soft: Brush? = null
    private var sharp: Brush? = null

    init {
        val m = PathMeasure().apply { setPath(home, true) }
        val at = List(N) { m.getPosition(m.length * it / N) }
        val touch = from ?: Offset(size.width / 2, size.height)
        val near = at.indices.minBy { (at[it] - touch).getDistanceSquared() }
        val band = ringTint(palette, dark, e.search, N)
        List(N) { i ->
            val f = i.toFloat() / N
            val p = at[(near + i) % N]
            Triple((atan2(p.y - center.y, p.x - center.x) / (2 * PI.toFloat()) + 1) % 1f, min(f, 1 - f) * 2, band[i])
        }.sortedBy { it.first }.forEachIndexed { i, (a, d, c) -> turn[i] = a; far[i] = d; tint[i] = c }
        halo.topLeft = IntOffset(floor(area.left).toInt(), floor(area.top).toInt())
        // 밀도를 따로 만들어 준다. 그리는 중인 화면의 것을 그대로 넘기면 서로를 불러 끝나지 않는다
        halo.record(Density(s.density, s.fontScale), s.layoutDirection, IntSize(ceil(area.width).toInt() + 1, ceil(area.height).toInt() + 1)) {
            translate(-halo.topLeft.x.toFloat(), -halo.topLeft.y.toFloat()) { haze(home, GLOW, 1f, PLY) }
        }
    }

    fun fits(size: Size, palette: LightPalette, dark: Boolean, e: RingElement) = size == this.size && palette == this.palette && dark == this.dark && e.shape == shape && e.from == from

    /** 부품의 테두리를 [g]만큼 바깥으로. 둥글기도 그만큼 커진다. */
    private fun path(g: Float): Path = Path().apply {
        fun grow(c: CornerRadius) = CornerRadius(max(0f, c.x + g), max(0f, c.y + g))
        when (outline) {
            is Outline.Rounded -> outline.roundRect.let { r ->
                addRoundRect(RoundRect(r.left - px - g, r.top - py - g, r.right + px + g, r.bottom + py + g, grow(r.topLeftCornerRadius), grow(r.topRightCornerRadius), grow(r.bottomRightCornerRadius), grow(r.bottomLeftCornerRadius)))
            }
            is Outline.Rectangle -> outline.rect.let { r -> addRoundRect(RoundRect(Rect(r.left - px - g, r.top - py - g, r.right + px + g, r.bottom + py + g), CornerRadius(max(0f, g)))) }
            is Outline.Generic -> addPath(outline.path)
        }
    }

    private fun brush(light: (Float) -> Float): Brush {
        val stops = Array(N + 2) { n ->
            val i = if (n == 0 || n == N + 1) 0 else n - 1
            (when (n) { 0 -> 0f; N + 1 -> 1f; else -> turn[i] }) to tint[i]!!.copy(alpha = light(far[i]).coerceIn(0f, 1f))
        }
        return Brush.sweepGradient(*stops, center = center)
    }

    fun draw(s: DrawScope, t: Float, calm: Boolean, power: Float, out: Float) = with(s) {
        val run = if (calm) 1f else Std.transform((t / RUN).coerceAtMost(1f))
        val off = if (calm) .6f * smooth(0f, 120f, t) * (1 - smooth(160f, 560f, t)) else 1 - smooth(RUN + 60, RING, t)
        // 도는 동안만 장면마다 색띠를 새로 만들고, 다 돈 뒤에는 하나를 계속 쓴다. 머리는 조금 더 밝다
        fun lit(d: Float): Float { val z = run * 1.12f - d; return smooth(0f, .1f, z) * (1 + 1.4f * exp(-((z - .07f) / .08f).pow(2)) * (1 - run)) }
        val even = steady ?: brush { 1f }.also { steady = it }
        if (run < 1) { soft = brush { DEEP * lit(it) }; sharp = brush { .95f * lit(it) } } else { soft = null; sharp = null }
        val w = off * (.6f + .4f * power)
        tinted(area, soft ?: even, if (soft == null) DEEP * w else w) { drawLayer(halo) }
        drawPath(home, sharp ?: even, if (sharp == null) .95f * off else off, Stroke(2.5f.dp.toPx()))
        val hit = if (calm) 0f else ((t - RUN * .62f) / (RING - RUN * .62f)).coerceIn(0f, 1f)
        if (hit <= 0 || hit >= 1 || outline is Outline.Generic) return@with
        val e = Out.transform(hit)
        val a = (1 - hit).pow(1.5f) * power
        val echo = path((2 + out * power * e).dp.toPx())
        tinted(echo.getBounds().inflate(8.dp.toPx()), even, a) { haze(echo, 7 - 3 * e, .28f, THIN) }
        drawPath(echo, even, .7f * a, Stroke((3.5f - 2 * e).dp.toPx()))
    }

    /** 테두리에서 양쪽으로 [reach]dp까지 옅어지는 번짐의 모양(단색). 가장 짙은 자리가 [peak]. */
    private fun DrawScope.haze(path: Path, reach: Float, peak: Float, n: Int) {
        fun sum(k: Int) = peak * (k.toFloat() / n).pow(1.35f)
        for (i in 1..n) drawPath(path, Color.White, 1 - (1 - sum(i)) / (1 - sum(i - 1)), Stroke((2 * reach * (n + 1 - i) / n).dp.toPx()))
    }

    /** [shape]이 그린 모양에 색을 한 번만 입힌다. 색띠를 겹마다 그으면 흩뿌림이 쌓여 점무늬가 보인다. */
    private inline fun DrawScope.tinted(area: Rect, brush: Brush, alpha: Float, shape: DrawScope.() -> Unit) {
        val canvas = drawContext.canvas
        mask.alpha = min(1f, alpha)
        canvas.saveLayer(area, mask)
        shape()
        drawRect(brush, area.topLeft, area.size, blendMode = BlendMode.SrcIn)
        canvas.restore()
    }
}
