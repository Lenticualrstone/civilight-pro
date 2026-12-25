package app.civilight.pro.feature.scenario.impl

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import org.junit.Test
import kotlin.test.assertEquals

/** 지운 줄을 있던 자리에 두고 접는 셈. */
class FoldsTest {
    private fun lines(vararg ids: String) = linesOf(ids.map { Block(it, BlockType.Direction, null, it, 0) })
    private fun ids(l: List<Line>) = l.map { it.block.id }

    @Test fun `지운 줄은 접히는 동안 있던 자리에 남는다`() {
        val before = lines("a", "b", "c"); val now = lines("a", "c")
        assertEquals(listOf("a", "b", "c"), ids(withGone(now, goneFrom(before, now))))
        val top = lines("b", "c")
        assertEquals(listOf("a", "b", "c"), ids(withGone(top, goneFrom(before, top))))
    }

    @Test fun `잇따라 지운 이웃도 차례를 지킨다`() {
        val before = lines("a", "b", "c", "d"); val mid = lines("a", "c", "d"); val now = lines("a", "d")
        // 앞의 것이 먼저 접히기 시작하고, 뒤의 것이 그 뒤를 잇는다. 담긴 차례와 상관없이.
        val gone = goneFrom(mid, now) + goneFrom(before, mid)
        assertEquals(listOf("a", "b", "c", "d").toSet(), ids(withGone(now, gone)).toSet())
        assertEquals("a", ids(withGone(now, gone)).first()); assertEquals("d", ids(withGone(now, gone)).last())
        assertEquals(listOf("a", "b", "c", "d"), ids(withGone(now, goneFrom(before, now))))
    }

    @Test fun `앞 블록까지 없어졌으면 그 접히는 줄의 뒤에`() {
        val g = listOf(Gone(lines("c").single(), "b"), Gone(lines("b").single(), "a"))
        assertEquals(listOf("a", "b", "c", "d"), ids(withGone(lines("a", "d"), g)))
    }

    @Test fun `한꺼번에 많이 빠졌거나 처음 여는 때는 접지 않는다`() {
        assertEquals(emptyList(), goneFrom(lines("a", "b", "c", "d", "e"), lines("e")))
        assertEquals(emptyList(), goneFrom(emptyList(), lines("a")))
    }

    @Test fun `이미 돌아온 줄은 두 번 끼우지 않는다`() {
        val now = lines("a", "b", "c")
        assertEquals(listOf("a", "b", "c"), ids(withGone(now, listOf(Gone(now[1], "a")))))
    }
}
