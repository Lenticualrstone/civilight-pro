package app.civilight.pro.feature.mindmap.impl

import kotlin.random.Random
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ArrangeTest {
    private fun boxes(t: List<Tile>, p: List<Pair<Float, Float>>) = t.indices.map { CardBox(p[it].first, p[it].second, t[it].hw, t[it].hh) }
    private fun apart(b: List<CardBox>) { for (i in b.indices) for (j in 0 until i) assertTrue(!b[i].overlaps(b[j], 16f), "$i · $j 겹침") }
    private fun behind(b: List<CardBox>, links: List<Pair<Int, Int>>): Int = links.count { (x, y) ->
        val c = Curve().apply { set(b[x], b[y], 0f) }; b.indices.any { it != x && it != y && c.crosses(b[it], 0f) }
    }

    @Test fun 별_모양은_시안처럼_가운데와_네_귀퉁이() {
        // 무진 · 하늬 · 라온 · 북항 · 미르
        val t = listOf(48f, 69f, 72f, 45f, 72f).map { Tile(it, 28f) }
        val p = arrange(t, listOf(0 to 1, 1 to 2, 1 to 3, 1 to 4), 451f / 675f, 500f, 500f)
        val hub = p[1]
        assertEquals(setOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1), listOf(0, 2, 3, 4).map { (if (p[it].first < hub.first) -1 else 1) to (if (p[it].second < hub.second) -1 else 1) }.toSet())
        assertTrue(p[0].first < hub.first && p[0].second < hub.second, "첫 카드는 왼쪽 위")
        assertTrue(p[2].first > hub.first && p[2].second < hub.second, "둘째는 오른쪽 위")
        apart(boxes(t, p))
    }

    @Test fun 여러_모양을_겹치지_않게_놓고_같은_것은_늘_같게() {
        val rnd = Random(11)
        repeat(40) {
            val n = rnd.nextInt(1, 40)
            val t = List(n) { Tile(rnd.nextInt(40, 100).toFloat(), 28f) }
            val links = (1 until n).filter { rnd.nextInt(5) > 0 }.map { rnd.nextInt(it) to it }
            val a = arrange(t, links, if (it % 2 == 0) 0.67f else 1.1f)
            assertEquals(a, arrange(t, links, if (it % 2 == 0) 0.67f else 1.1f))
            val b = boxes(t, a)
            apart(b)
            assertTrue(behind(b, links) <= links.size / 6, "${behind(b, links)} / ${links.size}")
            val all = boundsOf(b)!!
            assertTrue(kotlin.math.abs(all.x) < 0.5f && kotlin.math.abs(all.y) < 0.5f)
        }
    }

    @Test fun 이어지지_않은_카드는_아래에_줄을_맞춘다() {
        val t = List(9) { Tile(60f, 28f) }
        val p = arrange(t, listOf(0 to 1, 1 to 2), 0.67f)
        assertTrue((3..8).minOf { p[it].second } > (0..2).maxOf { p[it].second })
        assertTrue(arrange(emptyList(), emptyList(), 1f).isEmpty())
        assertEquals(0f to 0f, arrange(listOf(Tile(60f, 28f)), emptyList(), 1f).single())
    }

    @Test fun 카드_200장_선_300개도_금방() {
        fun cards(n: Int): Pair<List<Tile>, List<Pair<Int, Int>>> {
            val rnd = Random(5); val tied = n * 9 / 10
            return List(n) { Tile(rnd.nextInt(45, 100).toFloat(), 28f) } to (1 until tied).map { rnd.nextInt(it) to it } + List(n * 6 / 10) { rnd.nextInt(tied) to rnd.nextInt(tied) }
        }
        val (t, links) = cards(200); val (few, ties) = cards(50)
        val small = fastest(4) { arrange(few, ties, 0.67f) }
        val all = fastest(2) { arrange(t, links, 0.67f) }
        println("자동 정렬 200장 $all ms · 50장 $small ms · ${all / small}배")
        apart(boxes(t, arrange(t, links, 0.67f)))
        // 네 배의 카드에 네 배의 세제곱을 넘지 않는다.
        assertTrue(all < small * 64, "50장의 ${all / small}배")
    }
}
