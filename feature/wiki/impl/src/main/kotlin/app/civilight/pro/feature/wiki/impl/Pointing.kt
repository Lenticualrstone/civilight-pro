package app.civilight.pro.feature.wiki.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import app.civilight.pro.core.designsystem.CvMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 막 만들거나 옮긴 줄 하나를 옅은 바탕으로 한 번 짚는다. 화면이 들고 있어, 넘겨서 줄이 나갔다 들어와도 다시 짚지 않는다. */
@Stable
internal class Pointing(private val scope: CoroutineScope) {
    private var id by mutableStateOf<String?>(null)
    private val shown = Animatable(0f)
    private var job: Job? = null

    fun at(row: String) {
        job?.cancel()
        job = scope.launch { id = row; shown.snapTo(1f); delay(CvMotion.POINT); shown.animateTo(0f, CvMotion.vanish()); id = null }
    }

    /** 그리기 단계에서 읽는다. */
    fun seen(row: String): Float = if (id == row) shown.value else 0f
}

@Composable
internal fun rememberPointing(): Pointing { val scope = rememberCoroutineScope(); return remember { Pointing(scope) } }

internal fun Modifier.pointed(by: Pointing, row: String, color: Color, shape: Shape): Modifier = drawBehind {
    val a = by.seen(row)
    if (a > 0f) drawOutline(shape.createOutline(size, layoutDirection, this), color, alpha = a)
}
