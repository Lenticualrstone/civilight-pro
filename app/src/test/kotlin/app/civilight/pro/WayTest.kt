package app.civilight.pro

import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WayTest {
    private data class K(val n: Int) : NavKey
    private fun keys(vararg n: Int): List<NavKey> = n.map(::K)

    @Test fun `위에서 걷히기만 하면 뒤로 간 것이다`() {
        val w = Way()
        w.turn(keys(1)); assertFalse(w.back)
        w.turn(keys(1, 2, 3)); assertFalse(w.back)
        w.turn(keys(1, 2)); assertTrue(w.back)
        // 바뀌지 않은 채 다시 짜도 방향은 그대로다.
        w.turn(keys(1, 2)); assertTrue(w.back)
        w.turn(keys(1, 2, 4)); assertFalse(w.back)
        w.turn(keys(1)); assertTrue(w.back)
    }

    @Test fun `걷고 다른 것을 얹으면 앞으로 간 것이다`() {
        val w = Way()
        w.turn(keys(1, 2, 3)); w.turn(keys(1, 4)); assertFalse(w.back)
        w.turn(keys(1, 5)); assertFalse(w.back)
    }

    @Test fun `맨 위의 화면이 짜이기 전에는 보던 화면이 남고, 짜이면 그것만 보인다`() {
        val w = Way()
        w.top = "목록"; w.enter("목록"); assertTrue(w.shows("목록"))
        w.top = "장"; assertTrue(w.shows("목록"))
        w.enter("장"); assertFalse(w.shows("목록")); assertTrue(w.shows("장"))
        // 나타나는 도중에 되돌아감: 전환이 끝나기를 기다리지 않는다.
        w.top = "목록"; assertTrue(w.shows("목록")); assertFalse(w.shows("장"))
    }
}
