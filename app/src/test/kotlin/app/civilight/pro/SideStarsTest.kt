package app.civilight.pro

import org.junit.Test
import org.junit.Assert.assertEquals

class SideStarsTest {
    @Test fun `즐겨찾기는 다섯까지`() {
        val seven = (1..7).toList()
        assertEquals(listOf(1, 2, 3, 4, 5), sideStars(seven))
        assertEquals(listOf(1), sideStars(listOf(1)))
    }
}
