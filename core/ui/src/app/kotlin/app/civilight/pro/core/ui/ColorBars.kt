package app.civilight.pro.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.model.ColorValues
import kotlin.math.roundToInt

private val HueStops = listOf(0f, 60f, 120f, 180f, 240f, 300f, 360f).map { ColorValues.fromHsv(it, 1f, 1f).toColor() }
private fun percent(v: Float) = "${(v * 100).roundToInt()}%"

/** 색상 · 채도 · 밝기 막대. */
@Composable
internal fun HsvBars(state: ColorPickerState) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    val h = state.hsv
    HueBar(state)
    ColorBar("채도", percent(h.saturation), h.saturation, listOf(ColorValues.fromHsv(h.hue, 0f, h.value).toColor(), ColorValues.fromHsv(h.hue, 1f, h.value).toColor()), state.color.toColor(), state::setSaturation)
    ColorBar("밝기", percent(h.value), h.value, listOf(Color.Black, ColorValues.fromHsv(h.hue, h.saturation, 1f).toColor()), state.color.toColor(), state::setValue, state.minValue)
}

@Composable
private fun HueBar(state: ColorPickerState) =
    ColorBar("색상", "${state.hsv.hue.roundToInt()}°", state.hsv.hue / 360f, HueStops, ColorValues.fromHsv(state.hsv.hue, 1f, 1f).toColor(), { state.setHue(it * 360f) })

/** 누른 자리로 바로 가고, 옆으로 끌면 따라온다. 위아래로 끌면 시트가 스크롤되게 넘겨준다. */
private suspend fun PointerInputScope.slide(onAt: (Offset) -> Unit) = awaitEachGesture {
    val down = awaitFirstDown()
    val go = awaitHorizontalTouchSlopOrCancellation(down.id) { c, _ -> c.consume(); onAt(c.position) }
    if (go != null) drag(go.id) { it.consume(); onAt(it.position) }
    else currentEvent.changes.firstOrNull { it.id == down.id }?.let { if (!it.pressed && !it.isConsumed) { it.consume(); onAt(it.position) } }
}

/** 고를 수 없는 쪽(너무 어두운 곳)의 빗금. */
private fun DrawScope.hatch(area: Size) {
    var x = -area.height
    while (x < area.width) { drawLine(Color(0x8C808080), Offset(x, area.height), Offset(x + area.height, 0f), 3.dp.toPx()); x += 7.dp.toPx() }
}

/** 손잡이: 흰 테 3과 옅은 먹 테 1. */
private fun DrawScope.knob(at: Offset, r: Float, color: Color) {
    drawCircle(Color.Black.copy(alpha = 0.35f), r, at)
    drawCircle(Color.White, r - 1.dp.toPx(), at)
    drawCircle(color, r - 4.dp.toPx(), at)
}

/** 조절 막대 하나: 보이기 28, 누르는 자리 48. 읽어 주기에서는 값을 읽고 올리고 내린다. [min]보다 아래는 고를 수 없다. */
@Composable
private fun ColorBar(label: String, value: String, at: Float, colors: List<Color>, thumb: Color, onChange: (Float) -> Unit, min: Float = 0f) {
    val change by rememberUpdatedState(onChange)
    val floor by rememberUpdatedState(min)
    val c = Cv.colors
    Column {
        Row {
            Text(label, Modifier.weight(1f), style = Cv.type.caption, color = c.sub)
            Text(value, style = Cv.type.caption, color = c.on)
        }
        Canvas(
            Modifier.fillMaxWidth().height(48.dp).pointerInput(Unit) {
                val r = 14.dp.toPx()
                slide { change(((it.x - r) / (size.width - r * 2)).coerceIn(floor, 1f)) }
            }.semantics(mergeDescendants = true) {
                contentDescription = label
                stateDescription = value
                progressBarRangeInfo = ProgressBarRangeInfo(at, 0f..1f)
                setProgress { v -> change(v.coerceIn(floor, 1f)); true }
                customActions = listOf(
                    CustomAccessibilityAction("$label 올리기") { change((at + 0.05f).coerceIn(floor, 1f)); true },
                    CustomAccessibilityAction("$label 내리기") { change((at - 0.05f).coerceIn(floor, 1f)); true },
                )
            },
        ) {
            val r = 14.dp.toPx()
            val top = size.height / 2 - r
            val bar = Size(size.width, r * 2)
            drawRoundRect(Brush.horizontalGradient(colors), Offset(0f, top), bar, CornerRadius(r))
            if (min > 0f) drawContext.canvas.run {
                save()
                val path = androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, top, size.width, top + r * 2, CornerRadius(r))) }
                clipPath(path)
                clipRect(0f, top, r + (size.width - r * 2) * min, top + r * 2)
                translate(0f, top)
                hatch(bar)
                restore()
            }
            drawRoundRect(Color.Black.copy(alpha = 0.12f), Offset(0f, top), bar, CornerRadius(r), style = Stroke(1.dp.toPx()))
            knob(Offset(r + (size.width - r * 2) * at.coerceIn(0f, 1f), size.height / 2), r, thumb)
        }
    }
}

/** 판: 가로 채도, 세로 밝기, 아래에 색상 막대. */
@Composable
internal fun SvBoard(state: ColorPickerState) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val h = state.hsv
    val min = state.minValue
    Canvas(
        Modifier.fillMaxWidth().height(168.dp).clip(RoundedCornerShape(16.dp)).pointerInput(state) {
            awaitEachGesture {
                fun pick(o: Offset) { state.setSaturation(o.x / size.width); state.setValue(1f - o.y / size.height) }
                val down = awaitFirstDown()
                down.consume()
                pick(down.position)
                drag(down.id) { it.consume(); pick(it.position) }
            }
        }.semantics(mergeDescendants = true) {
            contentDescription = "채도와 밝기"
            stateDescription = "채도 ${percent(h.saturation)}, 밝기 ${percent(h.value)}"
            customActions = listOf(
                CustomAccessibilityAction("채도 올리기") { state.setSaturation(h.saturation + 0.05f); true }, CustomAccessibilityAction("채도 내리기") { state.setSaturation(h.saturation - 0.05f); true },
                CustomAccessibilityAction("밝기 올리기") { state.setValue(h.value + 0.05f); true }, CustomAccessibilityAction("밝기 내리기") { state.setValue(h.value - 0.05f); true },
            )
        },
    ) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, ColorValues.fromHsv(h.hue, 1f, 1f).toColor())))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        if (min > 0f) drawContext.canvas.run {
            val y = size.height * (1f - min)
            save()
            clipRect(0f, y, size.width, size.height)
            translate(0f, y)
            hatch(Size(size.width, size.height - y))
            restore()
        }
        val r = 14.dp.toPx()
        knob(Offset((size.width * h.saturation).coerceIn(r, size.width - r), (size.height * (1f - h.value)).coerceIn(r, size.height - r)), r, state.color.toColor())
    }
    HueBar(state)
}
