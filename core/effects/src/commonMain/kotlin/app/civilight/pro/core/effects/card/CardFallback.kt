package app.civilight.pro.core.effects.card

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.civilight.pro.core.effects.hourglass.HourglassColors
import app.civilight.pro.core.effects.hourglass.HourglassLayout
import kotlin.math.min

/** 대체(API 29–32): 깎인 팔각 판에 그림 + 판 두 장 윤곽(정지 그림). */
@Composable
internal fun CardFallback(modifier: Modifier, img: ImageBitmap, engraved: Boolean, layout: HourglassLayout) {
    Canvas(modifier) {
        val nr = min(size.width * 1.55f, size.height) * layout.cardScale
        val cx = size.width / 2; val cy = size.height * .47f
        fun oct(hw: Float, hh: Float, c: Float, dx: Float = 0f, dy: Float = 0f) = Path().apply {
            moveTo(cx + dx - hw + c, cy + dy - hh); lineTo(cx + dx + hw - c, cy + dy - hh); lineTo(cx + dx + hw, cy + dy - hh + c)
            lineTo(cx + dx + hw, cy + dy + hh - c); lineTo(cx + dx + hw - c, cy + dy + hh); lineTo(cx + dx - hw + c, cy + dy + hh)
            lineTo(cx + dx - hw, cy + dy + hh - c); lineTo(cx + dx - hw, cy + dy - hh + c); close()
        }
        val hw = .66f * nr; val hh = .96f * nr; val c = .105f * nr
        drawPath(oct(hw, hh, c, .055f * nr, .065f * nr), Color.White.copy(alpha = .35f), style = Stroke(1.2f * density))
        val front = oct(hw, hh, c)
        drawPath(front, Color.White.copy(alpha = .05f))
        if (!engraved) {
            val inner = oct(hw - .08f * nr, hh - .08f * nr, (.105f - .08f * .5858f) * nr)
            clipPath(inner) {
                val iw = 2 * (hw - .08f * nr); val ih = 2 * (hh - .08f * nr)
                drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset((cx - iw / 2).toInt(), (cy - ih / 2).toInt()), IntSize(iw.toInt(), ih.toInt()))
            }
        }
        drawPath(front, Brush.linearGradient(listOf(Color.White.copy(alpha = .9f), Color.White.copy(alpha = .25f)), Offset(cx - hw, cy - hh), Offset(cx + hw, cy + hh)), style = Stroke(1.5f * density))
    }
}

/** 대체(API 29–32) 뒤 무대: 먹 바탕 + 광원 색 번짐. */
@Composable
internal fun BackFallback(modifier: Modifier, colors: HourglassColors, lit: Float) {
    Canvas(modifier) {
        drawRect(Brush.radialGradient(listOf(Color(0xFF1A1A1C), Color(0xFF0B0B0C)), center, size.maxDimension * .7f))
        val r = min(size.width, size.height) * .7f
        drawCircle(Brush.radialGradient(listOf(colors.light.copy(alpha = .22f * (.3f + .7f * lit)), Color.Transparent), Offset(size.width / 2, size.height * .47f), r), r, Offset(size.width / 2, size.height * .47f))
    }
}
