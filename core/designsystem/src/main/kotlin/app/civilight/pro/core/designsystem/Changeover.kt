package app.civilight.pro.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException

/**
 * 화면 전체의 모양(테마 · 밝기 · 글꼴)이 바뀔 때: 앞 모습의 그림 한 장을 위에 얹어 옅어지게 한다. 색마다 따로 움직이지 않으므로 화면은 한 번만 다시 그린다.
 * 바뀌는 도중에 또 바꾸면 보이던 그대로를 다시 앞 모습으로 삼는다. [target]이 바뀌면 [content]는 그림을 뜬 다음 프레임에 새 값을 받는다.
 */
@Composable
fun <T> CvChangeover(target: T, content: @Composable (T) -> Unit) {
    var shown by remember { mutableStateOf(target) }
    var before by remember { mutableStateOf<ImageBitmap?>(null) }
    var taking by remember { mutableStateOf(false) }
    val fade = remember { Animatable(0f) }
    val layer = rememberGraphicsLayer()
    val calm = rememberSystemReducedMotion()
    LaunchedEffect(target) {
        if (target == shown && before == null) return@LaunchedEffect
        if (target != shown) {
            try {
                taking = true
                withFrameNanos {}; withFrameNanos {}
                before = layer.toImageBitmap()
                fade.snapTo(1f)
            } catch (e: CancellationException) { throw e } catch (_: Exception) { before = null } finally { taking = false }
            shown = target
        }
        fade.animateTo(0f, if (calm) tween(CvMotion.OUT) else CvMotion.normal(0.004f))
        before = null
    }
    Box(
        Modifier.fillMaxSize().drawWithContent {
            val seen: DrawScope.() -> Unit = {
                this@drawWithContent.drawContent()
                // 옅어지는 도중에 접거나 펴면 앞 그림은 크기가 맞지 않는다.
                before?.takeIf { it.width == size.width.roundToInt() && it.height == size.height.roundToInt() }?.let { drawImage(it, alpha = fade.value.coerceIn(0f, 1f)) }
            }
            if (taking) { layer.record(block = seen); drawLayer(layer) } else seen()
        },
    ) { content(shown) }
}
