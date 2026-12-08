package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.zIndex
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
 * - 꾹 누르면 블록이 살짝 들리고(짧은 진동) 블록 메뉴([menu]). 손을 떼면 메뉴가 남는다.
 * - 누른 채 움직이면 메뉴가 닫히고 끌기([onDragStart] · [onDrag] · [onDragEnd]). 그냥 누르면 아무 일도 없다(링크만 열림).
 * - 밀기 · ⋮ 없음(시안 12 · 3차).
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
    lifted: Boolean = false,
    dragDy: Float = 0f,
    onDragStart: () -> Unit = {},
    onDrag: (Float) -> Unit = {},
    onDragEnd: (dragged: Boolean) -> Unit = {},
    menu: @Composable () -> Unit = {},
) {
    val reduced = Cv.reducedMotion
    val haptic = LocalHapticFeedback.current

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
    val cbOnMenu by androidx.compose.runtime.rememberUpdatedState(onMenu)
    val cbDragStart by androidx.compose.runtime.rememberUpdatedState(onDragStart)
    val cbDrag by androidx.compose.runtime.rememberUpdatedState(onDrag)
    val cbDragEnd by androidx.compose.runtime.rememberUpdatedState(onDragEnd)

    Box(
        modifier
            .fillMaxWidth()
            .zIndex(if (lifted) 1f else 0f)
            .graphicsLayer {
                translationY = dragDy
                if (lifted) {
                    shadowElevation = 8.dp.toPx()
                    scaleX = 1.01f; scaleY = 1.01f
                    shape = RoundedCornerShape(12.dp)
                    clip = false
                }
            }
            .clip(RoundedCornerShape(12.dp))
            .then(if (lifted) Modifier.background(MaterialTheme.colorScheme.background) else Modifier)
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
        Box(
            Modifier
                .fillMaxWidth()
                .then(
                    if (!enabled) Modifier else Modifier.pointerInput(block.id) {
                        // 꾹 = 메뉴, 이어서 움직이면 끌기. 움직임이 손 떨림 범위를 넘을 때 끌기로 본다.
                        val slop = viewConfiguration.touchSlop
                        var moved = 0f
                        var dragged = false
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                moved = 0f; dragged = false
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                cbOnMenu()
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                moved += amount.y
                                if (!dragged && kotlin.math.abs(moved) > slop) { dragged = true; cbDragStart(); cbDrag(moved) }
                                else if (dragged) cbDrag(amount.y)
                            },
                            onDragEnd = { cbDragEnd(dragged); dragged = false },
                            onDragCancel = { cbDragEnd(false); dragged = false },
                        )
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
