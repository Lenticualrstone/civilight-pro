package app.civilight.pro.core.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.PopupProperties
import app.civilight.pro.core.effects.backdrop.BackdropMode
import app.civilight.pro.core.effects.backdrop.BackdropMotion
import app.civilight.pro.core.effects.backdrop.FrostCapture
import app.civilight.pro.core.effects.backdrop.backdropBehind
import app.civilight.pro.core.effects.backdrop.backdropScrim
import app.civilight.pro.core.effects.backdrop.canBlurBackdrop
import app.civilight.pro.core.effects.backdrop.frostSource
import app.civilight.pro.core.effects.backdrop.frostedPanel
import app.civilight.pro.core.effects.backdrop.rememberFrostCapture

/*
 * 창 · 아래 시트 · 메뉴의 뒤 배경 처리(설정 › 화면 효과 › 뒤 배경 처리, 탐정 시안 7판 · focus.py).
 * 앱 껍데기가 [OverlayBackdropHost]로 뒤 화면을 감싸고, 앱의 창 · 시트 · 메뉴는 모두 [CvAlertDialog] · [CvModalBottomSheet] · [CvDropdownMenu]를 쓴다.
 * - 어둡게만(처음 값): 지금과 같다 — 시트는 M3 스크림, 창은 창 어둡게, 메뉴는 없음. 아무것도 더하지 않는다.
 * - 배경 블러: 뒤 화면 16dp 흐림 + 먹 스크림 32%(앱 껍데기가 한 번 그림). API 31 미만이면 흐림 없이 40%. 창 · 시트 자체 어둡게는 끈다.
 * - 서리유리: 뒤 화면은 선명, 앞 면(창 · 시트 · 메뉴 바탕)이 반투명 종이 + 그 아래만 흐림. 스크림 없음.
 * 액체 은 · 금은 쓰지 않는다(앞 면은 종이 · 먹만).
 */

/** 열린 창 · 시트 · 메뉴 수와 서리유리용 뒤 화면 층. 앱에 하나. */
@Stable
class OverlayBackdrop internal constructor(internal val capture: FrostCapture) {
    var open by mutableIntStateOf(0)
        internal set
}

val LocalOverlayBackdrop = staticCompositionLocalOf<OverlayBackdrop?> { null }

/**
 * 앱 껍데기에 한 번: [content](뒤 화면) 위에 뒤 배경 처리를 건다. 창 · 시트 · 메뉴는 따로 떠 있는 창이라
 * 여기서는 뒤 화면 흐림 · 스크림 · 서리유리용 기록만 한다.
 */
@Composable
fun OverlayBackdropHost(fx: Fx, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val capture = rememberFrostCapture()
    val host = remember(capture) { OverlayBackdrop(capture) }
    val opening = host.open > 0
    val progress by animateFloatAsState(
        if (opening) 1f else 0f,
        if (fx.reduced) snap() else tween(if (opening) BackdropMotion.OPEN_MS else BackdropMotion.CLOSE_MS),
        label = "뒤 배경",
    )
    val mode = fx.backdrop
    androidx.compose.runtime.CompositionLocalProvider(LocalOverlayBackdrop provides host) {
        Box(modifier) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (mode == BackdropMode.Frosted) Modifier.frostSource(capture) else Modifier)
                    .backdropBehind(mode, progress),
            ) { content() }
            // 배경 블러의 스크림만 여기서(어둡게만은 각 부품이 지금처럼, 서리유리는 스크림 없음).
            if (mode == BackdropMode.Blur && progress > 0f) Box(Modifier.fillMaxSize().backdropScrim(mode, progress))
        }
    }
}

/** 열려 있는 동안 뒤 배경 처리를 켠다. */
@Composable
private fun RegisterOverlay() {
    val host = LocalOverlayBackdrop.current ?: return
    DisposableEffect(host) {
        host.open++
        onDispose { host.open-- }
    }
}

/** 지금 뒤 배경 모드(앱 껍데기 밖 — 미리보기 등 — 이면 어둡게만). */
@Composable
private fun overlayMode(): Pair<Fx?, BackdropMode> {
    val host = LocalOverlayBackdrop.current ?: return null to BackdropMode.DimOnly
    val fx = rememberFx()
    return fx to fx.backdrop
}

