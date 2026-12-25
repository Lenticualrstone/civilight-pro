package app.civilight.pro.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvField
import app.civilight.pro.core.designsystem.CvModes
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.model.ColorPickerMode
import app.civilight.pro.core.model.ColorValues
import app.civilight.pro.core.model.ColorValues.Hsv
import kotlinx.coroutines.flow.drop
import kotlin.math.roundToInt

/** 색 칸의 묶음 하나(쓰는 곳이 채움). [names]는 읽어 주기에 쓰는 이름(없으면 색 값). */
data class ColorChipGroup(val label: String, val colors: List<Long>, val names: List<String> = emptyList())

object ColorPickerDefaults {
    /** 기본 색 열. 채도를 누른 값이라 어느 테마에서도 튀지 않는다. */
    val BaseSwatches: List<Long> = listOf(
        0xFF202020L, 0xFF6B6B6BL, 0xFFF4F1EAL, 0xFF7A2E3AL, 0xFFB5523BL,
        0xFFD99A3DL, 0xFF6E7B3AL, 0xFF2F6B5EL, 0xFF2E4A7AL, 0xFF5B4A8CL,
    )
    val BaseSwatchNames: List<String> = listOf("먹", "회", "상아", "팥", "녹", "호박", "올리브", "청록", "남", "보라")

    /** 새 색상 블록의 처음 색. */
    const val FirstColor: Long = 0xFF202020L
}

/**
 * 색 고르기의 상태. 색상 · 채도 · 밝기를 따로 들고 있어 회색이 되어도 색상 막대의 자리가 튀지 않는다.
 * [minValue] = 밝기의 아래 한도(0–1). 어느 길로 골라도 그 아래로 내려가지 않는다.
 */
@Stable
class ColorPickerState(initial: Long, val minValue: Float = 0f) {
    /** 연 때의 색. */
    val initial: Long = ColorValues.clampValue(initial, minValue)

    var hsv: Hsv by mutableStateOf(ColorValues.toHsv(this.initial))
        private set

    /** 지금 색(ARGB). */
    val color: Long get() = hsv.toArgb()

    /** 색을 통째로. 회색이면 색상은 지금 값을 그대로 둔다. */
    fun setColor(argb: Long) {
        val h = ColorValues.toHsv(ColorValues.opaque(argb))
        hsv = Hsv(if (h.saturation == 0f || h.value == 0f) hsv.hue else h.hue, h.saturation, h.value).withMinValue(minValue)
    }

    fun setHue(hue: Float) { hsv = hsv.copy(hue = hue.coerceIn(0f, 360f)) }
    fun setSaturation(s: Float) { hsv = hsv.copy(saturation = s.coerceIn(0f, 1f)) }
    fun setValue(v: Float) { hsv = hsv.copy(value = v.coerceIn(minValue, 1f)) }
    fun reset() { hsv = ColorValues.toHsv(initial) }
}

@Composable
fun rememberColorPickerState(initial: Long, minValue: Float = 0f): ColorPickerState = remember(initial, minValue) { ColorPickerState(initial, minValue) }

/** 색이 바뀔 때마다 알린다. 연 때의 색은 알리지 않는다(열기만 해도 고친 것으로 보이지 않게). */
@Composable
private fun Report(state: ColorPickerState, onChange: (Long) -> Unit) {
    val change by rememberUpdatedState(onChange)
    LaunchedEffect(state) { snapshotFlow { state.color }.drop(1).collect { change(it) } }
}

/**
 * 시트 없이 쓰는 색 고르기(쓰는 곳의 시트 안에 그대로 넣을 때).
 *
 * @param mode 직접 고르는 방식. 앱 전체가 하나로 기억하려면 [ColorPickerSheet]처럼 설정 값을 넘긴다.
 * @param onChange 움직일 때마다(미리보기). 취소하면 쓰는 곳이 [ColorPickerState.initial]로 되돌린다.
 * @param onRevert null이면 연 때의 색으로. 있으면 쓰는 곳이 정한다(「자동으로」).
 * @param onPhoto null이면 「사진」 버튼이 없다. 쓰는 곳이 사진을 고르고 [EyedropperScreen]을 띄운 뒤 [ColorPickerState.setColor].
 */
@Composable
fun ColorPicker(
    state: ColorPickerState,
    mode: ColorPickerMode,
    onModeChange: (ColorPickerMode) -> Unit,
    onCancel: () -> Unit,
    onDone: (Long) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "색 고르기",
    revertLabel: String = "처음 색으로",
    onRevert: (() -> Unit)? = null,
    chipGroups: List<ColorChipGroup> = emptyList(),
    showBaseSwatches: Boolean = true,
    onPhoto: (() -> Unit)? = null,
    onChange: (Long) -> Unit = {},
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Report(state, onChange)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = Cv.type.heading, color = Cv.colors.on)
        QuietButton(revertLabel, { onRevert?.invoke() ?: state.reset() }, edge = EdgeAlign.End)
    }
    PickerBody(state, mode, onModeChange, chipGroups, showBaseSwatches, onPhoto)
    PickerEnd(onCancel) { onDone(state.color) }
}

