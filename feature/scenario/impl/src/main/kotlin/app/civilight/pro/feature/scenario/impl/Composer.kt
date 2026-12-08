/*
 * 입력란(컴포저).
 * 입력란 아래쪽 여백 · 키보드 처리(navigationBarsPadding + imePadding)와 「보내기 버튼은 글이 있을 때만」 흐름은
 * Google Jetchat 샘플의 UserInput.kt를 참고해 각색했다.
 *   출처: https://github.com/android/compose-samples/tree/main/Jetchat
 *   라이선스: Apache License 2.0 (https://www.apache.org/licenses/LICENSE-2.0)
 * 바뀐 점: 엔터는 줄바꿈(보내기는 버튼으로만), 모드 3개(대사 · 지침 · 장면)와 모드별 왼쪽 버튼 · 입력란 모양.
 */
package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.VerticalAlignBottom
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.civilight.pro.core.designsystem.Avatar
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.Hairline
import app.civilight.pro.core.designsystem.ScriptText
import app.civilight.pro.core.model.BlockType

private val Modes = listOf(BlockType.Dialogue, BlockType.Direction, BlockType.Scene)
private val SlotButton = 48.dp
private val SlotGap = 8.dp

/**
 * 입력란. 위: 모드 막대(왼쪽에 짧게, 보내기 위는 비움). 아래: 왼쪽 버튼 · 입력란 · 보내기.
 * 왼쪽 버튼은 모드마다 다르다: 대사 = 화자 프로필, 지침 = 첨부(문서 연결), 장면 = 없음(입력란이 그 자리까지).
 */
@Composable
internal fun Composer(
    state: ComposerState,
    speakerName: String?,
    focusRequester: FocusRequester,
    maxContentWidth: Dp,
    ready: Boolean,
    onSend: () -> Unit,
    onSpeakerClick: () -> Unit,
    onAttachClick: () -> Unit,
    onCancelEdit: () -> Unit,
    onEndInsert: () -> Unit,
    insertLabel: String?,
    speakerMenu: @Composable () -> Unit,
) {
    val (bg, fg) = Cv.surfaceColors("composer")
    Surface(color = bg, contentColor = fg) {
        Column(Modifier.fillMaxWidth()) {
            Hairline()
            Column(
                Modifier
                    .navigationBarsPadding()
                    .imePadding()
                    .fillMaxWidth()
                    .wrapContentWidth()
                    .widthIn(max = maxContentWidth)
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when {
                    state.editing != null -> ContextBar(Icons.Outlined.Edit, "수정 중", "취소", onCancelEdit)
                    insertLabel != null -> ContextBar(Icons.Outlined.VerticalAlignBottom, insertLabel, "끝내기", onEndInsert)
                }
                ModeBar(state.mode) { state.setModeTo(it) }
                InputRow(state, speakerName, focusRequester, ready, onSend, onSpeakerClick, onAttachClick, speakerMenu)
            }
        }
    }
}

@Composable
private fun ContextBar(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, action: String, onAction: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        TextButton(onClick = onAction) { Text(action) }
    }
}

