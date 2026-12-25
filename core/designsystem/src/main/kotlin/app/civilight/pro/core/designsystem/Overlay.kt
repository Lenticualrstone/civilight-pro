package app.civilight.pro.core.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * 떠 있는 것(시안 2쪽 「떠오르는 것」). 메뉴 · 시트 · 확인 창 · 알림을 따로 뜨는 창이 아니라 앱의 뿌리에 그린다.
 * 그래서 키보드가 내려가지 않고, 접고 펴도 쓰던 글이 남고, 앱과 웹에서 같은 모습 · 같은 움직임이다.
 */

@Stable
class OverlayState {
    internal class Entry {
        var locals by mutableStateOf<CompositionLocalContext?>(null)
        var content by mutableStateOf<@Composable () -> Unit>({})
        /** 닫히는 중이 아닌가. */
        var live by mutableStateOf(true)
    }
    internal val entries = mutableStateListOf<Entry>()
    internal val flyers = mutableStateListOf<Entry>()
    /** 막는 것이 떠 있는가(뒤 화면의 읽어 주기 · 포커스를 멈춘다). */
    val open: Boolean get() = entries.isNotEmpty()
    /** 겹쳐 있으면 맨 위의 것. 닫히는 중인 것은 세지 않는다 — 그 아래의 입력란이 바로 초점을 받을 수 있게. */
    internal val top: Entry? get() = entries.lastOrNull { it.live } ?: entries.lastOrNull()
}

val LocalOverlay = staticCompositionLocalOf<OverlayState> { error("OverlayHost 밖") }

/** 떠 있는 물건의 그림자(0 4 24, 검정 18%). 면은 불투명하다. */
@Composable
fun Modifier.floating(shape: Shape, color: Color): Modifier =
    dropShadow(shape, Shadow(24.dp, Color.Black, offset = DpOffset(0.dp, 4.dp), alpha = 0.18f)).background(color, shape)

/** 앱의 뿌리. [content] 위에 메뉴 · 시트 · 확인 창 · 알림을 그린다. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun OverlayHost(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val overlay = remember { OverlayState() }
    val seats = remember { PressSeats() }
    val confirm = remember { CvConfirm(seats) }
    val notice = remember { CvNotice(overlay) }
    val seating = remember { Seating(seats, panel = false) }
    CompositionLocalProvider(LocalOverlay provides overlay, LocalConfirm provides confirm, LocalNotice provides notice, LocalSeating provides seating) {
        FocusBack(overlay, seats)
        Box(modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize()
                    .focusProperties { onEnter = { if (overlay.open) cancelFocusChange() } }.focusGroup()
                    .then(if (overlay.open) Modifier.clearAndSetSemantics {} else Modifier),
            ) { content() }
            // 겹쳐 떠 있으면(시트 위의 확인 창 · 메뉴) 맨 위의 것만 읽어 주고, 초점도 그 안에만 든다.
            for (e in overlay.entries) key(e) { Box(Modifier.fillMaxSize().zIndex(1f).focusProperties { onEnter = { if (overlay.top !== e) cancelFocusChange() } }.focusGroup().then(if (overlay.top !== e) Modifier.clearAndSetSemantics {} else Modifier)) { e.locals?.let { CompositionLocalProvider(it) { e.content() } } } }
            for (e in overlay.flyers) key(e) { Box(Modifier.fillMaxSize().zIndex(1f).clearAndSetSemantics {}) { e.locals?.let { CompositionLocalProvider(it) { e.content() } } } }
            NoticeLayer(notice)
        }
        ConfirmLayer(confirm)
    }
}

/** 떠 있던 것이 모두 닫히면 키보드의 초점을 누른 자리로 돌려준다. 그 줄이 사라졌으면(삭제) 그 아래 줄로. */
@Composable
private fun FocusBack(overlay: OverlayState, seats: PressSeats) {
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val open = overlay.open
    val opener = remember { arrayOfNulls<SeatNode>(1) }
    var was by remember { mutableStateOf(Rect.Zero) }
    LaunchedEffect(open) {
        if (open) { opener[0] = seats.opener(); was = opener[0]?.bounds() ?: Rect.Zero; return@LaunchedEffect }
        val seat = opener[0] ?: return@LaunchedEffect
        opener[0] = null
        if (!keyboard) return@LaunchedEffect
        seat.focus()
        // 지운 줄은 조금 뒤에 사라진다.
        delay(400)
        if (!seat.isAttached && !overlay.open) seats.beside(was)?.focus()
    }
}

/** 부른 자리의 테마 · 저장소를 그대로 가지고 뿌리에 그린다. 닫히는 움직임이 끝나면 저절로 사라진다. */
@Composable
fun CvPortal(visible: Boolean, presence: CvPresence = rememberCvPresence(visible), content: @Composable (CvPresence) -> Unit) {
    if (!presence.present) return
    val overlay = LocalOverlay.current
    val locals = currentCompositionLocalContext
    val body by rememberUpdatedState(content)
    val entry = remember { OverlayState.Entry() }
    entry.locals = locals
    entry.live = visible
    DisposableEffect(overlay, entry) {
        entry.content = { body(presence) }
        overlay.entries += entry
        onDispose { overlay.entries -= entry }
    }
}

/** 화면 위로 잠깐 날아가는 그림(창의 왼쪽 위가 원점). 아무것도 막지 않고, 읽어 주기에도 없다. */
@Composable
fun CvFlyer(content: @Composable () -> Unit) {
    val overlay = LocalOverlay.current
    val locals = currentCompositionLocalContext
    val body by rememberUpdatedState(content)
    val entry = remember { OverlayState.Entry() }
    entry.locals = locals
    DisposableEffect(overlay, entry) {
        entry.content = { body() }
        overlay.flyers += entry
        onDispose { overlay.flyers -= entry }
    }
}

/**
 * 버튼의 뜻이 바뀌면 바뀐 이름([text])이 버튼 바로 아래에 잠깐(1.2초) 뜬다(잠금). 떠 있어 아무것도 밀지 않는다. 버튼을 담은 Box 안에 함께 둔다.
 * 읽어 주기는 버튼의 이름이 이미 알리므로 여기서는 읽지 않는다.
 */
