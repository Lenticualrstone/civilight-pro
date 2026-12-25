package app.civilight.pro.core.brand

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import app.civilight.pro.core.designsystem.Cv
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** 시작 장면이 메인 홈과 나누는 것. 값은 그리기 단계에서만 읽는다. */
internal object BookSeat {
    /** 책이 옮겨 앉을 자리(이름 옆의 [BookMark]). */
    var place by mutableStateOf<Rect?>(null)
    /** 장면이 시작한 뒤 지난 시간(밀리초). 장면이 없으면 [OVER]. */
    var at by mutableFloatStateOf(OVER)
    /** 빛방울이 바닥에 닿는 때. */
    var land = OVER
    const val OVER = 1e9f
    /** 메인 홈으로 이어지는 장면이 도는 중인가. */
    val on: Boolean get() = at < OVER
}

/** 시작 장면에서 [i]번째로 올라오는 메인 홈의 묶음. 장면이 없을 때는 아무 일도 없다. */
fun Modifier.introRise(i: Int): Modifier = graphicsLayer {
    if (!BookSeat.on) return@graphicsLayer
    val p = risen(BookSeat.at - BookSeat.land, i)
    alpha = p.coerceIn(0f, 1f)
    translationY = (1 - p) * 18.dp.toPx()
}

/** 앱 이름: 옮겨 앉는 책의 뒤에서 옆으로 나온다. */
fun Modifier.introName(): Modifier = graphicsLayer {
    if (!BookSeat.on) return@graphicsLayer
    val p = settle(BookSeat.at - WORD, .9f, 300f)
    alpha = p.coerceIn(0f, 1f)
    translationX = (p - 1) * 14.dp.toPx()
}

/**
 * 시작 장면(시안 splash-Book · splash-BookOpen). 빈 바탕에서 책이 열리고, 책은 이름 옆으로 옮겨 앉고, 빛 한 방울이 바닥에 떨어져 메인 홈의 빛이 된다.
 * 화면은 그동안 아래에서 이미 그려지고 있다. 끝까지 한 번 돌고 1.3초부터는 누를 수 있다. 동작 줄이기에서는 없다.
 *
 * [home] = 처음 보이는 화면이 메인 홈인가. 아니면(쓰던 자리로 돌아옴) 책이 열린 뒤 바로 옅어진다.
 * [paper] = 본문 종이의 자리와 둥글기([corner]). 바탕이 이 자리로 줄어들어 종이가 된다. [drop] = 빛방울을 그리는가(빛을 껐으면 false).
 * [onLand] = 빛방울이 바닥에 닿은 순간 한 번, [onDone] = 다 끝나면 한 번. 도중에 그만두면 [onLand]는 불리지 않을 수 있다.
 */
@Composable
fun BookSplash(onDone: () -> Unit, modifier: Modifier = Modifier, home: Boolean = false, paper: () -> Rect? = { null }, corner: Dp = 0.dp, drop: Boolean = false, onLand: () -> Unit = {}) {
    val done by rememberUpdatedState(onDone)
    val landed by rememberUpdatedState(onLand)
    val calm = Cv.reducedMotion
    // 처음 그릴 때부터 홈의 묶음이 숨어 있게, 짜는 동안에 시작을 적는다. 도중에 화면의 모습이 바뀌어도 장면은 처음의 것으로 끝낸다.
    val toHome = remember { home }
    val play = remember { !calm.also { if (!it && toHome) { BookSeat.land = BookSeat.OVER; BookSeat.at = 0f } } }
    if (!play) {
        LaunchedEffect(Unit) { landed(); done() }
        return
    }
    var at by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(true) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current.density
    LaunchedEffect(Unit) {
        try {
            var last = 0L
            var land = false
            // 앱이 뜨는 동안 늦은 장면은 건너뛰지 않고 이어 간다.
            while (at < if (toHome) BookSeat.land.coerceAtMost(LEAVE + 1000) + RISEN else LEAVE + FADE) withFrameNanos { now ->
                if (last != 0L) at += min(50f, (now - last) / 1e6f)
                last = now
                if (toHome) {
                    if (box != IntSize.Zero && !land) BookSeat.land = LEAVE + fallTime(floor(paper(), box) / density - DROP_AT.y - box.height / 2f / density)
                    BookSeat.at = at
                    if (!land && at >= BookSeat.land) { land = true; landed() }
                }
                if (held && at >= SEATED) held = false
            }
            done()
        } finally {
            if (toHome) BookSeat.at = BookSeat.OVER
        }
    }
    val c = Cv.colors
    val halo = remember { Paint() }
    Canvas(
        modifier.fillMaxSize().onSizeChanged { box = it }
            .then(if (held) Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } } else Modifier),
    ) {
        val t = at
        val gone = if (toHome) 0f else part(t, LEAVE, LEAVE + FADE)
        if (t < LEAVE || !toHome) drawRect(c.bg, alpha = 1 - gone) else shrink(c.bg, paper(), corner, part(t, LEAVE, LEAVE + 300))
        halo(haloAt(t), t, c.dark, halo)
        if (toHome && drop && t >= LEAVE && t < BookSeat.land) drop(t - LEAVE, paper(), c.dark)
        if (t >= SEATED) return@Canvas
        // 책은 108 칸으로 그린다. 가운데의 큰 칸에서, 표식의 칸(가운데 72만 보임)으로.
        val seat = BookSeat.place
        val go = if (toHome && seat != null) settle(t - SIT, 1f, 900f) else 0f
        val fade = if (toHome && seat == null) 1 - part(t, LEAVE, LEAVE + FADE) else 1 - gone
        val unit = lerp(UNIT * this.density, (seat?.minDimension ?: 0f) / 72f, go)
        val mid = lerp(center, seat?.center ?: center, go)
        withTransform({
            translate(mid.x - 54f * unit, mid.y - 54f * unit)
            scale(unit, unit, Offset.Zero)
        }) { drawBook(c.dark, pose = bookAt(t).fade(fade)) }
    }
}

