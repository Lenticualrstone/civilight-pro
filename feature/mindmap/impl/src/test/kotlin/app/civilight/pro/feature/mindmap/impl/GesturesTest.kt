package app.civilight.pro.feature.mindmap.impl

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import org.junit.Test
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun listen(hands: PointerInputScope, d: Desk) = suspend { hands.graphTouches(d.state, d.g) }.startCoroutine(Continuation(EmptyCoroutineContext) { it.getOrThrow() })

/** 손가락이 판에 닿아 떨어질 때까지: 화면의 고리([graphTouches])를 그대로 돌리고 손가락만 지어낸다. */
class GesturesTest {
    private class TimeUp : RuntimeException()

    /** 판 위의 손가락들. 자리는 px(배율 1, 밀도 1이라 dp와 같다). */
    private class Hands(val d: Desk) : PointerInputScope, AwaitPointerEventScope, Density by Density(1f) {
        override val size = IntSize(1000, 800)
        override val extendedTouchPadding = Size.Zero
        override val viewConfiguration = object : ViewConfiguration {
            override val longPressTimeoutMillis = 500L; override val doubleTapTimeoutMillis = 300L; override val doubleTapMinTimeMillis = 40L; override val touchSlop = 18f
        }
        override var interceptOutOfBoundsChildEvents = false
        override var currentEvent = PointerEvent(emptyList()); private set
        private var waiting: Continuation<PointerEvent>? = null
        private var timed = false
        private var now = 0L
        private val down = LinkedHashMap<Long, Offset>()

        override suspend fun <R> awaitPointerEventScope(block: suspend AwaitPointerEventScope.() -> R): R = block(this)
        override suspend fun awaitPointerEvent(pass: PointerEventPass): PointerEvent = suspendCoroutine { waiting = it }
        override suspend fun <T> withTimeout(timeMillis: Long, block: suspend AwaitPointerEventScope.() -> T): T = block(this)
        override suspend fun <T> withTimeoutOrNull(timeMillis: Long, block: suspend AwaitPointerEventScope.() -> T): T? { timed = true; return try { block(this) } catch (_: TimeUp) { null } finally { timed = false } }

        init { listen(this, d) }

        private fun send(at: Map<Long, Offset>, up: Set<Long> = emptySet(), stolen: Boolean = false) {
            now += 16
            val e = PointerEvent(at.map { (id, p) -> PointerInputChange(PointerId(id), now, p, id !in up, now - 16, down[id] ?: p, id in down, isInitiallyConsumed = stolen) })
            down.clear(); down += at.filterKeys { it !in up }
            currentEvent = e
            waiting.let { w -> waiting = null; w?.resume(e) }
        }
        fun press(p: Offset, id: Long = 1) = send(down + (id to p))
        fun move(p: Offset, id: Long = 1) = send(down + (id to p))
        fun lift(id: Long = 1) = send(LinkedHashMap(down), setOf(id))
        /** 시스템이 손짓을 가져감: 모든 손가락이 이미 받아 간 채로 떨어진다. */
        fun steal() = send(LinkedHashMap(down), down.keys.toSet(), stolen = true)
        fun rest(ms: Long) { now += ms }
        /** 꾹 누르고 기다린다. 기다리는 이가 없으면 false. */
        fun hold(): Boolean { if (!timed) return false; now += 500; waiting.let { w -> waiting = null; w!!.resumeWithException(TimeUp()) }; return true }
        fun tap(p: Offset) { press(p); lift() }
        fun drag(from: Offset, to: Offset, steps: Int = 8) { press(from); for (i in 1..steps) move(from + (to - from) * (i / steps.toFloat())) }
    }
    private fun near(a: Float, b: Float, off: Float = 1f) = assertTrue(abs(a - b) < off, "$a ≠ $b")
    private fun Desk.saved(id: String) = shelf.now.map.node(id)!!.let { it.x + it.width / 2 to it.y + it.height / 2 }

