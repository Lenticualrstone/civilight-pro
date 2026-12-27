package app.civilight.pro.core.format; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.BlockSpot
import app.civilight.pro.core.model.CanvasDoc
import app.civilight.pro.core.model.CanvasEdge
import app.civilight.pro.core.model.CanvasNode
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.MapSidecar
import app.civilight.pro.core.model.NodeInfo
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.NodeRole
import app.civilight.pro.core.model.Relation
import app.civilight.pro.core.model.TrashLinks
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.check.Test
import kotlin.random.Random
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertNull
import app.civilight.pro.core.check.assertSame

class TrashPlaceTest {
    private val chapter = Chapter("ch", "1장")

    /** [ids]에서 하나씩 지웠다가 되살리는 흉내. */
    private class Bin(val chapter: Chapter, var ids: List<String>) {
        val trashed = LinkedHashMap<String, BlockSpot>()
        fun delete(id: String) {
            trashed[id] = TrashPlace.spot(chapter, ids, id, trashed.entries.reversed().map { it.key to it.value })
            ids = ids - id
        }
        fun restore(id: String) { ids = ids.toMutableList().apply { add(TrashPlace.place(ids, trashed.remove(id)!!)!!, id) } }
    }

    /** 어떤 순서로 지우고 어떤 순서로 되살려도 처음 차례로 돌아온다. */
    @Test
    fun anyOrderComesBackTheSame() {
        val all = ('a'..'j').map { "$it" }
        repeat(500) { seed ->
            val r = Random(seed)
            val b = Bin(chapter, all)
            val gone = all.shuffled(r).take(r.nextInt(1, all.size + 1))
            // 지우기와 되살리기를 섞는다.
            for (x in gone) { b.delete(x); if (r.nextInt(4) == 0) b.restore(b.trashed.keys.random(r)) }
            b.trashed.keys.toList().shuffled(r).forEach(b::restore)
            assertEquals(all, b.ids, "seed $seed")
        }
    }

    @Test
    fun placeWhenNeighborsAreGone() {
        val spot = BlockSpot("ch", "1장", before = listOf("b", "a"), after = listOf("d"), index = 2)
        assertEquals(2, TrashPlace.place(listOf("a", "b", "d"), spot))
        assertEquals(1, TrashPlace.place(listOf("a", "x", "d"), spot))
        assertEquals(1, TrashPlace.place(listOf("x", "d"), spot))
        assertNull(TrashPlace.place(listOf("x", "y"), spot), "기댈 이웃이 없음")
        assertEquals(0, TrashPlace.place(emptyList(), spot))
        assertEquals(0, TrashPlace.place(listOf("x"), BlockSpot("ch", "1장")), "맨 앞이던 것은 맨 앞으로")
    }

    @Test
    fun chapterGoesBackByIndex() {
        fun c(id: String, i: Int) = Chapter(id, id, index = i)
        assertEquals(listOf(c("a", 0), c("b", 1), c("d", 3)), TrashPlace.insert(listOf(c("a", 0), c("d", 3)), c("b", 1)))
        // 지운 사이 같은 번호를 받은 장이 있으면 뒤로 민다. 빈 번호를 만나면 거기까지만.
        assertEquals(listOf(c("a", 0), c("b", 1), c("x", 2), c("y", 3), c("z", 9)), TrashPlace.insert(listOf(c("a", 0), c("x", 1), c("y", 2), c("z", 9)), c("b", 1)))
    }

