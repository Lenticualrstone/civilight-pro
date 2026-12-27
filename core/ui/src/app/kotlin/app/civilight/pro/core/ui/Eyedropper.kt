package app.civilight.pro.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.model.ColorValues
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 무대는 밝기 설정과 무관하게 늘 먹이다(사진의 색이 바르게 보이게). */
private val Stage = Color(0xFF0D0D0F)

/**
 * 사진에서 색 고르기. 끌면 손가락 위에 돋보기가 뜨고, 손을 떼도 그 자리에 남는다. 색은 그 자리 둘레 5×5의 평균이라 사진의 잡티를 타지 않는다.
 * 사진은 저장하지 않는다. 고를 사진은 쓰는 곳이 정한다.
 *
 * @param minValue 색 고르기의 밝기 아래 한도와 같게(그 아래의 색은 올려서 돌려준다).
 */
@Composable
fun EyedropperScreen(image: ImageBitmap, onUse: (Long) -> Unit, onCancel: () -> Unit, minValue: Float = 0f, open: Boolean = true) {
    // 고른 자리(그림 좌표). 처음은 가운데.
    var point by remember(image) { mutableStateOf(IntOffset(image.width / 2, image.height / 2)) }
    var dragging by remember { mutableStateOf(false) }
    val picked = remember(image, point) { ColorValues.clampValue(sampleAverage(image, point), minValue) }

    PhotoLayer(
        open = open, title = "사진에서 고르기", onCancel = onCancel, stageColor = Stage,
        info = {
            Row(Modifier.widthIn(max = 540.dp).fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ColorSwatchChip(picked, 48.dp, 16.dp)
                Text(ColorValues.toHex(picked), style = Cv.type.item, color = Cv.colors.on)
            }
        },
        footer = {
            SecondaryButton("취소", onCancel, Modifier.weight(1f))
            PrimaryButton("완료", { onUse(picked) }, Modifier.weight(1f))
        },
    ) {
        fun move(x: Int, y: Int) {
            val step = max(1, min(image.width, image.height) / 50)
            point = IntOffset((point.x + x * step).coerceIn(0, image.width - 1), (point.y + y * step).coerceIn(0, image.height - 1))
        }
        Canvas(
            Modifier.fillMaxSize().pointerInput(image) {
                awaitEachGesture {
                    fun at(o: Offset) { val f = fit(image, size.toSize()); val s = f.width / image.width; point = IntOffset(((o.x - f.left) / s).toInt().coerceIn(0, image.width - 1), ((o.y - f.top) / s).toInt().coerceIn(0, image.height - 1)) }
                    val down = awaitFirstDown()
                    dragging = true
                    at(down.position)
                    try { drag(down.id) { it.consume(); at(it.position) } } finally { dragging = false }
                }
            }.semantics {
                contentDescription = "사진. 고른 자리의 색 ${ColorValues.toHex(picked)}"
                customActions = listOf(
                    CustomAccessibilityAction("왼쪽으로") { move(-1, 0); true }, CustomAccessibilityAction("오른쪽으로") { move(1, 0); true },
                    CustomAccessibilityAction("위로") { move(0, -1); true }, CustomAccessibilityAction("아래로") { move(0, 1); true },
                )
            },
        ) {
            val f = fit(image, size)
            val s = f.width / image.width
            drawImage(image, dstOffset = IntOffset(f.left.roundToInt(), f.top.roundToInt()), dstSize = IntSize(f.width.roundToInt(), f.height.roundToInt()), filterQuality = FilterQuality.Medium)
            val at = Offset(f.left + (point.x + 0.5f) * s, f.top + (point.y + 0.5f) * s)
            drawCircle(Color.Black.copy(alpha = 0.5f), 15.dp.toPx(), at, style = Stroke(1.dp.toPx()))
            drawCircle(Color.White, 14.dp.toPx(), at, style = Stroke(2.dp.toPx()))
            if (dragging) loupe(image, point, at, s)
        }
    }
}

/** 무대 안에 사진 전체가 들어가는 자리. */
private fun fit(image: ImageBitmap, stage: Size): Rect {
    val s = min(stage.width / image.width, stage.height / image.height)
    return Rect(Offset((stage.width - image.width * s) / 2, (stage.height - image.height * s) / 2), Size(image.width * s, image.height * s))
}

/** 돋보기(아홉 배): 손가락 위, 자리가 없으면 아래. 가운데 네모가 색을 재는 자리. */
private fun DrawScope.loupe(image: ImageBitmap, point: IntOffset, at: Offset, scale: Float) {
    val r = 52.dp.toPx()
    val gap = 34.dp.toPx()
    val px = scale * 9f
    val y = if (at.y - gap - r * 2 >= 0f) at.y - gap - r else at.y + gap + r
    val c = Offset(at.x.coerceIn(r + 4f, max(r + 4f, size.width - r - 4f)), y.coerceIn(r, max(r, size.height - r)))
    val half = r / px
    val sx = point.x + 0.5f - half
    val sy = point.y + 0.5f - half
    clipPath(Path().apply { addOval(Rect(c, r)) }) {
        drawRect(Stage, c - Offset(r, r), Size(r * 2, r * 2))
        // 사진 밖은 그리지 않고 무대의 색으로 남긴다.
        val x0 = max(0, sx.toInt()); val y0 = max(0, sy.toInt())
        val x1 = min(image.width - 1, (sx + half * 2).toInt()); val y1 = min(image.height - 1, (sy + half * 2).toInt())
        if (x1 >= x0 && y1 >= y0) drawImage(
            image, IntOffset(x0, y0), IntSize(x1 - x0 + 1, y1 - y0 + 1),
            IntOffset((c.x - r + (x0 - sx) * px).roundToInt(), (c.y - r + (y0 - sy) * px).roundToInt()), IntSize(((x1 - x0 + 1) * px).roundToInt(), ((y1 - y0 + 1) * px).roundToInt()),
            filterQuality = FilterQuality.None,
        )
        val q = max(7.dp.toPx(), 2.5f * px)
        drawRect(Color.Black.copy(alpha = 0.6f), c - Offset(q + 1, q + 1), Size(q * 2 + 2, q * 2 + 2), style = Stroke(1.dp.toPx()))
        drawRect(Color.White, c - Offset(q, q), Size(q * 2, q * 2), style = Stroke(2.dp.toPx()))
    }
    drawCircle(Color.Black.copy(alpha = 0.4f), r + 4.dp.toPx(), c, style = Stroke(1.dp.toPx()))
    drawCircle(Color.White, r + 1.5.dp.toPx(), c, style = Stroke(3.dp.toPx()))
}

/** 둘레 5×5의 평균. 가장자리는 그림 안쪽 화소를 되풀이한다. */
private fun sampleAverage(image: ImageBitmap, at: IntOffset): Long {
    val x0 = max(0, at.x - 2); val x1 = min(image.width - 1, at.x + 2)
    val y0 = max(0, at.y - 2); val y1 = min(image.height - 1, at.y + 2)
    val w = x1 - x0 + 1
    val h = y1 - y0 + 1
    val buf = IntArray(w * h)
    image.readPixels(buf, startX = x0, startY = y0, width = w, height = h)
    return ColorValues.averageAround(buf, w, h, at.x - x0, at.y - y0)
}
