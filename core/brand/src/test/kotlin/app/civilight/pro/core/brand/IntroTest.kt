package app.civilight.pro.core.brand

import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IntroTest {
    @Test
    fun `빈 바탕에서 시작해 떠나기 전에 다 열림`() {
        assertEquals(0f, bookAt(0f).alpha)
        assertEquals(0f, bookAt(200f).glow)
        val b = bookAt(LEAVE)
        assertTrue(listOf(b.lean, b.lift, b.glow, b.alpha).all { abs(it - 1) < .03f })
        val end = bookAt(SEATED)
        assertTrue(listOf(end.lean, end.lift, end.glow, end.alpha).all { abs(it - 1) < .002f })
    }

    @Test
    fun `빛무리는 책이 열릴 때 번지고 떠날 때 걷힘`() {
        assertEquals(0f, haloAt(240f).a)
        assertEquals(1f, haloAt(650f).a)
        assertEquals(24f, haloAt(650f).r)
        assertEquals(0f, haloAt(LEAVE + 200).a)
    }

    @Test
    fun `빛방울은 살짝 솟았다가 1초 안팎에 바닥에 닿음`() {
        assertTrue(dropped(20f) < 0f && dropSpeed(0f) < 0f)
        for (depth in listOf(130f, 341f, 410f)) assertEquals(depth, dropped(fallTime(depth)), .1f)
        assertTrue(LEAVE + fallTime(341f) in 980f..1080f)
        assertTrue(fallTime(-5f).isFinite())
    }

    @Test
    fun `책이 앉은 때에는 자리가 다 맞고 홈의 묶음은 차례로 올라옴`() {
        assertEquals(1f, settle(SEATED - SIT, 1f, 900f), .001f)
        assertEquals(0f, risen(0f, 0))
        assertTrue(risen(120f, 0) > risen(120f, 3))
        for (i in 0..20) assertEquals(1f, risen(RISEN, i), .002f)
    }
}
