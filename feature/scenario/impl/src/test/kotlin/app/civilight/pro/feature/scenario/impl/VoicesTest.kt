package app.civilight.pro.feature.scenario.impl

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType.Dialogue
import app.civilight.pro.core.model.BlockType.Direction
import app.civilight.pro.core.designsystem.rubber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoicesTest {
    private fun say(id: String, who: String?) = Block(id, Dialogue, who, "말")
    private val any: (String) -> Boolean = { true }

    @Test fun `화자의 차례는 처음 나온 차례이고 쓸 때마다 바뀌지 않는다`() {
        val b = listOf(say("1", "가"), say("2", "나"), say("3", "가"))
        assertEquals(listOf("가", "나", "다"), voicesOf(b, listOf("나", "가", "다"), any))
        assertEquals(listOf("가", "나", "다"), voicesOf(b + say("4", "나"), listOf("다", "나", "가"), any))
    }

    @Test fun `보관하거나 지운 인물은 빠진다`() = assertEquals(listOf("나"), voicesOf(listOf(say("1", "가"), say("2", "나")), emptyList()) { it != "가" })

    @Test fun `얼굴의 차례는 고르거나 보내도 그대로이고 새 얼굴은 끝에 붙는다`() {
        val first = rowOf(emptyList(), listOf("가", "나", "다"), "가", any)
        assertEquals(listOf("가", "나", "다"), first)
        // 빈 장에서 먼저 보인 셋 가운데 「나」로 첫 대사를 보냈다: 이 장의 화자는 하나뿐이지만 줄은 그대로.
        assertEquals(first, rowOf(first, listOf("나"), "나", any))
        val more = rowOf(first, listOf("나"), "새", any)
        assertEquals(listOf("가", "나", "다", "새"), more)
        assertEquals(more, rowOf(more, listOf("새", "나"), "가", any)) // 다른 얼굴로 옮겨 가도 남는다
    }

    @Test fun `보관한 사람은 줄에서 빠지되 지금 화자면 남는다`() {
        val row = listOf("가", "나", "다")
        assertEquals(listOf("가", "다"), rowOf(row, listOf("가"), "가") { it != "나" })
        assertEquals(row, rowOf(row, listOf("가"), "나") { it != "나" })
    }

    @Test fun `셋까지는 모두 보이고 넷부터는 셋과 나머지 수`() {
        assertEquals(FaceWindow(0, 0), windowOf(0, 4)); assertEquals(1, windowOf(0, 4).cells)
        for (n in 1..3) assertEquals(FaceWindow(n, 0), windowOf(n, 4))
        assertEquals(FaceWindow(3, 1), windowOf(4, 4)); assertEquals(FaceWindow(3, 7), windowOf(10, 9))
        // 글자가 아주 커서 칸이 모자라면 얼굴을 줄이고 나머지 수는 남긴다.
        assertEquals(FaceWindow(1, 2), windowOf(3, 2)); assertEquals(FaceWindow(2, 4), windowOf(6, 3))
        for (n in 0..8) for (room in 2..6) windowOf(n, room).let { assertEquals(n, it.seats + it.rest); assertTrue(it.cells <= room, "$n 명 · $room 칸") }
    }

    @Test fun `놓으면 던진 쪽의 가까운 얼굴에 맞춰 멈추고 끝을 넘지 않는다`() {
        val far = windowOf(6, 4).far
        assertEquals(-144f, far)
        assertEquals(0f, stopAt(-20f, 0f, far)); assertEquals(-48f, stopAt(-30f, 0f, far))
        assertEquals(-96f, stopAt(-30f, -400f, far)) // 66만큼 더 간 자리
        assertEquals(far, stopAt(-100f, -3000f, far)); assertEquals(0f, stopAt(-100f, 3000f, far)); assertEquals(0f, stopAt(33f, 0f, far))
    }

    @Test fun `창 밖의 화자를 고르면 보이는 데까지만 민다`() {
        val w = windowOf(6, 4)
        assertEquals(0f, showAt(2, 0f, w)); assertEquals(-48f, showAt(3, 0f, w)); assertEquals(-144f, showAt(5, 0f, w))
        assertEquals(-48f, showAt(1, -144f, w)); assertEquals(-96f, showAt(3, -96f, w))
        assertEquals(0f, showAt(-1, 0f, w)); assertEquals(0f, showAt(1, -144f, windowOf(3, 4))) // 화자가 줄면 처음으로
        for (i in 0..5) for (from in 0 downTo -3) (i * SEAT + showAt(i, from * SEAT, w)).let { x -> assertTrue(x >= 0f && x + SEAT <= w.seats * SEAT, "$i · $from") }
    }

    @Test fun `끝에 걸친 얼굴은 끝선 안에서 작아진다`() {
        val wide = 3 * SEAT
        assertEquals(1f, edgeOf(0f, wide)); assertEquals(1f, edgeOf(96f, wide)); assertEquals(0f, edgeOf(-48f, wide)); assertEquals(0f, edgeOf(144f, wide))
        for (x in -48..144 step 4) {
            val v = edgeOf(x.toFloat(), wide)
            val mid = x + SEAT / 2 + edgeShift(x.toFloat(), v)
            // 테두리까지의 반지름 22.
            assertTrue(mid - 22 * v >= -0.01f && mid + 22 * v <= wide + 0.01f, "x = $x")
        }
    }

    @Test fun `늘어진 줄을 다시 잡아도 보이던 자리에서 이어진다`() {
        for (at in listOf(0f, -50f, -144f, 12f, 25f, -160f)) assertEquals(at, rubber(gripOf(at, -144f, 60f), -144f, 0f, 60f), 0.01f)
    }

    @Test fun `줄은 손을 따라가고 놓으면 얼굴에 멈추며 화자가 줄면 되돌아온다`() {
        val s = FaceSlide(CoroutineScope(Job())).apply { calm = true }
        val w = windowOf(6, 4)
        s.fit(w, 4); assertEquals(-96f, s.at) // 처음부터 지금 화자가 보인다
        s.grab(); s.drag(-20f); assertEquals(-116f, s.at)
        s.show(0); assertEquals(-116f, s.at) // 잡고 있는 동안에는 끌려가지 않는다
        s.drop(0f); assertEquals(-96f, s.at)
        s.grab(); s.drag(-10f); s.release(); assertEquals(-96f, s.at); s.release()
        assertTrue(s.page(SEAT)); assertEquals(-144f, s.at); assertTrue(!s.page(SEAT))
        s.fit(windowOf(3, 4), 1); s.show(1); assertEquals(0f, s.at)
    }

    @Test fun `처음 화자는 마지막 대사 - 이 장의 화자 - 하나뿐인 인물 차례`() {
        assertEquals("나", firstVoice(listOf(say("1", "가"), say("2", "나"), say("3", null)), listOf("가", "나"), listOf("가", "나"), any))
        assertEquals("가", firstVoice(emptyList(), listOf("가", "나"), listOf("가", "나"), any))
        assertEquals("다", firstVoice(emptyList(), emptyList(), listOf("다"), any))
        assertNull(firstVoice(emptyList(), emptyList(), listOf("다", "라"), any))
    }

    @Test fun `대사로 돌아온 블록은 제 화자를 되찾는다`() {
        val d = Block("2", Direction, "가", "말")
        val list = listOf(say("1", "나"), d)
        assertEquals("가", voiceFor(d, list, null, "다", any))
        // 자료층이 화자를 지웠어도
        assertEquals("가", voiceFor(d.copy(speaker = null), list, "가", "다", any))
        assertEquals("나", voiceFor(d.copy(speaker = null), list, null, "다", any))
        assertEquals("다", voiceFor(d.copy(speaker = null), listOf(d), null, "다", any))
        assertEquals("가", voiceFor(d, list, null, "다") { it != "가" }) // 보관한 인물의 대사는 지침을 거쳐도 그 인물의 것
        assertEquals("나", voiceFor(d.copy(speaker = null), list, "가", "다") { it != "가" })
    }
}