/** 색 고르기 시트. 직접 고르는 방식(막대 · 판)은 기기에 하나로 기억한다. 그만두면 [onChange]로 처음 색을 한 번 알리고 [onCancel]. */
@Composable
fun ColorPickerSheet(
    state: ColorPickerState,
    onCancel: () -> Unit,
    onDone: (Long) -> Unit,
    title: String = "색 고르기",
    revertLabel: String = "처음 색으로",
    onRevert: (() -> Unit)? = null,
    chipGroups: List<ColorChipGroup> = emptyList(),
    showBaseSwatches: Boolean = true,
    onPhoto: (() -> Unit)? = null,
    onChange: (Long) -> Unit = {},
    open: Boolean = true,
) {
    val app = LocalAppContainer.current
    val settings by app.settings.settings.collectAsState()
    val cancel = { if (state.color != state.initial) onChange(state.initial); onCancel() }
    Report(state, onChange)
    CvSheet(
        open, cancel, title, dialogWidth = 475.dp,
        actions = { QuietButton(revertLabel, { onRevert?.invoke() ?: state.reset() }, Modifier.slim(40.dp), edge = if (Cv.frame.wide) EdgeAlign.None else EdgeAlign.End) },
        footer = { PickerEnd(cancel) { onDone(state.color) } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { PickerBody(state, settings.colorPickerMode, app.settings::setColorPickerMode, chipGroups, showBaseSwatches, onPhoto) }
    }
}

@Composable
private fun PickerEnd(onCancel: () -> Unit, onDone: () -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    SecondaryButton("취소", onCancel, Modifier.weight(1f))
    PrimaryButton("완료", onDone, Modifier.weight(1f))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickerBody(state: ColorPickerState, mode: ColorPickerMode, onMode: (ColorPickerMode) -> Unit, groups: List<ColorChipGroup>, base: Boolean, onPhoto: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ColorSwatchChip(state.color, 48.dp, 16.dp)
        HexField(state, Modifier.weight(1f))
        if (onPhoto != null) SecondaryButton("사진", onPhoto, icon = Ic.Image)
    }
    val shown = groups.filter { it.colors.isNotEmpty() }
    for (g in shown) Group(g.label) {
        FlowRow(Modifier.bleed(6.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            g.colors.forEachIndexed { i, c -> SelectableColorChip(c, c == state.color, g.names.getOrNull(i) ?: ColorValues.toHex(c)) { state.setColor(c) } }
        }
    }
    if (base) Group("기본 색") {
        ColorChipGrid(ColorPickerDefaults.BaseSwatches, ColorPickerDefaults.BaseSwatchNames, state.color.takeIf { x -> shown.none { x in it.colors } }, state::setColor)
    }
    Column {
        CvModes(listOf("막대", "판"), if (mode == ColorPickerMode.Bars) 0 else 1, { onMode(if (it == 0) ColorPickerMode.Bars else ColorPickerMode.Board) })
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (mode == ColorPickerMode.Bars) HsvBars(state) else SvBoard(state)
            if (state.minValue > 0f) Text("밝기는 ${(state.minValue * 100).roundToInt()}%부터", style = Cv.type.caption, color = Cv.colors.sub)
        }
    }
}

@Composable
private fun Group(label: String, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(label, style = Cv.type.caption, color = Cv.colors.sub)
    content()
}

/** 색 값 칸. `#`은 없어도 되고 소문자 · 세 자리 · rgb(…)도 받는다. 잘못된 값이면 이유를 보이고 색은 그대로 둔다. */
@Composable
private fun HexField(state: ColorPickerState, modifier: Modifier = Modifier) {
    var text by remember { mutableStateOf(ColorValues.toHex(state.color)) }
    var tried by remember { mutableStateOf(false) }
    // 이 칸이 마지막으로 넣은 색. 다른 길로 색이 바뀌면(적는 중이어도) 칸의 글을 맞춘다.
    var pushed by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(state) { snapshotFlow { state.color }.collect { if (it != pushed) { text = ColorValues.toHex(it); tried = false; pushed = null } } }
    val wrong = ColorValues.parse(text) == null && text.isNotBlank() && (tried || text.removePrefix("#").length >= 6)
    CvField(
        text, { t -> text = t.take(24); ColorValues.parse(t)?.let { state.setColor(it); pushed = state.color } }, "색 값", modifier, placeholder = "#202020",
        error = if (wrong) "0–9와 A–F 여섯 자리" else null,
        options = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
        actions = KeyboardActions(onDone = { tried = true; if (ColorValues.parse(text) != null) text = ColorValues.toHex(state.color); defaultKeyboardAction(ImeAction.Done) }),
    )
}
