package app.civilight.pro.feature.scenario.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvField
import app.civilight.pro.core.designsystem.CvModes
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.RoundAction
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.ui.fromHand
import app.civilight.pro.core.ui.isHeld
import app.civilight.pro.core.ui.isUndo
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
    /** 빈 입력란에서의 Ctrl + Z: 되돌렸으면 true. 쓰던 글이 있으면 그 글의 되돌리기가 먼저다. */
    val undo: () -> Boolean,
)

/** 입력란에 커서가 있을 때의 키. 막대의 버튼에 초점이 있으면 Enter는 그 버튼의 것이다. */
private fun fieldKeys(e: KeyEvent, pen: ComposerState, acts: ComposerActs): Boolean {
    val once = e.type == KeyEventType.KeyDown && !e.isHeld()
    return when {
        // 메모와 같이 Enter로 보내고 Shift + Enter로 줄을 바꾼다. 화면 자판의 줄바꿈은 그대로.
        (e.key == Key.Enter || e.key == Key.NumPadEnter) && (e.isCtrlPressed || e.isMetaPressed || !e.isShiftPressed && e.fromHand()) -> { if (once) acts.send(); true }
        e.isUndo && pen.untouched -> { if (once) acts.undo(); true }
        e.isUndo && pen.input.text.isEmpty() && pen.editing == null -> { if (once) acts.undo(); true }
        else -> false
    }
}

/**
 * 입력 막대. 첫 줄은 모드와 옆 얼굴, 둘째 줄은 입력란과 보내기 — 모드가 바뀌어도 입력란의 자리와 크기는 같고 오른쪽 위 한 칸만 바뀐다.
 * 낮은 창에서는 같은 네 조각을 한 줄로 놓는다(입력란은 하나뿐이라 접고 펴도 키보드와 글이 이어진다).
 */
