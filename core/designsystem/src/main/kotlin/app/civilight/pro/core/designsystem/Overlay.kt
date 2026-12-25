package app.civilight.pro.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/*
 * 떠 있는 것(시안 2쪽 「떠오르는 것」). 메뉴 · 시트 · 확인 창 · 알림을 따로 뜨는 창이 아니라 앱의 뿌리에 그린다.
 * 그래서 키보드가 내려가지 않고, 접고 펴도 쓰던 글이 남고, 앱과 웹에서 같은 모습 · 같은 움직임이다.
 */

@Stable
class OverlayState {
    internal class Entry {
        var locals by mutableStateOf<CompositionLocalContext?>(null)
        var content by mutableStateOf<@Composable () -> Unit>({})
    }
    internal val entries = mutableStateListOf<Entry>()
    /** 막는 것이 떠 있는가(뒤 화면의 읽어 주기 · 포커스를 멈춘다). */
    val open: Boolean get() = entries.isNotEmpty()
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
    val confirm = remember { CvConfirm() }
    val notice = remember { CvNotice(overlay) }
    CompositionLocalProvider(LocalOverlay provides overlay, LocalConfirm provides confirm, LocalNotice provides notice) {
        Box(modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize()
                    .focusProperties { onEnter = { if (overlay.open) cancelFocusChange() } }.focusGroup()
                    .then(if (overlay.open) Modifier.clearAndSetSemantics {} else Modifier),
            ) { content() }
            for (e in overlay.entries) key(e) { Box(Modifier.fillMaxSize().zIndex(1f)) { e.locals?.let { CompositionLocalProvider(it) { e.content() } } } }
            NoticeLayer(notice)
        }
        ConfirmLayer(confirm)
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
    DisposableEffect(overlay, entry) {
        entry.content = { body(presence) }
        overlay.entries += entry
        onDispose { overlay.entries -= entry }
    }
}

/** 열린 직후 0.3초의 누름은 버린다(두 번 두드리다 확인 창의 버튼까지 눌리는 일을 막는다). */
@Composable
private fun rememberGuard(): (() -> Unit) -> Unit {
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(300); ready = true }
    return { if (ready) it() }
}

@Composable
private fun PanelLocals(gutter: Dp = 24.dp, content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalContentColor provides Cv.colors.on, LocalTextStyle provides Cv.type.item, LocalCvGutter provides gutter, content = content,
)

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

/** 속을 마음대로 채우는 메뉴 면. */
@Composable
fun CvMenuPanel(open: Boolean, onDismiss: () -> Unit, place: MenuPlace = MenuPlace.Button, title: String = "메뉴", width: Dp = 240.dp, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    var anchor by remember { mutableStateOf(Rect.Zero) }
    // 자리를 차지하지 않고 부모 Box의 자리만 잰다.
    Layout(Modifier.onGloballyPositioned { me -> me.parentLayoutCoordinates?.takeIf { it.isAttached }?.let { p -> val o = p.positionInWindow(); anchor = Rect(o, Size(p.size.width.toFloat(), p.size.height.toFloat())) } }) { _, _ -> layout(0, 0) {} }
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
                    Modifier.graphicsLayer {
                        shape.p = p.progress
                        this.shape = shape
                        clip = true
                        shadowElevation = 10.dp.toPx() * p.progress
                        alpha = (p.progress * 3f).coerceIn(0f, 1f)
                    }.background(c.menu).pointerInput(Unit) { detectTapGestures {} }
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
            val gap = (if (place == MenuPlace.Block) 16.dp else 4.dp).roundToPx()
            val w = width.roundToPx().coerceAtMost((right - left).coerceAtLeast(0))
            val m = ms.first().measure(Constraints(w, w, 0, (bottom - top).coerceAtLeast(0)))
            val endAlign = place == MenuPlace.Button && a.center.x > cons.maxWidth / 2f
            val wantX = when {
                place == MenuPlace.Block -> a.left + (if (a.width > w + 80.dp.toPx()) 44.dp.toPx() else 0f)
                endAlign -> a.right - w
                else -> a.left
            }
            val x = wantX.roundToInt().coerceIn(left, (right - w).coerceAtLeast(left))
            val above = (a.top - gap - m.height).roundToInt()
            val below = (a.bottom + gap).roundToInt()
            val y = (if (place == MenuPlace.Block) (if (above >= top) above else below) else (if (below + m.height <= bottom || above < top) below else above))
                .coerceIn(top, (bottom - m.height).coerceAtLeast(top))
            shape.from(Offset((a.center.x - x).coerceIn(0f, w.toFloat()), if (y + m.height / 2f < a.center.y) m.height.toFloat() else 0f))
            layout(cons.maxWidth, cons.maxHeight) { m.place(x, y) }
        }
    }
}

