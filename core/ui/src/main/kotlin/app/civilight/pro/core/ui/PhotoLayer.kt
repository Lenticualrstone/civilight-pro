package app.civilight.pro.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Crumb
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvBack
import app.civilight.pro.core.designsystem.CvPortal
import app.civilight.pro.core.designsystem.TopBar
import kotlinx.coroutines.delay

/** [now]가 비어도 옅어져 사라질 때까지 마지막 것을 그려 둔다. 속에는 지금 열려 있는지를 함께 준다. */
@Composable
fun <T : Any> Lingering(now: T?, content: @Composable (T, open: Boolean) -> Unit) {
    var last by remember { mutableStateOf(now) }
    if (now != null) last = now
    LaunchedEffect(now == null) { if (now == null) { delay(500); last = null } }
    last?.let { key(it) { content(it, now != null) } }
}

/**
 * 사진만 보는 전체 화면(자르기 · 사진에서 색 고르기): 위 막대, 무대, 아래 버튼. 부른 시트 위를 덮는다.
 */
@Composable
internal fun PhotoLayer(
    open: Boolean,
    title: String,
    onCancel: () -> Unit,
    stageColor: Color,
    footer: @Composable RowScope.() -> Unit,
    info: (@Composable () -> Unit)? = null,
    error: String? = null,
    stage: @Composable BoxScope.() -> Unit,
) = CvPortal(open) { p ->
    val c = Cv.colors
    CvBack(open, onCancel)
    Box(Modifier.fillMaxSize().semantics { paneTitle = title; isTraversalGroup = true }) {
        Column(Modifier.fillMaxSize().graphicsLayer { alpha = p.progress.coerceIn(0f, 1f) }.background(c.bg).pointerInput(Unit) { detectTapGestures {} }) {
            TopBar(
                title, Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                crumbs = listOf(Crumb(title)), onBack = onCancel, line = false,
            )
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().background(stageColor), content = stage)
            Column(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                info?.invoke()
                if (error != null) Text(error, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Cv.type.caption, color = c.danger)
                Row(Modifier.widthIn(max = 540.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = footer)
            }
        }
    }
}
