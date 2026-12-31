package app.civilight.pro.core.ui

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 잇따라 지운 블록을 알림 하나에 모으는 셈. */
class PileTest {
    @Test fun `잇따라 지우면 수로 모이고 마지막 것부터 하나씩 돌아온다`() {
        val p = Pile(); val a = Any(); val b = Any()
        p.add("t1", "대사", null); assertEquals("대사 삭제됨", p.text); p.told = a
        p.add("t2", "지침", a); assertEquals("블록 2개 삭제됨", p.text); p.told = b
        assertEquals("t2", p.pop()?.id); assertEquals("대사 삭제됨", p.text)
        assertEquals("t1", p.pop()?.id); assertNull(p.text); assertNull(p.pop()?.id)
    }

    @Test fun `알림이 사라졌거나 다른 알림이 덮었으면 새로 센다`() {
        val p = Pile(); val a = Any()
        p.add("t1", "대사", null); p.told = a
        p.add("t2", "지침", null); assertEquals("지침 삭제됨", p.text); p.told = a
        p.add("t3", "장면", Any()); assertEquals("장면 삭제됨", p.text); assertEquals("t3", p.pop()?.id); assertNull(p.pop()?.id)
    }

    @Test fun `다른 길로 되돌린 것은 빠지고 남은 것만 센다`() {
        val p = Pile(); val a = Any()
        p.add("t1", "대사", null); p.told = a; p.add("t2", "지침", a)
        assertEquals(true, p.drop("t2")); assertEquals("대사 삭제됨", p.text)
        assertEquals(false, p.drop("t2")); assertEquals("t1", p.pop()?.id); assertNull(p.text)
    }
}