@Composable
fun CvTip(text: String) {
    val last = remember { arrayOf(text) }
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(text) {
        if (last[0] == text) return@LaunchedEffect
        last[0] = text; on = true; delay(1200); on = false
    }
    var seat by remember { mutableStateOf(Rect.Zero) }
    Layout(Modifier.onGloballyPositioned { me -> me.parentLayoutCoordinates?.takeIf { it.isAttached }?.let { p -> seat = Rect(p.positionInWindow(), Size(p.size.width.toFloat(), p.size.height.toFloat())) } }) { _, _ -> layout(0, 0) {} }
    val p = rememberCvPresence(on, tween(CvMotion.IN), tween(CvMotion.OUT))
    if (p.present) CvFlyer {
        Layout({ Text(text, Modifier.background(Cv.colors.bg, RoundedCornerShape(8.dp)).padding(horizontal = 6.dp), style = Cv.type.caption, color = Cv.colors.sub, maxLines = 1) }) { ms, c ->
            val t = ms.first().measure(c.copy(minWidth = 0, minHeight = 0))
            layout(c.maxWidth, c.maxHeight) {
                val x = (seat.center.x - t.width / 2f).roundToInt().coerceIn(0, (c.maxWidth - t.width).coerceAtLeast(0))
                t.placeWithLayer(x, seat.bottom.roundToInt()) { alpha = p.progress.coerceIn(0f, 1f) }
            }
        }
    }
}

/** 닫히는 동안 남아 있는 것은 눌리지 않는다: 잇달아 두 번 두드려도 같은 일을 두 번 하지 않는다. */
private fun Modifier.live(open: Boolean): Modifier = if (open) this else pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
}

/** 열린 직후 0.3초의 누름은 버린다(두 번 두드리다 확인 창의 버튼까지 눌리는 일을 막는다). */
@Composable
private fun rememberGuard(): (() -> Unit) -> Unit {
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(300); ready = true }
    return { if (ready) it() }
}

@Composable
internal fun PanelLocals(gutter: Dp = 24.dp, content: @Composable () -> Unit) {
    val seats = LocalSeating.current?.seats
    CompositionLocalProvider(
        LocalContentColor provides Cv.colors.on, LocalTextStyle provides Cv.type.item, LocalCvGutter provides gutter, LocalIconSeat provides null,
        LocalSeating provides remember(seats) { seats?.let { Seating(it, panel = true) } }, content = content,
    )
}

internal fun smooth(from: Float, to: Float, at: Float): Float { val t = ((at - from) / (to - from)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

// ── 메뉴 ──

/** 메뉴의 한 줄. 삭제([danger])는 맨 아래, 빨강. */
@Immutable
class MenuItem(
    val text: String, val icon: ImageVector? = null, val checked: Boolean? = null, val danger: Boolean = false, val enabled: Boolean = true,
    /** 메뉴를 닫지 않고 그대로 둔다(하위 메뉴로 바꿀 때). */
    val stay: Boolean = false, val onClick: () -> Unit,
)

enum class MenuPlace {
    /** 버튼 아래. 버튼이 화면 오른쪽이면 오른끝을 맞춘다. */
    Button,
    /** 꾹 누른 블록 위로 16, 자리가 없으면 아래로 16. 블록을 덮지 않는다. */
    Block,
}

/**
 * 메뉴(폭 240, 줄 48). 여는 버튼과 같은 Box 안에 둔다 — 그 Box가 기준 자리다.
 * 면이 버튼 쪽에서 펼쳐지고 글은 늘어나지 않는다. 바깥을 누르거나 뒤로 가면 닫힌다.
 */
@Composable
fun CvMenu(open: Boolean, onDismiss: () -> Unit, items: List<MenuItem>, place: MenuPlace = MenuPlace.Button, title: String = "메뉴", width: Dp = 240.dp) =
    CvMenuPanel(open, onDismiss, place, title, width) { close ->
        val c = Cv.colors
        for (m in items) Row(
            Modifier.fillMaxWidth().tap(RoundedCornerShape(0.dp), { if (!m.stay) close(); m.onClick() }, m.enabled).heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val color = if (m.danger) c.danger else c.on
            val dim = if (m.enabled) 1f else 0.38f
            if (m.icon != null) RowIcon(m.icon, (if (m.danger) c.danger else c.sub).copy(alpha = dim))
            Text(m.text, Modifier.weight(1f), style = if (m.checked == true) Cv.type.strong else Cv.type.plain, color = color.copy(alpha = dim))
            if (m.checked != null) RowCheck(m.checked)
        }
    }

/** 담고 있는 칸의 네모(창 기준). */
private fun LayoutCoordinates.around(): Rect? = takeIf { it.isAttached }?.parentLayoutCoordinates?.takeIf { it.isAttached }?.let { Rect(it.positionInWindow(), Size(it.size.width.toFloat(), it.size.height.toFloat())) }

/** 속을 마음대로 채우는 메뉴 면. */
@Composable
fun CvMenuPanel(open: Boolean, onDismiss: () -> Unit, place: MenuPlace = MenuPlace.Button, title: String = "메뉴", width: Dp = 240.dp, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    var anchor by remember { mutableStateOf(Rect.Zero) }
    // 닫혀 있는 동안에는 자리의 손잡이만 들고 있다 — 목록을 넘길 때 줄마다 자리를 셈하지 않게.
    val spot = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val now by rememberUpdatedState(open)
    var used by remember { mutableStateOf(false) }
    // 여는 순간의 자리는 들고 있던 것으로 바로 셈하고, 열려 있는 동안에는 따라간다(접고 펴기).
    remember(open) { if (open) { used = true; spot[0]?.around()?.let { anchor = it } }; open }
    // 자리를 차지하지 않고 부모 Box의 자리만 잰다.
    Layout(Modifier.onGloballyPositioned { me -> spot[0] = me; if (now) me.around()?.let { anchor = it } }) { _, _ -> layout(0, 0) {} }
    if (!used) return
    CvPortal(open, rememberCvPresence(open, CvMotion.quick(), tween(CvMotion.OUT))) { p ->
        CvBack(open, onDismiss)
        MenuSurface(anchor, place, title, width, open, onDismiss, p, content)
    }
}

@Composable
private fun MenuSurface(anchor: Rect, place: MenuPlace, title: String, width: Dp, open: Boolean, onDismiss: () -> Unit, p: CvPresence, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val c = Cv.colors
    var origin by remember { mutableStateOf(Offset.Zero) }
    val shape = remember { UnfoldShape() }
    val dismiss by rememberUpdatedState(onDismiss)
    val insets = WindowInsets.safeDrawing
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }.then(if (open) Modifier.pointerInput(Unit) { detectTapGestures { dismiss() } } else Modifier)) {
        Layout(
            content = {
                Column(
                    // 그림자는 다 펼친 모양 하나만 두고, 면이 거의 펼쳐진 뒤에 옅게 나타난다(펼치는 동안 다시 번지게 하지 않는다).
                    Modifier.dropShadow(MenuShape) { radius = 24.dp.toPx(); offset = Offset(0f, 4.dp.toPx()); color = Color.Black; alpha = 0.18f * smooth(0.6f, 1f, p.progress) }.graphicsLayer {
                        shape.p = p.progress
                        this.shape = shape
                        clip = true
                        alpha = (p.progress * 3f).coerceIn(0f, 1f)
                    }.background(c.menu).live(open).pointerInput(Unit) { detectTapGestures {} }
                        .semantics { paneTitle = title; isTraversalGroup = true; dismiss { dismiss(); true } }
                        .verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                ) { PanelLocals { content(onDismiss) } }
            },
        ) { ms, cons ->
            val a = anchor.translate(-origin)
            val margin = 12.dp.roundToPx()
            val left = margin + insets.getLeft(this, layoutDirection)
            val right = cons.maxWidth - margin - insets.getRight(this, layoutDirection)
            val top = 8.dp.roundToPx() + insets.getTop(this)
            val bottom = cons.maxHeight - margin - insets.getBottom(this)
            val w = width.roundToPx().coerceAtMost((right - left).coerceAtLeast(0))
            val m = ms.first().measure(Constraints(w, w, 0, (bottom - top).coerceAtLeast(0)))
            val s = if (place == MenuPlace.Block) blockMenu(a, IntSize(w, m.height), IntRect(left, top, right, bottom), 16.dp.roundToPx(), 44.dp.roundToPx(), 80.dp.roundToPx())
            else buttonMenu(a, IntSize(w, m.height), IntRect(left, top, right, bottom), 4.dp.roundToPx(), cons.maxWidth)
            shape.from(s.pivot)
            layout(cons.maxWidth, cons.maxHeight) { m.place(s.at) }
        }
    }
}

