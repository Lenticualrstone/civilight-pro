package app.civilight.pro.core.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 접은 화면 475 × 751에서 메뉴(폭 240)가 놓이는 자리. 1px = 1dp로 센다. */
class MenuSeatTest {
    private val room = IntRect(12, 32, 463, 727)
    private val menu = IntSize(240, 300)
    private fun block(a: Rect, room: IntRect = this.room, menu: IntSize = this.menu) = blockMenu(a, menu, room, 16, 44, 80)

    @Test fun `블록 위에 자리가 있으면 위로`() = assertEquals(IntOffset(68, 184), block(Rect(24f, 500f, 451f, 580f)).at)

    @Test fun `위가 막혔으면 아래로`() = assertEquals(IntOffset(68, 176), block(Rect(24f, 100f, 451f, 160f)).at)

    @Test fun `키보드가 떠서 위아래가 모두 막히면 오른쪽 끝에서 블록 가운데에`() {
        val a = Rect(24f, 220f, 451f, 300f)
        val s = block(a, IntRect(12, 32, 463, 430))
        assertEquals(IntOffset(223, 110), s.at)
        assertTrue(s.at.x - a.left >= 190f, "얼굴과 글머리가 보인다")
        assertEquals(Offset(0f, 150f), s.pivot)
    }

    @Test fun `화면보다 긴 블록도 보이는 부분의 가운데`() {
        val s = block(Rect(24f, -400f, 451f, 900f))
        assertEquals(IntOffset(223, 230), s.at)
    }

    @Test fun `메뉴가 자리만큼 크면 위 끝에 맞춘다`() {
        assertEquals(32, block(Rect(24f, 220f, 451f, 300f), IntRect(12, 32, 463, 200), IntSize(240, 168)).at.y)
    }

    @Test fun `버튼 메뉴는 오른쪽 버튼에서 오른끝을 맞추고 아래가 막히면 위로`() {
        assertEquals(IntOffset(223, 60), buttonMenu(Rect(415f, 8f, 463f, 56f), menu, room, 4, 475).at)
        val up = buttonMenu(Rect(24f, 660f, 72f, 708f), menu, room, 4, 475)
        assertEquals(IntOffset(24, 356), up.at)
        assertEquals(300f, up.pivot.y)
    }
}