    @Test fun 카드를_끌어_놓으면_그_자리가_저장되고_그_카드가_골라진다() {
        val d = Desk(); val h = Hands(d)
        h.drag(d.at(800f), d.at(800f, 160f)); assertTrue(d.state.nodes.getValue("n4").held); h.rest(300); h.move(d.at(800f, 160f)); h.lift(); d.rest()
        assertEquals(800 to 160, d.saved("n4")); assertEquals("n4", d.g.kept.picked); assertFalse(d.state.nodes.getValue("n4").held)
    }

    @Test fun 끌던_손가락을_시스템이_가져가면_카드는_온_자리로_돌아가고_저장되지_않는다() {
        val d = Desk(); val h = Hands(d); var seen: String? = null; d.g.onPick = { seen = it.id }
        h.drag(d.at(800f), d.at(800f, 160f)); h.steal(); d.rest()
        assertEquals(800 to 0, d.saved("n4")); near(d.state.nodes.getValue("n4").y, 0f); assertFalse(d.state.nodes.getValue("n4").held); assertEquals("n4", seen)
        // 대기만 한 손가락이면 누른 것도 아니다.
        val x = d.g.kept.picked; h.press(d.at(0f)); h.steal(); assertEquals(x, d.g.kept.picked); assertFalse(d.state.nodes.getValue("n0").pressed)
    }

    @Test fun 점은_조금만_끌어도_선이_나오고_다른_카드에_놓으면_관계_시트가_열린다() {
        val d = Desk(); val h = Hands(d); h.tap(d.at(0f)); d.rest(); assertEquals("n0", d.g.kept.picked)
        h.press(d.at(64f)); h.move(d.at(67f)); assertTrue(d.state.tie.pull!!.quick); assertEquals(1, d.state.tie.pull!!.side)
        h.move(d.at(300f, 60f)); h.move(d.at(600f, 45f)); assertEquals("n3", d.state.tie.pull?.to?.id); h.lift()
        assertEquals("n0" to "n3", d.g.kept.from to d.g.kept.to); assertNotNull(d.state.tie.pending); assertEquals(0 to 0, d.saved("n0"))
        d.g.back(); d.rest(); assertEquals("n0", d.g.kept.picked); assertFalse(d.g.linking)
    }

    @Test fun 점에서_나온_선을_빈_곳이나_이어진_카드에_놓으면_감겨_돌아간다() {
        val d = Desk(); val h = Hands(d); h.tap(d.at(0f)); d.rest()
        h.drag(d.at(64f), d.at(100f, 200f)); h.lift(); d.rest(); assertNull(d.state.tie.pull); assertFalse(d.g.linking); assertTrue(d.told.isEmpty())
        h.drag(d.at(64f), d.at(200f, 5f)); h.lift(); d.rest(); assertEquals(listOf("이미 연결된 카드"), d.told); assertNull(d.g.kept.to)
        // 도중에 시스템이 가져가도 같다.
        h.drag(d.at(64f), d.at(600f, 40f)); h.steal(); d.rest(); assertNull(d.state.tie.pull); assertNull(d.g.kept.to)
    }

    @Test fun 점을_누르기만_하면_아무_일도_없고_그_둘레의_카드와_선은_눌린다() {
        val d = Desk(); val h = Hands(d); h.tap(d.at(0f)); d.rest()
        h.tap(d.at(60f)); d.later(); assertEquals("n0", d.g.kept.picked); assertFalse(d.g.linking)
        // 점 옆의 빈 자리를 빗맞혀도 풀리지 않는다.
        h.rest(500); h.tap(d.at(70f, -23f)); d.later(); assertEquals("n0", d.g.kept.picked)
        h.rest(500); h.tap(d.at(85f)); assertEquals(d.line("스승").id, d.g.kept.line)
    }

