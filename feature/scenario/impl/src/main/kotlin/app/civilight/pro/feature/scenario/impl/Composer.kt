package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvField
import app.civilight.pro.core.designsystem.CvModes
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.CvSwap
import app.civilight.pro.core.designsystem.Face
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.RoundAction
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.designsystem.lineAbove
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.ui.paperBottom

/** 입력 막대의 높이(한 줄일 때). 옮기기 막대와 웹 연결 막대도 같은 자리에 같은 높이로 앉는다. */
internal val BarHeight = 116.dp
internal val BarHeightShort = 64.dp

private val Modes = listOf(BlockType.Dialogue, BlockType.Direction, BlockType.Scene)

internal class ComposerActs(
    val send: () -> Unit,
    val cancel: () -> Unit,
    val speak: (String) -> Unit,
    val voices: () -> Unit,
    val link: () -> Unit,
)

/**
 * 입력 막대. 첫 줄은 모드와 옆 얼굴, 둘째 줄은 입력란과 보내기 — 모드가 바뀌어도 입력란의 자리와 크기는 같고 오른쪽 위 한 칸만 바뀐다.
 * 낮은 창에서는 같은 네 조각을 한 줄로 놓는다(입력란은 하나뿐이라 접고 펴도 키보드와 글이 이어진다).
 */
@Composable
internal fun Composer(pen: ComposerState, strip: Strip, cast: Cast, look: LinkLook, focus: FocusRequester, acts: ComposerActs) {
    val short = Cv.frame.short
    val editing = pen.editing != null
    Layout(
        modifier = Modifier.fillMaxWidth().lineAbove(Cv.colors.line).paperBottom().page().onPreviewKeyEvent { e ->
            when {
                (e.key == Key.Enter || e.key == Key.NumPadEnter) && (e.isCtrlPressed || e.isMetaPressed) -> { if (e.type == KeyEventType.KeyDown) acts.send(); true }
                e.key == Key.Escape && pen.editing != null -> { if (e.type == KeyEventType.KeyDown) acts.cancel(); true }
                else -> false
            }
        },
        content = {
            CvSwap(editing, align = Alignment.CenterStart) { e ->
                if (e) Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Ic.Pen, null, Modifier.size(18.dp), tint = Cv.colors.sub)
                    Text("편집 중", style = Cv.type.strong, color = Cv.colors.on, maxLines = 1)
                    QuietButton("취소", acts.cancel, description = "편집 취소")
                } else Box(Modifier.bleed(10.dp, 0.dp).horizontalScroll(rememberScrollState())) {
                    Box(Modifier.offset(x = 10.dp)) { CvModes(Modes.map { it.label() }, Modes.indexOf(pen.mode), { pen.turn(Modes[it]) }) }
                }
            }
            CvSwap(pen.mode, align = Alignment.CenterEnd) { m ->
                when (m) {
                    BlockType.Dialogue -> Faces(strip, pen.speaker, cast, acts)
                    BlockType.Direction -> Box(Modifier.bleed(0.dp, 13.dp)) { IconBtn(Ic.Clip, "페이지 링크 추가", acts.link, tint = Cv.colors.sub) }
                    BlockType.Scene -> Spacer(Modifier.height(48.dp))
                }
            }
            val name = if (pen.mode == BlockType.Dialogue) pen.speaker?.let { "${cast.name(it)}의 대사" } ?: "대사" else pen.mode.label()
            CvField(pen.input, pen::onInput, name, Modifier.focusRequester(focus), maxLines = if (short) 2 else 5, transform = look)
            RoundAction(if (editing) Ic.Check else Ic.Send, if (editing) "편집 완료" else "보내기", acts.send, enabled = editing || pen.input.text.isNotBlank())
        },
    ) { (head, side, field, send), c ->
        val gap = 8.dp.roundToPx()
        val free = c.copy(minWidth = 0, minHeight = 0)
        val s = send.measure(free)
        val f2 = side.measure(free)
        val room = (c.maxWidth - f2.width - gap).coerceAtLeast(0)
        if (short) {
            val h = head.measure(free.copy(maxWidth = (room / 2).coerceAtLeast(0)))
            val f = field.measure(Constraints.fixedWidth((c.maxWidth - h.width - f2.width - s.width - gap * 3).coerceAtLeast(0)))
            val pad = 8.dp.roundToPx()
            val tall = maxOf(h.height, f2.height, f.height, s.height)
            layout(c.maxWidth, tall + pad * 2) {
                h.place(0, pad + (tall - h.height) / 2)
                f2.place(h.width + gap, pad + (tall - f2.height) / 2)
                f.place(h.width + f2.width + gap * 2, pad + (tall - f.height) / 2)
                s.place(c.maxWidth - s.width, pad + tall - s.height)
            }
        } else {
            val h = head.measure(free.copy(maxWidth = room))
            val f = field.measure(Constraints.fixedWidth((c.maxWidth - s.width - gap).coerceAtLeast(0)))
            val top = 4.dp.roundToPx()
            val row = maxOf(h.height, f2.height)
            val low = maxOf(f.height, s.height)
            layout(c.maxWidth, top + row + low + 16.dp.roundToPx()) {
                h.place(0, top + (row - h.height) / 2)
                f2.place(c.maxWidth - f2.width, top + (row - f2.height) / 2)
                f.place(0, top + row + low - f.height)
                s.place(c.maxWidth - s.width, top + row + low - s.height)
            }
        }
    }
}

