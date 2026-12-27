package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.civilight.pro.core.designsystem.LocalOverlay
import app.civilight.pro.core.ui.imeTargetBottom
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** 화면 키보드가 올라오지 않는 것으로 볼 때까지(ms). [EndWithKeyboard]가 쓰기를 마치는 때(250)보다 늦다. */
private const val NoKeyboard = 400L

/**
 * 화면의 맨 아래: 키보드의 여백 하나, 그 위에 막대([bar], 없으면 null). 키보드가 오르내릴 때 막대와 여백이 한 몸으로 움직여
 * 이 자리의 높이가 끊기지 않는다. 키보드를 내리면 막대는 끝까지 함께 내려간 뒤에 사라진다.
 * [stays] = 쓰기를 마친 막대를 키보드가 내려가는 동안 남겨 둘지. 그동안([content]의 live = false)은 눌리지 않는다.
 */
@Composable
internal fun <T : Any> KeyboardDock(bar: T?, stays: (T) -> Boolean, modifier: Modifier = Modifier, content: @Composable (T, live: Boolean) -> Unit) {
    val density = LocalDensity.current
    val overlay = LocalOverlay.current
    val ime = WindowInsets.ime
    val to = imeTargetBottom()
    val up by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    val ride = remember { BarRide() }
    // 물리 키보드처럼 화면 키보드 없이 쓰는 중.
    var bare by remember { mutableStateOf(false) }
    // 막대는 끝났는데 키보드가 내려가지 않는다(다른 칸이 쓰고 있다).
    var kept by remember { mutableStateOf(false) }
    LaunchedEffect(bar != null, to > 0, overlay.open) {
        kept = false
        if (bar == null) { bare = false; if (to > 0) { delay(NoKeyboard); kept = true } }
        else if (to > 0) bare = false
        else if (!overlay.open && !bare) { delay(NoKeyboard); bare = true }
    }
    val last = remember { mutableListOf<T>() }
    val shown = bar ?: last.firstOrNull()?.takeIf { up && !kept && stays(it) }
    SideEffect { last.clear(); if (shown != null) last += shown }
    Layout(
        content = {
            if (shown != null) Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars).then(if (bar != null) Modifier else Modifier.idle())) { content(shown, bar != null) }
        },
        modifier = modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.ime).clipToBounds(),
    ) { ms, c ->
        val seen = ride.at(ime.getBottom(this), to, bare)
        val p = ms.firstOrNull()?.measure(c.copy(minHeight = 0))
        layout(c.maxWidth, ((p?.height ?: 0) * seen).roundToInt()) { p?.place(0, 0) }
    }
}

private fun Modifier.idle(): Modifier = clearAndSetSemantics {}.pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
}

/** 막대가 키보드 위로 나온 만큼(0–1). 화면 키보드의 높이만 따르므로 저 혼자 움직이지 않는다. */
internal class BarRide {
    /** 키보드가 다 올라왔다. 그 뒤로는 키보드의 높이가 바뀌어도(이모지 판) 막대는 다 나와 있다. */
    private var full = false
    /** 막대가 다 나오는 키보드의 높이. */
    private var top = 0

    /** [ime] = 지금 높이, [to] = 키보드가 갈 높이(내려가는 중이면 0), [bare] = 화면 키보드 없이 쓰는 중. */
    fun at(ime: Int, to: Int, bare: Boolean): Float {
        if (bare) { full = true; top = maxOf(ime, to); return 1f }
        if (to > 0) {
            if (ime >= to) full = true
            top = if (full) ime else to
        } else full = false
        return if (full) 1f else if (top <= 0) 0f else (ime.toFloat() / top).coerceIn(0f, 1f)
    }
}