/** 누른 자리에서 펼쳐지는 둥근 네모. 글은 제 크기로 있고 면만 넓어진다. */
private class UnfoldShape : Shape {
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
 * [scroll] = false면 속에 스스로 스크롤하는 목록을 둔다. [footer]는 늘 보이는 아래쪽 버튼.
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
    content: @Composable ColumnScope.() -> Unit,
) = CvPortal(open, rememberCvPresence(open, CvMotion.slow(0.001f), CvMotion.normal(0.001f))) { p ->
    val c = Cv.colors
    val wide = Cv.frame.wide
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    var height by remember { mutableFloatStateOf(1f) }
    val dismiss by rememberUpdatedState(onDismiss)
    val can by rememberUpdatedState(dismissable && open)
    CvBack(open) { if (onBack != null) onBack() else if (dismissable) onDismiss() }
    LaunchedEffect(open) { if (open) drag.snapTo(0f) }

    suspend fun settle(v: Float) {
        if (can && (drag.value > height * 0.35f || v > 1400f) && drag.value > 0f) dismiss() else drag.animateTo(0f, CvMotion.normal(), v)
    }
    val nested = remember {
        object : NestedScrollConnection {
            // 올릴 때는 시트가 먼저 제자리로, 내릴 때는 목록이 맨 위에 닿은 뒤에 시트가 따라온다.
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0f || drag.value <= 0f) return Offset.Zero
                val used = available.y.coerceAtLeast(-drag.value)
                scope.launch { drag.snapTo(drag.value + used) }
                return Offset(0f, used)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0f || source != NestedScrollSource.UserInput || !can) return Offset.Zero
                scope.launch { drag.snapTo(drag.value + available.y) }
                return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drag.value <= 0f) return Velocity.Zero
                settle(available.y)
                return available
            }
        }
    }
    val handle = Modifier.draggable(
        rememberDraggableState { d -> if (can) scope.launch { drag.snapTo((drag.value + d).coerceAtLeast(0f)) } }, Orientation.Vertical, enabled = !wide,
        onDragStopped = { settle(it) },
    )
    val shape = if (wide) PanelShape else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Box(Modifier.fillMaxSize()) {
        Scrim(p, open, if (dismissable) onDismiss else ({}))
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.ime.union(if (wide) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0))).padding(top = if (wide) 24.dp else 56.dp, bottom = if (wide) 24.dp else 0.dp),
            contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter,
        ) {
            val reduced = Cv.reducedMotion
            Column(
                modifier.widthIn(max = if (wide) dialogWidth else 640.dp).fillMaxWidth().then(if (wide) Modifier.padding(horizontal = 24.dp) else Modifier)
                    .onSizeChanged { height = it.height.toFloat() }
                    .graphicsLayer {
                        if (reduced) alpha = p.progress
                        else if (wide) { alpha = p.progress.coerceIn(0f, 1f); scaleX = 0.96f + 0.04f * p.progress; scaleY = scaleX }
                        else translationY = (size.height * (1f - p.progress) + drag.value).coerceAtLeast(0f)
                        this.shape = shape
                        clip = true
                    }
                    .background(c.sheet).pointerInput(Unit) { detectTapGestures {} }
                    .semantics { paneTitle = title; isTraversalGroup = true; if (dismissable) dismiss { dismiss(); true } }
                    .then(if (wide) Modifier else Modifier.nestedScroll(nested)),
            ) {
                PanelLocals {
                    if (!wide) Box(handle.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(36.dp, 4.dp).background(c.edge, CircleShape)) }
                    if (titleShown) Row(handle.fillMaxWidth().padding(start = if (onBack != null) 10.dp else 24.dp, end = 24.dp, top = if (wide) 16.dp else 0.dp).heightIn(min = if (wide) 48.dp else 40.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (onBack != null) IconBtn(Ic.Back, "뒤로", onBack)
                        Text(title, Modifier.weight(1f).semantics { heading() }, style = Cv.type.heading, color = c.on)
                        actions?.invoke(this)
                        if (wide && dismissable) IconBtn(Ic.Close, "닫기", onDismiss, Modifier.bleed(0.dp, 14.dp))
                    }
                    Column(
                        Modifier.weight(1f, fill = false).fillMaxWidth().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = if (footer == null) 24.dp else 8.dp),
                    ) {
                        content()
                        if (footer == null && !wide) BottomInset()
                    }
                    if (footer != null) Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        footer()
                        if (!wide) BottomInset()
                    }
                }
            }
        }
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
private fun Scrim(p: CvPresence, active: Boolean, onDismiss: () -> Unit) {
    val c = Cv.colors
    val dismiss by rememberUpdatedState(onDismiss)
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = p.progress.coerceIn(0f, 1f) }.background(c.scrim)
            .then(if (active) Modifier.pointerInput(Unit) { detectTapGestures { dismiss() } } else Modifier),
    )
}