/** 메뉴를 놓을 자리([at], 왼쪽 위)와 펼쳐지는 기준점([pivot], 메뉴 안의 좌표). */
internal class MenuSeat(val at: IntOffset, val pivot: Offset)

/** 버튼 아래, 자리가 없으면 위. 버튼이 화면 오른쪽이면 오른끝을 맞춘다. [room] = 메뉴를 둘 수 있는 네모. */
internal fun buttonMenu(a: Rect, menu: IntSize, room: IntRect, gap: Int, width: Int): MenuSeat {
    val x = (if (a.center.x > width / 2f) a.right - menu.width else a.left).roundToInt().within(room.left, room.right - menu.width)
    val above = (a.top - gap - menu.height).roundToInt()
    val below = (a.bottom + gap).roundToInt()
    val y = (if (below + menu.height <= room.bottom || above < room.top) below else above).within(room.top, room.bottom - menu.height)
    return MenuSeat(IntOffset(x, y), edgePivot(a, x, y, menu))
}

/**
 * 누른 블록([a])의 위로 [gap], 자리가 없으면 아래로 [gap]. 위아래 모두 자리가 없으면(키보드가 떠 있을 때) 오른쪽 끝에 붙여
 * 블록의 얼굴과 글머리를 남기고, 세로는 보이는 블록의 가운데에 맞춘다. 넓은 블록([wide] 넘게 남음)에서는 [inset]만큼 들여 글에 맞춘다.
 */
internal fun blockMenu(a: Rect, menu: IntSize, room: IntRect, gap: Int, inset: Int, wide: Int): MenuSeat {
    val above = (a.top - gap - menu.height).roundToInt()
    val below = (a.bottom + gap).roundToInt()
    if (above < room.top && below + menu.height > room.bottom) {
        val seen = (a.top.coerceIn(room.top.toFloat(), room.bottom.toFloat()) + a.bottom.coerceIn(room.top.toFloat(), room.bottom.toFloat())) / 2
        val y = (seen - menu.height / 2f).roundToInt().within(room.top, room.bottom - menu.height)
        return MenuSeat(IntOffset((room.right - menu.width).coerceAtLeast(room.left), y), Offset(0f, (seen - y).coerceIn(0f, menu.height.toFloat())))
    }
    val x = (a.left + if (a.width > menu.width + wide) inset else 0).roundToInt().within(room.left, room.right - menu.width)
    val y = (if (above >= room.top) above else below).within(room.top, room.bottom - menu.height)
    return MenuSeat(IntOffset(x, y), edgePivot(a, x, y, menu))
}

private fun edgePivot(a: Rect, x: Int, y: Int, menu: IntSize) = Offset((a.center.x - x).coerceIn(0f, menu.width.toFloat()), if (y + menu.height / 2f < a.center.y) menu.height.toFloat() else 0f)
private fun Int.within(from: Int, to: Int): Int = coerceIn(from, to.coerceAtLeast(from))

private val MenuShape = RoundedCornerShape(24.dp)

/** 누른 자리에서 펼쳐지는 둥근 네모. 글은 제 크기로 있고 면만 넓어진다. */
internal class UnfoldShape : Shape {
    var p by mutableFloatStateOf(0f)
    private var pivot by mutableStateOf(Offset.Zero)
    fun from(o: Offset) { pivot = o }
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { 24.dp.toPx() }
        val t = p.coerceIn(0f, 1f)
        val k = 0.3f + 0.7f * t
        val l = pivot.x * (1 - k)
        val y0 = pivot.y * (1 - k)
        return Outline.Rounded(RoundRect(Rect(l, y0, l + size.width * k, y0 + size.height * k), CornerRadius(r)))
    }
}

