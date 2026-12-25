package app.civilight.pro.feature.wiki.impl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingLineTest {
    private val seen = listOf(Line("~속성", -40, 100), Line("a", 60, 100), Line("b", 160, 300), Line("c", 460, 80))
    private val keys = listOf("~제목", "a", "b", "c")

    @Test fun `읽던 높이에 가장 가까운 줄을 잡는다`() = assertEquals("b", readingLine(seen, keys, null, 300f)?.key)

    @Test fun `쓰는 중인 블록이 보이면 그것이 먼저다`() {
        assertEquals("c", readingLine(seen, keys, "c", 300f)?.key)
        assertEquals("b", readingLine(seen, keys, "화면 밖", 300f)?.key)
    }

    @Test fun `옆으로 옮겨 간 속성은 잡지 않는다`() {
        assertEquals("a", readingLine(seen, keys, null, 0f)?.key)
        assertNull(readingLine(seen.take(1), keys, null, 0f))
    }
}
