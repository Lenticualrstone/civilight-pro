package app.civilight.pro.core.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.designsystem.contrast
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.model.ColorValues

internal fun Long.toColor(): Color = Color(ColorValues.opaque(this).toInt())

/** 이 값보다 바탕과 비슷한 색은 테를 짙게 두른다. */
private const val WEAK_EDGE = 1.5f

/** 색 칸의 테: 바탕과 비슷하면 짙은 회색, 아니면 옅은 테. */
@Composable
private fun edgeOf(argb: Long): Color = if (contrast(argb.toColor(), Cv.colors.bg) < WEAK_EDGE) Cv.colors.edge else Cv.colors.line

/** 대표색을 테로 그릴 때의 색. 바탕과 너무 비슷하면 회색으로 물러난다. */
@Composable
fun accentRingColor(argb: Long): Color = if (contrast(argb.toColor(), Cv.colors.bg) < WEAK_EDGE) Cv.colors.edge else argb.toColor()

/** 색 하나(그림만): 둥근 네모와 테 1. */
@Composable
fun ColorSwatchChip(argb: Long, size: Dp, corner: Dp = 8.dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(corner)
    Box(modifier.size(size).clip(shape).background(argb.toColor()).border(1.dp, edgeOf(argb), shape))
}

/** 고르는 동그라미: 보이기 36, 누르는 자리 48. 고른 것은 틈 2 뒤에 강조색 테 2. */
@Composable
internal fun Dot(color: Color, selected: Boolean, name: String, onClick: () -> Unit, modifier: Modifier = Modifier, edge: Color? = null, content: @Composable () -> Unit = {}) {
    val ring = Cv.colors.accent
    val r by animateFloatAsState(if (selected) 1f else 0f, CvMotion.quick<Float>().orSnap(), label = "고른 색")
    Box(
        modifier.size(48.dp).tap(CircleShape, onClick, role = Role.RadioButton).semantics { contentDescription = name; this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(36.dp).drawBehind { if (r > 0f) drawCircle(ring, size.minDimension / 2 + 3.dp.toPx() * r, alpha = r, style = Stroke(2.dp.toPx())) }
                .background(color, CircleShape).then(if (edge != null) Modifier.border(1.dp, edge, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

/** 고를 수 있는 색 하나. 고른 것은 색만이 아니라 테와 표시로도 안다. */
@Composable
fun SelectableColorChip(argb: Long, selected: Boolean, name: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Dot(argb.toColor(), selected, name, onClick, modifier, edgeOf(argb)) {
        if (selected) Icon(Ic.Check, null, Modifier.size(18.dp), tint = if (ColorValues.luminance(argb) > 0.4) Color(0xFF1F1F1F) else Color.White)
    }

/** 색 칸의 줄(한 줄에 다섯). */
@Composable
fun ColorChipGrid(colors: List<Long>, names: List<String>, selected: Long?, onPick: (Long) -> Unit, modifier: Modifier = Modifier) = Column(modifier.bleed(6.dp).selectableGroup()) {
    colors.chunked(5).forEachIndexed { row, list ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            list.forEachIndexed { i, c -> SelectableColorChip(c, c == selected, names.getOrNull(row * 5 + i) ?: ColorValues.toHex(c)) { onPick(c) } }
        }
    }
}