// ── 시트 · 대화상자 ──

/**
 * 고르거나 짧게 적는 판. 접은 화면은 아래에서 올라오는 시트(손잡이를 끌어 닫음), 600–839는 폭 640까지,
 * 펼친 화면은 가운데 대화상자([dialogWidth], 오른쪽 위에 닫기). 도중에 접거나 펴도 쓰던 글이 남는다.
 * [half]면 접은 화면에서 절반 높이로 올라와 뒤가 보이고, 밀어 올리면 다 펼쳐진다(사이드 보기).
 * [scroll] = false면 속에 스스로 스크롤하는 목록을 둔다. [footer]는 늘 보이는 아래쪽 버튼(낮은 창에 키보드가 떠 있는 동안에는 속과 함께 넘긴다).
 * [scrollKey]가 바뀌면 속을 맨 위에서 다시 본다. 시트의 위 끝은 그대로 — 새 속이 짧아도 줄어들지 않는다.
 */
@Composable
fun CvSheet(
    open: Boolean,
    onDismiss: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    scroll: Boolean = true,
    dialogWidth: Dp = 540.dp,
    dismissable: Boolean = true,
    titleShown: Boolean = true,
    onBack: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    half: Boolean = false,
    scrollKey: Any? = null,
    content: @Composable ColumnScope.() -> Unit,
) = CvPortal(open, rememberCvPresence(open, CvMotion.slow(0.001f), CvMotion.normal(0.001f))) { p ->
    val c = Cv.colors
    val wide = Cv.frame.wide
    val reduced = Cv.reducedMotion
    val scope = rememberCoroutineScope()
    val rest = remember { SheetRest() }
    rest.calm = reduced
    // 낮은 창(접은 화면을 가로로)에 키보드까지 뜨면 남는 높이가 160쯤이라 입력란이 가려진다: 그동안만 위 여백을 줄이고 아래 버튼도 속과 함께 넘긴다.
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val typing by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    val tight = Cv.frame.short && typing
    val held = remember { intArrayOf(0) }
    val dismiss by rememberUpdatedState(onDismiss)
    val can by rememberUpdatedState(dismissable && open)
    CvBack(open) { if (onBack != null) onBack() else if (dismissable) onDismiss() }
    // 닫히는 도중에 다시 열면, 끌어 내려 닫던 시트도 쉬던 자리로 돌아온다.
    // 끌던 도중에 펴서 대화상자가 되었다가 다시 접을 때도.
    LaunchedEffect(open, wide) { if (open) rest.home() }
    // 올라오는 도중에 잡으면 거기서부터 손가락을 따라온다.
    suspend fun seize() {
        if (!can || p.settled || p.progress >= 1f) return
        val at = if (reduced) rest.y.value else rest.y.value + (rest.height - rest.y.value) * (1f - p.progress)
        p.finish(); rest.y.snapTo(at)
    }

    // 던지면 그쪽의 다음 자리, 살며시 놓으면 저절로 닿을 데서 가장 가까운 자리.
    val throwing = with(LocalDensity.current) { 400.dp.toPx() }
    suspend fun settle(v: Float) {
        val to = rest.next(v, throwing, can)
        if (to < rest.height) { rest.go(to, v); return }
        p.push = -v / (rest.height - rest.y.value).coerceAtLeast(1f)
        dismiss()
        // 저장하는 중이라 닫지 않는 시트는 제자리로 되돌아간다.
        withFrameNanos {}; withFrameNanos {}
        if (can) { p.push = 0f; rest.home() }
    }
    val nested = remember {
        object : NestedScrollConnection {
            // 올릴 때는 시트가 먼저 제자리로, 내릴 때는 목록이 맨 위에 닿은 뒤에 시트가 따라온다.
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0f || rest.y.value <= 0f) return Offset.Zero
                val used = available.y.coerceAtLeast(-rest.y.value)
                scope.launch { rest.y.snapTo((rest.y.value + used).coerceAtLeast(0f)) }
                return Offset(0f, used)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0f || source != NestedScrollSource.UserInput || !can) return Offset.Zero
                scope.launch { seize(); rest.y.snapTo(rest.y.value + available.y) }
                return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (rest.y.value <= 0f || rest.resting) return Velocity.Zero
                settle(available.y)
                return available
            }
        }
    }
    val pulled = remember { floatArrayOf(0f) }
    val handle = Modifier.draggable(
        // 끝을 넘겨 끌면 고무줄처럼 조금만 따라온다. 닫을 수 없는 시트는 아래로도.
        rememberDraggableState { d -> pulled[0] += d; val at = rubber(pulled[0], 0f, if (can) rest.height else 0f, throwing / 20f); scope.launch { rest.y.snapTo(at) } }, Orientation.Vertical, enabled = !wide,
        onDragStarted = { seize(); pulled[0] = rest.y.value }, onDragStopped = { settle(it) },
    )
    val shape = if (wide) PanelShape else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Box(Modifier.fillMaxSize()) {
        Scrim(p, open, if (wide) null else rest, if (dismissable) onDismiss else ({}))
        Box(
            Modifier.fillMaxSize().onSizeChanged { rest.room = it.height.toFloat() }.windowInsetsPadding(WindowInsets.ime.union(if (wide) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0))).padding(top = if (tight) 8.dp else if (wide) 24.dp else 56.dp, bottom = if (!wide) 0.dp else if (tight) 8.dp else 24.dp),
            contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter,
        ) {
            Column(
                modifier.widthIn(max = if (wide) dialogWidth else 640.dp).fillMaxWidth().then(if (wide) Modifier.padding(horizontal = 24.dp) else Modifier)
                    .onSizeChanged { size -> rest.measured(size.height.toFloat(), half && !wide) { to -> scope.launch(start = CoroutineStart.UNDISPATCHED) { rest.y.snapTo(to) } } }
                    // 위로 넘겨 끌 때 드러나는 아래쪽도 시트와 같은 색.
                    .then(if (wide || reduced) Modifier else Modifier.drawBehind { val y = rest.y.value; if (y < 0f) drawRect(c.sheet, Offset(0f, size.height + y - 1f), Size(size.width, 1f - y)) })
                    .graphicsLayer {
                        if (reduced) { alpha = p.progress; if (!wide) translationY = rest.y.value }
                        else if (wide) { alpha = p.progress.coerceIn(0f, 1f); scaleX = 0.96f + 0.04f * p.progress; scaleY = scaleX }
                        else translationY = rest.y.value + (size.height - rest.y.value) * (1f - p.progress)
                        this.shape = shape
                        clip = true
                    }
                    .background(c.sheet).live(open).pointerInput(Unit) { detectTapGestures {} }
                    .semantics { paneTitle = title; isTraversalGroup = true; if (dismissable) dismiss { dismiss(); true } }
                    .then(if (wide) Modifier else Modifier.nestedScroll(nested)),
            ) {
                val inner = tight && scroll && footer != null
                PanelLocals {
                    if (!wide) Box(handle.fillMaxWidth().then(if (half && open) Modifier.grip(rest) { to -> scope.launch { rest.go(to, 0f) } } else Modifier).padding(top = 8.dp, bottom = 12.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(36.dp, 4.dp).background(c.edge, CircleShape)) }
                    if (titleShown) Row(handle.fillMaxWidth().padding(start = if (onBack != null) 10.dp else 24.dp, end = 24.dp, top = if (wide) 16.dp else 0.dp).heightIn(min = if (wide) 48.dp else 40.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (onBack != null) IconBtn(Ic.Back, "뒤로", onBack)
                        Text(title, Modifier.weight(1f).semantics { heading() }, style = Cv.type.heading, color = c.on)
                        actions?.invoke(this)
                        if (wide && dismissable) IconBtn(Ic.Close, "닫기", onDismiss, Modifier.bleed(0.dp, 14.dp))
                    }
                    Column(
                        Modifier.weight(1f, fill = false).fillMaxWidth()
                            .then(if (scrollKey == null) Modifier else Modifier.layout { m, k ->
                                val box = m.measure(k.copy(minHeight = held[0].coerceIn(k.minHeight, k.maxHeight)))
                                held[0] = maxOf(held[0], box.height)
                                layout(box.width, box.height) { box.place(0, 0) }
                            })
                            .then(if (scroll) Modifier.verticalScroll(key(scrollKey) { rememberScrollState() }) else Modifier)
                            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = if (footer == null || inner) 24.dp else 8.dp),
                    ) {
                        content()
                        if (inner) Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { footer?.invoke(this) }
                        if ((footer == null || inner) && !wide) BottomInset()
                    }
                    if (footer != null && !inner) Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        footer()
                        if (!wide) BottomInset()
                    }
                }
            }
        }
    }
}

