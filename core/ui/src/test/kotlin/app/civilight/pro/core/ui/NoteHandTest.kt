package app.civilight.pro.core.ui

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** 메모를 끌어 보내는 손: 언제 놓치고 다시 잡아도 보이던 자리에서 이어지고, 한 번 놓으면 한 번만 간다. */
class NoteHandTest {
    private val clock = BroadcastFrameClock()
    private val seats = DropSeats()
    private val given = mutableListOf<Pair<String, GivePlace>>()
    private val told = mutableListOf<String>()
    private var bar: String? = null
    private var now = 0L
    private val rows = mutableMapOf("a" to Rect(300f, 100f, 560f, 164f), "b" to Rect(300f, 164f, 560f, 228f))
    private val hand = NoteHand(seats, CoroutineScope(Dispatchers.Unconfined + Job() + clock)).also { h ->
        h.rowAt = { rows[it] }
        h.seatAt = { if (it == GivePlace.Wiki) Rect(0f, 400f, 240f, 440f) else Rect(0f, 300f, 240f, 340f) }
        h.refusal = { bar }; h.onRefuse = { told += it }; h.onGive = { id, to -> given += id to to }
    }

    private fun frames(n: Int) = repeat(n) { now += 16_000_000; clock.sendFrame(now) }
    private fun near(a: Offset, b: Offset) = assertTrue((a - b).getDistance() < 0.5f, "$a ≠ $b")
    private fun lift(id: String = "a") = assertNotNull(hand.start(id, id, "", Offset(400f, 130f)))
    private val wiki = Offset(100f, 420f)
    private val outside = Offset(700f, 600f)

    @Test fun `놓을 자리에 놓으면 한 번 가고 줄에 빛이 돈다`() {
        val p = lift()
        assertEquals(0.4f, hand.paleness("a"))
        frames(40)
        near(Offset(416f, 142f), p.at())
        hand.drag(p, wiki)
        assertEquals(GivePlace.Wiki, seats.over)
        hand.drop(p, Offset.Zero)
        // 한 손짓의 끝이 두 번 와도 한 번만.
        hand.drop(p, Offset.Zero); hand.cancel(p)
        assertEquals(listOf("a" to GivePlace.Wiki), given)
        assertEquals(1f, hand.paleness("a"))
        frames(120)
        assertNull(hand.paper)
        assertEquals(1, seats.lands[GivePlace.Wiki]?.count)
        assertTrue(seats.faint.isEmpty())
    }

    @Test fun `밖에 놓으면 제 줄로 돌아간다`() {
        val p = lift(); frames(40)
        hand.drag(p, outside); hand.drop(p, Offset.Zero)
        frames(4)
        assertSame(p, hand.paper)
        frames(120)
        assertNull(hand.paper)
        assertTrue(given.isEmpty())
    }

    @Test fun `돌아가던 종이를 다시 잡으면 보이던 자리에서 이어진다`() {
        val p = lift(); frames(40)
        hand.drag(p, outside); hand.drop(p, Offset.Zero)
        frames(5)
        val seen = p.at()
        assertSame(p, lift())
        near(seen, p.at())
        frames(60)
        near(Offset(416f, 142f), p.at())
        assertEquals(1f, p.grow.value, 0.01f)
    }

    @Test fun `들어가던 종이를 다시 잡거나 되돌려도 튀지 않고 빛은 한 번`() {
        val p = lift(); frames(40)
        hand.drag(p, wiki); hand.drop(p, Offset.Zero)
        frames(3)
        val seen = p.at()
        assertSame(p, lift())
        near(seen, p.at())
        assertEquals(1, seats.lands[GivePlace.Wiki]?.count)
        frames(60)
        assertEquals(0f, p.small.value, 0.01f)
        hand.drag(p, wiki); hand.drop(p, Offset.Zero)
        frames(3)
        val way = p.at()
        hand.back("a", "a", "", GivePlace.Wiki)
        assertSame(p, hand.paper)
        near(way, p.at())
        frames(120)
        assertNull(hand.paper)
        assertEquals(1, seats.lands[GivePlace.Wiki]?.count, "되돌린 것은 닿지 않았다")
    }

    @Test fun `든 동안 다른 손가락은 들지도 놓지도 못한다`() {
        val p = lift(); frames(10)
        assertNull(hand.start("b", "b", "", Offset(400f, 190f)))
        hand.send("b", "b", "", GivePlace.Wiki); hand.back("b", "b", "", GivePlace.Wiki)
        assertSame(p, hand.paper)
        hand.drag(p, wiki); hand.drop(p, Offset.Zero)
        // 놓은 뒤에는 다른 줄을 들 수 있고, 가던 것은 닿은 것으로 친다.
        val q = lift("b")
        assertEquals(1, seats.lands[GivePlace.Wiki]?.count)
        hand.cancel(p)
        assertSame(q, hand.paper)
        assertEquals(0.4f, hand.paleness("b"))
    }

    @Test fun `놓을 수 없으면 밝아지지 않고 까닭만 알린다`() {
        bar = "웹에서 편집 중"
        val p = lift()
        assertTrue(seats.faint.isEmpty())
        hand.drag(p, wiki)
        assertNull(seats.over)
        hand.drop(p, Offset.Zero); frames(120)
        assertTrue(given.isEmpty())
        assertEquals(listOf("웹에서 편집 중"), told)
        assertNull(hand.paper)
    }

    @Test fun `줄이 사라져도 종이는 돌아가 없어진다`() {
        val p = lift(); frames(10)
        rows.clear()
        hand.cancel(); frames(120)
        assertNull(hand.paper)
        assertNull(hand.start("a", "a", "", Offset.Zero))
        assertTrue(p.ink.value == 1f)
    }

    @Test fun `글자를 크게 하면 종이도 줄만큼 높다`() {
        assertEquals(64f, hand.tall(Rect(0f, 0f, 200f, 48f)))
        assertEquals(104f, hand.tall(Rect(0f, 0f, 200f, 104f)))
    }

    @Test fun `동작 줄이기에서는 바로 놓이고 결과는 같다`() {
        hand.reduced = true
        val p = lift(); frames(2)
        near(Offset(416f, 142f), p.at())
        hand.drag(p, wiki); hand.drop(p, Offset.Zero); frames(20)
        assertNull(hand.paper)
        assertEquals(listOf("a" to GivePlace.Wiki), given)
        assertEquals(1, seats.lands[GivePlace.Wiki]?.count)
    }
}
