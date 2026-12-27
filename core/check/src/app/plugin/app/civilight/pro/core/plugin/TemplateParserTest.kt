package app.civilight.pro.core.plugin; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import java.io.File
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFailsWith

class TemplateParserTest {
    /** 앱에 들어 있는 사건 템플릿을 그대로 읽는다(core/data 자산). */
    @Test
    fun bundledEventTemplate() {
        val f = listOf("../data/src/main/assets/templates/event.template.json", "core/data/src/main/assets/templates/event.template.json")
            .map(::File).first { it.exists() }
        val t = TemplateParser.parse(f.readText())
        assertEquals("event", t.kind)
        assertEquals(listOf("장소", "관련 인물 · 세력"), t.infobox.map { it.label })
        assertEquals(listOf("소개", "배경", "전개", "결과"), t.sections.map { it.heading })
        assertEquals("무슨 일이었는지 두세 줄로.", t.sections.first().hint)
    }

    @Test
    fun rejectsOtherFiles() {
        assertFailsWith<TemplateParser.InvalidTemplate> { TemplateParser.parse("""{"format":"civilight-theme/2"}""") }
        assertFailsWith<TemplateParser.InvalidTemplate> { TemplateParser.parse("""{"format":"civilight-template/1","id":"../x","kind":"event"}""") }
        assertFailsWith<TemplateParser.InvalidTemplate> { TemplateParser.parse("not json") }
    }

    @Test
    fun skipsEmptyRows() {
        val t = TemplateParser.parse("""{"format":"civilight-template/1","id":"a","kind":"event","infobox":[{"label":" "},{"label":"장소"}],"sections":[{"heading":""},{"heading":"개요"}]}""")
        assertEquals(listOf("장소"), t.infobox.map { it.label })
        assertEquals(listOf("개요"), t.sections.map { it.heading })
    }
}
