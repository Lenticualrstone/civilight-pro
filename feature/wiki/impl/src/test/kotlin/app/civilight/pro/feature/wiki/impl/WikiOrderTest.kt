package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.InfoField
import app.civilight.pro.core.model.Relation
import app.civilight.pro.core.model.WikiPage
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WikiOrderTest {
    private fun page(id: String, kind: String = Category.Character, title: String = id, aff: String? = null, at: Long = 0, year: Int? = null, order: Int? = null) =
        WikiPage(id, kind, title, affiliation = aff, updatedAt = at, time = if (kind == Category.Event) EventTime(year) else null, order = order)

    private val nation = page("n", Category.Nation, "북쪽 섬나라")
    private val inside = page("f1", Category.Faction, "등불조합", aff = "n")
    private val loose = page("f2", Category.Faction, "밀수선단")
    private val people = listOf(
        page("a", title = "하늬", aff = "f1", at = 1), page("b", title = "무진", aff = "f1", at = 5), page("c", title = "라온", aff = "f2"),
        page("d", title = "미르"), page("e", title = "소라", aff = "n"), page("x", title = "가온", aff = "지워진 것"),
    )
    private val all = people + nation + inside + loose

    @Test fun `소속으로 묶고 소속 없음은 맨 뒤`() {
        val g = groupPages(people, all, WikiSort.Name)
        assertEquals(listOf("북쪽 섬나라", "북쪽 섬나라 › 등불조합", "밀수선단", "소속 없음"), g.map { it.title })
        assertEquals(listOf("무진", "하늬"), g[1].pages.map { it.title })
        assertEquals(listOf("가온", "미르"), g[3].pages.map { it.title })
        assertNull(g[3].id)
    }

    @Test fun `정렬을 바꿔도 묶음의 차례는 그대로`() {
        val g = groupPages(people.map { if (it.id == "a") it.copy(updatedAt = 9) else it }, all, WikiSort.Recent)
        assertEquals(groupPages(people, all, WikiSort.Name).map { it.title }, g.map { it.title })
        assertEquals(listOf("하늬", "무진"), g[1].pages.map { it.title })
    }

    @Test fun `즐겨찾기를 눌러도 줄의 자리는 그대로`() {
        val g = groupPages(people.map { if (it.id == "a") it.copy(favorite = true) else it }, all, WikiSort.Name)
        assertEquals(listOf("무진", "하늬"), g[1].pages.map { it.title })
    }

    private fun event(id: String, year: Int?, aff: String? = null, order: Int? = null) = page(id, Category.Event, aff = aff, year = year, order = order)

    @Test fun `연도 순서, 때 모름은 맨 뒤, 하위 사건은 상위 바로 아래`() {
        val o = timelineOrder(listOf(event("모름", null), event("나", 312), event("가의 하위", 312, "나"), event("다", 312), event("옛일", -120)))
        assertEquals(listOf("옛일", "나", "가의 하위", "다", "모름"), o.map { it.id })
    }

    @Test fun `정해 둔 순서가 있으면 그대로 따른다`() {
        val o = timelineOrder(listOf(event("나", 312, order = 1), event("하위", 312, "나", order = 0), event("새것", 312)))
        assertEquals(listOf("하위", "나", "새것"), o.map { it.id })
    }

    @Test fun `서로를 상위로 가리켜도 빠지는 사건이 없다`() {
        assertEquals(setOf("가", "나"), timelineOrder(listOf(event("가", 1, "나"), event("나", 1, "가"))).map { it.id }.toSet())
    }

    @Test fun `연도는 윗줄과 다를 때만 적는다`() {
        val o = timelineOrder(listOf(event("가", 312), event("나", 312, "가"), event("다", 318), event("라", null, "가")))
        val r = timelineRows(o, o, "때 모름")
        assertEquals(listOf("312년", null, "318년", "때 모름"), r.map { it.label })
        assertEquals(listOf(false, true, false, false), r.map { it.under })
        assertEquals("가", r[3].parent?.id)
    }

    @Test fun `순서는 같은 해 안에서만 바뀐다`() {
        val o = timelineOrder(listOf(event("가", 1), event("나", 1), event("다", 1), event("라", 2)))
        assertEquals(listOf("나", "다", "가", "라"), moveInYear(o, "가", "다")?.map { it.id })
        assertEquals(listOf("다", "가", "나", "라"), moveInYear(o, "다", "가")?.map { it.id })
        assertNull(moveInYear(o, "가", "라"))
        assertNull(moveInYear(o, "가", "title"))
        assertNull(stepInYear(o, "가", -1))
        assertNull(stepInYear(o, "다", 1))
        assertEquals(listOf("나", "가", "다", "라"), stepInYear(o, "가", 1)?.map { it.id })
        assertEquals(listOf("가", "나", "다"), sameYear(o, "나"))
    }

    @Test fun `간추린 속성은 시안의 차례대로, 빈 것은 뺀다`() {
        val p = page("a", aff = "f1").copy(infobox = listOf(InfoField("역할", "견습 항해사"), InfoField("고향", "북항", "p"), InfoField("나이", "")))
        val r = peekProps(p, (all + page("p", Category.Place, "북항")).associateBy { it.id }, "때")
        assertEquals(listOf("역할", "소속", "고향"), r.map { it.label })
        assertEquals("[[page:p|북항]]", r[2].text)
    }

    @Test fun `관계는 한 페이지에 한 번, 이쪽이 적은 것이 먼저`() {
        val a = page("a").copy(relations = listOf(Relation("b", "스승")))
        val b = page("b").copy(relations = listOf(Relation("a", "제자")))
        val c = page("c").copy(relations = listOf(Relation("a", "옛 친구")))
        val list = listOf(a, b, c)
        assertEquals(listOf("b" to "스승", "c" to "옛 친구"), peekRelations(a, list, list.associateBy { it.id }).map { it.page.id to it.label })
    }
}
