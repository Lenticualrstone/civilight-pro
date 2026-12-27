package app.civilight.pro.core.brand

import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IntroTest {
    @Test
    fun `빈 바탕에서 시작해 옅어지기 전에 다 열림`() {
        assertEquals(0f, bookAt(0f).alpha)
        assertEquals(0f, bookAt(100f).glow)
        val b = bookAt(LEAVE)
        assertTrue(listOf(b.lean, b.lift, b.glow, b.alpha).all { abs(it - 1) < .01f })
    }

    @Test
    fun `책은 튕기지 않고 열림`() {
        var was = bookAt(0f)
        for (t in 5..700 step 5) {
            val b = bookAt(t.toFloat())
            assertTrue(b.lean in was.lean..1f && b.lift in was.lift..1f)
            was = b
        }
    }

    @Test
    fun `장면은 0점6초에 다 걷힘`() {
        assertEquals(1f, shownAt(LEAVE))
        assertEquals(0f, shownAt(LEAVE + FADE))
        assertEquals(600f, LEAVE + FADE)
    }
}
