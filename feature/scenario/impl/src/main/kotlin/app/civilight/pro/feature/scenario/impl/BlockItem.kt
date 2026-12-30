package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.Reorder
import app.civilight.pro.core.designsystem.RowShape
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.reorderHandle
import app.civilight.pro.core.designsystem.reorderItem
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.model.BlockType

/** 고른 면이 블록 밖으로 나가는 폭. 자리는 차지하지 않는다. */
private val FillX = 12.dp
private val FillY = 8.dp
/** 누르는 자리는 위아래로 2씩만 넓다(이어진 대사의 사이가 4라서). */
private val TapY = 2.dp

/** 블록 한 줄이 할 수 있는 일. [edit]가 false면 읽기만(링크는 눌림). */
internal class BlockActs(
    val edit: Boolean,
    val menu: (String) -> Unit,
    val face: (String) -> Unit,
    /** 손가락으로 짧게 누름: 그 글자에 커서를 두고 고친다. 자리를 모르면 null. 메뉴는 꾹 누를 때만. */
    val tap: (id: String, at: Int?) -> Unit,
    /** 메뉴를 연 손을 떼지 않고 끌기 시작함. */
    val pull: (String) -> Unit,
    val step: (String, Int) -> Unit,
)

@Composable
internal fun LazyItemScope.BlockItem(
    line: Line,
    speaker: Speaker,
    links: Links,
    r: Reorder,
    acts: BlockActs,
    selected: Boolean,
    /** 찾아온 블록: 옅은 면이 잠깐 놓였다가 한 번 옅어진다. */
    flash: Boolean,
    light: Int,
    /** 사이드바로 나르는 중인 블록의 줄은 옅다([Carry.veil]). */
    carry: Carry?,
    /** 블록에 붙는 것: 추가할 자리 표시, 메뉴. */
    extra: @Composable BoxScope.() -> Unit = {},
    marked: Boolean = false,
) {
    val c = Cv.colors
    val b = line.block
    val gutter = Cv.gutter
    val held = r.moving(b.id) && !r.away
    val finger = remember { booleanArrayOf(false) }
    val spot = remember { TextSpot() }
    val lit by animateFloatAsState(if (flash) 1f else 0f, if (flash) snap() else CvMotion.vanish(), label = "찾아온 블록")
    val over = (line.gap.dp - TapY * 2).coerceAtLeast(0.dp)
    // 카드가 떠 있으면 줄의 그림자는 그 카드가 갖는다.
    val copied = carry?.load?.block?.id == b.id
    val shape = remember(over, gutter, copied) { if (copied) NoShape else LiftShape(over + TapY - FillY, gutter) }
    Box(
        Modifier.zIndex(if (held || marked) 1f else if (selected || flash) -1f else 0f).then(reorderItem(r, b.id, shape))
            .page().padding(top = over)
            // 옅은 동안에도 테두리 빛이 줄의 끝에서 잘리지 않게 한 장으로 굽지 않는다.
            .graphicsLayer { alpha = carry?.veil(b.id) ?: 1f; compositingStrategy = CompositingStrategy.ModulateAlpha },
    ) {
        Box(
            Modifier.fillMaxWidth().bleed(FillX)
                .drawBehind {
                    val face = if (held) c.menu else if (selected) c.fill else if (lit > 0f) c.fill.copy(alpha = c.fill.alpha * lit) else return@drawBehind
                    val y = (FillY - TapY).toPx()
                    drawRoundRect(face, Offset(0f, -y), Size(size.width, size.height + y * 2), CornerRadius(16.dp.toPx()))
                }
                .semantics { stateDescription = if (b.type == BlockType.Dialogue) "${speaker.name}의 대사" else b.type.label() }
                .then(
                    if (!acts.edit) Modifier else Modifier.onPlaced { spot.box = it }.fingers(finger, spot).tap(RowShape, { if (finger[0]) acts.tap(b.id, spot.cursor(b.text, links::title)) else acts.menu(b.id) }, label = "블록 메뉴")
                        .reorderHandle(r, b.id, hold = true, onHold = { acts.menu(b.id) }, onStep = { acts.step(b.id, it) }, onPull = { acts.pull(b.id) }, carry = carry),
                )
                .padding(horizontal = FillX, vertical = TapY),
        ) {
            BlockBody(line, speaker, links, Modifier.fillMaxWidth(), light, spot = spot, onFace = if (acts.edit) ({ acts.face(b.id) }) else null)
        }
        extra()
    }
}

/** 추가할 자리 · 옮길 자리의 표시. 두 블록 사이의 틈에 얹혀 이웃을 밀지 않는다. [shift] = 블록의 끝에서 틈의 가운데까지. */
@Composable
internal fun BoxScope.Slot(on: Boolean, text: String, top: Boolean, shift: Dp, onClick: (() -> Unit)? = null) {
    if (!on) return
    val c = Cv.colors
    Row(
        Modifier.align(if (top) Alignment.TopCenter else Alignment.BottomCenter).fillMaxWidth()
            .layout { m, cons -> val p = m.measure(cons); layout(p.width, 0) { p.place(0, -p.height / 2 + (if (top) -shift else shift).roundToPx()) } }
            .then(if (onClick == null) Modifier else Modifier.tap(CircleShape, onClick, label = "추가할 자리 취소")),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.weight(1f).height(2.dp).background(c.accent, CircleShape))
        Text(text, Modifier.background(c.bg, CircleShape), style = Cv.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.accent, maxLines = 1)
        Box(Modifier.weight(1f).height(2.dp).background(c.accent, CircleShape))
    }
}

/** 지금 누르고 있는 것이 손가락이나 펜인지 [now]에 적는다. 뗀 뒤에는 지운다 — 키보드와 읽어 주기의 누르기가 손가락으로 보이지 않게. */
private fun Modifier.fingers(now: BooleanArray, spot: TextSpot): Modifier = pointerInput(now) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        now[0] = down.type != PointerType.Mouse
        spot.at = down.position
        // 「누르기」는 손을 뗀 그 사건의 가운데 차례(Main)에 불린다. 다 돈 뒤(Final)에 지운다.
        while (awaitPointerEvent(PointerEventPass.Final).changes.any { it.pressed }) { }
        now[0] = false
    }
}

private val NoShape = object : Shape { override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Rectangle(Rect.Zero) }

/** 들린 블록의 그림자: 화면 폭의 줄이 아니라 고른 면과 같은 자리. */
private class LiftShape(private val top: Dp, private val gutter: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val w = (size.width - gutter.toPx() * 2).coerceAtMost(Cv.readable.toPx()) + FillX.toPx() * 2
        val x = (size.width - w) / 2
        Outline.Rounded(RoundRect(Rect(x, top.toPx(), x + w, size.height + (FillY - TapY).toPx()), CornerRadius(16.dp.toPx())))
    }
    override fun equals(other: Any?) = other is LiftShape && other.top == top && other.gutter == gutter
    override fun hashCode() = top.hashCode() * 31 + gutter.hashCode()
}