// ── 확인 창 ──

/** 확인 창을 부르는 손잡이. 삭제 · 복원 · 숨기기 · 숨김 해제는 모두 이것을 거친다. */
@Stable
class CvConfirm {
    internal class Request(val title: String, val body: String, val action: String, val danger: Boolean, val single: Boolean = false, val cancel: String = "취소", val lead: (@Composable () -> Unit)? = null, val onConfirm: () -> Unit)
    internal var request by mutableStateOf<Request?>(null)

    /** [danger] = 빨강(삭제에만). 복원 · 숨기기 · 숨김 해제는 먹. [cancel] = 왼쪽 버튼의 글(실패를 알리는 창은 「닫기」). [lead] = 제목 앞의 그림(48). */
    fun ask(title: String, body: String, action: String, danger: Boolean = false, cancel: String = "취소", lead: (@Composable () -> Unit)? = null, onConfirm: () -> Unit) {
        request = Request(title, body, action, danger, cancel = cancel, lead = lead, onConfirm = onConfirm)
    }
    /** 알려 주기만 하는 창: 「확인」 하나. */
    fun tell(title: String, body: String) { request = Request(title, body, "확인", danger = false, single = true) {} }
    fun cancel() { request = null }
}

val LocalConfirm = staticCompositionLocalOf<CvConfirm> { error("OverlayHost 밖") }