/** 시안에서 책의 한 칸(dp): 108 칸이 314. */
private const val UNIT = 314f / 108
/** 빛방울이 떠나는 자리(책장의 끝, 화면 가운데에서 dp). */
private val DROP_AT = Offset(12 * UNIT, 12 * UNIT)

private fun floor(paper: Rect?, box: IntSize): Float = paper?.bottom ?: box.height.toFloat()

/** 하얀 바탕이 줄어들어 본문 종이가 된다. 종이 자리는 비워 그 아래의 진짜 종이가 보인다. */
private fun DrawScope.shrink(bg: Color, paper: Rect?, corner: Dp, p: Float) {
    if (paper == null || p >= 1f) return
    val full = size.toRect()
    val r = corner.toPx()
    val now = Rect(lerp(full.left, paper.left, p), lerp(full.top, paper.top, p), lerp(full.right, paper.right, p), lerp(full.bottom, paper.bottom, p))
    if (now == paper) return
    drawPath(Path().apply {
        fillType = PathFillType.EvenOdd
        addRoundRect(RoundRect(now, CornerRadius(r * p)))
        addRoundRect(RoundRect(paper, CornerRadius(r)))
    }, bg)
}

/** 책을 감싸는 빛무리. 색은 하늘과 보라 사이를 비스듬히 흐르고, 가장자리로 갈수록 옅어진다. */
private fun DrawScope.halo(h: Halo, t: Float, dark: Boolean, paint: Paint) {
    if (h.a < .01f) return
    val at = center + (h.at - Offset(54f, 54f)) * (UNIT * density)
    val r = h.r * UNIT * 1.3f * density
    val area = Rect(at, r)
    val turn = 1 + t / 2000
    val way = Offset(cos(turn), sin(turn)) * r
    val canvas = drawContext.canvas
    paint.alpha = .95f * h.a
    canvas.saveLayer(area, paint)
    drawCircle(Brush.linearGradient(if (dark) HaloDark else HaloLight, at - way, at + way), r, at)
    drawCircle(Brush.radialGradient(*Fade, center = at, radius = r), r, at, blendMode = BlendMode.DstIn)
    canvas.restore()
}

private val Fade = Array(17) { i -> (i / 16f).let { it to Color.Black.copy(alpha = exp(-it * it * 2.4f) * (1 - it * it).pow(1.2f)) } }
private val Soft = Array(17) { i -> (i / 16f).let { it to exp(-it * it * 3.6f) * (1 - it.pow(4)) } }
private val HaloLight = listOf(Color(0xFFB348B0), Color(0xFF6548D7), Color(0xFF2190C5), Color(0xFF6548D7), Color(0xFFB348B0))
private val HaloDark = listOf(Color(0xFFA95EC4), Color(0xFF7A62E6), Color(0xFF3496BE), Color(0xFF7A62E6), Color(0xFFA95EC4))
private val DropLight = Color(0xFFE88431)
private val DropDark = Color(0xFFC4843A)

/** 빛방울 하나: 떨어질수록 길어지고, 바닥의 가운데로 휜다. */
private fun DrawScope.drop(ms: Float, paper: Rect?, dark: Boolean) {
    val from = center + DROP_AT * density
    val floor = floor(paper, IntSize(size.width.toInt(), size.height.toInt()))
    val y = (from.y + dropped(ms) * density).coerceAtMost(floor)
    val f = ((y - from.y) / (floor - from.y).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val x = lerp(from.x, paper?.center?.x ?: center.x, f * f)
    val long = min(1f, abs(dropSpeed(ms)) / 1800)
    val w = (10 - 3 * long) * density
    val h = (10 + 16 * long) * density
    val color = if (dark) DropDark else DropLight
    fun blob(cy: Float, rx: Float, ry: Float, a: Float) = withTransform({ translate(x, cy); scale(rx, ry, Offset.Zero) }) {
        drawCircle(Brush.radialGradient(*Array(Soft.size) { Soft[it].first to color.copy(alpha = Soft[it].second * a) }, center = Offset.Zero, radius = 1f), 1f, Offset.Zero)
    }
    blob(y - h * .5f, w * 3.2f, h * 2.2f, .4f)
    blob(y - h * .2f, w * 2.2f, h * 1.7f, .5f)
    drawOval(if (dark) DropLight else DropDark, Offset(x - w * .55f, y - h * .5f), Size(w * 1.1f, h))
}
