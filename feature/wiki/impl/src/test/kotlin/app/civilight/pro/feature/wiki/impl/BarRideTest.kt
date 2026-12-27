package app.civilight.pro.feature.wiki.impl

import org.junit.Assert.assertEquals
import org.junit.Test

class BarRideTest {
    private val ride = BarRide()
    private fun seen(want: Float, ime: Int, to: Int, bare: Boolean = false) = assertEquals(want, ride.at(ime, to, bare), 0.001f)

    @Test fun `키보드와 함께 나왔다가 함께 들어간다`() {
        seen(0f, 0, 0); seen(0f, 0, 800); seen(0.5f, 400, 800); seen(1f, 800, 800)
        seen(1f, 800, 0); seen(0.5f, 400, 0); seen(0f, 0, 0)
    }

    @Test fun `오르는 도중에 내리거나 내리는 도중에 올려도 튀지 않는다`() {
        seen(0.5f, 400, 800); seen(0.5f, 400, 0); seen(0.25f, 200, 0); seen(0.25f, 200, 800); seen(1f, 800, 800)
    }

    @Test fun `다 올라온 뒤에 키보드의 높이가 바뀌어도 막대는 그대로다`() {
        seen(1f, 800, 800); seen(1f, 800, 1000); seen(1f, 900, 1000); seen(1f, 1000, 600); seen(1f, 600, 600)
        seen(0.5f, 300, 0)
    }

    @Test fun `화면 키보드가 없으면 늘 나와 있고 늦게 올라와도 들어가지 않는다`() {
        seen(1f, 0, 0, bare = true); seen(1f, 0, 800, bare = true); seen(1f, 100, 800); seen(1f, 800, 800)
    }
}
