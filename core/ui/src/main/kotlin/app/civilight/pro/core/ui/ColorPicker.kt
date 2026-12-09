package app.civilight.pro.core.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.flow.drop
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvSegmented
import app.civilight.pro.core.model.ColorPickerMode
import app.civilight.pro.core.model.ColorValues
import app.civilight.pro.core.model.ColorValues.Hsv
import kotlin.math.roundToInt

/*
 * 색 고르기 공용 부품(시안 19 4부 · 탐정 시안 8판 「색 고르기 부품」). 위키 「색상 시안지」 · 모래시계 색 · 조사 노트 메모가 같은 것을 쓴다.
 * 참고안: research/wiki-color-swatch.md 3 · 4절(Craft CMS 색 칸 = 칩 + 헥스 + 팔레트, GoDaddy compose-color-picker = HSV 판 · 막대,
 * Android 접근성 48dp · 조절 막대, WCAG 1.4.11 비텍스트 대비 → 칩 테 · 고른 칩은 색이 아닌 고리 + 체크).
 *
 * 위에서부터: 제목 + 되돌리기 · 지금 칩 · 처음 칩 + 헥스 칸 + 「사진」 · 칩 줄(쓰는 곳이 채움) · 기본 견본 10 · 「막대 | 판」 · 직접 고르기 · 취소 / 완료.
 * 테마 밖 색을 만들 수 있다(규칙 예외 — 사용자 결정). 투명도 · 색 조화 추천 · 이름 자동 짓기는 넣지 않는다.
 */

/** 칩 줄 하나(쓰는 곳이 채움). 예: 시안지 = 「이 문서의 색」, 모래시계 = 사진에서 뽑은 색. [names]는 화면 읽기 이름(없으면 헥스). */
data class ColorChipGroup(val label: String, val colors: List<Long>, val names: List<String> = emptyList())

object ColorPickerDefaults {
    /** 기본 견본 10(먹 · 회 · 상아 · 팥 · 녹 · 호박 · 올리브 · 청록 · 남 · 보라 — 채도를 누른 값, 시안 19 `BASE`). */
    val BaseSwatches: List<Long> = listOf(
        0xFF202020L, 0xFF6B6B6BL, 0xFFF4F1EAL, 0xFF7A2E3AL, 0xFFB5523BL,
        0xFFD99A3DL, 0xFF6E7B3AL, 0xFF2F6B5EL, 0xFF2E4A7AL, 0xFF5B4A8CL,
    )
    val BaseSwatchNames: List<String> = listOf("먹", "회", "상아", "팥", "녹", "호박", "올리브", "청록", "남", "보라")

    /** 새 시안지의 처음 색 = 먹(기본 견본 첫 칸). */
    const val FirstColor: Long = 0xFF202020L
}

/**
 * 색 고르기 상태. 색상 · 채도 · 밝기를 따로 들고 있어 회색이 되어도 색상 막대 자리가 튀지 않는다.
 * [minValue] = 밝기 아래 한도(0–1). 모든 입구(막대 · 판 · 헥스 · 칩 · 스포이트)에서 이 아래로 내려가지 않는다 — 모래시계 색은 0.35.
 */
@Stable
class ColorPickerState(initial: Long, val minValue: Float = 0f) {
    /** 시트를 연 때의 색(「처음」 칩 · 「처음 색으로」 · 취소). */
    val initial: Long = ColorValues.clampValue(initial, minValue)

    var hsv: Hsv by mutableStateOf(ColorValues.toHsv(this.initial))
        private set

    /** 지금 색(ARGB). */
    val color: Long get() = hsv.toArgb()

