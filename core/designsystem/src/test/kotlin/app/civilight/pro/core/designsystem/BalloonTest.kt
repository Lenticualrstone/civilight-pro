package app.civilight.pro.core.designsystem

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class BalloonTest {
    // 화면 400 × 800, 끝에서 12. 누른 것은 폭 8, 줄 높이 28.
    private fun place(x: Float, y: Float, need: Float, bottom: Float = 788f) =
        Rect(x, y, x + 8f, y + 28f).let { balloonPlace(it, it, need, 320f, 12f, 388f, 12f, bottom, 8f) }

    @Test fun `가운데에 맞추되 끝에서 12 안쪽`() {
        assertEquals(44f, place(200f, 100f, 56f).left, 0f)
        assertEquals(12f, place(30f, 100f, 56f).left, 0f)
        assertEquals(68f, place(380f, 100f, 56f).left, 0f)
    }

    @Test fun `아래 먼저, 모자라면 위`() {
        place(200f, 100f, 56f).let { assertEquals(true, it.below); assertEquals(136f, it.y, 0f); assertEquals(56f, it.height, 0f) }
        place(200f, 740f, 56f).let { assertEquals(false, it.below); assertEquals(732f, it.y, 0f) }
    }

    @Test fun `둘 다 모자라면 넓은 쪽에서 안에서 넘긴다`() {
        // 낮은 창: 위 80, 아래 36.
        place(200f, 100f, 176f, bottom = 172f).let { assertEquals(false, it.below); assertEquals(80f, it.height, 0f) }
        place(200f, 20f, 176f, bottom = 172f).let { assertEquals(true, it.below); assertEquals(116f, it.height, 0f) }
    }
}
