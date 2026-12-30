package app.civilight.pro.feature.wiki.impl

import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.BacklinkPage
import app.civilight.pro.core.model.CanvasDoc
import app.civilight.pro.core.model.CanvasEdge
import app.civilight.pro.core.model.CanvasNode
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.MapSidecar
import app.civilight.pro.core.model.NodeInfo
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import org.junit.Assert.assertEquals
import org.junit.Test

/** 화면에 무엇을 어떤 차례 · 틈으로 놓을지의 셈. */
class PageViewTest {
    private fun page(id: String, title: String = id, archived: Boolean = false, at: Long = 0) = WikiPage(id, "character", title, archived = archived, updatedAt = at)

    // ── 백링크 ──

    @Test fun `위의 관계와 하위 사건에 이미 보인 까닭은 백링크에서 뺀다`() {
        val all = listOf(BacklinkPage(page("a"), "관계"), BacklinkPage(page("b"), "관계 · 본문"), BacklinkPage(page("c"), "상위 사건"), BacklinkPage(page("d"), "상위 사건 · 각주"), BacklinkPage(page("e"), "관계"))
        assertEquals(listOf("b" to "본문", "d" to "각주", "e" to "관계"), otherLinks(all, tied = setOf("a", "b"), below = setOf("c", "d")).map { it.page.id to it.where })
    }

    // ── 이름으로 찾기 ──

    @Test fun `이름이 그 글로 시작하는 것이 먼저, 보관한 것과 자기는 뺀다`() {
        val all = listOf(page("1", "늙은 하늬"), page("2", "하늬"), page("3", "하늘"), page("4", "하나", archived = true), page("5", "하지"), page("6", ""))
        assertEquals(listOf("3", "2", "1"), findPages(all, "하늬".take(1) + "늘", null).map { it.id } + findPages(all, "하늬", null).map { it.id })
        assertEquals(listOf("3", "2", "1"), findPages(all, "하", "5").map { it.id })
    }

    @Test fun `글자를 다 치기 전에도 찾던 페이지가 남는다`() {
        val all = listOf(page("a", "등불"), page("b", "등부 해안"), page("c", "먼 등대"))
        assertEquals(listOf("a", "b", "c"), findPages(all, "등", null).map { it.id }.sorted())
        assertEquals(listOf("b", "a"), findPages(all, "등부", null).map { it.id })
        assertEquals(listOf("a"), findPages(all, "등불", null).map { it.id })
    }

    @Test fun `아무것도 적지 않으면 최근에 고친 것부터`() =
        assertEquals(listOf("b", "c", "a"), findPages(listOf(page("a", at = 1), page("b", at = 9), page("c", at = 5)), " ", null).map { it.id })

    // ── 관계도 블록 ──

    private fun node(id: String, x: Int, text: String? = null) = CanvasNode(id, "text", x, 0, 100, 60, text)
    private val map = NodeMap(
        "main",
        CanvasDoc(
            listOf(node("n1", 0), node("n2", 300), node("n3", 600), node("n4", 900, "\n첫 줄\n둘째 줄")),
            listOf(CanvasEdge("e1", "n1", "n2", label = "스승"), CanvasEdge("e2", "n2", "n1", label = "스승"), CanvasEdge("e3", "n2", "n3", label = "동료"), CanvasEdge("e4", "n1", "n4")),
        ),
        MapSidecar(mapOf("n1" to NodeInfo(pageId = "p1"), "n2" to NodeInfo(pageId = "p2"), "n3" to NodeInfo(chapterId = "ch"))),
    )
    private val pages = listOf(page("p1", "하늬"), page("p2", "무진")).associateBy { it.id }
    private fun view(b: PageBlock, id: String = "p1") = nodeView(map, b, id, pages) { "1장 · 등" }

    @Test fun `이 페이지 둘레는 곧바로 이어진 카드까지, 서로 이은 선은 하나로`() {
        val v = view(PageBlock("b", PageBlock.Node, scope = PageBlock.ScopePage))
        assertEquals(listOf("하늬", "무진", "첫 줄"), v.cards.map { it.title })
        assertEquals(listOf(Triple("n1", "n2", true), Triple("n1", "n4", false)), v.lines.map { Triple(it.from, it.to, it.both) })
        assertEquals(50f to 30f, v.cards.first().let { it.x to it.y })
    }

    @Test fun `관계도에 없는 페이지는 빈 모습`() = assertEquals(0, view(PageBlock("b", PageBlock.Node), id = "없음").cards.size)

    @Test fun `전체 범위는 모든 카드, 장 카드는 장의 이름`() =
        assertEquals(listOf("하늬", "무진", "1장 · 등", "첫 줄"), view(PageBlock("b", PageBlock.Node, scope = PageBlock.ScopeView)).cards.map { it.title })

    // ── 블록 사이의 틈 ──

    @Test fun `제목 바로 아래 글은 붙고, 나머지는 제 틈`() {
        fun gap(a: String, b: String, note: Boolean = false, wide: Boolean = false) = blockGap(PageBlock("a", a), PageBlock("b", b), note, wide)
        assertEquals(0.dp, gap(PageBlock.Section, PageBlock.Paragraph))
        assertEquals(8.dp, gap(PageBlock.Section, PageBlock.Image))
        assertEquals(12.dp, gap(PageBlock.Paragraph, PageBlock.Paragraph))
        assertEquals(16.dp, gap(PageBlock.Paragraph, PageBlock.Paragraph, note = true))
        assertEquals(16.dp, gap(PageBlock.Paragraph, PageBlock.Section))
        assertEquals(24.dp, gap(PageBlock.Paragraph, PageBlock.Section, wide = true))
        assertEquals(0.dp, blockGap(null, PageBlock("b", PageBlock.Section), note = false, wide = false))
    }

    // ── 관계 이름 추천 ──

    @Test fun `많이 쓴 관계 이름이 먼저, 흔한 이름은 뒤에 한 번씩`() {
        val a = page("a").copy(relations = listOf(app.civilight.pro.core.model.Relation("b", "라이벌"), app.civilight.pro.core.model.Relation("c", "라이벌"), app.civilight.pro.core.model.Relation("d", "동료")))
        assertEquals(listOf("라이벌", "동료", "스승", "가족", "친구"), tieNames(listOf(a)))
    }

    @Test fun `사이드 보기는 빈 글만 빼고 본문을 모두 보인다`() {
        val p = WikiPage("p", Category.Character, "하늬", blocks = listOf(
            PageBlock("a", PageBlock.Section, text = "소개"), PageBlock("b", PageBlock.Paragraph), PageBlock("c", PageBlock.Paragraph, text = "북항의 **견습**[^1][^2]. [[page:a|등]]"),
            PageBlock("d", PageBlock.Image, image = "x.webp"), PageBlock("e", PageBlock.Quote, text = "불은 꺼지지 않는다."),
        ))
        assertEquals(listOf("a", "c", "d", "e"), peekBlocks(p).map { it.id })
        assertEquals("각주 번호만 빠지고 서식과 링크는 남는다", "북항의 **견습**. [[page:a|등]]", peekBlocks(p)[1].text)
    }
}
