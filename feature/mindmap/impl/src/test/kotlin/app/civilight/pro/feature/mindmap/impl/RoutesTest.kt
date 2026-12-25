package app.civilight.pro.feature.mindmap.impl

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RoutesTest {
    private fun box(x: Float, y: Float, hw: Float = 65f, hh: Float = 28f) = CardBox(x, y, hw, hh)
    private fun curve(a: CardBox, b: CardBox, r: Route) = Curve().apply { set(a, b, r.bend) }

    @Test fun 막는_카드가_없으면_곧게_가고_이름은_한가운데() {
        val a = box(104f, 280f, 48f); val b = box(342f, 280f, 69f)
        assertEquals(Route(0f, 0.5f), routeOf(a, b, 0f, 40f, emptyList()))
        val c = curve(a, b, Route(0f, 0.5f))
        assertTrue(abs(c.x(c.t0) - a.right) < 0.2f && abs(c.x(c.t1) - b.left) < 0.2f)
        assertTrue(abs(c.x(0.5f) - 223f) < 0.01f)
    }

    @Test fun 가운데_카드를_돌아간다() {
        val a = box(0f, 0f); val b = box(500f, 0f); val o = box(250f, 0f)
        val r = routeOf(a, b, 0f, 40f, listOf(o))
        assertTrue(r.bend != 0f)
        assertFalse(curve(a, b, r).crosses(o))
        // 이미 휘어 있는 쪽을 먼저 고른다: 끄는 동안 길이 반대쪽으로 튀지 않는다.
        assertTrue(routeOf(a, b, 0f, 40f, listOf(o), prefer = 60f).bend > 0 && routeOf(a, b, 0f, 40f, listOf(o), prefer = -60f).bend < 0)
    }

    @Test fun 선은_비켜_갔는데_이름이_걸리면_이름만_비켜_앉는다() {
        val a = box(0f, 0f, 40f); val b = box(600f, 0f, 40f); val o = box(300f, 41f, 40f)
        val r = routeOf(a, b, 0f, 60f, listOf(o))
        assertEquals(0f, r.bend)
        assertTrue(r.at != 0.5f)
        val c = curve(a, b, r)
        assertFalse(CardBox(c.x(r.at), c.y(r.at), 30f, LABEL_HH).overlaps(o, LABEL_GAP))
    }

    @Test fun 길을_찾았으면_어느_카드에도_걸리지_않는다() {
        val rnd = Random(7)
        var bent = 0; var stuck = 0; var all = 0
        repeat(300) {
            val cards = ArrayList<CardBox>()
            while (cards.size < 14) { val b = box(rnd.nextInt(-500, 500).toFloat(), rnd.nextInt(-500, 500).toFloat(), rnd.nextInt(45, 100).toFloat()); if (cards.none { it.overlaps(b, 24f) }) cards += b }
            val a = cards[0]; val b = cards[1]; val others = cards.drop(2)
            val r = routeOf(a, b, 0f, 50f, others); val c = curve(a, b, r); all++
            assertEquals(r, routeOf(a, b, 0f, 50f, others))
            if (!c.open) return@repeat
            if (r.bend != 0f) bent++
            if (others.any { c.crosses(it, 0f) }) stuck++
        }
        assertTrue(bent > 40, "돌아간 선 $bent")
        assertTrue(stuck <= all / 50, "길을 못 찾은 선 $stuck / $all")
    }

    @Test fun 같은_두_카드_사이의_선은_벌어진다() {
        val a = box(0f, 0f); val b = box(400f, 0f)
        val up = curve(a, b, routeOf(a, b, -22f, 40f, emptyList())); val down = curve(a, b, routeOf(a, b, 22f, 40f, emptyList()))
        assertTrue(abs(up.y(0.5f) - down.y(0.5f)) >= 43f)
    }

    @Test fun 붙어_있는_카드_사이에는_선을_그리지_않는다() {
        assertFalse(curve(box(0f, 0f), box(60f, 0f), Route(0f, 0.5f)).open)
        assertTrue(labelRoom(curve(box(0f, 0f), box(150f, 0f), Route(0f, 0.5f)), 60f) < 0)
    }

    @Test fun 선_가까이를_잰다() {
        val c = curve(box(0f, 0f), box(400f, 0f), Route(0f, 0.5f))
        assertTrue(abs(c.away(200f, 15f) - 15f) < 0.1f); assertTrue(c.away(200f, 90f) > 80f)
    }

    @Test fun 카드_200장_선_300개의_길을_한_번에_찾는다() {
        val rnd = Random(3)
        val cards = List(200) { box(it % 20 * 240f, it / 20 * 160f, rnd.nextInt(45, 100).toFloat()) }
        val links = List(300) { rnd.nextInt(200) to rnd.nextInt(200) }.filter { it.first != it.second }
        val c = Curve()
        repeat(3) { links.forEach { (a, b) -> routeOf(cards[a], cards[b], 0f, 50f, cards.filterIndexed { i, _ -> i != a && i != b }, curve = c) } }
        val t = System.nanoTime()
        links.forEach { (a, b) -> routeOf(cards[a], cards[b], 0f, 50f, cards.filterIndexed { i, _ -> i != a && i != b }, curve = c) }
        val ms = (System.nanoTime() - t) / 1e6
        println("길 찾기 ${links.size}개 $ms ms")
        assertTrue(ms < 1500, "$ms ms")
    }
}
