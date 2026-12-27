package app.civilight.pro.core.effects.light

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.roundToInt

/** 한 칸의 크기(dp). 시안의 멈춘 그림과 같다. */
private const val CELL = 4

/** 셰이더를 못 쓰는 기기의 멈춘 빛: 같은 식을 낮은 해상도로 한 번만 셈한 그림. 크기가 바뀌는 동안은 앞의 그림을 늘려 쓴다. */
@Composable
internal fun rememberStill(palette: LightPalette, dark: Boolean, tm: Double, k: Float, size: () -> IntSize, veil: (Float) -> LightVeil): State<ImageBitmap?> {
    val density = LocalDensity.current.density
    return produceState(null as ImageBitmap?, palette, dark, k, density) {
        var made = false
        snapshotFlow(size).collectLatest { s ->
            if (s.width <= 0 || s.height <= 0) return@collectLatest
            if (made) delay(80)   // 크기가 이어서 바뀌는 동안은 셈을 미룬다. 색 · 밝기가 바뀐 때는 바로
            made = true
            value = withContext(Dispatchers.Default) { still(s.width / density, s.height / density, palette, dark, tm, k, veil(s.height / density)) }
        }
    }
}

private fun still(w: Float, h: Float, palette: LightPalette, dark: Boolean, tm: Double, k: Float, veil: LightVeil): ImageBitmap {
    val f = LightField()
    f.frame(w, h, tm, dark, palette, LightPose().apply { this.k = k })
    val cols = ceil(w / CELL).toInt()
    val rows = ceil(f.reach / CELL).toInt()
    val image = ImageBitmap(cols, rows)
    val canvas = Canvas(image)
    val paint = Paint().apply { blendMode = BlendMode.Src; isAntiAlias = false }
    val c = FloatArray(4)
    for (j in 0 until rows) for (i in 0 until cols) {
        val x = (i + .5f) * CELL
        val y = h - (rows - j - .5f) * CELL
        f.still(x, y, c)
        val a = c[3] * veil.at(x, y, w, h)
        if (a < .002f) continue
        val grain = ((i * 7 + j * 13) % 16 / 16f - .47f) / 255   // 낮은 짙기에서 층이 보이지 않게
        fun tone(v: Float) = (v + grain).coerceIn(0f, 1f)
        paint.color = Color(tone(c[0]), tone(c[1]), tone(c[2]), tone(a))
        canvas.drawRect(Rect(i.toFloat(), j.toFloat(), i + 1f, j + 1f), paint)
    }
    return image
}

/** 멈춘 그림을 [w] × [h](dp) 종이의 바닥에 맞춰 늘려 그린다. */
internal fun DrawScope.drawStill(image: ImageBitmap, w: Float, h: Float, alpha: Float) {
    val tall = (image.height * CELL * density).roundToInt()
    drawImage(image, dstOffset = IntOffset(0, (h * density).roundToInt() - tall), dstSize = IntSize((w * density).roundToInt(), tall), alpha = alpha)
}
