package app.civilight.pro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvBack
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.PanelShape
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.designsystem.rubber
import app.civilight.pro.core.effects.light.PaperLight
import app.civilight.pro.core.effects.light.PaperLightLayer
import app.civilight.pro.core.ui.LocalPaperBottom
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 넓은 화면의 사이드바 폭, 접은 화면의 서랍 폭, 바깥 여백. */
private val SIDE = 240.dp
private val DRAWER = 320.dp
private val EDGE = 8.dp
internal val PAPER = 20.dp

/** 종이가 놓인 자리(뿌리의 px). 시작 장면의 바탕이 이 자리로 줄어든다. */
@Stable
internal class PaperSeat { var at by mutableStateOf<Rect?>(null) }

/** 접은 화면의 서랍. 손가락을 그대로 따라가고, 움직이는 도중에도 되돌릴 수 있다. */
@Stable
internal class SideDrawer(private val scope: CoroutineScope, opened: Boolean) {
    /** 0 = 닫힘, 1 = 다 열림. */
    val at = Animatable(if (opened) 1f else 0f)
    var opened by mutableStateOf(opened)
        private set
    internal var reduced = false
    /** 넓은 화면에는 서랍이 없다. 끌던 도중에 펴면 놓았다는 말이 뒤늦게 온다. */
    internal var shut = false
    /** 다 열린 뒤에도 끌면 넘을 수 있는 만큼(서랍 폭의 몫). */
    internal var spare = 0f
    /** 손가락이 있는 자리. 고무줄이 늘어난 만큼 [at]보다 앞서 있다. */
    private var finger = 0f

    fun open() = go(true, 0f)
    fun close() = go(false, 0f)
    fun snapClosed() { opened = false; scope.launch { at.snapTo(0f) } }
    /** 움직이는 도중에 잡아도 보이던 자리에서 이어진다. */
    internal fun hold() { finger = at.value }
    internal fun drag(by: Float) { if (shut) return; finger += by; val to = rubber(finger.coerceAtLeast(0f), 0f, 1f, spare); scope.launch { at.snapTo(to) } }
    /** 놓은 뒤: 던진 방향으로, 느리면 가까운 쪽으로. [velocity] = 1초에 몇 폭. */
    internal fun release(velocity: Float) = go(if (velocity > 1f) true else if (velocity < -1f) false else at.value > 0.5f, velocity)
    private fun go(open: Boolean, velocity: Float) {
        if (shut) return snapClosed()
        opened = open
        scope.launch {
            if (reduced) at.snapTo(if (open) 1f else 0f)
            else at.animateTo(if (open) 1f else 0f, CvMotion.slow(0.001f), initialVelocity = velocity)
        }
    }
}

@Composable
internal fun rememberSideDrawer(): SideDrawer {
    val scope = rememberCoroutineScope()
    var saved by rememberSaveable { mutableStateOf(false) }
    val drawer = remember { SideDrawer(scope, saved) }
    drawer.reduced = Cv.reducedMotion
    LaunchedEffect(drawer.opened) { saved = drawer.opened }
    return drawer
}

/**
 * 앱의 틀. 접은 화면은 종이 한 장, 넓은 화면은 옅은 회색 바닥 위에 사이드바와 흰 종이.
 * 종이는 어느 폭에서든 같은 자리의 같은 것이라, 접고 펴도 쓰던 글 · 스크롤 · 커서가 그대로다.
 *
 * [side] 사이드바(또는 사이드 보기). [drag] 종이를 옆으로 쓸어 서랍을 열 수 있는 화면인지. [float] 종이 맨 아래에 떠 있는 것(웹 연결 막대).
 */
