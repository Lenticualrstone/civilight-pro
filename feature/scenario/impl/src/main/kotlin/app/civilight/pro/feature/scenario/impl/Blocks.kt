package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.ScriptText
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import kotlin.math.abs

/** `[[문서 이름]]` 연결. */
internal val LinkPattern = Regex("""\[\[([^\[\]\n]{1,80})]]""")

/** 연결 대상: 위키 문서 또는 장. */
internal sealed interface LinkTarget {
    data class Page(val id: String) : LinkTarget
    data class Chapter(val id: String) : LinkTarget
}

/**
 * 원고 블록 하나. 좌/우로 나누지 않고 모두 같은 방향.
 * - 옆으로 밀면 수정(입력란으로 옮겨 감), 길게 누르면 블록 메뉴([menu]).
 * - [momentToken]이 바뀌면 저장 순간(0.9초 한 번 옅어지는 바탕)을 보여 준다.
 */
@Composable
internal fun BlockItem(
    block: Block,
    speakerName: String?,
    selected: Boolean,
    momentToken: Int,
    enabled: Boolean,
    resolveLink: (String) -> LinkTarget?,
    onOpenLink: (LinkTarget) -> Unit,
    onEdit: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    menu: @Composable () -> Unit = {},
) {
    val reduced = Cv.reducedMotion
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val threshold = with(density) { 72.dp.toPx() }
    val maxShift = with(density) { 104.dp.toPx() }
    var dx by remember { mutableFloatStateOf(0f) }
    var crossed by remember { mutableStateOf(false) }

    // 저장 순간: 발광 보라를 아주 옅게 깔았다가 0.9초에 걸쳐 걷는다(빛 · 그라데이션 없음).
    val moment = remember { Animatable(0f) }
    LaunchedEffect(momentToken) {
        if (momentToken == 0) return@LaunchedEffect
        moment.snapTo(1f)
        if (reduced) { kotlinx.coroutines.delay(CvMotion.Moment.toLong()); moment.snapTo(0f) }
        else moment.animateTo(0f, androidx.compose.animation.core.tween(CvMotion.Moment, easing = CvMotion.Standard))
    }
    val tint = Cv.colors.glow
    val outline = Cv.colors.accent

    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            // 블록 위에 덮어 칠한다(장면 띠 위에서도 보이게).
            .drawWithContent {
                drawContent()
                if (moment.value > 0f) drawRect(tint.copy(alpha = 0.16f * moment.value))
            }
            .then(if (selected) Modifier.border(1.5.dp, outline, RoundedCornerShape(12.dp)) else Modifier)
            .semantics(mergeDescendants = true) {
                if (enabled) {
                    onLongClick("블록 메뉴") { onMenu(); true }
                    customActions = listOf(
                        CustomAccessibilityAction("수정") { onEdit(); true },
                        CustomAccessibilityAction("블록 메뉴") { onMenu(); true },
                    )
                }
            },
    ) {
        // 밀었을 때 드러나는 연필(수정 표시).
        if (dx != 0f) {
            val p = (abs(dx) / threshold).coerceIn(0f, 1f)
            Box(Modifier.matchParentSize().padding(horizontal = 16.dp), contentAlignment = if (dx > 0) Alignment.CenterStart else Alignment.CenterEnd) {
                Icon(
                    Icons.Outlined.Edit, null,
                    Modifier.size(22.dp).graphicsLayer { alpha = p; scaleX = 0.6f + 0.4f * p; scaleY = 0.6f + 0.4f * p },
                    tint = if (p >= 1f) Cv.colors.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = dx }
                .then(
                    if (!enabled) Modifier else Modifier
                        .draggable(
                            orientation = Orientation.Horizontal,
                            state = rememberDraggableState { d ->
                                // 끝으로 갈수록 덜 움직인다(고무줄).
                                val next = (dx + d * (1f - abs(dx) / maxShift * 0.6f)).coerceIn(-maxShift, maxShift)
                                dx = next
                                val over = abs(next) >= threshold
                                if (over && !crossed) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                crossed = over
                            },
                            onDragStopped = {
                                val go = abs(dx) >= threshold
                                crossed = false
                                if (go) onEdit()
                                if (reduced) dx = 0f
                                else animate(dx, 0f, animationSpec = tween(CvMotion.Short, easing = CvMotion.Standard)) { v, _ -> dx = v }
                            },
                        )
                        .pointerInput(block.id) {
                            detectTapGestures(onLongPress = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onMenu()
                            })
                        },
                )
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            BlockBody(block, speakerName, resolveLink, onOpenLink)
        }
        menu()
    }
}

@Composable
private fun BlockBody(block: Block, speakerName: String?, resolveLink: (String) -> LinkTarget?, onOpenLink: (LinkTarget) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val text = linkedText(block.text, resolveLink, onOpenLink, onBand = block.type == BlockType.Scene)
    when (block.type) {
        BlockType.Dialogue -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            SpeakerAvatar(block.speaker, speakerName, size = 36.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(speakerName ?: NoName, style = MaterialTheme.typography.labelLarge, color = if (speakerName == null) cs.onSurfaceVariant else cs.onSurface)
                Box(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(cs.surfaceContainer)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                ) { Text(text, style = ScriptText.dialogue, color = cs.onSurface) }
            }
        }
        BlockType.Direction -> Box(
            Modifier
                .fillMaxWidth()
                .dashedBorder(1.5.dp, cs.outline, Cv.shapes.blockNote)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) { Text(text, style = ScriptText.direction, color = cs.onSurfaceVariant) }
        BlockType.Scene -> Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Cv.shapes.blockScene))
                .background(Cv.colors.band)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) { Text(text, style = ScriptText.scene, color = Cv.colors.onBand) }
    }
}

/**
 * `[[이름]]` 중 찾을 수 있는 문서는 남보라 글자 + 밑줄 링크(누르면 열림), 못 찾으면 그대로.
 * 옅은 면은 누르거나 가리키는 동안에만 깐다. 장면 띠([onBand]) 위에서는 띠 위 남보라만 쓴다(띠용 옅은 면 역할이 없다).
 */
@Composable
private fun linkedText(raw: String, resolve: (String) -> LinkTarget?, open: (LinkTarget) -> Unit, onBand: Boolean): AnnotatedString {
    val link = if (onBand) Cv.colors.linkOnBand else Cv.colors.link
    val pressBg = if (onBand) Color.Unspecified else Cv.colors.linkContainer
    if (!raw.contains("[[")) return AnnotatedString(raw)
    return remember(raw, resolve, link, pressBg) {
        val rest = SpanStyle(color = link, textDecoration = TextDecoration.Underline)
        val active = rest.copy(background = pressBg)
        buildAnnotatedString {
            var last = 0
            for (m in LinkPattern.findAll(raw)) {
                append(raw.substring(last, m.range.first))
                val name = m.groupValues[1].trim()
                val target = resolve(name)
                if (target == null) append(m.value)
                else withLink(
                    LinkAnnotation.Clickable(
                        tag = name,
                        styles = TextLinkStyles(style = rest, focusedStyle = active, hoveredStyle = active, pressedStyle = active),
                        linkInteractionListener = { open(target) },
                    ),
                ) { append(name) }
                last = m.range.last + 1
            }
            append(raw.substring(last))
        }
    }
}
