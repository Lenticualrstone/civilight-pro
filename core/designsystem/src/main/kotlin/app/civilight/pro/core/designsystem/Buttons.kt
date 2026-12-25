package app.civilight.pro.core.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/*
 * 버튼(시안 2쪽). 높이 48, 끝까지 둥글게, 진할수록 먼저.
 * 안쪽 여백은 여기서만 정한다: 주 24 · 보조 20 · 글자 20, 아이콘이 있는 쪽은 4 적게(아이콘 상자의 빈 칸만큼).
 * 쓰는 곳에서는 자리(폭 · 정렬)만 정하고 padding을 더하지 않는다.
 */

/** 글 옆 아이콘의 크기. 기기 글자를 키우면 28까지 함께 커진다. */
@Composable
fun iconSize(base: Dp = 20.dp): Dp = (base * LocalDensity.current.fontScale.coerceAtLeast(1f)).coerceAtMost(28.dp).coerceAtLeast(base)

@Composable
private fun ButtonBody(text: String, style: TextStyle, icon: ImageVector?, side: Dp, busy: Boolean, busyText: String?, alternatives: List<String>, color: Color) {
    val shown = if (busy && busyText != null) busyText else text
    val widths = if (busyText == null) alternatives else alternatives + text + busyText
    // 도는 표시는 아이콘 자리에, 아이콘이 없으면 글 자리에 겹쳐 교대한다. 바뀔 글([busyText])이 있으면 글만. 어느 쪽이든 폭은 그대로다.
    val over = busy && icon == null && busyText == null
    val turn = animateFloatAsState(if (over) 1f else 0f, if (over) tween(CvMotion.IN) else tween(CvMotion.OUT), label = "진행")
    Box(Modifier.padding(start = if (icon != null) side - 4.dp else side, end = side).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.graphicsLayer { alpha = 1f - turn.value },
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) CvSwap(busy) { if (it) Spinner(color, size = iconSize()) else Icon(icon, null, Modifier.size(iconSize()), tint = color) }
            // 글이 바뀌는 버튼은 가장 긴 글의 폭으로 고정한다.
            Box(contentAlignment = Alignment.Center) {
                for (t in widths) Text(t, Modifier.alpha(0f).clearAndSetSemantics {}, style = style, maxLines = 1)
                if (widths.isEmpty()) Text(shown, style = style, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                else CvSwap(shown) { Text(it, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        if (over) Spinner(color)
    }
}

/** 0.3초를 넘길 때만 도는 표시를 보인다. */
@Composable
private fun rememberLate(busy: Boolean): Boolean {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(busy) { late = false; if (busy) { delay(300); late = true } }
    return late
}

@Composable
fun Spinner(color: Color = Cv.colors.sub, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    val turn = if (Cv.reducedMotion) 0f else rememberInfiniteTransition(label = "도는 중").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "각").value
    Canvas(modifier.size(size)) {
        val w = this.size.minDimension
        rotate(turn) { drawArc(color, 0f, 270f, false, Offset(w / 6, w / 6), Size(w * 2 / 3, w * 2 / 3), style = Stroke(w / 10, cap = StrokeCap.Round)) }
    }
}

/** 주 버튼. 한 화면에 하나. [busy]면 0.3초 뒤부터 도는 표시와 [busyText](「가져오는 중」), 그동안 다시 눌리지 않는다. 폭은 바뀌지 않는다. */
@Composable
fun PrimaryButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true,
    busy: Boolean = false, alternatives: List<String> = emptyList(), danger: Boolean = false, pair: Boolean = false, busyText: String? = null,
) {
    val c = Cv.colors
    val shape = CircleShape
    Box(
        modifier.alpha(if (enabled) 1f else 0.38f).heightIn(min = 48.dp).tap(shape, onClick, enabled && !busy, onInk = true)
            .background(if (danger) c.danger else c.on).semantics { if (busy) stateDescription = "진행 중" },
        contentAlignment = Alignment.Center,
    ) { ButtonBody(text, Cv.type.strong, icon, if (pair) 20.dp else 24.dp, rememberLate(busy), busyText, alternatives, c.inv) }
}

/** 보조 버튼. 주 버튼 옆이나 덜 중요한 일. */
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, busy: Boolean = false, alternatives: List<String> = emptyList(), busyText: String? = null) {
    val c = Cv.colors
    Box(
        modifier.alpha(if (enabled) 1f else 0.38f).heightIn(min = 48.dp).background(c.fill, CircleShape).tap(CircleShape, onClick, enabled && !busy).semantics { if (busy) stateDescription = "진행 중" },
        contentAlignment = Alignment.Center,
    ) { ButtonBody(text, Cv.type.item, icon, 20.dp, rememberLate(busy), busyText, alternatives, c.on) }
}

