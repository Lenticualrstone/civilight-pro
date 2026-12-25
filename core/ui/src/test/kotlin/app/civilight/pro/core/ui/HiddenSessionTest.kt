package app.civilight.pro.core.ui

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HiddenSessionTest {
    @Test fun `방금 숨긴 프로젝트만 열린 채로 있고 떠나면 잠긴다`() {
        val s = HiddenSession()
        s.keep("a")
        assertTrue(s.opens("a"))
        assertFalse(s.opens("b"))
        assertFalse(s.unlocked)
        s.at("a")
        assertTrue(s.opens("a"))
        s.at(null)
        assertFalse(s.opens("a"))
        assertFalse(s.awake)
    }

    @Test fun `잠그면 머물던 것도 잠기고, 열면 모두 열린다`() {
        val s = HiddenSession()
        s.unlock(); s.keep("a")
        assertTrue(s.opens("b"))
        s.lock()
        assertEquals(listOf(false, false), listOf(s.opens("a"), s.opens("b")))
    }
}