/** 끌지 않고 시트를 펼치고 줄이는 길(읽어 주기). 절반에서는 아래쪽 줄이 화면 밖에 있어 이것 없이는 닿지 못한다. */
private fun Modifier.grip(rest: SheetRest, go: (Float) -> Unit): Modifier = if (rest.halfAt <= 0f) this else semantics {
    val low = rest.low
    contentDescription = "시트 높이"
    stateDescription = if (low) "절반" else "전체"
    onClick(if (low) "전체로 펼치기" else "절반으로 줄이기") { go(if (low) 0f else rest.halfAt); true }
}

/** 아래에서 올라온 시트가 멈추는 자리. 0 = 다 펼침, [half] = 절반, [height] = 닫힘(모두 다 펼친 자리에서 내려간 px). */
@Stable
internal class SheetRest {
    val y = Animatable(0f)
    var height by mutableFloatStateOf(1f); private set
    /** 시트를 둘 수 있는 높이. */
    var room = 0f
    private var half by mutableFloatStateOf(0f)
    val halfAt: Float get() = half
    /** 절반 자리에 쉬는가. */
    var low by mutableStateOf(false); private set
    /** 동작 줄이기: 놓으면 자리를 바로 바꾼다. */
    var calm = false
    private var placed = false

    /** 막의 짙기: 쉬는 자리에서 1, 내려간 만큼 옅어진다. */
    val shade: Float get() = ((height - y.value) / (height - half).coerceAtLeast(1f)).coerceIn(0f, 1f)
    /** 쉬는 자리에 가만히 있는가(던진 손가락이 목록의 것인지 가린다). */
    val resting: Boolean get() = !y.isRunning && (y.value == 0f || y.value == half)

    /** 높이를 재면: 절반에서 시작하는 시트는 화면의 0.6만큼만 보이게 한다. 내용이 바뀌어 높이가 달라져도 보이는 만큼은 그대로다. */
    fun measured(now: Float, halved: Boolean, put: (Float) -> Unit) {
        height = now
        half = if (halved) (now - room * 0.6f).coerceAtLeast(0f) else 0f
        if (!placed) { placed = true; low = halved; put(half) } else if (low && !y.isRunning) put(half)
    }

    fun next(v: Float, throwing: Float, can: Boolean): Float {
        val stops = listOfNotNull(0f, half.takeIf { it > 0f }, height.takeIf { can })
        val at = y.value
        val ahead = if (abs(v) < throwing) stops else stops.filter { if (v < 0f) it < at else it > at }.ifEmpty { stops }
        val far = at + toss(v)
        return ahead.minBy { abs(it - far) }
    }

    /** 쉬던 자리로. 아직 재지 않은 시트는 [measured]가 놓는다. */
    suspend fun home() { if (placed) move(CvMotion.slow(0.5f), 0f) }

    suspend fun go(to: Float, v: Float) { low = half > 0f && to == half; move(CvMotion.drop(0.5f), v) }

