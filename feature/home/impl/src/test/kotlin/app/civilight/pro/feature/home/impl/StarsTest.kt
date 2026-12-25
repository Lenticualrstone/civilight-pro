package app.civilight.pro.feature.home.impl

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.WikiPage
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StarsTest {
    private fun p(id: String, title: String, on: Boolean = true, archived: Boolean = false) = WikiPage(id, Category.Character, title, favorite = on, archived = archived)
    private val pages = listOf(p("a", "하늬"), p("b", "무진"), p("c", "가람"), p("d", "끈 별", on = false), p("e", "보관", archived = true))

    @Test fun `옮기지 않았으면 이름순`() = assertEquals(listOf("c", "b", "a"), starPages(pages, emptyList()).map { it.id })

    @Test fun `옮긴 것은 그 차례대로, 새 즐겨찾기는 뒤에`() = assertEquals(listOf("a", "c", "b"), starPages(pages, listOf("a", "d", "e")).map { it.id })

    @Test fun `한 칸과 먼 칸 옮기기`() {
        assertEquals(listOf("b", "a", "c"), movedTo(listOf("a", "b", "c"), "a", 1))
        assertEquals(listOf("c", "a", "b"), movedTo(listOf("a", "b", "c"), "c", 0))
        assertNull(movedTo(listOf("a", "b"), "a", 0))
        assertNull(movedTo(listOf("a", "b"), "a", 2))
        assertNull(movedTo(listOf("a", "b"), "x", 1))
    }

    @Test fun `지금 보이지 않는 것의 차례는 잃지 않는다`() = assertEquals(listOf("b", "a", "d"), keptOrder(listOf("b", "a"), listOf("a", "d", "b")))

    @Test fun `저장된 차례가 따라왔거나 즐겨찾기가 바뀌었으면 손에서 놓는다`() {
        val moving = listOf("b", "a")
        assertEquals(false, caughtUp(moving, listOf("a", "b")))
        assertEquals(true, caughtUp(moving, listOf("b", "a")))
        // 끄거나 켠 것이 있으면 옛 차례가 나중에 되살아나지 않게.
        assertEquals(true, caughtUp(moving, listOf("a")))
        assertEquals(true, caughtUp(moving, listOf("a", "b", "c")))
    }
}