    /** 색을 통째로(헥스 · 칩 · 스포이트). 회색이면 색상은 지금 값을 그대로 둔다. */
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
fun rememberColorPickerState(initial: Long, minValue: Float = 0f): ColorPickerState =
    remember(initial, minValue) { ColorPickerState(initial, minValue) }

/**
 * 색 고르기 내용(시트 없이) — 쓰는 곳의 시트 안에 그대로 넣을 때(예: 모래시계 색 시트에서 칸을 누르면 같은 시트 안에서 열림).
 *
 * @param mode 직접 고르기 방식. 앱 전체 하나로 기억하려면 [ColorPickerSheet]처럼 설정 값을 넘긴다.
 * @param onChange 움직일 때마다(실시간 미리보기). 취소면 쓰는 곳이 [ColorPickerState.initial]로 되돌린다.
 * @param onRevert null이면 「처음 색으로」 = 시트를 연 때의 색. 값이 있으면 쓰는 곳이 정함(모래시계 「자동으로」 = 칸을 자동으로 돌리고 닫기).
 * @param onPhoto null이면 「사진」 단추를 숨긴다. 누르면 쓰는 곳이 사진을 고르고 [EyedropperScreen]을 띄운 뒤 [ColorPickerState.setColor].
 */
@OptIn(ExperimentalLayoutApi::class)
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
) {
    val copy = LocalAppCopy.current
    val latestOnChange by rememberUpdatedState(onChange)
    // 연 때의 색은 알리지 않는다(열기만 해도 문서가 바뀐 것으로 보이지 않게).
    LaunchedEffect(state) { snapshotFlow { state.color }.drop(1).collect { latestOnChange(it) } }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // ── 제목 + 되돌리기 ──
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp), modifier = Modifier.weight(1f))
            TextButton(onClick = { onRevert?.invoke() ?: state.reset() }, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(revertLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // ── 지금 · 처음 · 헥스 · 사진 ──
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabeledChip(state.color, 48.dp, 10.dp, "지금", "지금 색 ${ColorValues.toHex(state.color)}")
            LabeledChip(state.initial, 32.dp, 7.dp, "처음", "처음 색 ${ColorValues.toHex(state.initial)}", Modifier.padding(top = 8.dp))
            HexField(state, Modifier.weight(1f))
            if (onPhoto != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, Cv.colors.hairline, RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button, onClickLabel = "사진에서 고르기", onClick = onPhoto)
                            .semantics { contentDescription = "사진에서 고르기" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Colorize, contentDescription = null, modifier = Modifier.size(22.dp)) }
                    Text("사진", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // ── 칩 줄(쓰는 곳이 채움) + 기본 견본 ──
        val inGroups = chipGroups.any { g -> g.colors.any { it == state.color } }
        chipGroups.filter { it.colors.isNotEmpty() }.forEach { g ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SmallLabel(g.label)
                FlowRow(Modifier.offset(x = (-6).dp)) {
                    g.colors.forEachIndexed { i, c ->
                        SelectableColorChip(c, selected = c == state.color, name = g.names.getOrNull(i) ?: ColorValues.toHex(c)) { state.setColor(c) }
                    }
                }
            }
        }
        // 판 모드는 판이 커서 기본 견본을 접는다(쓰는 곳의 칩 줄은 남음).
        if (showBaseSwatches && mode == ColorPickerMode.Bars) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SmallLabel("기본 견본")
                ColorChipGrid(
                    colors = ColorPickerDefaults.BaseSwatches,
                    names = ColorPickerDefaults.BaseSwatchNames,
                    selected = state.color.takeIf { !inGroups },
                    onPick = state::setColor,
                )
            }
        }

        // ── 직접 고르기: 막대 | 판 ──
        Row(verticalAlignment = Alignment.CenterVertically) {
            SmallLabel("직접 고르기", Modifier.weight(1f))
            CvSegmented(
                listOf("막대", "판"),
                if (mode == ColorPickerMode.Bars) 0 else 1,
                { onModeChange(if (it == 0) ColorPickerMode.Bars else ColorPickerMode.Board) },
                Modifier.width(132.dp),
                itemHeight = 32.dp,
                label = "고르는 방식",
            )
        }
        if (mode == ColorPickerMode.Bars) HsvBars(state) else SvBoard(state)

        if (state.minValue > 0f) {
            Text(
                copy.say(
                    "늘 어두운 무대 위라 밝기는 ${(state.minValue * 100).roundToInt()}% 아래로 내려가지 않아요.",
                    "늘 어두운 무대 위라 밝기는 ${(state.minValue * 100).roundToInt()}% 아래로 내리지 않는다.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ── 취소 · 완료 ──
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("취소") }
            Button(onClick = { onDone(state.color) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("완료") }
        }
    }
}

