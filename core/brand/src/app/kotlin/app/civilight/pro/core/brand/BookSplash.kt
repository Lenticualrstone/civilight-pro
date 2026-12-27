package app.civilight.pro.core.brand

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import app.civilight.pro.core.designsystem.Cv
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * 시작 장면(0.6초). 빈 바탕에서 책이 열리고, 바탕과 함께 옅어져 아래에서 이미 그려지고 있던 화면이 보인다.
 * 그동안의 누름은 받지 않는다. 동작 줄이기에서는 없다. [onDone] = 다 끝나면 한 번.
 */
@Composable
fun BookSplash(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val done by rememberUpdatedState(onDone)
    val calm = Cv.reducedMotion
    val play = remember { !calm }
    if (!play) {
        LaunchedEffect(Unit) { done() }
        return
    }
    var at by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        // 앱이 뜨는 동안 늦은 장면은 건너뛰지 않고 이어 간다.
        while (at < LEAVE + FADE) withFrameNanos { now ->
            if (last != 0L) at += min(50f, (now - last) / 1e6f)
            last = now
        }
        done()
    }
    val c = Cv.colors
    val halo = remember { Paint() }
    Canvas(modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }) {
        val shown = shownAt(at)
        val pose = bookAt(at)
        drawRect(c.bg, alpha = shown)
        halo(pose.glow * shown, c.dark, halo)
        // 책은 108 칸으로 그린다.
        val unit = UNIT * density
        withTransform({
            translate(center.x - 54f * unit, center.y - 54f * unit)
            scale(unit, unit, Offset.Zero)
        }) { drawBook(c.dark, pose = pose.fade(shown)) }
    }
}

/** 시안에서 책의 한 칸(dp): 108 칸이 314. */
private const val UNIT = 314f / 108
/** 책을 감싸는 빛무리의 가운데(108 칸)와 반지름. */
private val HaloAt = Offset(64f, 65f)
private const val HALO = 24f

/** 책을 감싸는 빛무리. 색은 하늘과 보라 사이를 비스듬히 흐르고, 가장자리로 갈수록 옅어진다. 제자리에서 켜지기만 한다. */
private fun DrawScope.halo(a: Float, dark: Boolean, paint: Paint) {
    if (a < .01f) return
    val at = center + (HaloAt - Offset(54f, 54f)) * (UNIT * density)
    val r = HALO * UNIT * 1.3f * density
    val area = Rect(at, r)
    val way = Offset(cos(1.2f), sin(1.2f)) * r
    val canvas = drawContext.canvas
    paint.alpha = .95f * a
    canvas.saveLayer(area, paint)
    drawCircle(Brush.linearGradient(if (dark) HaloDark else HaloLight, at - way, at + way), r, at)
    drawCircle(Brush.radialGradient(*Fade, center = at, radius = r), r, at, blendMode = BlendMode.DstIn)
    canvas.restore()
}

private val Fade = Array(17) { i -> (i / 16f).let { it to Color.Black.copy(alpha = exp(-it * it * 2.4f) * (1 - it * it).pow(1.2f)) } }
private val HaloLight = listOf(Color(0xFFB348B0), Color(0xFF6548D7), Color(0xFF2190C5), Color(0xFF6548D7), Color(0xFFB348B0))
private val HaloDark = listOf(Color(0xFFA95EC4), Color(0xFF7A62E6), Color(0xFF3496BE), Color(0xFF7A62E6), Color(0xFFA95EC4))
