package app.civilight.pro.core.format; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.WikiPage
import java.io.File
import java.nio.file.Files
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertNull
import app.civilight.pro.core.check.assertTrue

class ProjectMigrationTest {
    private fun tmp(): File = Files.createTempDirectory("mig").toFile()

    /** 0.2.0.0이 쓴 project.json: 기본 분류 다섯 + 사용자 분류가 목록으로 저장되어 있다. */
    @Test
    fun addsEventAfterBuiltinsWhenCategoriesStored() {
        val dir = tmp()
        File(dir, "project.json").writeText(
            """{"id":"prj_a","title":"유리등 항로","createdAt":1,"updatedAt":2,"categories":[""" +
                """{"id":"character","name":"인물","icon":"person","builtin":true},""" +
                """{"id":"nation","name":"국가","icon":"flag","builtin":true},""" +
                """{"id":"faction","name":"세력","icon":"shield","builtin":true},""" +
                """{"id":"place","name":"장소","icon":"pin","builtin":true},""" +
                """{"id":"term","name":"용어","icon":"book","builtin":true},""" +
                """{"id":"cat_x","name":"종족","icon":"pets","builtin":false}]}""",
        )
        val meta = ProjectFolder(dir).readProject()
        assertEquals(listOf("character", "nation", "faction", "place", "term", "event", "cat_x"), meta.categories.map { it.id })
        assertTrue(meta.categories.first { it.id == Category.Event }.builtin)
    }

    /** categories 키가 없는 project.json(아주 옛 파일)은 기본값 = 사건 포함 기본 분류. */
    @Test
    fun defaultsIncludeEventWhenCategoriesMissing() {
        val dir = tmp()
        File(dir, "project.json").writeText("""{"id":"prj_a","title":"t","createdAt":1,"updatedAt":2}""")
        val meta = ProjectFolder(dir).readProject()
        assertEquals(Category.Defaults.map { it.id }, meta.categories.map { it.id })
    }

    /** 즐겨찾기의 차례: 적은 대로 다시 읽히고, 칸이 없는 옛 파일은 빈 차례로 열린다. */
    @Test
    fun starOrderSurvivesTheFile() {
        val dir = tmp()
        File(dir, "project.json").writeText("""{"id":"prj_a","title":"t","createdAt":1,"updatedAt":2}""")
        val old = ProjectFolder(dir).readProject()
        assertEquals(emptyList(), old.starOrder)
        ProjectFolder(dir).writeProject(old.copy(starOrder = listOf("pg_b", "pg_a")))
        assertEquals(listOf("pg_b", "pg_a"), ProjectFolder(dir).readProject().starOrder)
    }

    @Test
    fun migrateIsIdempotent() {
        val m = ProjectMeta("prj_a", "t", createdAt = 1, updatedAt = 2)
        assertEquals(m, ProjectMigration.migrate(m))
        val once = ProjectMigration.migrate(m.copy(categories = Category.Defaults.filter { it.id != Category.Event }))
        assertEquals(once, ProjectMigration.migrate(once))
    }

    @Test
    fun legacyEventCategoryNeedsOneQuestion() {
        val legacy = Category("cat_ev", "사건", "event")
        val m = ProjectMigration.migrate(ProjectMeta("prj_a", "t", createdAt = 1, updatedAt = 2, categories = Category.Defaults.take(5) + legacy))
        assertEquals("cat_ev", ProjectMigration.legacyEventCategory(m)?.id)
        assertTrue(ProjectMigration.needsEventMerge(m, listOf("cat_ev", "character")))
        assertFalse(ProjectMigration.needsEventMerge(m, listOf("character")))
        assertFalse(ProjectMigration.needsEventMerge(m.copy(eventMergeAsked = true), listOf("cat_ev")))
        assertNull(ProjectMigration.legacyEventCategory(ProjectMeta("prj_b", "t", createdAt = 1, updatedAt = 2)))
    }

    /** 때는 `when`으로 저장되고 그대로 읽힌다. 때 없는 문서에는 `when` · `order`가 안 생긴다. */
    @Test
    fun eventTimeRoundTrip() {
        val f = ProjectFolder(tmp())
        f.writePage(WikiPage("pg_e", Category.Event, "등불 전쟁", time = EventTime(298, false, "298–301년"), order = 1))
        f.writePage(WikiPage("pg_c", Category.Character, "하늬"))
        val text = File(f.root, "pages/event/pg_e.json").readText()
        assertTrue("\"when\":{" in text, text)
        assertFalse("\"when\"" in File(f.root, "pages/character/pg_c.json").readText())
        assertFalse("\"order\"" in File(f.root, "pages/character/pg_c.json").readText())
        val back = f.readPages().associateBy { it.id }
        assertEquals(EventTime(298, false, "298–301년"), back.getValue("pg_e").time)
        assertEquals(1, back.getValue("pg_e").order)
        assertNull(back.getValue("pg_c").time)
    }
}
