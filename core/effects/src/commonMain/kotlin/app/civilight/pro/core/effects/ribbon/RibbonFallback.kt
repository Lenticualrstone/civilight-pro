package app.civilight.pro.core.effects.ribbon

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.sin

/** API 29–32 대체 — 금 그라디언트 곡선 한 줄(정지 그림). */
@Composable
internal fun RibbonFallback(modifier: Modifier) {
    Canvas(modifier) {
        drawRect(Brush.radialGradient(listOf(Color(0xFF1A1A1C), Color(0xFF0B0B0C)), center, size.maxDimension * .7f))
        val W = size.width; val H = size.height
        val path = Path()
        for (i in 0..80) {
            val s = i / 80f * 6.2832f * .9f + .5f
            val x = W * .5f + W * .36f * sin(s); val y = H * .46f + H * .2f * sin(2 * s + .7f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Brush.linearGradient(listOf(Color(0xFF8A6A2E), Color(0xFFF4D58A), Color(0xFFB08A3C), Color(0xFFFFE7A8)), Offset(0f, 0f), Offset(W, H)),
            style = Stroke(H * .045f, cap = StrokeCap.Round))
    }
}
