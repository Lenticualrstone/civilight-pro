package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.horizontalScrollAxisRange
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.Face
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.designsystem.rubber
import app.civilight.pro.core.designsystem.tap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 얼굴 줄의 자리(dp, 0 = 처음 · 음수 = 왼쪽으로 민 만큼). 손가락을 그대로 따라오고 끝에서는 늘어지며, 놓으면 던진 속도로 미끄러져 얼굴에 맞춰 멈춘다.
 * 도중에 누르거나 잡으면 보이던 자리에서 이어진다. 그리는 단계에서만 읽는다.
 */
@Stable
internal class FaceSlide(private val scope: CoroutineScope) {
    var at by mutableFloatStateOf(0f)
        private set
    /** 저절로 움직이는 중: 이때 누르면 얼굴을 고르는 것이 아니라 줄을 붙잡는다. */
    var moving by mutableStateOf(false)
        private set
    internal var calm = false
    private var window: FaceWindow? = null
    /** 멈춰 있거나 멈출 자리. */
    private var goal = 0f
    private var hand = 0f
    private var held = false
    private var job: Job? = null

    /** 창이 놓이거나 바뀔 때마다. 처음에는 지금 화자([i])가 보이는 자리에서 시작한다. */
    fun fit(next: FaceWindow, i: Int) {
        val first = window == null
        window = next
        if (first) { goal = showAt(i, 0f, next); at = goal }
    }

    /** 지금 화자를 창 안으로. 손이 잡고 있는 동안에는 놓을 때까지 둔다. */
    fun show(i: Int) { window?.let { w -> if (!held) go(showAt(i, goal, w)) } }

    fun grab() {
        job?.cancel()
        moving = false; held = true
        hand = gripOf(at, window?.far ?: 0f, STRETCH)
    }

    fun drag(by: Float) {
        hand += by
        at = rubber(hand, window?.far ?: 0f, 0f, STRETCH)
    }

    /** 놓았다. [speed] = 초당 dp. */
    fun drop(speed: Float) {
        held = false
        go(stopAt(at, speed, window?.far ?: 0f), speed)
    }

    fun release() { if (held) drop(0f) }

    /** 손짓 없이 넘기기(읽어 주기). 더 넘길 것이 없으면 false. */
    fun page(by: Float): Boolean {
        val to = stopAt(goal - by, 0f, window?.far ?: 0f)
        if (to == goal) return false
        go(to)
        return true
    }

    private fun go(to: Float, speed: Float = 0f) {
        goal = to
        job?.cancel()
        if (calm || at == to) { at = to; moving = false; return }
        moving = true
        job = scope.launch {
            animate(at, to, speed, CvMotion.slow(0.05f)) { v, _ -> at = v }
            moving = false
        }
    }

    private companion object { const val STRETCH = 60f }
}

/**
 * 옆 얼굴: 누르면 그 사람이 화자, 지금 화자를 누르면 전체 목록. 얼굴은 제자리에 있고 테두리만 옮겨 간다.
 * 셋까지 보이고, 넷부터는 옆으로 밀거나 「+N」에서 고른다. 끝에 걸친 얼굴은 잘리지 않고 끝선 안에서 작아진다.
 */
@Composable
internal fun Faces(row: List<String>, now: String?, slide: FaceSlide, cast: Cast, acts: ComposerActs, end: Dp) = BoxWithConstraints(Modifier.bleed(0.dp, end)) {
    val c = Cv.colors
    val density = LocalDensity.current
    val window = windowOf(row.size, ((maxWidth + 1.dp) / SEAT.dp).toInt()) // 1 = px로 맞추며 깎인 몫
    val at = row.indexOf(now)
    slide.calm = Cv.reducedMotion
    SideEffect { slide.fit(window, at) }
    LaunchedEffect(slide, at, window) { slide.show(at) }
    // 잡은 채로 모드가 바뀌거나 화자가 셋으로 줄면 놓은 것으로 친다.
    DisposableEffect(slide, window.rest > 0) { onDispose { slide.release() } }
    val ring by animateFloatAsState(at.coerceAtLeast(0) * SEAT, CvMotion.normal<Float>().orSnap(), label = "화자 테두리")
    // 얼굴이 늘거나 줄면 남은 얼굴은 새 자리로 미끄러지고, 새 얼굴은 그 틈에 떠오른다. 낮은 창에서는 줄이 왼쪽에 붙어 남은 얼굴이 움직일 일이 없다.
    val right = !Cv.frame.short
    val cells by animateFloatAsState(window.cells.toFloat(), CvMotion.normal<Float>().orSnap(), label = "얼굴 칸")
    Row(Modifier.graphicsLayer { translationX = if (right) (window.cells - cells) * SEAT.dp.toPx() else 0f }) {
        val wide = window.seats * SEAT
        if (window.seats > 0) Box(
            Modifier.size(wide.dp, SEAT.dp).clipToBounds()
                .draggable(
                    rememberDraggableState { slide.drag(it / density.density) }, Orientation.Horizontal, enabled = window.rest > 0, startDragImmediately = slide.moving,
                    onDragStarted = { slide.grab() }, onDragStopped = { slide.drop(it / density.density) },
                )
                .semantics {
                    if (window.rest > 0) {
                        horizontalScrollAxisRange = ScrollAxisRange({ (-slide.at * density.density).coerceAtLeast(0f) }, { -window.far * density.density })
                        scrollBy { x, _ -> slide.page(x / density.density) }
                    }
                }
                .selectableGroup()
                .drawBehind {
                    if (at < 0) return@drawBehind
                    val x = ring + slide.at
                    val v = edgeOf(x, wide)
                    if (v > 0.02f) drawCircle(c.accent, 21.dp.toPx() * v, Offset((x + SEAT / 2 + edgeShift(x, v)).dp.toPx(), size.height / 2), alpha = v, style = Stroke(2.dp.toPx() * v))
                },
        ) {
            row.forEachIndexed { i, id -> key(id) {
                val s = cast.of(id)
                Box(
                    Modifier.graphicsLayer {
                        val x = i * SEAT + slide.at
                        val v = edgeOf(x, wide)
                        translationX = (x + edgeShift(x, v)).dp.toPx()
                        scaleX = v.coerceAtLeast(0.01f); scaleY = scaleX
                        alpha = if (v > 0.02f) v * (if (i < window.cells) (cells - i).coerceIn(0f, 1f) else 1f) else 0f
                    }
                        .size(SEAT.dp).onFocusChanged { if (it.isFocused) slide.show(i) }
                        .tap(CircleShape, { if (id == now) acts.voices() else acts.speak(id) }, role = Role.RadioButton, label = if (id == now) "화자 목록" else "화자 전환")
                        .semantics { contentDescription = s.name; selected = id == now },
                    contentAlignment = Alignment.Center,
                ) { SpeakerFace(s) }
            } }
        }
        if (window.rest > 0 || row.isEmpty()) Box(
            Modifier.graphicsLayer { alpha = (cells - window.seats).coerceIn(0f, 1f) }.size(SEAT.dp)
                .tap(CircleShape, acts.voices).semantics { contentDescription = if (row.isEmpty()) "화자 선택" else "화자 전체 보기"; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            if (row.isEmpty()) Face("", c.plain)
            else Box(Modifier.size(36.dp).background(c.fill, CircleShape), contentAlignment = Alignment.Center) {
                Text("+${window.rest}", Modifier.clearAndSetSemantics {}, style = Cv.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.on, maxLines = 1)
            }
        }
    }
}
