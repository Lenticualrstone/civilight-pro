package app.civilight.pro.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 누름 · 올림(웹의 마우스)을 옅은 면 하나로 알린다. 물결은 쓰지 않는다. 글과 크기는 그대로. */
internal class CvIndication(private val color: Color, private val press: Float, private val hover: Float) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource, color, press, hover)
    override fun equals(other: Any?): Boolean = other is CvIndication && other.color == color && other.press == press && other.hover == hover
    override fun hashCode(): Int = (color.hashCode() * 31 + press.hashCode()) * 31 + hover.hashCode()
}

private class PressNode(private val source: InteractionSource, private val color: Color, private val press: Float, private val hover: Float) : Modifier.Node(), DrawModifierNode {
    private val alpha = Animatable(0f)
    override fun onAttach() {
        coroutineScope.launch {
            val live = ArrayList<Interaction>()
            var since: TimeMark? = null
            var fade: Job? = null
            source.interactions.collect { i ->
                when (i) {
                    is PressInteraction.Press, is HoverInteraction.Enter, is FocusInteraction.Focus -> live += i
                    is PressInteraction.Release -> live -= i.press
                    is PressInteraction.Cancel -> live -= i.press
                    is HoverInteraction.Exit -> live -= i.enter
                    is FocusInteraction.Unfocus -> live -= i.focus
                }
                val to = when {
                    live.any { it is PressInteraction.Press } -> press
                    live.any { it is HoverInteraction.Enter } -> hover
                    else -> 0f
                }
                fade?.cancel()
                // 누름은 바로 다 짙어지고, 떼면 잠깐 머문 뒤 옅어진다. 넘기기로 바뀐 것은 누름이 아니니 머물지 않는다.
                // 톡 누르면 떼는 것이 곧바로 따라온다. 누름은 여기서 바로 칠해 두어야 취소되지 않는다.
                fade = launch(start = CoroutineStart.UNDISPATCHED) {
                    if (i is PressInteraction.Press) { since = TimeSource.Monotonic.markNow(); alpha.snapTo(to) }
                    else {
                        if (i is PressInteraction.Release) since?.let { delay(CvMotion.HOLD - it.elapsedNow().inWholeMilliseconds) }
                        alpha.animateTo(to, tween(CvMotion.IN))
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        // 바탕을 `tap` 뒤에 칠하는 버튼도 있어 맨 위에 얹는다.
        drawContent()
        if (alpha.value > 0f) drawRect(color, alpha = alpha.value)
    }
}

/** 키보드로 옮겨 다닐 때만 보이는 테두리(2, 바깥으로 2). */
private fun Modifier.focusRing(show: Boolean, shape: Shape, color: Color): Modifier = if (!show) this else drawWithContent {
    drawContent()
    val gap = 3.dp.toPx()
    translate(-gap, -gap) {
        drawOutline(shape.createOutline(Size(size.width + gap * 2, size.height + gap * 2), layoutDirection, this), color, style = Stroke(2.dp.toPx()))
    }
}

/**
 * 누르는 자리. 모양대로 자르고, 누르는 동안 옅은 면을 얹는다.
 * [onInk]면 짙은 바탕(주 버튼) 위라 밝은 쪽으로 얹는다.
 */
@Composable
fun Modifier.tap(
    shape: Shape,
    onClick: () -> Unit,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    label: String? = null,
    onInk: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    longLabel: String? = null,
    source: MutableInteractionSource = remember { MutableInteractionSource() },
): Modifier {
    val c = Cv.colors
    val focused by source.collectIsFocusedAsState()
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val haptic = LocalHapticFeedback.current
    val seating = LocalSeating.current
    val seat = remember { SeatRef() }
    val look = remember(c, onInk) { if (onInk) CvIndication(c.inv, 0.18f, 0.08f) else CvIndication(c.on, 0.075f, 0.035f) }
    return this
        .then(if (seating == null || seating.panel) Modifier else SeatElement(seat, seating.seats))
        .focusRing(focused && keyboard, shape, c.accent)
        .clip(shape)
        .combinedClickable(
            interactionSource = source, indication = look, enabled = enabled, role = role, onClickLabel = label, onLongClickLabel = longLabel,
            onLongClick = onLongClick?.let { { haptic.performHapticFeedback(HapticFeedbackType.LongPress); it() } }, hapticFeedbackEnabled = false,
            onClick = { seating?.seats?.press(seat.node, seating.panel); onClick() },
        )
}

/**
 * 자리는 그대로 두고 좌우로 넓혀 그린다. 목록의 줄(12)이나 글자 버튼(16 · 20)의 여백을 칸 밖으로 빼서
 * 눈에 보이는 글과 아이콘이 칸의 끝에 맞게 한다. 여백 값은 부품 안에서만 정한다.
 */
fun Modifier.bleed(start: Dp = 0.dp, end: Dp = start): Modifier = layout { m, c ->
    val s = start.roundToPx()
    val e = end.roundToPx()
    val p = m.measure(c.offset(horizontal = s + e))
    val w = c.constrainWidth((p.width - s - e).coerceAtLeast(0))
    layout(w, p.height) { p.place(if (layoutDirection == LayoutDirection.Ltr) -s else -e, 0) }
}
