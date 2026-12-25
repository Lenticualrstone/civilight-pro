package app.civilight.pro.core.brand

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion

/** 시작 장면의 길이(밀리초). 이보다 길게 붙잡지 않는다. */
private const val LONG = 600

/** 시작 장면의 책이 옮겨 앉을 자리. 그동안 그 자리의 [BookMark]는 비켜 있다. */
internal object BookSeat {
    var place by mutableStateOf<Rect?>(null)
    var flying by mutableStateOf(false)
}

private fun part(t: Float, from: Int, to: Int) = CvMotion.Standard.transform(((t - from) / (to - from)).coerceIn(0f, 1f))

/**
 * 시작 장면. 시스템 스플래시의 덮인 책에서 이어져, 책이 기대며 열리고 빛이 번진 뒤 이름 옆 자리로 옮겨 앉는다(자리가 없는 화면이면 그 자리에서 사라짐).
 * 화면은 그동안 아래에서 이미 그려지고 있다. 0.6초, 누르면 바로 끝. 동작 줄이기에서는 없다. [onDone]은 한 번 불린다.
 */
@Composable
fun BookSplash(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val done by rememberUpdatedState(onDone)
    if (Cv.reducedMotion) {
        LaunchedEffect(Unit) { done() }
        return
    }
    val clock = remember { Animatable(0f) }
    var skipped by remember { mutableStateOf(false) }
    LaunchedEffect(skipped) {
        if (skipped) { done(); return@LaunchedEffect }
        BookSeat.flying = true
        try {
            clock.animateTo(LONG.toFloat(), tween(LONG, easing = LinearEasing))
            done()
        } finally {
            BookSeat.flying = false
        }
    }
    val c = Cv.colors
    Canvas(
        modifier.fillMaxSize()
            // 옮겨 앉을 자리가 없으면 통째로 옅어진다.
            .graphicsLayer { alpha = if (BookSeat.place == null) 1f - leaving(clock.value) else 1f }
            .pointerInput(Unit) { awaitPointerEventScope { awaitPointerEvent().changes.forEach { it.consume() }; skipped = true } },
    ) {
        val t = clock.value
        val seat = BookSeat.place
        val go = if (seat == null) 0f else leaving(t)
        drawRect(c.bg, alpha = 1f - go)
        // 책은 108 칸으로 그린다. 가운데의 큰 칸에서, 표식의 칸(가운데 72만 보임)으로.
        val box = BOX.dp.toPx()
        val unit = lerp(box, (seat?.minDimension ?: 0f) * 108f / 72f, go) / 108f
        val at = lerp(center, seat?.center ?: center, go)
        withTransform({
            translate(at.x - 54f * unit, at.y - 54f * unit)
            scale(unit, unit, Offset.Zero)
        }) { drawBook(c.dark, pose = BookPose(lean = part(t, 0, 220), lift = part(t, 90, 280), glow = part(t, 140, 360))) }
    }
}

private fun leaving(t: Float) = part(t, 360, LONG)

/** 시스템 스플래시가 아이콘을 그리는 크기(108 칸 전체). */
private const val BOX = 288