    /** 가는 동안 속의 높이가 달라져 절반의 자리가 옮겨졌으면 거기까지 마저 간다. */
    private suspend fun move(by: AnimationSpec<Float>, v: Float) {
        val to = if (low) half else 0f
        if (calm) y.snapTo(to) else y.animateTo(to, by, v)
        val now = if (low) half else 0f
        if (now != to) y.snapTo(now)
    }
}

/** 제스처 막대의 자리. 키보드가 올라오면 0. */
@Composable
private fun BottomInset() {
    val nav = WindowInsets.navigationBars
    val ime = WindowInsets.ime
    Layout { _, c -> layout(c.minWidth, (nav.getBottom(this) - ime.getBottom(this)).coerceAtLeast(0)) {} }
}

/** 뒤를 덮는 막(검정 40%). 누르면 닫힌다. */
@Composable
private fun Scrim(p: CvPresence, active: Boolean, sheet: SheetRest? = null, onDismiss: () -> Unit) {
    val c = Cv.colors
    val dismiss by rememberUpdatedState(onDismiss)
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = p.progress.coerceIn(0f, 1f) * (sheet?.shade ?: 1f) }.background(c.scrim)
            .then(if (active) Modifier.pointerInput(Unit) { detectTapGestures { dismiss() } } else Modifier),
    )
}

// ── 확인 창 ──

/** 확인 창을 부르는 손잡이. 삭제 · 복원 · 숨기기 · 숨김 해제는 모두 이것을 거친다. */
@Stable
class CvConfirm internal constructor(private val seats: PressSeats? = null) {
    internal class Request(val title: String, val body: String, val action: String, val danger: Boolean, val single: Boolean = false, val cancel: String = "취소", val lead: (@Composable () -> Unit)? = null, internal val from: SeatNode? = null, val onConfirm: () -> Unit) {
        /** 하기로 했다: 누른 줄로 접히지 않고 그 자리에서 사라진다(그 줄이 없어질 수도 있다). */
        var done = false
    }
    internal var request by mutableStateOf<Request?>(null)

    /** [danger] = 빨강(삭제에만). 복원 · 숨기기 · 숨김 해제는 먹. [cancel] = 왼쪽 버튼의 글(실패를 알리는 창은 「닫기」). [lead] = 제목 앞의 그림(48). */
    fun ask(title: String, body: String, action: String, danger: Boolean = false, cancel: String = "취소", lead: (@Composable () -> Unit)? = null, onConfirm: () -> Unit) {
        request = Request(title, body, action, danger, cancel = cancel, lead = lead, from = seats?.fresh(), onConfirm = onConfirm)
    }
    /** 알려 주기만 하는 창: 「닫기」 하나. */
    fun tell(title: String, body: String) { request = Request(title, body, "닫기", danger = false, single = true, from = seats?.fresh()) {} }
    fun cancel() { request = null }
}

val LocalConfirm = staticCompositionLocalOf<CvConfirm> { error("OverlayHost 밖") }

@Composable
private fun ConfirmLayer(state: CvConfirm) {
    val now = state.request
    var last by remember { mutableStateOf<CvConfirm.Request?>(null) }
    if (now != null) last = now
    CvPortal(now != null, rememberCvPresence(now != null, if (now?.from != null) CvMotion.slow(0.001f) else CvMotion.quick(0.001f), if (last?.from != null && last?.done == false) CvMotion.normal(0.001f) else tween(CvMotion.OUT))) { p ->
        val r = last ?: return@CvPortal
        key(r) { ConfirmPanel(r, now != null, p) { if (state.request === r) state.cancel() } }
    }
}

@Composable
private fun ConfirmPanel(r: CvConfirm.Request, open: Boolean, p: CvPresence, close: () -> Unit) {
    val c = Cv.colors
    val guard = rememberGuard()
    val first = remember { FocusRequester() }
    val reduced = Cv.reducedMotion
    // 누른 줄에서 펼쳐지는 창: 줄의 네모가 창의 네모로 넓어지고, 그만두면 그 줄로 접힌다.
    val row = remember { if (reduced) null else r.from?.bounds() }
    var spot by remember { mutableStateOf(Offset.Zero) }
    CvBack(open, close)
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize()) {
        Scrim(p, open) { guard(close) }
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 32.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 400.dp).fillMaxWidth().onGloballyPositioned { spot = it.positionInWindow() }
                    .then(
                        if (row == null) Modifier.graphicsLayer { alpha = p.progress.coerceIn(0f, 1f); if (!reduced) { scaleX = 0.95f + 0.05f * p.progress; scaleY = scaleX } }.background(c.sheet, PanelShape)
                        else Modifier.unfold(row, { spot }, c.sheet, c.line) { if (r.done) 1f to p.progress else p.progress to 1f },
                    ).live(open).pointerInput(Unit) { detectTapGestures {} }
                    .semantics { paneTitle = r.title; isTraversalGroup = true; dismiss { close(); true } }
                    .padding(24.dp),
            ) {
                PanelLocals {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            r.lead?.invoke()
                            NameKept(r.title, Modifier.weight(1f))
                        }
                        if (r.body.isNotEmpty()) { Spacer(Modifier.size(16.dp)); Text(r.body, style = Cv.type.note, color = c.sub) }
                    }
                    Spacer(Modifier.size(24.dp))
                    if (r.single) PrimaryButton(r.action, { guard(close) }, Modifier.fillMaxWidth().focusRequester(first), pair = true)
                    else PairButtons(
                        { m -> SecondaryButton(r.cancel, { guard(close) }, m.focusRequester(first)) },
                        { m -> PrimaryButton(r.action, { guard { if (open && !r.done) { r.done = true; close(); r.onConfirm() } } }, m, danger = r.danger, pair = true) },
                    )
                }
            }
        }
    }
}

/**
 * 창의 면이 누른 줄([row], 창 기준)에서 제 크기로 넓어진다. 글은 면이 거의 펼쳐졌을 때 나타나고 늘어나지 않는다.
 * [at] = (펼친 정도, 전체 투명도).
 */
