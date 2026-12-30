package app.civilight.pro.feature.home.impl

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StarsTest {
    @Test fun `한 칸과 먼 칸 옮기기`() {
        assertEquals(listOf("b", "a", "c"), movedTo(listOf("a", "b", "c"), "a", 1))
        assertEquals(listOf("c", "a", "b"), movedTo(listOf("a", "b", "c"), "c", 0))
        assertNull(movedTo(listOf("a", "b"), "a", 0))
        assertNull(movedTo(listOf("a", "b"), "a", 2))
        assertNull(movedTo(listOf("a", "b"), "x", 1))
    }

    @Test fun `지금 보이지 않는 것의 차례는 잃지 않는다`() = assertEquals(listOf("b", "a", "d"), keptOrder(listOf("b", "a"), listOf("a", "d", "b")))

    @Test fun `저장된 차례가 따라왔거나 즐겨찾기가 바뀌었으면 손에서 놓는다`() {
        val moving = listOf("b", "a")
        assertEquals(false, caughtUp(moving, listOf("a", "b")))
        assertEquals(true, caughtUp(moving, listOf("b", "a")))
        // 끄거나 켠 것이 있으면 옛 차례가 나중에 되살아나지 않게.
        assertEquals(true, caughtUp(moving, listOf("a")))
        assertEquals(true, caughtUp(moving, listOf("a", "b", "c")))
    }
}
