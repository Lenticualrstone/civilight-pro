package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.Reorder
import app.civilight.pro.core.designsystem.RowShape
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.designsystem.lineAbove
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.reorderHandle
import app.civilight.pro.core.designsystem.reorderItem
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.effects.light.landingLight
import app.civilight.pro.core.model.BlockType

private val Bubble = RoundedCornerShape(topStart = 4.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 20.dp)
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
    light: Int,
    rise: Boolean,
    onRisen: () -> Unit,
    /** 블록에 붙는 것: 추가할 자리 표시, 메뉴. */
    extra: @Composable BoxScope.() -> Unit = {},
    marked: Boolean = false,
) {
    val c = Cv.colors
    val b = line.block
    val gutter = Cv.gutter
    val held = r.moving(b.id)
    val face by animateColorAsState(if (held) c.menu else if (selected) c.fill else c.fill.copy(alpha = 0f), tween(if (selected || held) CvMotion.IN else CvMotion.OUT), label = "고른 블록")
    val up = remember(b.id) { Animatable(if (rise && !r.list.isScrollInProgress) 1f else 0f) }
    val calm = Cv.reducedMotion
    if (rise) LaunchedEffect(b.id) { if (calm) up.snapTo(0f) else up.animateTo(0f, CvMotion.normal(0.001f)); onRisen() }
    val over = (line.gap.dp - TapY * 2).coerceAtLeast(0.dp)
    val shape = remember(over, gutter) { LiftShape(over + TapY - FillY, gutter) }
    Box(
        Modifier.zIndex(if (held || marked) 1f else if (selected) -1f else 0f).then(reorderItem(r, b.id, shape))
            .page().padding(top = over)
            .graphicsLayer { translationY = up.value * 28.dp.toPx(); alpha = 1f - up.value },
    ) {
        Box(
            Modifier.fillMaxWidth().bleed(FillX)
                .drawBehind {
                    if (face.alpha == 0f) return@drawBehind
                    val y = (FillY - TapY).toPx()
                    drawRoundRect(face, Offset(0f, -y), Size(size.width, size.height + y * 2), CornerRadius(16.dp.toPx()))
                }
                .semantics { stateDescription = if (b.type == BlockType.Dialogue) "${speaker.name}의 대사" else b.type.label() }
                .then(if (!acts.edit) Modifier else Modifier.tap(RowShape, { acts.menu(b.id) }, label = "블록 메뉴").reorderHandle(r, b.id, hold = true, onHold = { acts.menu(b.id) }, onStep = { acts.step(b.id, it) }))
                .padding(horizontal = FillX, vertical = TapY),
        ) {
            when (b.type) {
                BlockType.Dialogue -> Dialogue(line, speaker, links, light, if (acts.edit) ({ acts.face(b.id) }) else null)
                BlockType.Direction -> BlockText(
                    b.text, links, Cv.type.direction, c.sub,
                    Modifier.fillMaxWidth()
                        .drawBehind { drawRoundRect(c.edge, Offset(17.dp.toPx(), 0f), Size(2.dp.toPx(), size.height), CornerRadius(1.dp.toPx())) }
                        .padding(start = 48.dp).landingLight(light, RoundedCornerShape(12.dp), pad = DpSize(12.dp, 6.dp)),
                )
                BlockType.Scene -> BlockText(
                    b.text, links, Cv.type.scene, c.on,
                    Modifier.fillMaxWidth().lineAbove(c.on).padding(top = 12.dp).landingLight(light, RoundedCornerShape(12.dp), pad = DpSize(12.dp, 6.dp)),
                )
            }
        }
        extra()
    }
}

@Composable
private fun Dialogue(line: Line, who: Speaker, links: Links, light: Int, onFace: (() -> Unit)?) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    val b = line.block
    if (line.head) Box(if (onFace == null) Modifier else Modifier.tap(CircleShape, onFace, label = "화자 변경").semantics { contentDescription = "화자 ${who.name}" }) {
        SpeakerFace(who)
    } else Spacer(Modifier.width(36.dp))
    Column(Modifier.weight(1f)) {
        if (line.head) {
            Text(who.name, Modifier.clearAndSetSemantics {}, style = Cv.type.caption.copy(fontWeight = FontWeight.SemiBold), color = who.tone.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
        }
        BlockText(b.text, links, Cv.type.body, Cv.colors.on, Modifier.landingLight(light, Bubble).background(who.tone.container, Bubble).padding(horizontal = 16.dp, vertical = 8.dp))
    }
}

/** 추가할 자리 · 옮길 자리의 표시. 두 블록 사이의 틈에 얹혀 이웃을 밀지 않는다. [shift] = 블록의 끝에서 틈의 가운데까지. */
@Composable
internal fun BoxScope.Slot(text: String, top: Boolean, shift: Dp, onClick: (() -> Unit)? = null) {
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
