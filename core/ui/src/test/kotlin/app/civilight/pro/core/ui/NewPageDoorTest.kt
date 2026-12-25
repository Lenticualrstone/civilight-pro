package app.civilight.pro.core.ui

import app.civilight.pro.core.model.Category
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class NewPageDoorTest {
    private fun NewPageDoor.opened(kind: String?, fixed: Boolean = true, title: String = ""): Pair<NewPageDoor.Ask, NewPageDraft> { open("p", kind, fixed, title); val a = ask!!; return a to draft(a) }

    @Test fun `취소하고 다시 열면 쓰던 글이 종류마다 남아 있다`() {
        val door = NewPageDoor()
        val event = door.opened(Category.Event).second.apply { name = "등대선 충돌"; year = "320"; approx = true }
        door.ask = null
        assertEquals("", door.opened(Category.Place).second.name)
        assertSame(event, door.opened(Category.Event).second)
    }

    @Test fun `만든 뒤에는 비어 있는 새 초안`() {
        val door = NewPageDoor()
        val (ask, d) = door.opened(Category.Event); d.name = "등대선 충돌"
        door.forget(ask)
        val next = door.opened(Category.Event).second
        assertNotSame(d, next); assertEquals("", next.name)
    }

    @Test fun `미리 채운 이름은 남아 있던 초안보다 먼저다`() {
        val door = NewPageDoor()
        door.opened(Category.Term, fixed = false).second.name = "쓰다 만 것"
        assertEquals("북항", door.opened(Category.Term, fixed = false, title = "북항").second.name)
        assertEquals("쓰다 만 것", door.opened(Category.Term, fixed = false).second.name)
    }

    @Test fun `앱이 되살아나도 쓰던 글이 돌아온다`() {
        val door = NewPageDoor()
        door.opened(Category.Event).second.apply { name = "등대선 충돌"; year = "-12"; belongs = "e1" }
        door.opened(null, fixed = false).second.apply { kind = NewChapter; note = "글" }
        door.opened(Category.Place).second // 손대지 않은 것은 적지 않는다
        val kept = door.kept(); assertEquals(20, kept.size)
        val back = NewPageDoor().apply { restore(kept) }
        back.opened(Category.Event).second.run { assertEquals(listOf("등대선 충돌", "-12", "e1"), listOf(name, year, belongs)) }
        back.opened(null, fixed = false).second.run { assertEquals(NewChapter, kind); assertEquals("글", note) }
        assertTrue(NewPageDoor().apply { restore(listOf("망가진 것")) }.kept().isEmpty())
    }
}
