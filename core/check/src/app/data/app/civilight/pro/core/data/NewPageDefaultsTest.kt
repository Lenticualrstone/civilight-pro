package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.check.runBlocking
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals

class NewPageDefaultsTest {
    /** 도움말은 제목으로 찾는다. 첫 제목의 이름이 바뀌어도 먼저 만든 사건 페이지의 도움말이 끊기지 않는다. */
    @Test fun oldEventPagesKeepTheirHint() {
        assertEquals(mapOf("개요" to "가", "소개" to "가", "배경" to "나"), withOldHeading(mapOf("소개" to "가", "배경" to "나")))
        assertEquals(mapOf("배경" to "나"), withOldHeading(mapOf("배경" to "나")))
    }

    /** 새 프로젝트의 차례만 다르고 종류는 하나도 빠지지 않는다. */
    @Test fun startingKindsAreTheSameSet() {
        assertEquals(Category.Defaults.toSet(), Category.Starting.toSet())
        assertEquals(listOf("인물", "장소", "세력", "용어", "사건", "국가"), Category.Starting.map { it.name })
    }

    /** 틀이 없는 종류는 빈 문단 하나, 사건은 틀의 제목들. 쓰지 않은 제목을 미리 넣지 않는다. */
    @Test fun newPageHasNoMadeUpHeading() {
        val device = Device().apply { project050() }
        val event = java.io.File("src/main/assets/templates/event.template.json").readText()
        val s = device.start(templates = listOf(event)).open("prj_a").also { runBlocking { it.awaitLoaded() } }
        for (c in Category.Defaults - Category.Defaults.first { it.id == Category.Event }) {
            assertEquals(listOf(PageBlock.Paragraph to ""), s.createPage(c.id, "새 ${c.name}").blocks.map { it.type to it.text }, c.name)
        }
        val made = s.createPage(Category.Event, "소금 전쟁")
        assertEquals(listOf("소개", "배경", "전개", "결과"), made.blocks.filter { it.type == PageBlock.Section }.map { it.text })
        assertEquals(made.blocks.size, made.blocks.map { it.id }.toSet().size)
        device.idle()
        assertEquals(made.blocks, device.start().open("prj_a").also { runBlocking { it.awaitLoaded() } }.page(made.id)!!.blocks)
    }
}
