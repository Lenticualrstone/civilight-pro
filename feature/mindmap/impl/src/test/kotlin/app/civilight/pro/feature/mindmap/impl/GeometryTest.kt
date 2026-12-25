package app.civilight.pro.feature.mindmap.impl

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GeometryTest {
    private fun box(x: Float, y: Float, hw: Float = 65f, hh: Float = 28f) = CardBox(x, y, hw, hh)
    private fun near(a: Float, b: Float, by: Float = 0.05f) = assertTrue(abs(a - b) <= by, "$a ≠ $b")

    @Test fun 배율을_바꿔도_손가락_아래의_점은_그대로() {
        val rnd = Random(1)
        repeat(200) {
            val v = View(rnd.nextFloat() * 800 - 400, rnd.nextFloat() * 800 - 400, 0.25f + rnd.nextFloat() * 1.75f)
            val fx = rnd.nextFloat() * 1000; val fy = rnd.nextFloat() * 1000
            val n = v.zoomTo(0.1f + rnd.nextFloat() * 3f, fx, fy)
            assertTrue(n.zoom in MIN_ZOOM..MAX_ZOOM)
            near((fx - v.x) / v.zoom, (fx - n.x) / n.zoom, 0.5f)
            near((fy - v.y) / v.zoom, (fy - n.y) / n.zoom, 0.5f)
        }
    }

    @Test fun 맞추면_모든_카드가_여백_안에_들어오고_100퍼센트를_넘지_않는다() {
        val cards = listOf(box(100f, 280f), box(900f, 280f), box(500f, 1400f))
        val b = boundsOf(cards)!!
        val v = fitView(b, 1200f, 1800f, 2.6f)
        for (c in cards) {
            assertTrue(c.left * v.zoom * 2.6f + v.x >= 32 * 2.6f - 1 && c.right * v.zoom * 2.6f + v.x <= 1200 - 32 * 2.6f + 1)
            assertTrue(c.top * v.zoom * 2.6f + v.y >= 32 * 2.6f - 1 && c.bottom * v.zoom * 2.6f + v.y <= 1800 - 32 * 2.6f + 1)
        }
        assertEquals(1f, fitView(box(0f, 0f), 1200f, 1800f, 2.6f).zoom)
        assertNull(boundsOf(emptyList()))
    }

    @Test fun 판은_마지막_카드가_가운데에_올_때까지만_밀린다() {
        val b = boundsOf(listOf(box(0f, 0f), box(400f, 0f)))!!
        val r = panRange(b, 1f, 1000f, 1000f, 2f)
        near(r.minX, 500f - b.right * 2); near(r.maxX, 500f - b.left * 2)
        assertEquals(50f, rubber(50f, 0f, 100f, 160f))
        assertTrue(rubber(400f, 0f, 100f, 160f) in 100f..260f)
        assertTrue(rubber(-400f, 0f, 100f, 160f) in -160f..0f)
    }

    @Test fun 가운데나_끝이_가까우면_붙고_멀면_안_붙는다() {
        val o = box(100f, 100f, 60f)
        val s = snapTo(box(104f, 300f, 80f), listOf(o), 8f)
        near(s.dx, -4f); near(s.dy, 0f)
        val g = s.guides.single()
        assertTrue(g.vertical); near(g.at, 100f); near(g.from, 60f); near(g.to, 340f)
        // 가운데는 멀지만 왼쪽 끝이 맞는 때.
        val e = snapTo(box(125f, 300f, 80f), listOf(o), 8f)
        near(e.dx, -5f); near(e.guides.single().at, 40f)
        assertTrue(snapTo(box(160f, 300f, 80f), listOf(o), 8f).guides.isEmpty())
    }

    @Test fun 빈자리는_다른_카드와_떨어져_있다() {
        val taken = ArrayList<CardBox>()
        repeat(120) { val (x, y) = freeSpot(taken, 0f, 0f, 80f, 28f); val b = box(x, y, 80f); assertTrue(taken.none { it.overlaps(b, 24f) }); taken += b }
    }

    @Test fun 화살표는_그쪽의_가까운_카드로_간다() {
        val all = listOf(box(0f, 0f), box(240f, 10f), box(480f, 0f), box(0f, -200f), box(130f, 200f))
        assertEquals(1, nextCard(all[0], all, 1, 0)); assertEquals(3, nextCard(all[0], all, 0, -1)); assertEquals(4, nextCard(all[0], all, 0, 1)); assertNull(nextCard(all[0], all, -1, 0))
    }

    @Test fun 둥근_모서리_밖은_카드가_아니다() {
        val b = box(0f, 0f)
        assertTrue(b.holds(0f, 27f)); assertTrue(b.holds(64f, 0f)); assertTrue(!b.holds(64f, 27f))
        near(gapTo(b, 80f, 0f), 15f); near(gapTo(b, 0f, 0f), 0f)
    }
}
