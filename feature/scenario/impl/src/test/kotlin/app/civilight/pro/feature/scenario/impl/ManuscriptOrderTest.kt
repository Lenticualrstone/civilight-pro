package app.civilight.pro.feature.scenario.impl

import org.junit.Test
import kotlin.test.assertEquals

/** 순서를 바꾸는 동안의 장 번호. */
class ManuscriptOrderTest {
    @Test fun `끄는 동안에는 옛 번호, 앉은 뒤에는 새 번호`() {
        // 화면의 차례는 이미 b a c d
        val held = listOf("a", "b", "c", "d")
        assertEquals(1, numberIn(held, "b", 0)); assertEquals(0, numberIn(held, "a", 1))
        assertEquals(0, numberIn(null, "b", 0)); assertEquals(1, numberIn(null, "a", 1))
        assertEquals(4, numberIn(held, "새 장", 4))
    }
}