/** 앞 면 바탕: 서리유리면 반투명 종이 + 뒤 흐림, 아니면 null(부품의 바탕색 그대로). */
@Composable
private fun panelModifier(paper: Color, shape: Shape): Modifier? {
    val (fx, mode) = overlayMode()
    val host = LocalOverlayBackdrop.current
    if (fx == null || host == null || mode != BackdropMode.Frosted || !canBlurBackdrop) return null
    return Modifier.clip(shape).frostedPanel(mode, fx.frost, paper, host.capture)
}

/** 창(Dialog) 자체 어둡게: 어둡게만이면 그대로, 블러 · 서리유리면 끔(스크림은 앱 껍데기가 · 서리유리는 없음). */
@Composable
private fun DialogDim() {
    val (_, mode) = overlayMode()
    if (mode == BackdropMode.DimOnly) return
    ClearDialogDim()
}

/** M3 AlertDialog + 뒤 배경 처리. 매개변수는 M3와 같다. */
@Composable
fun CvAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    titleContentColor: Color = AlertDialogDefaults.titleContentColor,
    textContentColor: Color = AlertDialogDefaults.textContentColor,
    tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
    properties: DialogProperties = DialogProperties(),
) {
    RegisterOverlay()
    val panel = panelModifier(containerColor, shape)
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = { DialogDim(); confirmButton() },
        modifier = if (panel != null) modifier.then(panel) else modifier,
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        shape = shape,
        containerColor = if (panel != null) Color.Transparent else containerColor,
        iconContentColor = iconContentColor,
        titleContentColor = titleContentColor,
        textContentColor = textContentColor,
        tonalElevation = if (panel != null) 0.dp else tonalElevation,
        properties = properties,
    )
}

/** M3 ModalBottomSheet + 뒤 배경 처리. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CvModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.windowInsets },
    content: @Composable ColumnScope.() -> Unit,
) {
    RegisterOverlay()
    SheetEscape(onDismissRequest)
    // 웹의 넓은 창: 바닥 시트(휴대폰 관례) 대신 가운데 작은 창.
    if (LocalWebDesktop.current) { WebSheetDialog(onDismissRequest, containerColor, content); return }
    val (_, mode) = overlayMode()
    val panel = panelModifier(containerColor, shape)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = if (panel != null) modifier.then(panel) else modifier,
        sheetState = sheetState,
        shape = shape,
        containerColor = if (panel != null) Color.Transparent else containerColor,
        tonalElevation = if (panel != null) 0.dp else BottomSheetDefaults.Elevation,
        // 어둡게만 = M3 스크림 그대로. 블러는 앱 껍데기가 스크림을, 서리유리는 스크림 없음.
        scrimColor = if (mode == BackdropMode.DimOnly) BottomSheetDefaults.ScrimColor else Color.Transparent,
        contentWindowInsets = contentWindowInsets,
        content = content,
    )
}

/** M3 DropdownMenu + 뒤 배경 처리(열려 있는 동안만). */
@Composable
fun CvDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    scrollState: ScrollState = rememberScrollState(),
    properties: PopupProperties = PopupProperties(focusable = true),
    shape: Shape = MenuDefaults.shape,
    containerColor: Color = MenuDefaults.containerColor,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (expanded) RegisterOverlay()
    val panel = if (expanded) panelModifier(containerColor, shape) else null
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = if (panel != null) modifier.then(panel) else modifier,
        offset = offset,
        scrollState = scrollState,
        properties = properties,
        shape = shape,
        containerColor = if (panel != null) Color.Transparent else containerColor,
        tonalElevation = if (panel != null) 0.dp else MenuDefaults.TonalElevation,
        shadowElevation = MenuDefaults.ShadowElevation,
        content = content,
    )
}

/** 웹의 넓은 창에서 바닥 시트 대신 쓰는 가운데 창. 폭 560 안쪽, 높이는 창의 85%까지(넘치면 시트 안 목록이 스스로 스크롤). */
@Composable
private fun WebSheetDialog(onDismissRequest: () -> Unit, containerColor: Color, content: @Composable ColumnScope.() -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismissRequest,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            androidx.compose.ui.Modifier.fillMaxSize(),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            val maxH = maxHeight * 0.85f
            androidx.compose.material3.Surface(
                color = containerColor,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                tonalElevation = 0.dp,
                shadowElevation = 12.dp,
                modifier = androidx.compose.ui.Modifier.padding(24.dp).widthIn(max = 560.dp).heightIn(max = maxH),
            ) {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 20.dp, bottom = 8.dp), content = content)
            }
        }
    }
}