    @Test
    fun relationsReturnToTheirPlaces() {
        val page = WikiPage("p", "character", "하늬", affiliation = "x", relations = listOf(Relation("x", "스승"), Relation("y", "벗"), Relation("x", ""), Relation("x", "")))
        val cut = TrashPlace.cut(page, "x")!!
        assertNull(cut.rest.affiliation)
        assertEquals(listOf(Relation("y", "벗")), cut.rest.relations)
        assertEquals(page, TrashPlace.join(cut.rest, "x", cut.links))
        // 그 사이 다시 이은 관계는 겹치지 않고, 새로 정한 소속은 덮지 않는다.
        val edited = cut.rest.copy(affiliation = "z", relations = cut.rest.relations + Relation("x", "스승"))
        val back = TrashPlace.join(edited, "x", cut.links)
        assertEquals("z", back.affiliation)
        assertEquals(listOf("스승" to 1, "벗" to 1, "" to 2), listOf("스승", "벗", "").map { l -> l to back.relations.count { it.label == l } })
        assertNull(TrashPlace.cut(page, "none"))
        assertSame(page, TrashPlace.join(page, "x", cut.links))
    }

    @Test
    fun speakersReturnToTheirPlaces() {
        val c = chapter.copy(speakers = listOf("a", "b", "c"))
        val cut = TrashPlace.cut(c, "b")!!
        assertEquals(listOf("a", "c"), cut.rest.speakers)
        assertEquals(c, TrashPlace.join(cut.rest, "b", cut.links))
        assertSame(c, TrashPlace.join(c, "b", cut.links))
    }

    @Test
    fun cardsAndEdgesReturn() {
        fun n(id: String) = CanvasNode(id, "file", 0, 0, 100, 40)
        val map = NodeMap(
            "map_a",
            CanvasDoc(listOf(n("n1"), n("n2"), n("n3")), listOf(CanvasEdge("e1", "n1", "n2", label = "단서"), CanvasEdge("e2", "n3", "n1"), CanvasEdge("e3", "n2", "n3"))),
            MapSidecar(mapOf("n1" to NodeInfo(NodeRole.Page, "x"), "n2" to NodeInfo(NodeRole.Page, "y"), "n3" to NodeInfo(NodeRole.Note)), title = "실마리"),
        )
        val x = TrashPlace.cut(map, "x")!!
        assertEquals(listOf("n2", "n3") to listOf("e3"), x.rest.canvas.nodes.map { it.id } to x.rest.canvas.edges.map { it.id })
        assertEquals(map, TrashPlace.join(x.rest, x.links).rest)
        // 둘 다 뗐다가 하나만 돌아오면, 다른 끝이 없는 선은 넘겨준다.
        val y = TrashPlace.cut(x.rest, "y")!!
        val half = TrashPlace.join(y.rest, x.links, listOf(y.links))
        assertEquals(listOf("e1"), half.homeless.map { it.edge.id })
        assertEquals(listOf("n1", "n3") to listOf("e2"), half.rest.canvas.nodes.map { it.id } to half.rest.canvas.edges.map { it.id })
    }

    /** 한 문서의 관계 여럿을 어떤 순서로 떼고 이어도 처음 차례로 돌아온다. */
    @Test
    fun relationsReturnInAnyOrder() {
        val page = WikiPage("p", "character", "하늬", relations = listOf("a", "b", "c", "a", "d", "e").mapIndexed { i, t -> Relation(t, "$i") })
        val chapter = chapter.copy(speakers = listOf("e", "a", "d", "b", "c"))
        repeat(300) { seed ->
            val r = Random(seed)
            var p = page; var c = chapter
            val trash = LinkedHashMap<String, TrashLinks>()
            fun back(id: String) {
                val links = trash.remove(id)!!
                p = TrashPlace.join(p, id, links, trash.values.toList())
                c = TrashPlace.join(c, id, links, trash.values.toList())
            }
            for (id in listOf("a", "b", "c", "d", "e").shuffled(r).take(r.nextInt(1, 6))) {
                val others = trash.values.toList()
                val cp = TrashPlace.cut(p, id, others)!!; val cc = TrashPlace.cut(c, id, others)!!
                p = cp.rest; c = cc.rest; trash[id] = cp.links + cc.links
                if (r.nextInt(4) == 0) back(trash.keys.random(r))
            }
            trash.keys.toList().shuffled(r).forEach(::back)
            assertEquals(page, p, "seed $seed")
            assertEquals(chapter, c, "seed $seed")
        }
    }
}
