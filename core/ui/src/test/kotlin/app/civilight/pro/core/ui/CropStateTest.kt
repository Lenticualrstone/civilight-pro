package app.civilight.pro.core.ui

import androidx.compose.animation.core.snap
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 자르기의 셈: 어떻게 움직여도 놓으면 그림이 틀을 덮고, 접고 펴도 고른 자리가 남는다. */
class CropStateTest {
    private class Photo(override val width: Int, override val height: Int) : ImageBitmap {
        override val colorSpace: ColorSpace = ColorSpaces.Srgb
        override val hasAlpha = false
        override val config = ImageBitmapConfig.Argb8888
        override fun readPixels(buffer: IntArray, startX: Int, startY: Int, width: Int, height: Int, bufferOffset: Int, stride: Int) = Unit
        override fun prepareToDraw() = Unit
    }

    private object Clock : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R = onFrame(0L)
    }

    private fun square(size: Float) = Rect(48f, 100f, 48f + size, 100f + size)
    private fun crop(w: Int = 480, h: Int = 600, size: Float = 400f) = CropState(Photo(w, h), 512, 512).apply { place(square(size)) }

    private fun CropState.covers(): Boolean {
        val x = src.width * scale / 2 - frame.width / 2
        val y = src.height * scale / 2 - frame.height / 2
        return abs(offset.x) <= x + 0.01f && abs(offset.y) <= y + 0.01f
    }

    @Test fun `처음에는 틀을 꽉 채운다`() {
        val c = crop()
        assertEquals(400f / 480f, c.scale, 0.0001f)
        assertEquals(Offset.Zero, c.offset)
        assertTrue(c.covers())
    }

    @Test fun `끝을 넘겨 끌면 조금만 넘어가고 놓으면 돌아온다`() = runBlocking(Clock) {
        val c = crop()
        c.hold()
        c.move(Offset(900f, 900f), 1f, Offset.Zero, give = 110f)
        assertTrue(c.offset.x in 1f..110f)
        assertTrue(c.offset.y in 50f..160f)
        c.settle(snap())
        assertEquals(0f, c.offset.x, 0.01f)
        assertEquals(50f, c.offset.y, 0.01f)
        assertTrue(c.covers())
    }

    @Test fun `더 줄이거나 지나치게 키워도 놓으면 한도 안`() = runBlocking(Clock) {
        val c = crop()
        c.hold()
        c.move(Offset.Zero, 0.2f, Offset.Zero, give = 110f)
        assertTrue(c.zoom < 1f && c.zoom > 0.6f)
        c.settle(snap())
        assertEquals(1f, c.zoom, 0.0001f)
        c.move(Offset.Zero, 40f, Offset(30f, 40f), give = 110f)
        assertTrue(c.zoom > CropState.MAX_ZOOM)
        c.settle(snap())
        assertEquals(CropState.MAX_ZOOM, c.zoom, 0.0001f)
        assertTrue(c.covers())
    }

    @Test fun `확대할 때 손가락 사이의 자리는 움직이지 않는다`() {
        val c = crop()
        val pivot = Offset(60f, -40f)
        val before = (pivot - c.offset) / c.scale
        c.hold()
        c.move(Offset.Zero, 2f, pivot, give = 110f)
        val after = (pivot - c.offset) / c.scale
        assertEquals(before.x, after.x, 0.01f)
        assertEquals(before.y, after.y, 0.01f)
    }

    @Test fun `접고 펴서 틀이 커져도 고른 자리는 그대로`() {
        val c = crop()
        c.hold()
        c.move(Offset(-50f, 20f), 2f, Offset.Zero, give = 110f)
        val before = c.offset / c.scale
        c.place(square(700f))
        val after = c.offset / c.scale
        assertEquals(before.x, after.x, 0.01f)
        assertEquals(before.y, after.y, 0.01f)
        assertTrue(c.covers())
    }
}