/** 모드 막대: 왼쪽에 짧게. 오른쪽(보내기 바로 위)은 비워 둔다. */
@Composable
private fun ModeBar(mode: BlockType, onSelect: (BlockType) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SingleChoiceSegmentedButtonRow(Modifier.width(216.dp)) {
            Modes.forEachIndexed { i, m ->
                SegmentedButton(
                    selected = mode == m,
                    onClick = { onSelect(m) },
                    shape = SegmentedButtonDefaults.itemShape(i, Modes.size),
                    icon = {},
                    label = { Text(m.label(), maxLines = 1) },
                )
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun InputRow(
    state: ComposerState,
    speakerName: String?,
    focusRequester: FocusRequester,
    ready: Boolean,
    onSend: () -> Unit,
    onSpeakerClick: () -> Unit,
    onAttachClick: () -> Unit,
    speakerMenu: @Composable () -> Unit,
) {
    val reduced = Cv.reducedMotion
    val cs = MaterialTheme.colorScheme
    val mode = state.mode
    val isScene = mode == BlockType.Scene

    // 장면에서는 마지막으로 쓴 왼쪽 버튼(프로필 · 첨부)을 가운데로 줄인다.
    val lastSide = remember { mutableStateOf(if (isScene) BlockType.Dialogue else mode) }
    LaunchedEffect(mode) { if (mode != BlockType.Scene) lastSide.value = mode }
    val sideMode = if (isScene) lastSide.value else mode

    // 「다 · 가운데로 작아짐」: 장면으로 들어갈 때 버튼이 먼저(0.2초) 작아지고 칸 너비가 0.06초 뒤(0.24초) 줄어든다.
    // 나올 때는 칸이 먼저 생기고 버튼이 0.06초 뒤 커진다.
    val slotFrac by animateFloatAsState(
        if (isScene) 0f else 1f,
        cvTween(reduced, EditorMotion.Size, delay = if (isScene) EditorMotion.Lag else 0),
        label = "slot",
    )
    val btnScale by animateFloatAsState(
        if (isScene) 0f else 1f,
        cvTween(reduced, EditorMotion.ButtonScale, delay = if (isScene) 0 else EditorMotion.Lag),
        label = "button",
    )

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Box(
            Modifier
                .zIndex(1f)
                .width((SlotButton + SlotGap) * slotFrac)
                .height(SlotButton),
        ) {
            if (btnScale > 0f) Box(
                Modifier
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .requiredSize(SlotButton)
                    .graphicsLayer {
                        scaleX = btnScale; scaleY = btnScale
                        // 끝 15%에서만 사라진다(시안 mvShrinkC).
                        alpha = (btnScale / 0.15f).coerceAtMost(1f)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Crossfade(sideMode, animationSpec = cvTween(reduced, EditorMotion.Swap), label = "side") { side ->
                    if (side == BlockType.Direction) AttachButton(onAttachClick)
                    else SpeakerButton(speakerName, state.speakerSwitches, onSpeakerClick)
                }
                speakerMenu()
            }
        }
        Field(state, speakerName, focusRequester, Modifier.weight(1f))
        Spacer(Modifier.width(SlotGap))
        FilledIconButton(
            onClick = onSend,
            enabled = ready && state.canSend,
            modifier = Modifier.size(SlotButton),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = cs.primary, contentColor = cs.onPrimary,
                disabledContainerColor = cs.surfaceContainer, disabledContentColor = cs.onSurfaceVariant,
            ),
        ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = if (state.editing != null) "고친 내용 저장" else "보내기") }
    }
}

/** 화자 프로필 버튼. 화자가 바뀌면 바이올렛 링이 한 번(0.9초) 퍼진다. 동작 줄이기면 없음. */
@Composable
private fun SpeakerButton(name: String?, switches: Int, onClick: () -> Unit) {
    val reduced = Cv.reducedMotion
    val ring = remember { Animatable(0f) }
    val primary = MaterialTheme.colorScheme.primary
    // 버튼이 새로 그려질 때(장면 → 대사 등)는 링을 띄우지 않는다. 실제로 화자가 바뀐 때만 한 번.
    val seen = remember { intArrayOf(switches) }
    LaunchedEffect(switches) {
        if (switches == seen[0]) return@LaunchedEffect
        seen[0] = switches
        if (reduced) return@LaunchedEffect
        ring.snapTo(0.001f)
        ring.animateTo(1f, tween(CvMotion.Moment, easing = StandardDecelerate))
        ring.snapTo(0f)
    }
    Box(
        Modifier
            .size(SlotButton)
            .drawBehind {
                val p = ring.value
                if (p > 0f) {
                    // 시안: box-shadow 0 → 10px 퍼지며 사라짐.
                    val w = 10.dp.toPx() * p
                    val r = 20.dp.toPx() + w / 2
                    drawCircle(primary.copy(alpha = 0.55f * (1f - p)), radius = r, style = Stroke(width = w.coerceAtLeast(1f)))
                }
            }
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "화자 바꾸기 (지금 ${name ?: NoName})" },
        contentAlignment = Alignment.Center,
    ) { Avatar(name ?: "", size = 40.dp) }
}

@Composable
private fun AttachButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(SlotButton)
            .padding(2.dp)
            .clip(CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "문서 연결" },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.AttachFile, null, Modifier.size(20.dp)) }
}

/** 입력란. 모양은 보낼 블록을 따른다: 대사 알약 · 지침 점선 둥근 상자 · 장면 각진 상자(먹 선). */
@Composable
private fun Field(state: ComposerState, speakerName: String?, focusRequester: FocusRequester, modifier: Modifier) {
    val reduced = Cv.reducedMotion
    val cs = MaterialTheme.colorScheme
    val mode = state.mode
    val radius by animateDpAsState(
        when (mode) {
            BlockType.Dialogue -> 24.dp
            BlockType.Direction -> Cv.shapes.blockNote
            BlockType.Scene -> Cv.shapes.blockScene
        },
        cvTween(reduced, EditorMotion.Size),
        label = "radius",
    )
    val style = when (mode) {
        BlockType.Dialogue -> ScriptText.dialogue
        BlockType.Direction -> ScriptText.direction.copy(fontSize = ScriptText.dialogue.fontSize, lineHeight = ScriptText.dialogue.lineHeight)
        BlockType.Scene -> ScriptText.scene
    }.copy(color = cs.onSurface)
    val placeholder = when (mode) {
        BlockType.Dialogue -> speakerName?.let { "${it}의 대사" } ?: "대사"
        BlockType.Direction -> "지침 (행동·연기 지시)"
        BlockType.Scene -> "장면 (때·곳)"
    }
    val shape = RoundedCornerShape(radius)
    BasicTextField(
        value = state.input,
        onValueChange = state::onFieldChange,
        modifier = modifier
            .heightIn(min = SlotButton)
            .focusRequester(focusRequester),
        textStyle = style,
        cursorBrush = SolidColor(cs.onSurface),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        minLines = 1,
        maxLines = 6,
        decorationBox = { inner ->
            Box(
                Modifier
                    .heightIn(min = SlotButton)
                    .clip(shape)
                    .background(cs.background)
                    .then(
                        when (mode) {
                            BlockType.Dialogue -> Modifier.border(1.dp, cs.outline, shape)
                            BlockType.Direction -> Modifier.dashedBorder(1.5.dp, cs.outline, radius)
                            BlockType.Scene -> Modifier.border(1.5.dp, cs.onSurface, shape)
                        },
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (state.input.text.isEmpty()) Text(
                    placeholder, style = style, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                inner()
            }
        },
    )
}