@Composable
internal fun Frame(
    drawer: SideDrawer,
    light: PaperLight,
    drag: Boolean,
    floatRoom: Dp,
    seat: PaperSeat,
    side: @Composable () -> Unit,
    float: @Composable BoxScope.() -> Unit,
    paper: @Composable () -> Unit,
) {
    val c = Cv.colors
    val wide = Cv.frame.wide
    val density = LocalDensity.current
    val focus = LocalFocusManager.current
    val span = with(density) { (minOf(DRAWER, Cv.frame.width - 56.dp) + EDGE).toPx() }
    drawer.spare = with(density) { 20.dp.toPx() } / span
    // 접고 펼 때: 0 = 종이 한 장, 1 = 사이드바 옆의 종이. 속은 끝 폭으로 한 번만 재고, 그리는 자리만 옮긴다.
    val fold = animateFloatAsState(if (wide) 1f else 0f, spring<Float>(1f, 180f, 0.001f).orSnap(), label = "접고 펴기")
    val apart by remember { derivedStateOf { fold.value > 0f } }
    val out by remember(drawer) { derivedStateOf { drawer.at.value > 0f } }
    drawer.shut = wide
    // 넓은 화면으로 펴면 서랍은 사이드바가 된다.
    LaunchedEffect(wide) { if (wide) drawer.snapClosed() }
    LaunchedEffect(drawer.opened) { if (drawer.opened) focus.clearFocus() }

    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val safe = bars.asPaddingValues()
    val dir = androidx.compose.ui.platform.LocalLayoutDirection.current
    val top = safe.calculateTopPadding()
    val bottom = safe.calculateBottomPadding()
    val left = with(density) { bars.getLeft(density, dir).toDp() }
    val right = with(density) { bars.getRight(density, dir).toDp() }

    val lead = left + EDGE + SIDE + EDGE
    val head = top.coerceAtLeast(EDGE)
    val foot = bottom.coerceAtLeast(EDGE)
    val paperRect: DrawScope.() -> Rect = { val p = fold.value; Rect(lead.toPx() * p, head.toPx() * p, size.width - (right + EDGE).toPx() * p, size.height - foot.toPx() * p) }

    Box(
        Modifier.fillMaxSize().drawBehind {
            if (fold.value <= 0f) return@drawBehind drawRect(c.bg)
            val r = paperRect()
            drawRect(c.fill)
            drawRoundRect(c.bg, r.topLeft, r.size, CornerRadius(PAPER.toPx() * fold.value))
        }.drawWithContent {
            drawContent()
            if (fold.value <= 0f) return@drawWithContent
            val r = paperRect().deflate(0.5.dp.toPx())
            drawRoundRect(c.line, r.topLeft, r.size, CornerRadius(PAPER.toPx() * fold.value), Stroke(1.dp.toPx()), alpha = fold.value.coerceIn(0f, 1f))
        },
    ) {
        // ── 사이드바(넓은 화면) ──
        if (wide || apart) Box(
            Modifier.graphicsLayer { translationX = (fold.value - 1f) * (left + EDGE + SIDE).toPx() }.padding(start = left + EDGE, top = top.coerceAtLeast(EDGE), bottom = bottom.coerceAtLeast(EDGE)).width(SIDE).fillMaxHeight().padding(EDGE)
                .semantics { isTraversalGroup = true; paneTitle = "사이드바" },
        ) { side() }

        // ── 종이 ──
        val hidden = !wide && out && drawer.opened
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (wide) Modifier
                        .padding(start = lead, top = head, end = right + EDGE, bottom = foot)
                        .consumeWindowInsets(PaddingValues(start = lead, top = head, end = right + EDGE, bottom = foot))
                    else Modifier,
                )
                .graphicsLayer {
                    val p = fold.value
                    translationX = (p - if (wide) 1f else 0f) * lead.toPx()
                    clip = p > 0f
                    if (clip) shape = RoundedCornerShape(PAPER * p.coerceAtMost(1f))
                }
                .draggable(
                    rememberDraggableState { drawer.drag(it / span) }, Orientation.Horizontal,
                    enabled = !wide && (drag || drawer.opened), onDragStarted = { drawer.hold() },
                    onDragStopped = { drawer.release(it / span) },
                )
                .semantics { isTraversalGroup = true }
                .then(if (hidden) Modifier.clearAndSetSemantics { }.focusProperties { onEnter = { cancelFocusChange() } }.focusGroup() else Modifier),
        ) {
            PaperLightLayer(light, if (wide) PAPER else 0.dp, Modifier.matchParentSize().onGloballyPositioned { seat.at = Rect(it.positionInRoot(), it.size.toSize()) })
            val nav = if (wide) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            CompositionLocalProvider(LocalPaperBottom provides nav + floatRoom) {
                Box(
                    if (wide) Modifier.fillMaxSize()
                    else Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                ) { paper() }
            }
            float()
        }

        // ── 서랍(접은 화면) ──
        if (!wide && (out || drawer.opened)) {
            val scrim = c.scrim
            Box(
                Modifier.fillMaxSize()
                    .drawBehind { drawRect(scrim, alpha = drawer.at.value.coerceIn(0f, 1f)) }
                    .pointerInput(Unit) { detectTapGestures { drawer.close() } }
                    .draggable(rememberDraggableState { drawer.drag(it / span) }, Orientation.Horizontal, onDragStarted = { drawer.hold() }, onDragStopped = { drawer.release(it / span) })
                    .semantics { onClick("사이드바 닫기") { drawer.close(); true } },
            )
            Box(
                Modifier
                    .padding(start = left, top = top.coerceAtLeast(EDGE), bottom = bottom.coerceAtLeast(EDGE))
                    .offset { IntOffset(((drawer.at.value - 1f) * span).roundToInt(), 0) }
                    .padding(start = EDGE)
                    .width(minOf(DRAWER, Cv.frame.width - 56.dp)).fillMaxHeight()
                    .background(c.fill, PanelShape).clip(PanelShape)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .draggable(rememberDraggableState { drawer.drag(it / span) }, Orientation.Horizontal, onDragStarted = { drawer.hold() }, onDragStopped = { drawer.release(it / span) })
                    .padding(EDGE)
                    .semantics { isTraversalGroup = true; paneTitle = "사이드바"; dismiss { drawer.close(); true } },
            ) { side() }
            CvBack(drawer.opened) { drawer.close() }
        }
    }
}