/**
 * 색 고르기 시트. 커버(좁은 창) = 아래 시트, 펼친 화면 = 오른쪽 옆 시트(360dp).
 * 직접 고르기 방식(막대 | 판)은 기기 설정 `colorPickerMode` 하나로 기억한다.
 * 취소 · 바깥 누르기 · 뒤로 가기 = [onChange]로 처음 색을 한 번 알리고 [onCancel].
 */
@OptIn(ExperimentalMaterial3Api::class)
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
) {
    val app = LocalAppContainer.current
    val settings by app.settings.settings.collectAsState()
    val cancel = {
        if (state.color != state.initial) onChange(state.initial)
        onCancel()
    }
    val content: @Composable (Modifier) -> Unit = { m ->
        ColorPicker(
            state = state,
            mode = settings.colorPickerMode,
            onModeChange = app.settings::setColorPickerMode,
            onCancel = cancel,
            onDone = onDone,
            modifier = m,
            title = title,
            revertLabel = revertLabel,
            onRevert = onRevert,
            chipGroups = chipGroups,
            showBaseSwatches = showBaseSwatches,
            onPhoto = onPhoto,
            onChange = onChange,
        )
    }
    if (rememberWidthClass() == WidthClass.Compact) {
        ModalBottomSheet(
            onDismissRequest = cancel,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            content(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
            )
        }
    } else {
        Dialog(
            onDismissRequest = cancel,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            BackHandler { cancel() }
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(interactionSource = null, indication = null, onClick = cancel)
                    .windowInsetsPadding(WindowInsets.safeDrawing),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Surface(
                    modifier = Modifier
                        .width(360.dp)
                        .fillMaxHeight()
                        .clickable(interactionSource = null, indication = null) {}, // 안쪽 누르기는 닫지 않음
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                    shadowElevation = 6.dp,
                ) {
                    content(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 18.dp, vertical = 14.dp))
                }
            }
        }
    }
}

// ─────────────────────────── 칩 ───────────────────────────

/** 종이와 대비가 이 값보다 낮은 칩은 테를 짙게(시안 19 3절 — 이 시안의 기준, 1.4.11 통과 기준은 아님). */
private const val WEAK_EDGE = 1.5

/** 칩 안쪽 테 색: 종이와 비슷하면 짙은 회색(라이트 #707070 · 다크 #8A8A8A — 종이와 3:1 넘음), 아니면 옅은 테. */
@Composable
private fun chipEdge(argb: Long): Color {
    val surface = MaterialTheme.colorScheme.surface
    val dark = Cv.colors.dark
    val surfaceArgb = ColorValues.rgb((surface.red * 255).roundToInt(), (surface.green * 255).roundToInt(), (surface.blue * 255).roundToInt())
    return if (ColorValues.contrast(argb, surfaceArgb) < WEAK_EDGE) {
        if (dark) Color(0xFF8A8A8A) else Color(0xFF707070)
    } else {
        if (dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.14f)
    }
}

/**
 * 대표색 테 색(원고 프로필 테 · 입력란 화자 원 · 화자 목록, 시안 19 8부). 종이와 대비가 1.5 : 1 미만이면
 * 칩의 짙은 테와 같은 회색으로 물러난다(라이트 #707070 · 다크 #8A8A8A). 노드 점은 [ColorSwatchChip]이 같은 규칙을 쓴다.
 */
