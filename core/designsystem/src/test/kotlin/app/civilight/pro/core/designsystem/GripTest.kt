package app.civilight.pro.core.designsystem

import androidx.compose.ui.geometry.Offset
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 꾹 누른 손이 언제 끌기가 되는가. */
class GripTest {
    @Test fun `떨리기만 하는 손은 끌기가 아니다`() {
        val g = Grip().apply { take(sure = false) }
        repeat(20) { i -> assertFalse(g.move(Offset(0f, if (i % 2 == 0) 5f else -5f), 8f)) }
        assertFalse(g.pulled)
        assertEquals(100f, g.far)
    }

    @Test fun `떨어진 거리가 8을 넘는 그때 한 번만 끌기가 된다`() {
        val g = Grip().apply { take(sure = false) }
        assertFalse(g.move(Offset(-6f, 0f), 8f))
        assertTrue(g.move(Offset(0f, 6f), 8f))
        assertFalse(g.move(Offset(0f, 6f), 8f))
        assertTrue(g.pulled)
        assertEquals(Offset(-6f, 12f), g.gone)
    }

    @Test fun `손잡이와 마우스는 잡자마자 끌기다`() {
        val g = Grip().apply { take(sure = true) }
        assertTrue(g.pulled)
        assertFalse(g.move(Offset(0f, 40f), 8f))
        g.take(sure = false)
        assertFalse(g.pulled)
        assertEquals(Offset.Zero, g.gone)
    }
}