private fun Modifier.unfold(row: Rect, origin: () -> Offset, color: Color, line: Color, at: () -> Pair<Float, Float>): Modifier = graphicsLayer {
    alpha = at().second.coerceIn(0f, 1f)
}.drawWithCache {
    val path = Path()
    val ink = Paint()
    val edge = Stroke(1.dp.toPx())
    val own = Rect(Offset.Zero, size)
    onDrawWithContent {
        val p = at().first
        val r = lerp(row.translate(-origin()), own, p)
        val corner = CornerRadius((12 + 16 * p.coerceIn(0f, 1f)).dp.toPx())
        val seen = smooth(0f, 0.2f, p)
        drawRoundRect(color, r.topLeft, r.size, corner, alpha = seen)
        if (p < 1f) drawRoundRect(line, r.topLeft, r.size, corner, alpha = seen * (1 - smooth(0.5f, 1f, p)), style = edge)
        val words = smooth(0.55f, 0.95f, p)
        if (words <= 0f) return@onDrawWithContent
        if (words >= 1f && p >= 1f) return@onDrawWithContent drawContent()
        path.rewind(); path.addRoundRect(RoundRect(r, corner))
        ink.alpha = words
        clipPath(path) {
            drawIntoCanvas { it.saveLayer(own, ink) }
            this@onDrawWithContent.drawContent()
            drawIntoCanvas { it.restore() }
        }
    }
}

/**
 * 두 줄까지의 제목. 넘치면 「」 안의 이름 쪽을 줄인다 — 닫는 따옴표와 무엇을 하는지(「…」 삭제)는 끝까지 보인다.
 */
