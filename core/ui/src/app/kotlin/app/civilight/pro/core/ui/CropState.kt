package app.civilight.pro.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign

// 두 손가락 확대 · 끌어 옮기기 · 동그란 틀의 쓰임새는 uCrop(Yalantis, Apache-2.0)과 Compose-Cropper(SmartToolFactory, MIT)를
// 참고했다. 코드는 가져오지 않았고 Compose의 그림만으로 새로 써서 웹에서도 같은 셈으로 돈다.

/**
 * 사진 자르기의 셈. 보이는 자리와 저장하는 자리가 같은 [scale] · [offset]을 쓴다(보이는 그대로 저장).
 * 좌표: 틀의 가운데가 원점. [offset] = 그림 가운데가 틀 가운데에서 떨어진 거리(px).
 * 끄는 동안에는 끝을 조금 넘어가고(고무줄), 놓으면 [settle]이 틀 안에 꽉 차게 되돌린다.
 */
@Stable
internal class CropState(val src: ImageBitmap, val outW: Int, val outH: Int) {
    val aspect: Float = outW.toFloat() / outH

    /** 틀을 꽉 채우는 최소 배율에 곱하는 확대. 1..[MAX_ZOOM], 끄는 동안에는 조금 벗어난다. */
    var zoom by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    /** 무대 안의 틀 자리. */
    var frame by mutableStateOf(Rect.Zero)
        private set

    private val base: Float get() = if (frame.width <= 0f) 1f else max(frame.width / src.width, frame.height / src.height)
    /** 원본 픽셀 하나가 화면에서 차지하는 크기. */
    val scale: Float get() = base * zoom

    /** 접고 펴서 틀의 크기가 바뀌면 고른 자리도 같은 비율로 따라간다. */
    fun place(r: Rect) {
        if (r == frame) return
        val k = if (frame.width > 0f) r.width / frame.width else 1f
        frame = r
        offset = limit(offset * k, zoom)
        hold()
    }

    /** 그림이 늘 틀을 덮는 자리. */
    private fun limit(o: Offset, z: Float): Offset {
        val x = max(0f, (src.width * base * z - frame.width) / 2)
        val y = max(0f, (src.height * base * z - frame.height) / 2)
        return Offset(o.x.coerceIn(-x, x), o.y.coerceIn(-y, y))
    }

    // ── 손가락 ──
    private var rawZoom = 1f
    private var rawOffset = Offset.Zero
    private val run = Animatable(1f)

    /** 손을 댄 순간. 돌아가던 그림을 잡으면 그 자리에 선다. */
    fun hold() { rawZoom = zoom; rawOffset = offset }

    /** [pivot](틀 가운데 기준)을 축으로 [by]배, 이어서 [pan]만큼. [give] = 끝을 넘어갈 수 있는 거리. */
    fun move(pan: Offset, by: Float, pivot: Offset, give: Float) {
        val next = rawZoom * by
        rawOffset = pivot + (rawOffset - pivot) * by + pan
        rawZoom = next
        val z = 1f + rubber(next - 1f, 0f, MAX_ZOOM - 1f, 0.3f)
        // 고무줄로 덜 커진 만큼 자리도 덜 벌어진다.
        val o = pivot + (rawOffset - pivot) * (z / next)
        val rest = limit(o, z.coerceIn(1f, MAX_ZOOM))
        zoom = z
        offset = Offset(rest.x + stretch(o.x - rest.x, give), rest.y + stretch(o.y - rest.y, give))
    }

    /** 놓으면 앉을 자리. */
    private fun rest(toss: Offset = Offset.Zero): Pair<Float, Offset> {
        val z = zoom.coerceIn(1f, MAX_ZOOM)
        return z to limit(offset * (z / zoom) + toss, z)
    }

    suspend fun settle(spec: FiniteAnimationSpec<Float>, toss: Offset = Offset.Zero) { val (z, o) = rest(toss); go(z, o, spec) }

    /** 두 번 두드림 · 읽어 주기의 확대 · 축소. */
    suspend fun zoomTo(target: Float, pivot: Offset, spec: FiniteAnimationSpec<Float>) {
        val z = target.coerceIn(1f, MAX_ZOOM)
        go(z, limit(pivot + (offset - pivot) * (z / zoom), z), spec)
    }

    suspend fun panBy(by: Offset, spec: FiniteAnimationSpec<Float>) = settle(spec, by)

    private suspend fun go(z: Float, o: Offset, spec: FiniteAnimationSpec<Float>) {
        val z0 = zoom
        val o0 = offset
        if (z0 == z && o0 == o) return
        run.snapTo(0f)
        run.animateTo(1f, spec) { zoom = lerp(z0, z, value); offset = lerp(o0, o, value) }
        zoom = z; offset = o
        hold()
    }

    /** 틀 안을 [outW]×[outH]로 그린다. 동그란 틀이어도 네모로 저장한다(동그라미는 보여 줄 때 자른다). */
    fun render(): ImageBitmap {
        val (z, o) = rest()
        val k = outW / frame.width
        val s = base * z * k
        val out = ImageBitmap(outW, outH)
        Canvas(out).run {
            translate(outW / 2f + o.x * k - src.width * s / 2, outH / 2f + o.y * k - src.height * s / 2)
            scale(s, s)
            drawImage(src, Offset.Zero, Paint().apply { filterQuality = FilterQuality.High })
        }
        return out
    }

    companion object {
        const val MAX_ZOOM = 8f

        /** [over]만큼 넘어갔을 때 실제로 움직이는 거리. 멀수록 덜 움직이고 [give]를 넘지 않는다. */
        fun stretch(over: Float, give: Float): Float = if (over == 0f || give <= 0f) 0f else sign(over) * give * (1f - 1f / (abs(over) * 0.55f / give + 1f))
        fun rubber(v: Float, min: Float, max: Float, give: Float): Float { val c = v.coerceIn(min, max); return c + stretch(v - c, give) }
    }
}