@Composable
internal fun Composer(pen: ComposerState, voices: List<String>, alive: Set<String>, cast: Cast, look: LinkLook, focus: FocusRequester, acts: ComposerActs, onFocus: (Boolean) -> Unit = {}, more: @Composable () -> Unit = {}) {
    val short = Cv.frame.short
    val editing = pen.editing != null
    val lineHeight = Cv.type.input.lineHeight
    val row = remember(voices, pen.speaker, alive) { rowOf(pen.seated, voices, pen.speaker, alive::contains) }
    SideEffect { pen.seated = row }
    val scope = rememberCoroutineScope()
    val slide = remember { FaceSlide(scope) }
    val seats = if (short) windowOf(row.size, SHORT_SLOTS).cells else 0
    Layout(
        modifier = Modifier.fillMaxWidth().paperBottom().page().onPreviewKeyEvent { e ->
            when {
                e.key == Key.Escape && pen.editing != null -> { if (e.type == KeyEventType.KeyDown) acts.cancel(); true }
                else -> false
            }
        },
        content = {
            if (editing) Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Ic.Pen, null, Modifier.size(18.dp), tint = Cv.colors.sub)
                Text("편집 중", style = Cv.type.strong, color = Cv.colors.on, maxLines = 1)
                QuietButton("취소", acts.cancel, description = "편집 취소")
            } else Box(Modifier.bleed(10.dp, 0.dp).horizontalScroll(rememberScrollState())) {
                Box(Modifier.padding(start = 10.dp)) { CvModes(Modes.map { it.label() }, Modes.indexOf(pen.mode), { pen.turn(Modes[it]) }) }
            }
            // 고치는 동안에는 옆 얼굴 대신 더 보기가 앉는다. 화자는 그 안에서 바꾼다.
            if (editing) Box { more() } else when (pen.mode) {
                BlockType.Dialogue -> Faces(row, pen.speaker, slide, cast, acts, end = if (short) 0.dp else 6.dp)
                BlockType.Direction -> Box(Modifier.bleed(0.dp, if (short) 0.dp else 13.dp)) { IconBtn(Ic.Clip, "페이지 링크 추가", acts.link, tint = Cv.colors.sub) }
                BlockType.Scene -> Spacer(Modifier.height(48.dp))
            }
            val name = if (pen.mode == BlockType.Dialogue) pen.speaker?.let { "${cast.name(it)}의 대사" } ?: "대사" else pen.mode.label()
            CvField(pen.input, pen::onInput, name, Modifier.focusRequester(focus).onFocusChanged { onFocus(it.hasFocus) }.onPreviewKeyEvent { fieldKeys(it, pen, acts) }, maxLines = if (short) 2 else 5, transform = look)
            RoundAction(if (editing) Ic.Check else Ic.Send, if (editing) "편집 완료" else "보내기", acts.send, enabled = pen.input.text.isNotBlank())
        },
    ) { (head, side, field, send), c ->
        val gap = 8.dp.roundToPx()
        // 높이는 묶지 않는다: 키보드가 오르내리는 동안 매 장면 바뀌어, 얼굴 줄을 다시 짜게 한다.
        val free = Constraints(maxWidth = c.maxWidth)
        val s = send.measure(free)
        // 글자가 커서 한 줄짜리 입력란이 버튼보다 높으면, 버튼은 마지막 줄의 가운데에.
        val drop = ((lineHeight.roundToPx() + 20.dp.roundToPx() - s.height) / 2).coerceAtLeast(0)
        if (short) {
            val f2 = side.measure(free.copy(maxWidth = (SHORT_SLOTS * 48).dp.roundToPx()))
            val h = head.measure(free.copy(maxWidth = ((c.maxWidth - f2.width - gap) / 2).coerceAtLeast(0)))
            // 모드가 바뀌어도 입력란이 밀리지 않게, 옆 얼굴의 자리는 늘 비워 둔다.
            val seat = maxOf(f2.width, (seats * 48).dp.roundToPx())
            val f = field.measure(Constraints.fixedWidth((c.maxWidth - h.width - seat - s.width - gap * 3).coerceAtLeast(0)))
            val pad = 8.dp.roundToPx()
            val tall = maxOf(h.height, f2.height, f.height, s.height)
            layout(c.maxWidth, tall + pad * 2) {
                h.place(0, pad + (tall - h.height) / 2)
                f2.place(h.width + gap, pad + (tall - f2.height) / 2)
                f.place(h.width + seat + gap * 2, pad + (tall - f.height) / 2)
                s.place(c.maxWidth - s.width, pad + (tall - f.height) / 2 + f.height - s.height - drop)
            }
        } else {
            // 얼굴 줄은 모드 셋이 남긴 폭만큼. 글자가 아주 커도 얼굴 하나와 나머지 수의 자리는 남긴다. 마지막 모드의 누르는 여백 10은 겹쳐도 된다.
            val h = head.measure(free.copy(maxWidth = (c.maxWidth - 96.dp.roundToPx() - gap).coerceAtLeast(0)))
            val f2 = side.measure(free.copy(maxWidth = (c.maxWidth - h.width + 10.dp.roundToPx()).coerceIn(0, c.maxWidth)))
            val f = field.measure(Constraints.fixedWidth((c.maxWidth - s.width - gap).coerceAtLeast(0)))
            val top = 4.dp.roundToPx()
            val row = maxOf(h.height, f2.height)
            val low = maxOf(f.height, s.height)
            layout(c.maxWidth, top + row + low + 16.dp.roundToPx()) {
                h.place(0, top + (row - h.height) / 2)
                f2.place(c.maxWidth - f2.width, top + (row - f2.height) / 2)
                f.place(0, top + row + low - f.height)
                s.place(c.maxWidth - s.width, top + row + low - s.height - drop)
            }
        }
    }
}

/** 낮은 창의 얼굴 줄 칸 수: 얼굴 셋과 「+N」. */
private const val SHORT_SLOTS = 4

/** 끌지 않고 옮기기: 위로 · 아래로 자리를 고르고 「여기로 옮기기」. 입력 막대가 있던 자리에 같은 높이로. */
@Composable
internal fun MoveBar(up: Boolean, down: Boolean, ready: Boolean, onStep: (Int) -> Unit, onCancel: () -> Unit, onMove: () -> Unit) = Row(
    Modifier.fillMaxWidth().paperBottom().page().heightIn(min = if (Cv.frame.short) BarHeightShort else BarHeight),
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

/** 입력 막대가 있던 자리: 읽기 전용이면 [content](띠), 웹에서 편집 중이면 비워 둔다(껍데기의 막대가 앉는다). */
@Composable
internal fun BarRoom(content: @Composable () -> Unit = {}) = Box(
    Modifier.fillMaxWidth().paperBottom().page().heightIn(min = if (Cv.frame.short) BarHeightShort else BarHeight), contentAlignment = Alignment.Center,
) { content() }

@Composable
internal fun rememberLinkLook(links: Links): LinkLook {
    val c = Cv.colors.link
    return remember(links, c) { LinkLook(links::title, c) }
}