@Composable
private fun NameKept(text: String, modifier: Modifier) = BoxWithConstraints(modifier) {
    val style = Cv.type.heading
    val measure = rememberTextMeasurer(0)
    val width = constraints.maxWidth
    val shown = remember(text, width, style, measure) {
        fun fits(t: String) = !measure.measure(t, style, maxLines = 2, constraints = Constraints(maxWidth = width)).hasVisualOverflow
        val a = text.indexOf('「'); val b = text.lastIndexOf('」')
        if (fits(text) || a < 0 || b <= a + 1) text
        else {
            val head = text.substring(0, a + 1); val name = text.substring(a + 1, b); val tail = text.substring(b)
            var low = 1; var high = name.length - 1
            while (low < high) { val mid = (low + high + 1) / 2; if (fits(head + name.take(mid).trimEnd() + "…" + tail)) low = mid else high = mid - 1 }
            head + name.take(low).trimEnd() + "…" + tail
        }
    }
    Text(shown, Modifier.semantics { heading(); if (shown != text) contentDescription = text }, style = style, color = Cv.colors.on, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** 나란한 두 버튼: 같은 폭, 사이 8, 주 버튼은 오른쪽. 글이 커서 한 줄에 안 들어가면 위아래로(주 버튼이 위). */
@Composable
fun PairButtons(left: @Composable (Modifier) -> Unit, right: @Composable (Modifier) -> Unit, modifier: Modifier = Modifier) = Layout(
    content = { left(Modifier); right(Modifier) }, modifier.fillMaxWidth(),
) { ms, cons ->
    val gap = 8.dp.roundToPx()
    val half = (cons.maxWidth - gap) / 2
    if (ms.all { it.maxIntrinsicWidth(cons.maxHeight) <= half }) {
        val ps = ms.map { it.measure(Constraints(half, half)) }
        layout(cons.maxWidth, ps.maxOf { it.height }) { ps[0].place(0, 0); ps[1].place(cons.maxWidth - half, 0) }
    } else {
        val ps = ms.map { it.measure(Constraints(cons.maxWidth, cons.maxWidth)) }
        layout(cons.maxWidth, ps.sumOf { it.height } + gap) { ps[1].place(0, 0); ps[0].place(0, ps[1].height + gap) }
    }
}

// ── 알림 ──

/** 잠깐 뜨는 알림. 한 번에 하나. 4초, 되돌리기가 있으면 8초(읽어 주기를 쓰면 더 길게). */
@Stable
class CvNotice internal constructor(private val overlay: OverlayState) {
    /** [above] = 시트가 떠 있을 때 부른 알림은 시트 위에. 알림 뒤에 연 시트는 알림을 덮는다. */
    internal class Entry(val text: String, val action: String?, val above: Boolean, val done: String? = null, val brief: Boolean = false, val key: Any = Any(), val onAction: () -> Unit)
    internal var entry by mutableStateOf<Entry?>(null)
    /** 화면 아래의 막대(입력 막대 · 웹 연결 막대) 높이만큼 위로 띄운다. [NoticeRoom]이 정한다. */
    internal val rooms = mutableStateListOf<Room>()
    internal class Room(height: Dp) { var height by mutableStateOf(height) }

    /** 「되돌리기」를 누르면 같은 자리에서 글만 [undone]으로 바뀌어 잠깐 남는다. */
    fun show(text: String, action: String? = null, onAction: () -> Unit = {}) { entry = Entry(text, action, overlay.open, if (action == UNDO) undone(text) else null, onAction = onAction) }
    /** 알림의 버튼을 누름. */
    internal fun act(e: Entry) {
        if (entry !== e) return
        entry = e.done?.let { Entry(it, null, e.above, brief = true, key = e.key) {} }
        e.onAction()
    }
    /** [text]를 주면 그 알림일 때만 걷는다(남의 「되돌리기」는 두고). */
    fun clear(text: String? = null) { if (text == null || entry?.text == text) entry = null }
    /** 지금 알림이 떠 있는지. 알림과 자리가 겹치는 떠 있는 버튼이 비켜 준다. */
    val shown: Boolean get() = entry != null
    /** 지금 떠 있는 알림의 표. 잇따른 일을 한 알림에 모으는 쪽이, 제가 띄운 것이 아직 떠 있는지 본다. */
    val current: Any? get() = entry
}

private const val UNDO = "되돌리기"
/** 되돌리면 앞의 말이 그대로 살아나는 끝말. 「대사 삭제됨」 → 「대사 되돌림」. */
private val Undoable = setOf("삭제됨", "끊김", "뺌", "옮김", "변경됨", "저장됨")
/** 한 일의 이름을 남겨야 뜻이 뒤집히지 않는 끝말. 「숨김 해제됨」 → 「숨김 해제 되돌림」. */
private val Named = setOf("정렬됨", "해제됨", "복원됨", "보관됨", "숨김")

internal fun undone(text: String): String {
    val end = text.substringAfterLast(' ')
    val head = text.substringBeforeLast(' ', "")
    // 「이름」 뒤에 띄어 쓴 것만 대상의 이름이다. 붙여 쓴 것(「둘째 장」으로)은 간 곳이라 뺀다.
    val who = head.substringBeforeLast("」 ", "").let { if (it.isEmpty()) "" else "$it」 " }
    return when {
        end == "이동됨" -> "${who}이동 되돌림"
        end == "보냄" -> "${who}보내기 되돌림"
        end in Named -> (if (head.isEmpty()) "" else "$head ") + end.removeSuffix("됨") + " 되돌림"
        end in Undoable && head.isNotEmpty() -> "$head 되돌림"
        else -> "되돌림"
    }
}

val LocalNotice = staticCompositionLocalOf<CvNotice> { error("OverlayHost 밖") }

/** 이 화면의 아래쪽에는 [height] 높이의 막대가 있다. 알림이 그 위에 뜬다. */
@Composable
fun NoticeRoom(height: Dp) {
    val n = LocalNotice.current
    val room = remember { CvNotice.Room(height) }
    room.height = height
    DisposableEffect(n, room) { n.rooms += room; onDispose { n.rooms -= room } }
}

@Composable
private fun BoxScope.NoticeLayer(state: CvNotice) {
    val density = LocalDensity.current
    val e = state.entry
    var last by remember { mutableStateOf<CvNotice.Entry?>(null) }
    if (e != null) last = e
    val access: AccessibilityManager? = LocalAccessibilityManager.current
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(e, held) {
        if (e != null && !held) {
            val base = if (e.brief) 1200L else if (e.action != null) 8000L else 4000L
            delay(access?.calculateRecommendedTimeoutMillis(base, containsIcons = false, containsText = true, containsControls = e.action != null) ?: base)
            if (state.entry === e) state.clear()
        }
    }
    val p = rememberCvPresence(e != null, CvMotion.quick(0.001f), tween(CvMotion.IN))
    if (!p.present) return
    val shown = last ?: return
    // 미는 도중에 다른 까닭으로 걷히면 놓았다는 말이 오지 않는다 — 다음 알림의 시계가 멈춰 있지 않게.
    DisposableEffect(Unit) { onDispose { held = false } }
    val c = Cv.colors
    val reduced = Cv.reducedMotion
    val room = state.rooms.maxOfOrNull { it.height } ?: 0.dp
    // 옆으로 밀어 치운다: 던지거나 160 넘게 밀면 그쪽으로 나가고, 덜 밀면 제자리로.
    val scope = rememberCoroutineScope()
    val x = remember { Animatable(0f) }
    LaunchedEffect(shown.key) { x.snapTo(0f) }
    Box(
        Modifier.zIndex(if (shown.above) 2f else 0f).align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime)).padding(start = 24.dp, end = 24.dp, bottom = room + 12.dp).widthIn(max = 480.dp).fillMaxWidth()
            .graphicsLayer {
                translationX = x.value
                alpha = p.progress.coerceIn(0f, 1f) * (1f - 0.8f * (abs(x.value) / 420.dp.toPx()).coerceAtMost(1f))
                if (!reduced) translationY = NOTICE_RISE.toPx() * (1f - p.progress)
            }
            .draggable(
                rememberDraggableState { d -> scope.launch { x.snapTo(x.value + d) } }, Orientation.Horizontal,
                onDragStarted = { held = true },
                onDragStopped = { v ->
                    held = false
                    val far = with(density) { 160.dp.toPx() }; val fast = with(density) { 400.dp.toPx() }
                    val side = if (x.value < 0f) -1f else 1f
                    if (side * v > fast || (side * v > -fast / 4 && abs(x.value) > far)) {
                        x.animateTo(side * with(density) { 480.dp.toPx() }, if (reduced) tween(CvMotion.OUT) else CvMotion.slow(1f), v)
                        if (state.entry === e) state.clear()
                    } else x.animateTo(0f, if (reduced) tween(CvMotion.OUT) else CvMotion.drop(0.5f), v)
                },
            )
            .semantics { dismiss { state.clear(); true } },
    ) {
        // 새 알림이 오면 앞의 것은 위로 물러나며 옅어지고 새것이 올라온다. 되돌림의 글은 같은 알림 안에서 바뀐다.
        AnimatedContent(
            shown, Modifier.fillMaxWidth(), contentKey = { it.key }, label = "알림",
            transitionSpec = {
                val rise = with(density) { NOTICE_RISE.roundToPx() }; val leave = with(density) { 40.dp.roundToPx() }
                (if (reduced) fadeIn(tween(CvMotion.OUT)) togetherWith fadeOut(tween(CvMotion.OUT))
                else (fadeIn(tween(CvMotion.IN, 80)) + slideInVertically(tween(CvMotion.IN + 100, 80)) { rise }) togetherWith (fadeOut(tween(CvMotion.IN)) + slideOutVertically(tween(CvMotion.IN)) { -leave } + scaleOut(tween(CvMotion.IN), 0.96f)))
                    .using(SizeTransform(clip = false) { _, _ -> snap() })
            },
        ) { n ->
            Row(
                Modifier.fillMaxWidth().floating(PanelShape, c.on).pointerInput(Unit) { detectTapGestures {} }.heightIn(min = 56.dp).padding(start = 24.dp, end = 8.dp, top = 4.dp, bottom = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CvSwap(n.text, Modifier.weight(1f).padding(vertical = 8.dp), Alignment.CenterStart) { Text(it, Modifier.fillMaxWidth(), style = Cv.type.item, color = c.inv) }
                if (n.action != null) Box(Modifier.heightIn(min = 48.dp).tap(CircleShape, { state.act(n) }, onInk = true).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text(n.action, style = Cv.type.strong, color = c.inv, maxLines = 1)
                }
            }
        }
    }
}

private val NOTICE_RISE = 24.dp
