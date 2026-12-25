package app.civilight.pro.feature.mindmap.impl

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.NodeInfo
import app.civilight.pro.core.model.NodeRole
import app.civilight.pro.core.model.Relation
import app.civilight.pro.core.model.WikiPage
import kotlin.random.Random
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class BoardTest {
    private val names = listOf("p0", "p1", "p2", "p3")
    private fun page(id: String) = WikiPage(id, Category.Character, "이름 $id")
    private fun board(n: Int = 4, wiki: Boolean = true): Board {
        var b = Board(blankMap(), if (wiki) names.associateWith { emptyList() } else null)
        for (i in 0 until n) b = b.put(Item.Page(page("p$i")), i * 200f, 0f, id = "n$i")
        return b
    }
    private var next = 0
    private val ids = { "e${next++}" }
    private fun Board.line(label: String) = linesOf(map).first { it.label == label }
    /** 다시 맞춰도 바뀔 것이 없어야 한다 — 아니면 고친 선이 되살아난다. */
    private fun Board.steady() = also { assertSame(it, it.synced()) }

    @Test fun 저장된_상자의_가운데가_카드의_자리() {
        val b = board(1)
        val n = b.map.canvas.nodes.single()
        assertEquals(-84 to -28, n.x to n.y)
        assertEquals(40 - 84, b.moved(mapOf("n0" to (40f to 0f))).map.canvas.nodes.single().x)
    }

    @Test fun 이으면_관계도_적히고_맞춰도_그대로() {
        val b = board().joined("n0", "n1", " 스승 ", Way.Out, ids).steady()
        assertEquals(listOf(Relation("p1", "스승")), b.relations!!["p0"])
        assertTrue(b.relations["p1"]!!.isEmpty())
        val l = linesOf(b.map).single()
        assertTrue(l.toB && !l.toA && l.from == "n0" && l.to == "n1")
        val back = board().joined("n0", "n1", "", Way.In, ids).steady()
        assertEquals(listOf(Relation("p0", "")), back.relations!!["p1"])
    }

    @Test fun 서로는_두_쪽에_적고_화살촉_없는_선_하나() {
        val b = board().joined("n1", "n0", "옛 친구", Way.Both, ids).steady()
        assertEquals("옛 친구", b.relations!!["p0"]!!.single().label); assertEquals("옛 친구", b.relations["p1"]!!.single().label)
        assertEquals(2, b.map.canvas.edges.size)
        val l = linesOf(b.map).single()
        assertTrue(l.mutual)
        val one = b.flipped(l).steady()
        assertTrue(linesOf(one.map).single().let { !it.mutual && it.id == l.id }); assertEquals(1, one.relations!!.values.sumOf { it.size })
        val r = b.renamed(l, "원수").steady()
        assertEquals("원수", linesOf(r.map).single().label); assertEquals("원수", r.relations!!["p1"]!!.single().label)
        val c = b.cut(l).steady()
        assertTrue(c.map.canvas.edges.isEmpty() && c.relations!!.values.all { it.isEmpty() })
    }

    @Test fun 방향을_바꾸면_관계가_상대_페이지로_옮겨_간다() {
        val b = board().joined("n0", "n1", "스승", Way.Out, ids).joined("n0", "n2", "고향", Way.Out, ids)
        val f = b.flipped(b.line("스승")).steady()
        assertEquals(listOf(Relation("p2", "고향")), f.relations!!["p0"]); assertEquals(listOf(Relation("p0", "스승")), f.relations["p1"])
        assertEquals("n1", f.line("스승").from)
        assertEquals(b.relations!!["p0"]!!.toSet(), f.flipped(f.line("스승")).steady().relations!!["p0"]!!.toSet())
    }

    @Test fun 이름을_바꾸면_같은_관계의_자리에서_바뀌고_같은_이름은_합쳐진다() {
        val b = board().joined("n0", "n1", "스승", Way.Out, ids).joined("n0", "n2", "고향", Way.Out, ids).joined("n0", "n1", "은인", Way.Out, ids)
        val r = b.renamed(b.line("스승"), "선배").steady()
        assertEquals(listOf("선배", "고향", "은인"), r.relations!!["p0"]!!.map { it.label })
        val m = b.renamed(b.line("은인"), "스승").steady()
        assertEquals(1, linesOf(m.map).count { it.label == "스승" }); assertEquals(2, m.relations!!["p0"]!!.size)
        assertEquals("", linesOf(b.renamed(b.line("고향"), "  ").steady().map).first { it.b == "n2" }.label)
    }

    @Test fun 같은_두_카드의_선들은_벌려_놓는다() {
        val b = board().joined("n0", "n1", "스승", Way.Out, ids).joined("n0", "n1", "제자", Way.In, ids)
        val l = linesOf(b.map)
        assertEquals(2, l.size); assertEquals(44f, kotlin.math.abs(l[0].lane - l[1].lane))
        assertEquals(l[0].a, l[1].a)
    }

    @Test fun 위키에서_바뀐_관계를_따라간다() {
        val b = board(2)
        val more = b.copy(relations = b.relations!! + ("p0" to listOf(Relation("p1", "동료"), Relation("p3", "지도에 없음")))).synced(ids)
        assertEquals(listOf("동료"), more.map.canvas.edges.map { it.label })
        assertTrue(more.copy(relations = names.associateWith { emptyList() }).synced().map.canvas.edges.isEmpty())
        // 지워진 페이지의 선은 남긴다.
        assertEquals(1, more.copy(relations = mapOf("p0" to emptyList())).synced().map.canvas.edges.size)
        // 이미 관계가 있는 페이지를 놓으면 선이 함께 생긴다.
        val late = more.put(Item.Page(page("p3")), 0f, 300f, id = "n3")
        assertEquals(2, late.map.canvas.edges.size)
    }

    @Test fun 메모_관계도의_선은_그냥_선() {
        val b = board(wiki = false).joined("n0", "n1", "까닭", Way.Out, ids)
        assertSame(b, b.synced()); assertEquals(null, b.relations)
        assertEquals("n1", b.flipped(b.line("까닭")).line("까닭").from)
    }

    @Test fun 카드를_빼도_페이지의_관계는_남는다() {
        val b = board().joined("n0", "n1", "스승", Way.Out, ids)
        val w = b.without("n1").steady()
        assertTrue(w.map.canvas.edges.isEmpty() && "n1" !in w.map.sidecar.nodes); assertEquals(1, w.relations!!["p0"]!!.size)
        assertEquals(b, w.reverted(b, w))
    }

    @Test fun 되돌리면_그것만_물린다() {
        val a = board().joined("n0", "n1", "스승", Way.Out, ids)
        val moved = a.moved(mapOf("n0" to (500f to 500f), "n1" to (900f to 0f)))
        val later = moved.moved(mapOf("n2" to (77f to 77f))).joined("n2", "n3", "동료", Way.Both, ids)
        val u = later.reverted(a, moved).steady()
        assertEquals(a.map.node("n0"), u.map.node("n0")); assertEquals(later.map.node("n2"), u.map.node("n2")); assertEquals(3, u.map.canvas.edges.size)
        val joined = later.reverted(moved.moved(mapOf("n2" to (77f to 77f))), later).steady()
        assertEquals(1, joined.map.canvas.edges.size); assertTrue(joined.relations!!["p2"]!!.isEmpty())
    }

    @Test fun 무엇을_하든_되돌리면_처음과_같다() {
        val rnd = Random(21)
        repeat(300) {
            var b = board()
            repeat(4) { val x = rnd.nextInt(4); val y = (x + 1 + rnd.nextInt(3)) % 4; b = b.joined("n$x", "n$y", listOf("", "가", "나").random(rnd), Way.entries.random(rnd), ids) }
            b.steady()
            val lines = linesOf(b.map); val l = lines.random(rnd)
            val n = when (rnd.nextInt(5)) { 0 -> b.renamed(l, "다"); 1 -> b.flipped(l); 2 -> b.cut(l); 3 -> b.without("n${rnd.nextInt(4)}"); else -> b.put(Item.Text("글"), 0f, 0f) }
            n.steady()
            val u = n.reverted(b, n).steady()
            assertEquals(b.map.canvas.nodes, u.map.canvas.nodes); assertEquals(b.map.canvas.edges.toSet(), u.map.canvas.edges.toSet())
            assertEquals(b.relations!!.mapValues { it.value.toSet() }, u.relations!!.mapValues { it.value.toSet() })
        }
    }

    @Test fun 사이드카가_없으면_파일_경로로_짐작한다() {
        val b = board(1)
        val bare = b.map.copy(sidecar = b.map.sidecar.copy(nodes = emptyMap()))
        assertEquals(NodeInfo(NodeRole.Page, pageId = "p0"), bare.infoOf(bare.canvas.nodes.single()))
        assertEquals("n0", bare.nodeOfPage("p0")); assertFalse(bare.nodeOfPage("p1") != null)
    }
}
