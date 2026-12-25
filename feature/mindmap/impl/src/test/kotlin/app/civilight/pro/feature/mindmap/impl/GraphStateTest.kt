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

    /** 견줄 것: 모든 선의 길을 처음부터 찾기. */
    private fun everyRoute(s: GraphState) {
        val spots = s.order.associateWith { it.spot() }; val all = spots.values.toList(); val c = Curve()
        for (e in s.lines) routeOf(spots.getValue(e.a), spots.getValue(e.b), e.line.lane, e.nameW, all, 0f, c)
    }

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
        s.tie.start("a")
        s.tie.follow(Offset(v.screenX(200f), v.screenY(0f))); assertNull(s.tie.pull?.to)
        s.tie.follow(Offset(v.screenX(0f), v.screenY(200f - 28f - 30f))); assertNull(s.tie.pull?.to)
        assertTrue(s.tie.follow(Offset(v.screenX(0f), v.screenY(200f - 28f - 20f))))
        assertEquals("c", s.tie.pull?.to?.id)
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
        val each = fastest(5) { s.lift(n, at); repeat(100) { s.dragTo(at + Offset(it * 1.7f, it * 1.1f)) }; s.cancelDrag() } / 100
        val whole = fastest(5) { everyRoute(s) }
        println("끄는 한 장면 $each ms · 길을 모두 찾기 $whole ms")
        // 붙은 선과 걸리는 선만 다시 찾는다.
        assertTrue(each < whole / 3, "한 장면 $each ms · 모두 찾기 $whole ms")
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

    @Test fun `끝에서_집은_카드는_손가락이_벗어나거나_더_가기_전에는_판을_흐르게_하지_않는다`() {
        val s = state(); s.put(listOf(card("a", 0f, 0f), card("b", 900f, 0f))); s.view.open(MapView(230f, 0f, 1f))
        val v = s.view; val from = Offset(20f, v.screenY(0f)); val x = v.x
        s.lift(s.nodes.getValue("a"), from)
        s.dragTo(from + Offset(10f, 0f)); s.tick(); near(v.x, x)
        s.dragTo(Offset(300f, from.y)); s.tick(); near(v.x, x)
        s.dragTo(from); s.tick(); assertTrue(v.x > x + 1f)
    }

    @Test fun `키보드로_겨눈_카드가_끝에_있어도_판은_흐르지_않는다`() {
        val s = state(); s.put(listOf(card("a", 0f, 0f), card("b", 240f, 0f))); s.view.open(MapView(0f, 0f, 1f))
        val x = s.view.x
        s.tie.start("a"); s.tie.toward(s.nodes.getValue("b")); repeat(5) { s.tick() }
        near(s.view.x, x); assertEquals("b", s.tie.pull?.to?.id)
    }

    @Test fun `맞추는_도중의_누름은_버리지_않는다`() {
        val s = state(); s.put(listOf(card("a", 0f, 0f), card("b", 400f, 300f))); s.view.open(MapView(0f, 0f, 1f))
        s.view.fit(); assertEquals(false, s.view.stop())
    }

    @Test fun `카드_하나가_자라면_거기_걸린_선만_비켜_가고_줄면_돌아온다`() {
        val s = state(); val cards = List(8) { card("n$it", it * 400f, 900f) } + listOf(card("a", 0f, 0f), card("b", 400f, 0f), card("m", 200f, 80f))
        s.put(cards, listOf(line("e", "a", "b"), line("f", "n0", "n1"))); s.view.open(null)
        assertEquals(0f, s.line("e")!!.route.bend)
        s.rewrite(s.nodes.getValue("m"), "긴 글") { Tile(60f, 90f) }
        assertTrue(s.line("e")!!.route.bend != 0f); assertEquals(0f, s.line("f")!!.route.bend)
        s.rewrite(s.nodes.getValue("m"), "글") { Tile(60f, 28f) }
        assertEquals(0f, s.line("e")!!.route.bend)
    }

    @Test fun `카드_200장에서_한_글자를_쓸_때마다_길을_모두_다시_찾지_않는다`() {
        val s = state(); val r = kotlin.random.Random(7)
        val cards = List(200) { card("n$it", (it % 15) * 260f + r.nextInt(60), (it / 15) * 150f + r.nextInt(40)) }
        val lines = List(300) { val a = r.nextInt(200); val b = (a + 1 + r.nextInt(30)) % 200; line("e$it", "n${minOf(a, b)}", "n${maxOf(a, b)}") }
        s.put(cards, lines); s.view.open(null)
        val n = s.nodes.getValue("n97")
        val each = fastest(5) { repeat(20) { k -> s.rewrite(n, "글$k") { Tile(60f, 28f + k % 7 * 10) } } } / 20
        val whole = fastest(5) { everyRoute(s) }
        println("한 글자 $each ms · 길을 모두 찾기 $whole ms")
        assertTrue(each < whole * 0.8, "한 글자 $each ms · 모두 찾기 $whole ms")
    }

    @Test fun `점선은_손가락까지_뻗고_놓으면_카드로_되감긴다`() {
        val s = state(); s.reduced = false; s.put(listOf(card("a", 0f, 0f), card("b", 600f, 0f))); s.view.open(MapView(100f, 100f, 1f))
        val v = s.view; s.tie.start("a")
        for (i in 1..20) { s.tie.follow(Offset(v.screenX(10f * i), v.screenY(10f * i))); s.tick() }
        repeat(60) { s.tick() }
        near(s.tie.pull!!.x, 200f); near(s.tie.pull!!.y, 200f)
        s.tie.rewind(); repeat(200) { s.tick() }
        near(s.tie.pull!!.x, 60f); assertEquals(false, s.tie.pull!!.out)
        s.tie.toward(s.nodes.getValue("b")); repeat(120) { s.tick() }
        near(s.tie.pull!!.x, 600f - 60f)
    }

    @Test fun `막대에_덮인_카드만_그만큼_올라간다`() {
        val s = state(); s.put(listOf(card("a", 0f, 0f), card("b", 0f, 200f))); s.view.open(MapView(100f, 0f, 1f))
        val y = s.view.y; val a = s.nodes.getValue("a").spot(); val b = s.nodes.getValue("b").spot()
        s.view.uncover(a, 520f, 168f); near(s.view.y, y)
        s.view.uncover(b, 520f, 168f); near(s.view.screenY(b.bottom), 1000f - 168f)
    }

    @Test fun `가장자리의_카드를_옆_칸에_열면_판이_비켜나고_닫으면_돌아온다`() {
        val s = state(); s.put(listOf(card("a", 0f, 0f), card("b", 150f, 0f), card("c", -150f, 0f))); s.view.open(MapView(0f, 0f, 1f))
        val v = s.view; val x = v.x
        v.lean(40f); near(v.x, x); v.unlean(); near(v.x, x)
        v.lean(150f); near(v.x, x - 64f); v.unlean(); near(v.x, x)
        v.lean(-150f); near(v.x, x + 64f)
        // 그 사이 사람이 판을 옮겼으면 닫아도 그대로 둔다.
        v.stop(); v.pan(v.now.copy(x = v.x + 30f)); val moved = v.x
        v.unlean(); near(v.x, moved)
    }
}
