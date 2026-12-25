package app.civilight.pro.feature.scenario.impl

import org.junit.Test
import kotlin.test.assertEquals

/** 순서를 바꾼 뒤의 장 번호. */
class ChapterNumbersTest {
    @Test fun `끄는 동안에는 옛 번호, 앉은 뒤에는 새 번호`() {
        val n = ChapterNumbers()
        n.take(listOf("a", "b", "c", "d"))
        // 화면의 차례는 이미 b a c d
        assertEquals(1, n.of("b", 0)); assertEquals(0, n.of("a", 1))
        n.take(listOf("b", "a", "c", "d"))
        assertEquals(0, n.of("b", 0)); assertEquals(1, n.of("a", 1))
        assertEquals(4, n.of("새 장", 4))
    }

    @Test fun `번호가 바뀐 장만 위에서부터 차례로 넘어간다`() {
        assertEquals(mapOf("c" to 0, "a" to 1, "b" to 2), turnsOf(listOf("a", "b", "c", "d"), listOf("c", "a", "b", "d")))
        assertEquals(emptyMap(), turnsOf(listOf("a"), listOf("a")))
    }
}