@Composable
fun accentRingColor(argb: Long): Color {
    val surface = MaterialTheme.colorScheme.surface
    val surfaceArgb = ColorValues.rgb((surface.red * 255).roundToInt(), (surface.green * 255).roundToInt(), (surface.blue * 255).roundToInt())
    return if (ColorValues.contrast(argb, surfaceArgb) < WEAK_EDGE) {
        if (Cv.colors.dark) Color(0xFF8A8A8A) else Color(0xFF707070)
    } else Color(ColorValues.opaque(argb).toInt())
}

/** 색 칩 하나(그림만). 정사각 둥근 모서리 · 안쪽 1dp 테. 시안지 블록 · 크게 보기에서도 쓴다. */
@Composable
fun ColorSwatchChip(argb: Long, size: Dp, corner: Dp = 8.dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(Color(argb.toInt()))
            .border(1.dp, chipEdge(argb), shape),
    )
}

@Composable
private fun LabeledChip(argb: Long, size: Dp, corner: Dp, label: String, description: String, modifier: Modifier = Modifier) {
    Column(
        modifier.clearAndSetSemantics { contentDescription = description; liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ColorSwatchChip(argb, size, corner)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * 고를 수 있는 동그란 칩(보이기 36dp · 누르는 자리 48dp). 고른 칩은 색이 아니라 모양으로 — 종이 틈 2dp + 먹 고리 2dp + 가운데 체크.
 * 체크 색은 칩이 어두우면 흰색, 밝으면 먹.
 */
@Composable
fun SelectableColorChip(argb: Long, selected: Boolean, name: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.surface
    val edge = chipEdge(argb)
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name; this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(44.dp)) {
            val r = 18.dp.toPx()
            if (selected) {
                drawCircle(ink, radius = r + 4.dp.toPx())
                drawCircle(paper, radius = r + 2.dp.toPx())
            }
            drawCircle(Color(argb.toInt()), radius = r)
            drawCircle(edge, radius = r - 0.5.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        }
        if (selected) {
            val light = ColorValues.luminance(argb) > 0.4
            Icon(Icons.Outlined.Check, contentDescription = null, tint = if (light) Color(0xFF111111) else Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

/** 칩 격자(한 줄 다섯 칸). 기본 견본 · 사진 색 줄에 쓴다. */
@Composable
fun ColorChipGrid(colors: List<Long>, names: List<String>, selected: Long?, onPick: (Long) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.offset(x = (-6).dp)) {
        colors.chunked(5).forEachIndexed { row, list ->
            Row(Modifier.fillMaxWidth().padding(end = 0.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                list.forEachIndexed { i, c ->
                    SelectableColorChip(c, selected = c == selected, name = names.getOrNull(row * 5 + i) ?: ColorValues.toHex(c)) { onPick(c) }
                }
                repeat(5 - list.size) { Spacer(Modifier.size(48.dp)) }
            }
        }
    }
}

@Composable
private fun SmallLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

// ─────────────────────────── 헥스 칸 ───────────────────────────

/** 늘 보이는 헥스 칸. 잘못된 값이면 빨간 테 + 안내, 앞 색은 그대로. `#`은 없어도 되고 소문자 · 세 자리 · rgb(…)도 받는다. */
@Composable
private fun HexField(state: ColorPickerState, modifier: Modifier = Modifier) {
    val copy = LocalAppCopy.current
    var text by remember { mutableStateOf(ColorValues.toHex(state.color)) }
    var focused by remember { mutableStateOf(false) }
    var tried by remember { mutableStateOf(false) }
    // 이 칸이 마지막으로 넣은 색. 막대 · 칩 · 스포이트로 다른 색이 되면(적는 중이어도) 칸 글자를 맞춘다.
    var pushed by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(state) {
        snapshotFlow { state.color }.collect { if (it != pushed) { text = ColorValues.toHex(it); tried = false; pushed = null } }
    }
    val parsed = ColorValues.parse(text)
    val error = parsed == null && text.isNotBlank() && (tried || text.removePrefix("#").length >= 6)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { t ->
                text = t.take(24)
                ColorValues.parse(text)?.let { state.setColor(it); pushed = state.color }
            },
            singleLine = true,
            isError = error,
            label = { Text("헥스") },
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 15.sp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { tried = true; if (parsed != null) text = ColorValues.toHex(state.color) }),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .onFocusChanged { f ->
                    if (focused && !f.isFocused) {
                        // 칸을 떠나면: 맞으면 정돈된 모양으로, 틀리면 안내를 남김(앞 색은 그대로).
                        if (ColorValues.parse(text) != null) text = ColorValues.toHex(state.color) else tried = text.isNotBlank()
                    }
                    focused = f.isFocused
                },
        )
        if (error) {
            Text(
                copy.say("0–9 · A–F 여섯 자리로 적어 주세요. 그 전까지는 앞 색 그대로예요.", "0–9 · A–F 여섯 자리로 적자. 그 전까지는 앞 색 그대로다."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

// ─────────────────────────── 막대 · 판 ───────────────────────────

private val HueStops = listOf(0f, 60f, 120f, 180f, 240f, 300f, 360f).map { Color(ColorValues.fromHsv(it, 1f, 1f).toInt()) }

/** 막대 셋: 색상 · 채도 · 밝기. */
@Composable
private fun HsvBars(state: ColorPickerState) {
    val h = state.hsv
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ColorBar(
            label = "색상", valueText = "${h.hue.roundToInt()}°", fraction = h.hue / 360f,
            brush = Brush.horizontalGradient(HueStops), thumb = Color(ColorValues.fromHsv(h.hue, 1f, 1f).toInt()),
            steps = 360, onChange = { state.setHue(it * 360f) },
        )
        ColorBar(
            label = "채도", valueText = "${(h.saturation * 100).roundToInt()}%", fraction = h.saturation,
            brush = Brush.horizontalGradient(listOf(Color(ColorValues.fromHsv(h.hue, 0f, h.value).toInt()), Color(ColorValues.fromHsv(h.hue, 1f, h.value).toInt()))),
            thumb = Color(state.color.toInt()), steps = 100, onChange = state::setSaturation,
        )
        ColorBar(
            label = "밝기", valueText = "${(h.value * 100).roundToInt()}%", fraction = h.value,
            brush = Brush.horizontalGradient(listOf(Color.Black, Color(ColorValues.fromHsv(h.hue, h.saturation, 1f).toInt()))),
            thumb = Color(state.color.toInt()), steps = 100, min = state.minValue, onChange = state::setValue,
        )
    }
}

/**
 * 조절 막대 하나. 누르거나 끌어서 고르고, 화면 읽기에서는 「조절 막대」로 값을 읽고 올리고 내린다(setProgress).
 * [min]보다 아래는 빗금(고를 수 없음).
 */
@Composable
private fun ColorBar(
    label: String,
    valueText: String,
    fraction: Float,
    brush: Brush,
    thumb: Color,
    steps: Int,
    onChange: (Float) -> Unit,
    min: Float = 0f,
) {
    val latest by rememberUpdatedState(onChange)
    val thumbD = 28.dp
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace))
        }
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = label
                    stateDescription = valueText
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f, steps = 0)
                    setProgress { v -> latest(v.coerceIn(min, 1f)); true }
                    customActions = listOf(
                        CustomAccessibilityAction("$label 올리기") { latest((fraction + 1f / 20f).coerceIn(min, 1f)); true },
                        CustomAccessibilityAction("$label 내리기") { latest((fraction - 1f / 20f).coerceIn(min, 1f)); true },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
            val thumbPx = with(LocalDensity.current) { thumbD.toPx() }
            fun at(x: Float) = ((x - thumbPx / 2) / (widthPx - thumbPx)).coerceIn(min, 1f)
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(min, widthPx) {
                        detectTapGestures { latest(at(it.x)) }
                    }
                    .pointerInput(min, widthPx) {
                        detectDragGestures(onDragStart = { latest(at(it.x)) }) { change, _ -> change.consume(); latest(at(change.position.x)) }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Canvas(Modifier.fillMaxWidth().height(thumbD)) {
                    val r = size.height / 2
                    drawRoundRect(brush, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
                    if (min > 0f) {
                        // 아래 한도 빗금
                        val limitX = thumbPx / 2 + (size.width - thumbPx) * min
                        clipRect(right = limitX) {
                            var x = -size.height
                            while (x < limitX) {
                                drawLine(Color(0x8C808080), Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 3.dp.toPx())
                                x += 7.dp.toPx()
                            }
                        }
                    }
                    drawRoundRect(Color.Black.copy(alpha = 0.12f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                }
                Thumb(thumb, thumbD, Modifier.offset { IntOffset(((widthPx - thumbPx) * fraction.coerceIn(0f, 1f)).roundToInt(), 0) })
            }
        }
    }
}

/** 손잡이: 흰 테 3dp + 옅은 먹 테 1dp. */
@Composable
private fun Thumb(color: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2
        drawCircle(Color.Black.copy(alpha = 0.35f), radius = r)
        drawCircle(Color.White, radius = r - 1.dp.toPx())
        drawCircle(color, radius = r - 4.dp.toPx())
    }
}

/** 판: 가로 채도 × 세로 밝기 + 아래 색상 막대. */
@Composable
private fun SvBoard(state: ColorPickerState) {
    val h = state.hsv
    val min = state.minValue
    val sText = "${(h.saturation * 100).roundToInt()}%"
    val vText = "${(h.value * 100).roundToInt()}%"
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(12.dp))
                .semantics(mergeDescendants = true) {
                    role = Role.Image
                    contentDescription = "채도 · 밝기 판"
                    stateDescription = "채도 $sText, 밝기 $vText"
                    customActions = listOf(
                        CustomAccessibilityAction("채도 올리기") { state.setSaturation(h.saturation + 0.05f); true },
                        CustomAccessibilityAction("채도 내리기") { state.setSaturation(h.saturation - 0.05f); true },
                        CustomAccessibilityAction("밝기 올리기") { state.setValue(h.value + 0.05f); true },
                        CustomAccessibilityAction("밝기 내리기") { state.setValue(h.value - 0.05f); true },
                    )
                },
        ) {
            val wPx = with(LocalDensity.current) { maxWidth.toPx() }
            val hPx = with(LocalDensity.current) { maxHeight.toPx() }
            fun pick(o: Offset) {
                state.setSaturation((o.x / wPx).coerceIn(0f, 1f))
                state.setValue((1f - o.y / hPx).coerceIn(0f, 1f))
            }
            val pure = Color(ColorValues.fromHsv(h.hue, 1f, 1f).toInt())
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(wPx, hPx) { detectTapGestures { pick(it) } }
                    .pointerInput(wPx, hPx) { detectDragGestures(onDragStart = { pick(it) }) { c, _ -> c.consume(); pick(c.position) } },
            ) {
                drawRect(Brush.horizontalGradient(listOf(Color.White, pure)))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                if (min > 0f) {
                    val top = size.height * (1f - min)
                    clipRect(top = top) {
                        var x = -size.height
                        while (x < size.width) {
                            drawLine(Color(0x8C808080), Offset(x, size.height), Offset(x + size.height, top), strokeWidth = 3.dp.toPx())
                            x += 7.dp.toPx()
                        }
                    }
                }
                val c = Offset(size.width * h.saturation, size.height * (1f - h.value))
                drawCircle(Color.Black.copy(alpha = 0.35f), radius = 13.dp.toPx(), center = c)
                drawCircle(Color.White, radius = 12.dp.toPx(), center = c)
                drawCircle(Color(state.color.toInt()), radius = 9.dp.toPx(), center = c)
            }
        }
        ColorBar(
            label = "색상", valueText = "${h.hue.roundToInt()}°", fraction = h.hue / 360f,
            brush = Brush.horizontalGradient(HueStops), thumb = pure(h.hue),
            steps = 360, onChange = { state.setHue(it * 360f) },
        )
    }
}

private fun pure(hue: Float) = Color(ColorValues.fromHsv(hue, 1f, 1f).toInt())
