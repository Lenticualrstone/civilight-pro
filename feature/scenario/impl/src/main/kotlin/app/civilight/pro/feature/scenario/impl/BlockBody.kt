package app.civilight.pro.feature.scenario.impl

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.effects.light.landingLight
import app.civilight.pro.core.model.BlockType
import kotlin.math.roundToInt

/** 블록의 글씨. */
@Composable
internal fun BlockType.style(): TextStyle = when (this) { BlockType.Dialogue -> Cv.type.body; BlockType.Direction -> Cv.type.direction; BlockType.Scene -> Cv.type.scene }

/** 블록의 표(말풍선 · 세로줄 · 가로줄)와 글이 놓인 자리. 좌표는 몸의 왼쪽 위 기준 px. 재는 자리에서 적고 그릴 때 읽는다. */
@Stable
private class BodySeat {
    var mark by mutableStateOf(Rect.Zero)
    var ink by mutableStateOf(Rect.Zero)
}

/** 표의 모양. 말풍선일 때 왼쪽 위만 4, 나머지는 20. 가는 줄의 끝은 둥글다. */
internal fun markOutline(r: Rect, bubble: Boolean, density: Density): RoundRect = with(density) {
    val most = minOf(r.width, r.height) / 2
    val big = CornerRadius((if (bubble) 20.dp.toPx() else 1.dp.toPx()).coerceAtMost(most))
    RoundRect(r, if (bubble) CornerRadius(4.dp.toPx().coerceAtMost(most)) else big, big, big, big)
}

/** 테두리 빛이 타는 모양: 대사는 말풍선, 나머지는 글. */
private class LightShape(private val m: BodySeat, private val bubble: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        if (bubble) Outline.Rounded(markOutline(m.mark, true, density))
        else Outline.Rounded(RoundRect(Rect(m.ink.left, m.ink.top, size.width, m.ink.bottom), CornerRadius(with(density) { 12.dp.toPx() })))
}

/** 블록의 몸: 얼굴 · 이름 · 표 · 글. 세 종류가 같은 레이아웃 하나다. */
@Composable
internal fun BlockBody(
    line: Line, who: Speaker, links: Links, modifier: Modifier = Modifier, light: Int = 0, oneLine: Boolean = false, spot: TextSpot? = null, onFace: (() -> Unit)? = null,
) {
    val c = Cv.colors
    val b = line.block
    val talk = b.type == BlockType.Dialogue
    val style = b.type.style()
    val tint = when (b.type) { BlockType.Dialogue -> who.tone.container; BlockType.Direction -> c.edge; BlockType.Scene -> c.on }
    val color = if (b.type == BlockType.Direction) c.sub else c.on
    val seat = remember { BodySeat() }
    val shape = remember(seat, talk) { LightShape(seat, talk) }

    Layout(
        content = {
            if (line.head) {
                Box((if (onFace == null) Modifier else Modifier.tap(CircleShape, onFace, label = "화자 변경").semantics { contentDescription = "화자 ${who.name}" }).layoutId("얼굴")) { SpeakerFace(who) }
                NameLabel(who, Modifier.layoutId("이름"))
            }
            BlockText(b.text, links, style, { color }, Modifier.layoutId("글"), oneLine, spot)
        },
        modifier = modifier.landingLight(light, shape, pad = if (talk) DpSize.Zero else DpSize(12.dp, 6.dp)).drawBehind {
            drawOutline(Outline.Rounded(markOutline(seat.mark, talk, this)), tint)
        },
    ) { ms, cons ->
        val free = Constraints(maxWidth = cons.maxWidth)
        val face = ms.firstOrNull { it.layoutId == "얼굴" }?.measure(free)
        val left = (if (b.type == BlockType.Scene) 0.dp else 48.dp).roundToPx()
        val name = ms.firstOrNull { it.layoutId == "이름" }?.measure(Constraints(maxWidth = (cons.maxWidth - 48.dp.roundToPx()).coerceAtLeast(0)))
        val padX = (if (talk) 16.dp else 0.dp).roundToPx()
        val text = ms.first { it.layoutId == "글" }.measure(Constraints(maxWidth = (cons.maxWidth - left - padX * 2).coerceAtLeast(0)))
        val top = if (line.head) (name?.height ?: 0) + 4.dp.roundToPx() else 0
        val textY = when (b.type) { BlockType.Dialogue -> top + 8.dp.roundToPx(); BlockType.Direction -> 0; BlockType.Scene -> 12.dp.roundToPx() }
        val tall = when (b.type) {
            BlockType.Dialogue -> maxOf(if (line.head) 36.dp.roundToPx() else 0, textY + text.height + 8.dp.roundToPx())
            else -> textY + text.height
        }
        val ink = Rect(Offset((left + padX).toFloat(), textY.toFloat()), Size(text.width.toFloat(), text.height.toFloat()))
        seat.ink = ink
        seat.mark = when (b.type) {
            BlockType.Dialogue -> Rect(left.toFloat(), top.toFloat(), ink.right + padX, textY + text.height + 8.dp.toPx())
            BlockType.Direction -> Rect(17.dp.toPx(), 0f, 19.dp.toPx(), tall.toFloat())
            BlockType.Scene -> Rect(0f, 0f, cons.maxWidth.toFloat(), 1.dp.toPx().coerceAtLeast(1f))
        }
        layout(cons.maxWidth, tall) {
            face?.place(0, 0)
            name?.place(48.dp.roundToPx(), 0)
            text.place(ink.left.roundToInt(), ink.top.roundToInt())
        }
    }
}

/** 말풍선 위의 이름. */
@Composable
private fun NameLabel(who: Speaker, modifier: Modifier) {
    val color = who.tone.name
    BasicText(who.name, modifier.clearAndSetSemantics {}, Cv.type.caption.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, color = { color })
}
