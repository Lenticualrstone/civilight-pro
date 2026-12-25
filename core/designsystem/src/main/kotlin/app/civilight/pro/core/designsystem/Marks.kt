package app.civilight.pro.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch

// 켜짐 · 고름 · 즐겨찾기의 작은 표시. 바뀔 때 제자리에서 이어진다: 손잡이는 끌리고, 체크는 그어지고, 별은 차오른다.

/** 손잡이가 오가는 거리. */
private val RUN = 18.dp

/**
 * 스위치의 모양(44 × 26). 누르는 자리는 줄 전체이므로 [SwitchRow]로 쓴다.
 * [source] = 그 줄의 누름: 누르는 동안 손잡이가 조금 커진다. [onChange]가 있으면 손잡이를 끌 수도 있다(닿는 자리 68 × 48).
 */
@Composable
fun CvSwitch(on: Boolean, modifier: Modifier = Modifier, source: InteractionSource? = null, onChange: ((Boolean) -> Unit)? = null) {
    val c = Cv.colors
    val calm = Cv.reducedMotion
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val run = with(LocalDensity.current) { RUN.toPx() }
    val now by rememberUpdatedState(on)
    val change by rememberUpdatedState(onChange)
    val at = remember { Animatable(if (on) 1f else 0f) }
    var held by remember { mutableStateOf(false) }
    val finger = remember { floatArrayOf(0f) }
    val spec = CvMotion.quick<Float>().orSnap()
    // 끄는 도중에 줄이 잠기면(웹 편집 시작) 놓았다는 말이 오지 않는다.
    if (onChange == null && held) held = false
    LaunchedEffect(on, onChange == null) { if (!held) at.animateTo(if (on) 1f else 0f, spec) }
    val pressed = source?.collectIsPressedAsState()?.value == true || held
    val big = animateFloatAsState(if (pressed && !calm) 1.15f else 1f, CvMotion.quick<Float>().orSnap(), label = "스위치 손잡이")
    val drag = if (onChange == null) Modifier else Modifier.draggable(
        rememberDraggableState { d ->
            val was = finger[0]; val next = (was + d / run).coerceIn(0f, 1f)
            finger[0] = next
            if ((was > 0.5f) != (next > 0.5f)) haptic.performHapticFeedback(if (next > 0.5f) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            scope.launch { at.snapTo(next) }
        }, Orientation.Horizontal,
        onDragStarted = { held = true; finger[0] = at.value.coerceIn(0f, 1f) },
        onDragStopped = { v ->
            held = false
            val to = if (abs(v) > run / RUN.value * 200f) v > 0f else finger[0] > 0.5f
            if (to != now) change?.invoke(to)
            // 되묻거나 막혀서 바뀌지 않았으면 있던 자리로 돌아간다.
            withFrameNanos {}; withFrameNanos {}
            at.animateTo(if (now) 1f else 0f, spec)
        },
    )
    Box(modifier.size(44.dp, 26.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.requiredSize(68.dp, 48.dp).then(drag))
        Box(Modifier.size(44.dp, 26.dp).drawBehind {
            val q = at.value.coerceIn(0f, 1f); val w = 2.dp.toPx(); val r = size.height / 2
            drawRoundRect(lerp(c.bg, c.on, q), cornerRadius = CornerRadius(r))
            drawRoundRect(lerp(c.edge, c.on, q), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(r - w / 2), style = Stroke(w))
            drawCircle(lerp(c.edge, c.inv, q), 8.dp.toPx() * big.value, Offset(13.dp.toPx() + RUN.toPx() * at.value, r))
        })
    }
}

/** 줄 끝의 「고름」 표시: 고르면 획이 그어지고, 풀면 온 길로 되감긴다. */
@Composable
fun RowCheck(on: Boolean) {
    val c = Cv.colors
    val at = animateFloatAsState(if (on) 1f else 0f, (if (on) spring(1f, 320f, 0.002f) else CvMotion.quick(0.002f)).orSnap(), label = "고름")
    Box(
        Modifier.size(iconSize()).then(if (on) Modifier.semantics { contentDescription = "고름" } else Modifier).drawWithCache {
            val k = size.width / 24f
            val whole = Path().apply { moveTo(5 * k, 12 * k); lineTo(10 * k, 17 * k); lineTo(19 * k, 7 * k) }
            val measure = PathMeasure().apply { setPath(whole, false) }
            val part = Path()
            val pen = Stroke(1.7f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind {
                val v = at.value
                if (v <= 0.01f) return@onDrawBehind
                part.rewind()
                measure.getSegment(0f, measure.length * v.coerceAtMost(1f), part, true)
                drawPath(part, c.on, style = pen)
            }
        },
    )
}

/** 줄을 옮겨 고르면 체크 하나가 그 줄 끝으로 미끄러진다. 줄들을 담은 칸에 달고, 줄마다 [checkSeat]을 단다. [side] = 줄 끝에서 체크까지. */
@Composable
fun Modifier.checkSlide(slide: PickSlide, selected: Any?, side: Dp = 20.dp): Modifier {
    val color = Cv.colors.on
    val icon = iconSize()
    val path = remember { Path() }
    return slideMark(slide, selected) { r, a ->
        val w = icon.toPx(); val k = w / 24f
        val x = r.right - side.toPx() - w; val y = r.center.y - w / 2
        path.rewind(); path.moveTo(x + 5 * k, y + 12 * k); path.lineTo(x + 10 * k, y + 17 * k); path.lineTo(x + 19 * k, y + 7 * k)
        drawPath(path, color, a, Stroke(1.7f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

fun Modifier.checkSeat(slide: PickSlide, key: Any): Modifier = onPlaced { slide.place(key, it) }

/** 즐겨찾기 별: 켜면 금색이 가운데에서 차오르고, 끄면 빠진다. 누르는 자리는 부르는 쪽이 정한다. */
@Composable
fun StarMark(on: Boolean, size: Dp = 20.dp, line: androidx.compose.ui.graphics.Color = Cv.colors.sub) {
    val at = animateFloatAsState(if (on) 1f else 0f, (if (on) CvMotion.drop(0.002f) else CvMotion.quick(0.002f)).orSnap(), label = "별")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(Ic.Star, null, Modifier.size(size).graphicsLayer { alpha = 1f - smooth(0.5f, 1f, at.value) }, tint = line)
        Icon(Ic.StarOn, null, Modifier.size(size).graphicsLayer {
            val v = at.value
            alpha = smooth(0.02f, 0.5f, v); scaleX = 0.3f + 0.7f * v; scaleY = scaleX
        }, tint = Cv.colors.gold)
    }
}
