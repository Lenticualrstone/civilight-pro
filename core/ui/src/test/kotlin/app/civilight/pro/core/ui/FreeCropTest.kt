package app.civilight.pro.core.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 비율을 정하지 않는 자르기: 어느 변을 끌어도 틀은 사진 안에 있고, 접고 펴도 고른 자리가 남는다. */
class FreeCropTest {
    private class Photo(override val width: Int, override val height: Int) : ImageBitmap {
        override val colorSpace: ColorSpace = ColorSpaces.Srgb
        override val hasAlpha = false
        override val config = ImageBitmapConfig.Argb8888
        override fun readPixels(buffer: IntArray, startX: Int, startY: Int, width: Int, height: Int, bufferOffset: Int, stride: Int) = Unit
        override fun prepareToDraw() = Unit
    }

    /** 화면의 사진은 500×250, 배율 0.5. */
    private fun crop(w: Int = 1000, h: Int = 500) = FreeCrop(Photo(w, h)).apply { place(Size(540f, 800f), 20f, 20f) }
    private fun FreeCrop.pull(g: Grip, x: Float, y: Float) = drag(g, cut, Offset(x, y), 48f)

    @Test fun `처음에는 사진 전체다`() {
        val c = crop()
        assertTrue(c.untouched)
        assertEquals(c.photo, c.frame)
        assertEquals(IntOffset.Zero to IntSize(1000, 500), c.pixels())
    }

    @Test fun `모서리를 끌면 가로와 세로가 따로 바뀐다`() {
        val c = crop()
        c.pull(Grip(right = true, bottom = true), -100f, -25f)
        assertEquals(Rect(0f, 0f, 800f, 450f), c.cut)
        c.pull(Grip(top = true), 300f, 50f)
        assertEquals(Rect(0f, 100f, 800f, 450f), c.cut)
        assertFalse(c.untouched)
    }

    @Test fun `사진 밖으로 나가거나 너무 작아지지 않는다`() {
        val c = crop()
        c.pull(Grip(left = true, top = true), -900f, -900f)
        assertEquals(Rect(0f, 0f, 1000f, 500f), c.cut)
        c.pull(Grip(left = true), 9000f, 0f)
        assertEquals(96f, c.cut.width, 0.01f)
        assertEquals(1000f, c.cut.right, 0.01f)
    }

    @Test fun `가운데를 끌면 크기는 그대로 자리만 옮긴다`() {
        val c = crop()
        c.pull(Grip(right = true, bottom = true), -250f, -125f)
        c.pull(Grip(), 9000f, 10f)
        assertEquals(Rect(500f, 20f, 1000f, 270f), c.cut)
    }

    @Test fun `접고 펴도 고른 자리가 남는다`() {
        val c = crop()
        c.pull(Grip(left = true), 60f, 0f)
        val was = c.cut
        c.place(Size(1200f, 700f), 20f, 20f)
        assertEquals(was, c.cut)
        assertEquals(c.photo.left + was.left * c.scale, c.frame.left, 0.01f)
    }

    @Test fun `아주 긴 사진과 아주 작은 사진도 자를 수 있다`() {
        for (c in listOf(crop(20, 2048), crop(2048, 12), crop(1, 1))) {
            c.pull(Grip(right = true, bottom = true), -5000f, -5000f)
            val (at, size) = c.pixels()
            assertTrue(size.width >= 1 && size.height >= 1)
            assertTrue(at.x + size.width <= c.src.width && at.y + size.height <= c.src.height)
        }
    }

    @Test fun `잡는 곳`() {
        val c = crop()
        val f = c.frame
        assertEquals(Grip(left = true, top = true), c.grip(f.topLeft - Offset(10f, 10f), 24f))
        assertEquals(Grip(bottom = true), c.grip(f.bottomCenter, 24f))
        assertEquals(Grip(), c.grip(f.center, 24f))
        assertNull(c.grip(f.topLeft - Offset(60f, 0f), 24f))
    }
}
