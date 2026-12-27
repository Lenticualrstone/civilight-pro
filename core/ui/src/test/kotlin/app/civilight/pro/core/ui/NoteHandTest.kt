package app.civilight.pro.core.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** 메모를 끌어 보내는 손: 종이는 손가락을 따라다니고, 한 번 놓으면 한 번만 간다. */
class NoteHandTest {
    private val seats = DropSeats()
    private val given = mutableListOf<Pair<String, GivePlace>>()
    private val told = mutableListOf<String>()
    private var bar: String? = null
    private val rows = mutableMapOf("a" to Rect(300f, 100f, 560f, 164f), "b" to Rect(300f, 164f, 560f, 228f))
    private val hand = NoteHand(seats).also { h ->
        h.rowAt = { rows[it] }
        h.seatAt = { if (it == GivePlace.Wiki) Rect(0f, 400f, 240f, 440f) else Rect(0f, 300f, 240f, 340f) }
        h.refusal = { bar }; h.onRefuse = { told += it }; h.onGive = { id, to -> given += id to to }
    }

    private fun lift(id: String = "a") = assertNotNull(hand.start(id, id, "", Offset(400f, 130f)))
    private val wiki = Offset(100f, 420f)
    private val outside = Offset(700f, 600f)

    @Test fun `놓을 자리에 놓으면 한 번 가고 줄에 빛이 돈다`() {
        val p = lift()
        assertEquals(0.4f, hand.paleness("a"))
        assertEquals(Offset(416f, 142f), p.at)
        hand.drag(p, wiki)
        assertEquals(Offset(116f, 432f), p.at)
        assertEquals(GivePlace.Wiki, seats.over)
        hand.drop(p, Offset.Zero)
        // 한 손짓의 끝이 두 번 와도 한 번만.
        hand.drop(p, Offset.Zero); hand.cancel(p)
        assertEquals(listOf("a" to GivePlace.Wiki), given)
        assertEquals(1f, hand.paleness("a"))
        assertNull(hand.paper)
        assertEquals(1, seats.lands[GivePlace.Wiki]?.count)
        assertTrue(seats.faint.isEmpty())
    }

    @Test fun `밖에 놓으면 아무 데도 가지 않는다`() {
        val p = lift()
        hand.drag(p, outside); hand.drop(p, Offset.Zero)
        assertNull(hand.paper)
        assertEquals(1f, hand.paleness("a"))
        assertTrue(given.isEmpty())
        assertTrue(seats.lands.isEmpty())
    }

    @Test fun `든 동안 다른 손가락은 들지도 놓지도 못한다`() {
        val p = lift()
        assertNull(hand.start("b", "b", "", Offset(400f, 190f)))
        assertSame(p, hand.paper)
        hand.drag(p, wiki); hand.drop(p, Offset.Zero)
        // 놓은 뒤에는 다른 줄을 바로 들 수 있다.
        val q = lift("b")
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
        hand.drop(p, Offset.Zero)
        assertTrue(given.isEmpty())
        assertTrue(seats.lands.isEmpty())
        assertEquals(listOf("웹에서 편집 중"), told)
        assertNull(hand.paper)
    }

    @Test fun `줄이 사라져도 놓을 수 있고 다시 들 수는 없다`() {
        lift()
        rows.clear()
        hand.cancel()
        assertNull(hand.paper)
        assertNull(hand.start("a", "a", "", Offset.Zero))
    }

    @Test fun `글자를 크게 하면 종이도 줄만큼 높다`() {
        assertEquals(64f, hand.tall(Rect(0f, 0f, 200f, 48f)))
        assertEquals(104f, hand.tall(Rect(0f, 0f, 200f, 104f)))
    }
}
