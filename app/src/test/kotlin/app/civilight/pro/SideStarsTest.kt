package app.civilight.pro

import org.junit.Test
import org.junit.Assert.assertEquals

class SideStarsTest {
    @Test fun `즐겨찾기는 다섯까지, 모두 보기를 누르면 전부`() {
        val seven = (1..7).toList()
        assertEquals(listOf(1, 2, 3, 4, 5), sideStars(seven, all = false))
        assertEquals(seven, sideStars(seven, all = true))
        assertEquals(listOf(1), sideStars(listOf(1), all = false))
    }
}
