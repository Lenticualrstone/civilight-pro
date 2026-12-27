package app.civilight.pro.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.min
import kotlin.math.roundToInt

/** 손가락이 잡은 곳. 가운데를 잡으면 틀이 통째로 움직인다. */
internal data class Grip(val left: Boolean = false, val top: Boolean = false, val right: Boolean = false, val bottom: Boolean = false) {
    val whole: Boolean get() = !left && !top && !right && !bottom
}

/**
 * 비율을 정하지 않는 자르기의 셈. 사진은 가만히 있고 틀의 모서리와 변을 끈다.
 * [cut]은 원본의 화소 자리라 창의 크기가 바뀌어도(접고 펴기) 고른 자리가 그대로다.
 */
@Stable
internal class FreeCrop(val src: ImageBitmap) {
    private val all = Rect(0f, 0f, src.width.toFloat(), src.height.toFloat())
    var cut by mutableStateOf(all)
        private set
    /** 무대 안에서 사진이 놓인 자리. */
    var photo by mutableStateOf(Rect.Zero)
        private set

    val untouched: Boolean get() = cut == all
    /** 원본 화소 하나가 화면에서 차지하는 크기. */
    val scale: Float get() = if (photo.width <= 0f) 1f else photo.width / src.width
    /** 화면에서의 틀. */
    val frame: Rect get() = Rect(photo.left + cut.left * scale, photo.top + cut.top * scale, photo.left + cut.right * scale, photo.top + cut.bottom * scale)

    /** 무대에 맞춰 놓는다. [side] · [margin] = 좌우 · 위아래에 비워 둘 자리. */
    fun place(stage: Size, side: Float, margin: Float) {
        val k = min((stage.width - side * 2) / src.width, (stage.height - margin * 2) / src.height)
        if (k <= 0f) return
        val w = src.width * k
        val h = src.height * k
        photo = Rect(Offset((stage.width - w) / 2, (stage.height - h) / 2), Size(w, h))
    }

    /** [at]에 닿은 손가락이 잡는 곳. [reach] = 변에서 이만큼까지 잡힌다. 틀에서 멀면 null. */
    fun grip(at: Offset, reach: Float): Grip? {
        val f = frame
        if (at.x < f.left - reach || at.x > f.right + reach || at.y < f.top - reach || at.y > f.bottom + reach) return null
        // 틀이 작아 두 변이 함께 닿으면 가까운 쪽만. 속에도 잡을 자리를 남겨 통째로 옮길 수 있게 한다.
        val inX = min(reach, f.width / 4)
        val inY = min(reach, f.height / 4)
        val left = at.x < f.left + inX
        val top = at.y < f.top + inY
        return Grip(left, top, !left && at.x > f.right - inX, !top && at.y > f.bottom - inY)
    }

    /** [from]에서 시작해 화면에서 [by]만큼 끈 틀. [least] = 화면에서 가장 작은 변. */
    fun drag(g: Grip, from: Rect, by: Offset, least: Float) {
        val dx = by.x / scale
        val dy = by.y / scale
        val w = src.width.toFloat()
        val h = src.height.toFloat()
        if (g.whole) {
            cut = from.translate(dx.coerceIn(-from.left, w - from.right), dy.coerceIn(-from.top, h - from.bottom))
            return
        }
        // 이미 더 작게 잘라 둔 변은 그만큼까지는 둔다.
        val minW = min(least / scale, from.width)
        val minH = min(least / scale, from.height)
        cut = Rect(
            if (g.left) (from.left + dx).coerceIn(0f, from.right - minW) else from.left,
            if (g.top) (from.top + dy).coerceIn(0f, from.bottom - minH) else from.top,
            if (g.right) (from.right + dx).coerceIn(from.left + minW, w) else from.right,
            if (g.bottom) (from.bottom + dy).coerceIn(from.top + minH, h) else from.bottom,
        )
    }

    fun reset() { cut = all }

