package app.civilight.pro.feature.mindmap.impl

import androidx.compose.ui.geometry.Offset
import app.civilight.pro.core.data.MapView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 판의 지금 모습: 저장소와 맞추기 · 끌기 · 잇기 · 보기. 동작 줄이기로 두고 움직임 없이 결과만 본다. */
class GraphStateTest {
    private fun card(id: String, x: Float, y: Float) = CardInfo(id, CardInfo.Kind.Page, x, y, id)
    private fun line(id: String, a: String, b: String) = Line(id, null, a, b, "", toB = true, toA = false)
    private fun state() = GraphState(2f, CoroutineScope(Dispatchers.Unconfined)).also { it.reduced = true; it.view.reduced = true; it.view.resize(1000f, 1000f) }
    private fun GraphState.put(cards: List<CardInfo>, lines: List<Line> = emptyList()) = sync(cards, { Tile(60f, 28f) }, lines, { _, _ -> error("이름 없음") }, TIDY, jump = !view.ready)
    private fun near(a: Float, b: Float) = assertTrue(abs(a - b) < 0.6f, "$a ≠ $b")

    @Test fun `고르지_않은_카드도_바로_끌리고_놓은_자리를_돌려준다`() {
        val s = state(); s.put(listOf(card("a", 0f, 0f), card("b", 300f, 300f))); s.view.open(null)
        val v = s.view; val from = Offset(v.screenX(0f) + 10f, v.screenY(0f))
        assertEquals("a", s.cardAt(from)?.id)
        s.lift(s.nodes.getValue("a"), from)
        s.dragTo(from + Offset(100f, 40f))
        val (id, x, y) = assertNotNull(s.drop(0f, 0f))
        assertEquals("a", id); near(x, 100f / (2 * v.zoom)); near(y, 40f / (2 * v.zoom))
        assertEquals("a", s.order.last().id)
    }

    @Test fun `끄는_카드는_다른_카드의_가운데에_붙고_정렬선이_뜬다`() {
        val s = state(); s.put(listOf(card("a", 0f, 0f), card("b", 200f, 300f))); s.view.open(MapView(100f, 150f, 1f))
        val v = s.view; val from = Offset(v.screenX(0f), v.screenY(0f))
        s.lift(s.nodes.getValue("a"), from)
        assertTrue(s.dragTo(from + Offset(200f * 2 - 8f, 100f)))
        assertEquals(1, s.guides.count { it.vertical })
        near(s.drop(0f, 0f)!!.second, 200f)
        assertTrue(s.guides.isEmpty())
    }

    @Test fun `점선은_24_안의_카드에만_붙고_이미_이어진_카드에는_붙지_않는다`() {
        val s = state()
        s.put(listOf(card("a", 0f, 0f), card("b", 200f, 0f), card("c", 0f, 200f)), listOf(line("e", "a", "b"))); s.view.open(MapView(100f, 100f, 1f))
        val v = s.view
        s.startPull("a")
        s.pullTo(Offset(v.screenX(200f), v.screenY(0f))); assertNull(s.pull?.to)
        s.pullTo(Offset(v.screenX(0f), v.screenY(200f - 28f - 30f))); assertNull(s.pull?.to)
        assertTrue(s.pullTo(Offset(v.screenX(0f), v.screenY(200f - 28f - 20f))))
        assertEquals("c", s.pull?.to?.id)
    }

    @Test fun `저장소에서_빠진_카드와_선은_사라지고_끌던_카드가_지워지면_끌기도_끝난다`() {
        val s = state(); s.put(listOf(card("a", 0f, 0f), card("b", 200f, 0f)), listOf(line("e", "a", "b"))); s.view.open(null)
        s.lift(s.nodes.getValue("a"), Offset(10f, 10f))
        s.put(listOf(card("b", 200f, 0f)))
        assertNull(s.drop(0f, 0f)); assertTrue(s.lines.isEmpty()); assertEquals(1, s.leaving.size); assertEquals(1, s.fading.size)
    }

    @Test fun `카드_200장에서_끄는_동안의_셈이_한_장면을_넘지_않는다`() {
        val s = state(); val r = kotlin.random.Random(7)
        val cards = List(200) { card("n$it", (it % 15) * 260f + r.nextInt(60), (it / 15) * 150f + r.nextInt(40)) }
        val lines = List(300) { val a = r.nextInt(200); val b = (a + 1 + r.nextInt(30)) % 200; line("e$it", "n${minOf(a, b)}", "n${maxOf(a, b)}") }
        s.put(cards, lines); s.view.open(null)
        val n = s.nodes.getValue("n97"); val at = Offset(s.view.screenX(n.x), s.view.screenY(n.y))
        fun drag(times: Int): Double { s.lift(n, at); val t = System.nanoTime(); repeat(times) { s.dragTo(at + Offset(it * 1.7f, it * 1.1f)) }; return (System.nanoTime() - t) / 1e6 / times }
        drag(200); s.cancelDrag()
        val t = System.nanoTime(); s.lift(n, at); val lift = (System.nanoTime() - t) / 1e6; s.cancelDrag()
        val each = drag(200); s.drop(0f, 0f)
        println("집기 $lift ms · 끄는 한 장면 $each ms")
        assertTrue(each < 4.0, "한 장면 $each ms")
    }

    @Test fun `접고_펴도_보던_가운데와_배율은_그대로이고_맞춤이었으면_다시_맞춘다`() {
        val s = state(); s.put(listOf(card("a", 0f, 0f), card("b", 400f, 300f)))
        s.view.open(MapView(120f, 40f, 1.5f)); s.view.resize(2000f, 700f)
        near(s.view.mark.x, 120f); near(s.view.mark.y, 40f); assertEquals(1.5f, s.view.zoom)
        s.view.fit(); s.view.resize(1000f, 1000f)
        val a = s.view.zoom; s.view.fit(); assertEquals(a, s.view.zoom)
    }

    @Test fun `기억한_자리에_카드가_없으면_전체를_보인다`() {
        val s = state(); s.put(listOf(card("a", 0f, 0f))); s.view.open(MapView(9000f, 9000f, 1f))
        near(s.view.mark.x, 0f); near(s.view.mark.y, 0f)
    }

    @Test fun `키보드에_가린_만큼만_올렸다가_돌아온다`() {
        val s = state(); s.put(listOf(card("a", 0f, 0f), card("b", 0f, 200f))); s.view.open(MapView(0f, 0f, 1f))
        val y = s.view.y
        s.view.lift(228f, 500f); near(s.view.screenY(228f), 500f - 48f)
        s.view.unlift(); near(s.view.y, y)
        s.view.lift(-100f, 500f); near(s.view.y, y)
    }

    @Test fun `휠은_가리킨_점을_붙들고_배율을_바꾼다`() {
        val s = state(); s.put(listOf(card("a", 0f, 0f), card("b", 200f, 200f))); s.view.open(MapView(100f, 100f, 1f))
        val x = s.view.worldX(600f); s.view.wheel(1.3f, 600f, 500f)
        near(s.view.worldX(600f), x); assertEquals(1.3f, s.view.zoom)
        s.view.wheel(9f, 600f, 500f); assertEquals(MAX_ZOOM, s.view.zoom)
    }
}
