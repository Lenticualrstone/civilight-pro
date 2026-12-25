package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.model.Relation
import app.civilight.pro.core.model.WikiPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class TiesTest {
    private fun p(id: String, vararg r: Pair<String, String>, archived: Boolean = false) = WikiPage(id, "character", id, relations = r.map { Relation(it.first, it.second) }, archived = archived)
    private fun seen(me: WikiPage, vararg all: WikiPage) = tiesOf(me, listOf(me) + all).map { Triple(it.page.id, it.label, it.way) }

    @Test fun `양쪽이 같은 이름이면 서로 하나로 보인다`() {
        val me = p("a", "b" to "동료", "c" to "스승")
        assertEquals(
            listOf(Triple("b", "동료", Way.Both), Triple("c", "스승", Way.Out), Triple("b", "라이벌", Way.In), Triple("d", "제자", Way.In)),
            seen(me, p("b", "a" to "동료", "a" to "라이벌"), p("c"), p("d", "a" to "제자"), p("e", "a" to "보관", archived = true)),
        )
    }

    @Test fun `지워진 상대는 뺀다`() = assertEquals(emptyList<Any>(), seen(p("a", "x" to "스승")))

    @Test fun `잇기는 방향대로, 이미 있으면 다시 적지 않는다`() {
        val (a, b) = tie(p("a"), p("b"), "스승", Way.Out)
        assertEquals(listOf(Relation("b", "스승")), a.relations)
        assertEquals(emptyList<Relation>(), b.relations)
        val (a2, b2) = tie(a, b, "스승", Way.Both)
        assertSame(a, a2)
        assertEquals(listOf(Relation("a", "스승")), b2.relations)
    }

    @Test fun `이름을 바꾸면 자리는 그대로, 서로인 것은 양쪽 모두`() {
        val (a, b) = retie(p("a", "b" to "동료", "c" to "적"), p("b", "a" to "동료"), "동료", "벗", Way.Both)
        assertEquals(listOf(Relation("b", "벗"), Relation("c", "적")), a.relations)
        assertEquals(listOf(Relation("a", "벗")), b.relations)
    }

    @Test fun `방향을 뒤집으면 적힌 쪽이 바뀐다`() {
        val (a, b) = retie(p("a", "b" to "스승"), p("b"), "스승", "스승", Way.In)
        assertEquals(emptyList<Relation>(), a.relations)
        assertEquals(listOf(Relation("a", "스승")), b.relations)
        val (a2, b2) = retie(a, b, "스승", "스승", Way.Out)
        assertEquals(listOf(Relation("b", "스승")), a2.relations)
        assertEquals(emptyList<Relation>(), b2.relations)
    }

    @Test fun `바꾼 이름이 이미 있으면 하나만 남는다`() {
        val (a, _) = retie(p("a", "b" to "동료", "b" to "벗"), p("b"), "동료", "벗", Way.Out)
        assertEquals(listOf(Relation("b", "벗")), a.relations)
    }

    @Test fun `끊으면 양쪽에서 그 관계만 사라진다`() {
        val (a, b) = untie(p("a", "b" to "동료", "b" to "라이벌"), p("b", "a" to "동료"), "동료")
        assertEquals(listOf(Relation("b", "라이벌")), a.relations)
        assertEquals(emptyList<Relation>(), b.relations)
    }
}