    @Test fun 버튼으로_잇는_중에는_어디서_끌어도_선이_따라온다() {
        val d = Desk(); val h = Hands(d); h.tap(d.at(0f)); d.rest(); d.g.startLink()
        h.drag(d.at(400f, 250f), d.at(100f, 250f)); h.lift(); d.rest(); assertTrue(d.g.linking); assertEquals(false, d.state.tie.pull?.out)
        h.drag(d.at(400f, 250f), d.at(600f, 40f)); h.lift(); assertEquals("n3", d.g.kept.to)
    }

    @Test fun 두_번_누르면_고름은_그대로이고_누른_자리에서_커진다() {
        val d = Desk(); val h = Hands(d); val v = d.state.view; h.tap(d.at(0f)); d.rest(); h.rest(500)
        val p = Offset(500f, 650f); val x = v.worldX(p.x)
        h.tap(p); h.rest(150); h.tap(p); d.later()
        near(v.zoom, 1.6f, 0.01f); near(v.worldX(p.x), x); assertEquals("n0", d.g.kept.picked)
        // 멀리 떨어진 두 번이나 느린 두 번은 두 번 누름이 아니다.
        h.rest(500); h.tap(p); h.rest(400); h.tap(p); near(v.zoom, 1.6f, 0.01f)
        h.rest(500); h.tap(p); h.rest(100); h.tap(p + Offset(60f, 0f)); near(v.zoom, 1.6f, 0.01f)
    }

    @Test fun 빈_곳을_꾹_누르면_글_카드가_생기고_점의_자리에서는_생기지_않는다() {
        val d = Desk(); val h = Hands(d); h.press(d.at(400f, 200f)); assertTrue(h.hold()); h.lift(); d.rest()
        assertEquals(6, d.state.order.size); assertNotNull(d.g.kept.writing); d.g.back(); d.rest(); assertEquals(5, d.state.order.size)
        h.tap(d.at(0f)); d.rest(); h.press(d.at(75f, 20f)); assertFalse(h.hold()); h.lift()
    }

    @Test fun 카드를_끄는_동안_닿은_다른_손가락으로_건너뛰지_않는다() {
        val d = Desk(); val h = Hands(d); val n = d.state.nodes.getValue("n4")
        h.drag(d.at(800f), d.at(800f, 160f)); h.press(d.at(100f, 300f), id = 2); h.move(d.at(120f, 320f), id = 2); d.rest(30); near(n.y, 160f); near(n.x, 800f)
        h.lift(1); assertEquals(800 to 160, d.saved("n4")); h.move(d.at(300f, 100f), id = 2); h.lift(2); d.rest(); assertEquals(800 to 160, d.saved("n4"))
    }

    @Test fun 두_손가락을_벌리면_가운데를_붙들고_커진다() {
        val d = Desk(); val h = Hands(d); val v = d.state.view
        h.press(Offset(450f, 600f)); h.press(Offset(550f, 600f), id = 2); val x = v.worldX(500f)
        for (i in 1..5) { h.move(Offset(450f - i * 5f, 600f)); h.move(Offset(550f + i * 5f, 600f), id = 2) }
        near(v.zoom, 1.5f, 0.01f); near(v.worldX(500f), x); h.lift(2); h.lift(1); assertNull(d.g.kept.picked)
    }

    @Test fun 읽기_전용에서는_카드_위에서도_판이_밀리고_점은_없다() {
        val d = Desk(); d.g.canEdit = false; d.shelf.shut = true; val h = Hands(d); val y = d.state.view.y
        h.drag(d.at(0f), d.at(0f) + Offset(0f, 60f)); assertTrue(abs(d.state.view.y - y) > 30f); h.lift(); assertEquals(0 to 0, d.saved("n0"))
        h.rest(500); h.tap(d.at(200f)); d.rest(); assertEquals("n1", d.g.kept.picked); assertNull(d.state.tie.dotAt(d.at(260f)))
    }
}