/** 옆 얼굴: 누르면 그 사람이 화자, 지금 화자를 누르면 전체 목록. 얼굴은 제자리에 있고 테두리만 옮겨 간다. */
@Composable
private fun Faces(strip: Strip, now: String?, cast: Cast, acts: ComposerActs) {
    val c = Cv.colors
    val at = strip.shown.indexOf(now)
    val x by animateFloatAsState(at.coerceAtLeast(0).toFloat(), CvMotion.normal<Float>().orSnap(), label = "화자 테두리")
    // 그림 36을 누르는 자리 48 안에 두고, 마지막 얼굴의 끝을 칸의 끝에 맞춘다.
    Row(
        Modifier.bleed(0.dp, 6.dp).selectableGroup().drawBehind {
            if (at >= 0) drawCircle(c.accent, 21.dp.toPx(), Offset((x * 48 + 24).dp.toPx(), size.height / 2), style = Stroke(2.dp.toPx()))
        },
    ) {
        for (id in strip.shown) {
            val s = cast.of(id)
            Box(
                Modifier.size(48.dp).tap(CircleShape, { if (id == now) acts.voices() else acts.speak(id) }, role = Role.RadioButton, label = if (id == now) "화자 목록" else "화자 전환")
                    .semantics { contentDescription = s.name; selected = id == now },
                contentAlignment = Alignment.Center,
            ) { SpeakerFace(s) }
        }
        if (strip.rest > 0 || strip.shown.isEmpty()) Box(
            Modifier.size(48.dp).tap(CircleShape, acts.voices).semantics { contentDescription = if (strip.rest > 0) "화자 ${strip.rest}명 더" else "화자 선택"; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            if (strip.rest > 0) Box(Modifier.size(36.dp).background(c.fill, CircleShape), contentAlignment = Alignment.Center) {
                Text("+${strip.rest}", Modifier.clearAndSetSemantics {}, style = Cv.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.on, maxLines = 1)
            } else Face("", c.plain)
        }
    }
}

/** 끌지 않고 옮기기: 위로 · 아래로 자리를 고르고 「여기로 옮기기」. 입력 막대가 있던 자리에 같은 높이로. */
@Composable
internal fun MoveBar(up: Boolean, down: Boolean, ready: Boolean, onStep: (Int) -> Unit, onCancel: () -> Unit, onMove: () -> Unit) = Row(
    Modifier.fillMaxWidth().lineAbove(Cv.colors.line).paperBottom().page().heightIn(min = if (Cv.frame.short) BarHeightShort else BarHeight),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    StepButton(true, up) { onStep(-1) }
    StepButton(false, down) { onStep(1) }
    Spacer(Modifier.weight(1f))
    SecondaryButton("취소", onCancel)
    PrimaryButton("여기로 옮기기", onMove, enabled = ready)
}

@Composable
private fun StepButton(up: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = Cv.colors
    Box(
        Modifier.size(48.dp).background(c.fill, CircleShape).tap(CircleShape, onClick, enabled).semantics { contentDescription = if (up) "위로" else "아래로" },
        contentAlignment = Alignment.Center,
    ) { Icon(if (up) Ic.Up else Ic.Down, null, Modifier.size(22.dp), tint = c.on.copy(alpha = if (enabled) 1f else 0.38f)) }
}

/** 입력 막대를 감춘 동안 비워 두는 자리(웹에서 편집 중: 껍데기의 막대가 앉는다). */
@Composable
internal fun BarRoom() = Spacer(Modifier.fillMaxWidth().paperBottom().height(if (Cv.frame.short) BarHeightShort else BarHeight))

@Composable
internal fun rememberLinkLook(links: Links): LinkLook {
    val c = Cv.colors.link
    return remember(links, c) { LinkLook(links::title, c) }
}
