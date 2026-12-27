package app.civilight.pro.core.ui

import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.orSnap
import kotlin.math.exp
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 사진 자르기(시안 「프로필 자르기」): 끌어서 옮기고, 두 손가락 · 두 번 두드림 · 마우스 휠로 확대한다. 틀의 비율은 정해져 있다.
 */
@Composable
internal fun CropScreen(state: CropState, circle: Boolean, title: String, onCancel: () -> Unit, save: suspend (ImageBitmap) -> String?, onDone: (String) -> Unit, open: Boolean = true) =
    CropFrame(state, title, state::render, onCancel, save, onDone, open) { CropStage(state, circle, it) }

/** 비율을 정하지 않는 자르기: 틀의 모서리와 변을 끈다. 손대지 않고 「완료」하면 다시 저장하지 않고 그만둔다. */
@Composable
internal fun FreeCropScreen(state: FreeCrop, title: String, onCancel: () -> Unit, save: suspend (ImageBitmap) -> String?, onDone: (String) -> Unit, open: Boolean = true) =
    CropFrame(state, title, state::render, onCancel, save, onDone, open, same = { state.untouched }) { FreeCropStage(state, it) }

/** 자르기 화면의 틀. 완료하면 [save]가 그림을 저장하고(실패하면 이유가 뜨고 그대로 남는다) 바로 [onDone]이 온다. */
@Composable
private fun CropFrame(
    state: Any, title: String, render: () -> ImageBitmap, onCancel: () -> Unit, save: suspend (ImageBitmap) -> String?, onDone: (String) -> Unit, open: Boolean,
    same: () -> Boolean = { false }, stage: @Composable (enabled: Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember(state) { mutableStateOf(false) }
    var error by remember(state) { mutableStateOf<String?>(null) }

    fun finish() {
        // 그만두고 물러나는 중에 눌린 「완료」는 받지 않는다.
        if (busy || !open) return
        if (same()) return onCancel()
        busy = true
        error = null
        scope.launch {
            val out = withContext(Dispatchers.Default) { runCatching { render() }.getOrNull() }
            val path = out?.let { save(it) }
            if (path == null) { busy = false; error = "저장 안 됨 · 저장 공간을 비운 뒤 다시 시도"; return@launch }
            onDone(path)
        }
    }

    PhotoLayer(
        open = open, title = title, onCancel = { if (!busy) onCancel() }, stageColor = Cv.colors.press, error = error,
        footer = {
            SecondaryButton("취소", onCancel, Modifier.weight(1f), enabled = !busy)
            PrimaryButton("완료", { finish() }, Modifier.weight(1f), busy = busy, busyText = "저장 중")
        },
    ) { stage(!busy) }
}

@Composable
private fun CropStage(state: CropState, circle: Boolean, enabled: Boolean) {
    val density = LocalDensity.current
    val view = LocalViewConfiguration.current
    val scope = rememberCoroutineScope()
    val soft = CvMotion.slow(0.0005f).orSnap()
    val give = with(density) { 110.dp.toPx() }
    // 시안: 동그란 틀은 양옆 48. 네모 틀은 화면 여백과 같은 24.
    val margin = with(density) { (if (circle) 48.dp else 24.dp).toPx() }
    val job = remember { arrayOfNulls<Job>(1) }
    fun run(block: suspend () -> Unit) { job[0]?.cancel(); job[0] = scope.launch { block() } }

    Canvas(
        Modifier.fillMaxSize().onSizeChanged { s ->
            val w = min(s.width - margin * 2, (s.height - margin) * state.aspect)
            val h = w / state.aspect
            if (w > 0f) state.place(Rect(Offset((s.width - w) / 2, (s.height - h) / 2), Size(w, h)))
        }.then(
            if (!enabled) Modifier else Modifier.pointerInput(state) {
                var lastTap = 0L
                awaitEachGesture {
                    val down = awaitFirstDown()
                    job[0]?.cancel()
                    state.hold()
                    val track = VelocityTracker()
                    var gone = Offset.Zero
                    var moved = false
                    var fingers = 1
                    var up = down.uptimeMillis
                    while (true) {
                        val e = awaitPointerEvent()
                        up = e.changes.first().uptimeMillis
                        val live = e.changes.count { it.pressed }
                        val pan = e.calculatePan()
                        val by = e.calculateZoom()
                        gone += pan
                        if (live > 1 || gone.getDistance() > view.touchSlop) moved = true
                        if (live == 0) break
                        if (live != fingers) { track.resetTracking(); fingers = live }
                        if (moved) {
                            // 손을 떼는 순간의 무게중심은 쓸 수 없는 값이라 뺀다.
                            val at = e.calculateCentroid(useCurrent = false)
                            state.move(pan, by, if (at == Offset.Unspecified) Offset.Zero else at - state.frame.center, give)
                        }
                        track.addPosition(up, gone)
                        e.changes.forEach { it.consume() }
                    }
                    if (moved) {
                        val v = if (fingers == 1) track.calculateVelocity() else null
                        run { state.settle(soft, if (v == null) Offset.Zero else Offset(v.x, v.y) * 0.12f) }
                    } else if (down.uptimeMillis - lastTap < view.doubleTapTimeoutMillis) {
                        lastTap = 0L
                        run { state.zoomTo(if (state.zoom > 1.01f) 1f else 2.5f, down.position - state.frame.center, snap()) }
                    } else {
                        lastTap = up
                        run { state.settle(soft) }
                    }
                }
            }.pointerInput(state) {
                // 마우스 휠(웹 · 키보드가 달린 기기).
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        if (e.type != PointerEventType.Scroll) continue
                        val c = e.changes.first()
                        state.hold()
                        state.move(Offset.Zero, exp(-c.scrollDelta.y * 0.12f), c.position - state.frame.center, 0f)
                        c.consume()
                        run { state.settle(soft) }
                    }
                }
            },
        ).semantics {
            contentDescription = "사진. 틀 안만 저장"
            val step = state.frame.width * 0.1f
            fun act(name: String, block: suspend () -> Unit) = CustomAccessibilityAction(name) { run(block); true }
            customActions = listOf(
                act("확대") { state.zoomTo(state.zoom * 1.25f, Offset.Zero, snap()) }, act("축소") { state.zoomTo(state.zoom / 1.25f, Offset.Zero, snap()) },
                act("사진을 위로") { state.panBy(Offset(0f, -step), snap()) }, act("사진을 아래로") { state.panBy(Offset(0f, step), snap()) },
                act("사진을 왼쪽으로") { state.panBy(Offset(-step, 0f), snap()) }, act("사진을 오른쪽으로") { state.panBy(Offset(step, 0f), snap()) },
            )
        },
    ) {
        val r = state.frame
        if (r.width <= 0f) return@Canvas
        val s = state.scale
        val at = r.center + state.offset - Offset(state.src.width * s / 2, state.src.height * s / 2)
        withTransform({ translate(at.x, at.y); scale(s, s, Offset.Zero) }) { drawImage(state.src, filterQuality = FilterQuality.Medium) }
        frame(r, circle)
    }
}

/** 틀 밖은 어둡게, 틀에는 흰 테 2(안쪽). 네모 틀에는 목록에 보일 가운데 네모를 옅게 그린다. */
private fun DrawScope.frame(r: Rect, circle: Boolean) {
    val w = 2.dp.toPx()
    drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); if (circle) addOval(r) else addRect(r) }, Color(0x99000000))
    val inner = r.deflate(w / 2)
    if (circle) drawOval(Color.White, inner.topLeft, inner.size, style = Stroke(w))
    else {
        drawRect(Color.White, inner.topLeft, inner.size, style = Stroke(w))
        if (r.width > r.height * 1.05f) {
            val side = inner.height
            drawRoundRect(Color.White.copy(alpha = 0.7f), Offset(r.center.x - side / 2, inner.top), Size(side, side), CornerRadius(side / 3), style = Stroke(1.dp.toPx()))
        }
    }
}
