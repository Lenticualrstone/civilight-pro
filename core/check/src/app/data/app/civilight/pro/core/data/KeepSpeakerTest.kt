package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.BlockType
import kotlinx.coroutines.flow.first
import app.civilight.pro.core.check.runBlocking
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertNull
import app.civilight.pro.core.check.assertTrue

/** 대사를 지침으로 바꿨다가 되돌리면 제 화자로 돌아오고, 그 사이에는 화자로 세지 않는다. */
class KeepSpeakerTest {
    @Test
    fun speakerSurvivesChangingTheKind() {
        val device = Device().apply { project050() }
        val s = device.start().open("prj_a")
        runBlocking { s.blocksLoaded("ch_a").first { it } }
        val line = s.blocks("ch_a").value.first { it.id == "b_2" }
        assertTrue(s.updateBlock("ch_a", line.copy(type = BlockType.Direction)))
        device.idle()

        val again = device.start().open("prj_a")
        runBlocking { again.blocksLoaded("ch_a").first { it } }
        val kept = again.blocks("ch_a").value.first { it.id == "b_2" }
        assertEquals("pg_a", kept.speaker, "다시 켜도 화자를 기억한다")
        assertNull(runBlocking { again.search("불을 켜") }.single().speaker, "지침은 화자의 말로 찾지 않는다")
        val stats = runBlocking { again.chapterStats.first { "ch_a" in it } }.getValue("ch_a")
        assertEquals(emptyList(), stats.speakers, "지침만 남은 장에는 말한 사람이 없다")

        assertTrue(again.updateBlock("ch_a", kept.copy(type = BlockType.Dialogue)))
        assertEquals("하늬", runBlocking { again.search("불을 켜") }.single().speaker)
    }
}
