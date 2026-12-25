package app.civilight.pro.feature.scenario.impl

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType.Dialogue
import app.civilight.pro.core.model.BlockType.Direction
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VoicesTest {
    private fun say(id: String, who: String?) = Block(id, Dialogue, who, "말")
    private val any: (String) -> Boolean = { true }

    @Test fun `화자의 차례는 처음 나온 차례이고 쓸 때마다 바뀌지 않는다`() {
        val b = listOf(say("1", "가"), say("2", "나"), say("3", "가"))
        assertEquals(listOf("가", "나", "다"), voicesOf(b, listOf("나", "가", "다"), any))
        assertEquals(listOf("가", "나", "다"), voicesOf(b + say("4", "나"), listOf("다", "나", "가"), any))
    }

    @Test fun `보관하거나 지운 인물은 빠진다`() = assertEquals(listOf("나"), voicesOf(listOf(say("1", "가"), say("2", "나")), emptyList()) { it != "가" })

    @Test fun `셋까지는 모두 보인다`() = assertEquals(Strip(listOf("가", "나", "다"), 0), stripOf(listOf("가", "나", "다"), "나", null))

    @Test fun `넷부터는 먼저 나온 셋과 나머지 수`() = assertEquals(Strip(listOf("가", "나", "다"), 2), stripOf(listOf("가", "나", "다", "라", "마"), "가", null))

    @Test fun `목록에서 고른 사람은 셋째 자리에 앉고 다른 얼굴로 옮겨 가도 남는다`() {
        val all = listOf("가", "나", "다", "라", "마")
        assertEquals(Strip(listOf("가", "나", "마"), 2), stripOf(all, "마", "마"))
        assertEquals(Strip(listOf("가", "나", "마"), 2), stripOf(all, "가", "마"))
        assertEquals(Strip(listOf("가", "나", "다"), 2), stripOf(all, "다", "마"))
    }

    @Test fun `이 장에 없던 사람을 고르면 그 사람도 센다`() {
        assertEquals(Strip(listOf("가", "나", "새"), 0), stripOf(listOf("가", "나"), "새", "새"))
        assertEquals(Strip(listOf("가", "나", "새"), 1), stripOf(listOf("가", "나", "다"), "새", "새"))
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
        assertEquals("나", voiceFor(d, list, null, "다") { it != "가" })
    }
}
