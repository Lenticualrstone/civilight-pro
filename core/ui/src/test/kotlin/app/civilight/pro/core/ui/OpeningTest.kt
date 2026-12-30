package app.civilight.pro.core.ui

import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpeningTest {
    @Test fun `표는 그 화면이 한 번만 받는다`() {
        Opening.mark("ch_a")
        assertFalse(Opening.take("ch_b")); assertTrue(Opening.take("ch_a")); assertFalse(Opening.take("ch_a"))
    }
}