/** 글자 버튼의 글이나 아이콘을 칸의 어느 끝에 맞출지. */
enum class EdgeAlign { None, Start, End }

/** 면이 없는 버튼. 목록 끝의 「새 장」 같은 추가, 묶음 제목 옆의 「모두 보기」. */
@Composable
fun QuietButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true,
    edge: EdgeAlign = EdgeAlign.None, strong: Boolean = false, description: String? = null,
) {
    val c = Cv.colors
    val lead = if (icon != null) 16.dp else 20.dp
    val out = when (edge) { EdgeAlign.None -> Modifier; EdgeAlign.Start -> Modifier.bleed(lead, 0.dp); EdgeAlign.End -> Modifier.bleed(0.dp, 20.dp) }
    Box(
        modifier.then(out).alpha(if (enabled) 1f else 0.38f).heightIn(min = 48.dp).tap(CircleShape, onClick, enabled)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        contentAlignment = Alignment.Center,
    ) { ButtonBody(text, if (strong) Cv.type.strong else Cv.type.plain, icon, 20.dp, false, null, emptyList(), if (strong) c.on else c.sub) }
}

/** 위 막대의 아이콘이 화면을 옮겨도 그 자리에 남게 하는 것. 화면 틀(`PageBar`)이 막대 안에만 넣는다. */
val LocalIconSeat = compositionLocalOf<(@Composable (ImageVector) -> Modifier)?> { null }

/** 아이콘 버튼: 누르는 자리 48, 그림 22. 이름([label])은 읽어 주기와 웹의 도움말에 쓴다. */
@Composable
fun IconBtn(
    icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Cv.colors.on, size: Dp = 22.dp,
    enabled: Boolean = true, on: Boolean? = null,
) {
    Box(
        modifier.then(LocalIconSeat.current?.invoke(icon) ?: Modifier).size(48.dp).alpha(if (enabled) 1f else 0.38f).tap(CircleShape, onClick, enabled)
            .semantics { contentDescription = label; if (on != null) stateDescription = if (on) "켜짐" else "꺼짐" },
        contentAlignment = Alignment.Center,
    ) {
        if (icon === Ic.Star || icon === Ic.StarOn) StarMark(icon === Ic.StarOn, size, Cv.colors.on)
        else CvSwap(icon) { Icon(it, null, Modifier.size(size), tint = tint) }
    }
}

/** 접은 화면의 관계도에만 있는 추가 버튼. */
@Composable
fun AddButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Cv.colors
    Box(modifier.size(56.dp).tap(CircleShape, onClick, onInk = true).background(c.on).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(Ic.Plus, null, Modifier.size(24.dp), tint = c.inv)
    }
}

/** 보내기 · 편집 완료: 보낼 글이 없으면 옅게 꺼진다. 자리와 크기는 같다. */
@Composable
fun RoundAction(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    val c = Cv.colors
    val bg by androidx.compose.animation.animateColorAsState(if (enabled) c.on else c.fill, tween(CvMotion.IN), label = "보내기 바탕")
    val fg by androidx.compose.animation.animateColorAsState(if (enabled) c.inv else c.sub, tween(CvMotion.IN), label = "보내기 글")
    Box(modifier.size(48.dp).tap(CircleShape, onClick, enabled, onInk = true).background(bg).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        CvSwap(icon) { Icon(it, null, Modifier.size(22.dp), tint = fg) }
    }
}