@Composable
private fun ConfirmLayer(state: CvConfirm) {
    val now = state.request
    var last by remember { mutableStateOf<CvConfirm.Request?>(null) }
    if (now != null) last = now
    CvPortal(now != null, rememberCvPresence(now != null, CvMotion.quick(0.001f), tween(CvMotion.OUT))) { p ->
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
    CvBack(open, close)
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize()) {
        Scrim(p, open) { guard(close) }
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 32.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 400.dp).fillMaxWidth()
                    .graphicsLayer { alpha = p.progress.coerceIn(0f, 1f); if (!reduced) { scaleX = 0.95f + 0.05f * p.progress; scaleY = scaleX } }
                    .background(c.sheet, PanelShape).pointerInput(Unit) { detectTapGestures {} }
                    .semantics { paneTitle = r.title; isTraversalGroup = true; dismiss { close(); true } }
                    .padding(24.dp),
            ) {
                PanelLocals {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            r.lead?.invoke()
                            Text(r.title, Modifier.semantics { heading() }, style = Cv.type.heading, color = c.on)
                        }
                        if (r.body.isNotEmpty()) { Spacer(Modifier.size(16.dp)); Text(r.body, style = Cv.type.note, color = c.sub) }
                    }
                    Spacer(Modifier.size(24.dp))
                    if (r.single) PrimaryButton(r.action, { guard(close) }, Modifier.fillMaxWidth().focusRequester(first), pair = true)
                    else PairButtons(
                        { m -> SecondaryButton(r.cancel, { guard(close) }, m.focusRequester(first)) },
                        { m -> PrimaryButton(r.action, { guard { if (open) { close(); r.onConfirm() } } }, m, danger = r.danger, pair = true) },
                    )
                }
            }
        }
    }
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
    internal class Entry(val text: String, val action: String?, val above: Boolean, val onAction: () -> Unit)
    internal var entry by mutableStateOf<Entry?>(null)
    /** 화면 아래의 막대(입력 막대 · 웹 연결 막대) 높이만큼 위로 띄운다. [NoticeRoom]이 정한다. */
    internal val rooms = mutableStateListOf<Room>()
    internal class Room(height: Dp) { var height by mutableStateOf(height) }

    fun show(text: String, action: String? = null, onAction: () -> Unit = {}) { entry = Entry(text, action, overlay.open, onAction) }
    /** [text]를 주면 그 알림일 때만 걷는다(남의 「되돌리기」는 두고). */
    fun clear(text: String? = null) { if (text == null || entry?.text == text) entry = null }
    /** 지금 알림이 떠 있는지. 알림과 자리가 겹치는 떠 있는 버튼이 비켜 준다. */
    val shown: Boolean get() = entry != null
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
    val e = state.entry
    var last by remember { mutableStateOf<CvNotice.Entry?>(null) }
    if (e != null) last = e
    val access: AccessibilityManager? = LocalAccessibilityManager.current
    LaunchedEffect(e) {
        if (e != null) {
            val base = if (e.action != null) 8000L else 4000L
            delay(access?.calculateRecommendedTimeoutMillis(base, containsIcons = false, containsText = true, containsControls = e.action != null) ?: base)
            if (state.entry === e) state.clear()
        }
    }
    val p = rememberCvPresence(e != null, CvMotion.quick(0.001f), tween(CvMotion.IN))
    if (!p.present) return
    val shown = last ?: return
    val c = Cv.colors
    val reduced = Cv.reducedMotion
    val room = state.rooms.maxOfOrNull { it.height } ?: 0.dp
    Box(
        Modifier.zIndex(if (shown.above) 2f else 0f).align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime)).padding(start = 24.dp, end = 24.dp, bottom = room + 12.dp).widthIn(max = 480.dp).fillMaxWidth()
            .graphicsLayer { alpha = p.progress.coerceIn(0f, 1f); if (!reduced) translationY = 16.dp.toPx() * (1f - p.progress) },
    ) {
        CvSwap(shown, Modifier.fillMaxWidth()) { n ->
            Row(
                Modifier.fillMaxWidth().floating(PanelShape, c.on).pointerInput(Unit) { detectTapGestures {} }.heightIn(min = 56.dp).padding(start = 24.dp, end = 8.dp, top = 4.dp, bottom = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(n.text, Modifier.weight(1f).padding(vertical = 8.dp), style = Cv.type.item, color = c.inv)
                if (n.action != null) Box(Modifier.heightIn(min = 48.dp).tap(CircleShape, { if (state.entry === n) { state.clear(); n.onAction() } }, onInk = true).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text(n.action, style = Cv.type.strong, color = c.inv, maxLines = 1)
                }
            }
        }
    }
}