    /** 원본에서 잘라 낼 화소 자리. 적어도 1×1. */
    fun pixels(): Pair<IntOffset, IntSize> {
        val x = cut.left.roundToInt().coerceIn(0, src.width - 1)
        val y = cut.top.roundToInt().coerceIn(0, src.height - 1)
        return IntOffset(x, y) to IntSize((cut.right.roundToInt() - x).coerceIn(1, src.width - x), (cut.bottom.roundToInt() - y).coerceIn(1, src.height - y))
    }

    fun render(): ImageBitmap {
        val (at, size) = pixels()
        val out = ImageBitmap(size.width, size.height)
        Canvas(out).drawImageRect(src, at, size, IntOffset.Zero, size, Paint())
        return out
    }
}

@Composable
internal fun FreeCropStage(state: FreeCrop, enabled: Boolean) {
    val density = LocalDensity.current
    val margin = with(density) { 24.dp.toPx() }
    val least = margin * 2
    // 좌우의 변은 시스템의 「뒤로」 손짓이 시작하는 자리 안쪽에 놓는다. 거기 있으면 변을 끄는 손을 시스템이 가져가 화면이 닫힌다.
    val dir = LocalLayoutDirection.current
    val edge = WindowInsets.systemGestures
    val side = margin + maxOf(edge.getLeft(density, dir), edge.getRight(density, dir))
    val stage = remember { arrayOf(Size.Zero) }
    LaunchedEffect(state, side) { if (stage[0] != Size.Zero) state.place(stage[0], side, margin) }
    Canvas(
        Modifier.fillMaxSize().onSizeChanged { stage[0] = Size(it.width.toFloat(), it.height.toFloat()); state.place(stage[0], side, margin) }.then(
            if (!enabled) Modifier else Modifier.pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val grip = state.grip(down.position, margin) ?: return@awaitEachGesture
                    val from = state.cut
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        state.drag(grip, from, c.position - down.position, least)
                        c.consume()
                    }
                }
            },
        ).semantics {
            contentDescription = "사진. 틀 안만 저장"
            val (_, size) = state.pixels()
            stateDescription = "가로 ${size.width}, 세로 ${size.height}"
            fun act(name: String, g: Grip, x: Int, y: Int) = CustomAccessibilityAction(name) {
                val by = Offset(state.photo.width * 0.1f * x, state.photo.height * 0.1f * y)
                state.drag(g, state.cut, by, least); true
            }
            customActions = listOf(
                act("왼쪽 자르기", Grip(left = true), 1, 0), act("오른쪽 자르기", Grip(right = true), -1, 0),
                act("위쪽 자르기", Grip(top = true), 0, 1), act("아래쪽 자르기", Grip(bottom = true), 0, -1),
                CustomAccessibilityAction("처음대로") { state.reset(); true },
            )
        },
    ) {
        val p = state.photo
        if (p.width <= 0f) return@Canvas
        withTransform({ translate(p.left, p.top); scale(state.scale, state.scale, Offset.Zero) }) { drawImage(state.src, filterQuality = FilterQuality.Medium) }
        grips(state.frame)
    }
}

/** 틀 밖은 어둡게, 틀에는 흰 테 1, 잡는 모서리와 변의 가운데는 굵은 흰 획. */
private fun DrawScope.grips(r: Rect) {
    drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addRect(r) }, Color(0x99000000))
    drawRect(Color.White, r.topLeft, r.size, style = Stroke(1.dp.toPx()))
    val w = 4.dp.toPx()
    val arm = min(20.dp.toPx(), min(r.width, r.height) / 3)
    fun line(a: Offset, b: Offset) = drawLine(Color.White, a, b, w, StrokeCap.Round)
    for (x in listOf(r.left, r.right)) for (y in listOf(r.top, r.bottom)) {
        line(Offset(x, y), Offset(x + if (x == r.left) arm else -arm, y))
        line(Offset(x, y), Offset(x, y + if (y == r.top) arm else -arm))
    }
    if (r.width > arm * 4) for (y in listOf(r.top, r.bottom)) line(Offset(r.center.x - arm / 2, y), Offset(r.center.x + arm / 2, y))
    if (r.height > arm * 4) for (x in listOf(r.left, r.right)) line(Offset(x, r.center.y - arm / 2), Offset(x, r.center.y + arm / 2))
}
