package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.format.CvltJson
import app.civilight.pro.core.format.Layout
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.flow.first
import app.civilight.pro.core.check.runBlocking
import kotlinx.coroutines.withTimeout
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertSame
import app.civilight.pro.core.check.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

/** 큰 프로젝트(장 60 · 블록 2,400 · 페이지 500)에서도 셈 · 찾기 · 저장이 밀리지 않는지. 한도는 넉넉히 — 몇 배로 느려진 것만 잡는다. */
class ScaleTest {
    private val device = Device()
    private val base = "projects/prj_big"

    private fun build() {
        val pages = (0 until 500).map { n ->
            WikiPage(
                "pg_$n", "character", "인물 $n",
                blocks = (0 until 12).map { PageBlock("k$it", PageBlock.Paragraph, "[[page:pg_${(n + it) % 500}]]의 이야기 $it. 등대섬의 밤은 길고 파도는 낮다.") },
            )
        }
        for (p in pages) device.write("$base/${Layout.page(p.kind, p.id)}", CvltJson.encodeToString(WikiPage.serializer(), p))
        for (c in 0 until 60) {
            val blocks = (0 until 40).map { Block("b_${c}_$it", BlockType.Dialogue, "pg_${c + it}", "[[page:pg_${c + it}]], 불을 켜 줘. 물이 차오르고 있어 $it.", ts = it.toLong()) }
            device.write("$base/${Layout.blocks("ch_$c")}", blocks.joinToString("") { CvltJson.encodeToString(Block.serializer(), it) + "\n" })
            device.write("$base/${Layout.chapter("ch_$c")}", CvltJson.encodeToString(Chapter.serializer(), Chapter("ch_$c", "${c + 1}장", order = blocks.map { it.id }, index = c)))
        }
        device.write("$base/project.json", CvltJson.encodeToString(ProjectMeta.serializer(), ProjectMeta("prj_big", "큰 이야기", createdAt = 1, updatedAt = 1, lastChapterId = "ch_59")))
    }

    private fun within(limit: Duration, what: String, block: () -> Unit) {
        val took = measureTime(block)
        println("규모: $what ${took.inWholeMilliseconds}ms")
        assertTrue(took < limit, "$what: $took")
    }

    private fun wait(ready: suspend () -> Unit) = runBlocking { withTimeout(60_000) { ready() } }

    @Test
    fun bigProjectStaysQuick() {
        build()
        lateinit var r: ProjectRepository
        within(10.seconds, "서재 열기") { r = device.start() }
        within(20.seconds, "프로젝트 셈") { wait { r.summaries.first { it["prj_big"]?.chapters == 60 } } }
        lateinit var s: ProjectStore
        within(10.seconds, "프로젝트 열기") { s = r.open("prj_big"); wait { s.awaitLoaded() } }
        within(20.seconds, "장 60개 세기") { wait { s.chapterStats.first { it.size == 60 } } }
        val before = s.chapterStats.value
        assertEquals(40, before["ch_0"]?.blocks)
        within(5.seconds, "블록 200개 이어 쓰고 저장") {
            repeat(200) { s.addBlock("ch_59", BlockType.Direction, "이어 쓴 줄 $it") }
            device.idle()
        }
        assertEquals(SaveState.Saved, s.saveState.value)
        within(5.seconds, "바뀐 장만 다시 세기") {
            // 「인물 500」은 어느 장에도 나오지 않는다 — 다른 장의 셈은 그대로여야 한다.
            s.createPage("character", "인물 500")
            wait { s.chapterStats.first { it["ch_59"]?.blocks == 240 } }
        }
        for (c in 0 until 59) assertSame(before["ch_$c"], s.chapterStats.value["ch_$c"])
        within(5.seconds, "찾기") { wait { assertEquals(60, s.search("불을 켜 줘", limit = 5_000).map { it.chapterId }.distinct().size) } }
        within(5.seconds, "읽지 못한 부분 훑기") { s.unread; wait { s.exportUnread(java.io.ByteArrayOutputStream()) }; assertEquals(emptyList(), s.unread.value) }
    }
}
