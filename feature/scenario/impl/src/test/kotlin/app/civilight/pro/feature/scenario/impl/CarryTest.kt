package app.civilight.pro.feature.scenario.impl

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 사이드바로 끌기와 표의 모양의 셈. */
class CarryTest {
    private val seats = mapOf<Any, Rect>("2장" to Rect(20f, 200f, 240f, 248f), "3장" to Rect(20f, 248f, 240f, 296f))

    @Test fun `왼쪽으로 예순넷 넘게 오거나 사이드바에 들면 카드가 되고 돌아오면 풀린다`() {
        assertFalse(nearSide(false, false, -60f)); assertTrue(nearSide(false, false, -65f))
        assertTrue(nearSide(true, false, -50f)); assertFalse(nearSide(true, false, -39f))
        assertTrue(nearSide(false, true, 0f))
    }

    @Test fun `손가락 아래의 줄만 받는다`() {
        assertEquals("2장", seatAt(Offset(130f, 247f), seats)); assertEquals("3장", seatAt(Offset(130f, 248f), seats))
        // 사이드바의 왼쪽 여백에 있어도 줄의 높이면 그 줄.
        assertEquals("2장", seatAt(Offset(4f, 210f), seats))
        assertNull(seatAt(Offset(241f, 210f), seats)); assertNull(seatAt(Offset(100f, 300f), seats))
    }

    @Test fun `던진 만큼 세고 하나를 넘지 않는다`() {
        assertEquals(0.55f, landPower(0f)); assertEquals(1f, landPower(9000f))
    }

    @Test fun `가는 줄의 모서리는 굵기의 반을 넘지 않는다`() {
        val d = Density(1f)
        assertEquals(20f, markOutline(Rect(0f, 0f, 200f, 44f), true, d).topRightCornerRadius.x); assertEquals(4f, markOutline(Rect(0f, 0f, 200f, 44f), true, d).topLeftCornerRadius.x)
        assertEquals(1f, markOutline(Rect(17f, 0f, 19f, 24f), false, d).topRightCornerRadius.x)
    }
}
