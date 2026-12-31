package app.civilight.pro.core.ui

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.WikiPage
import org.junit.Test
import kotlin.test.assertEquals

class StarPagesTest {
    private fun p(id: String, title: String, on: Boolean = true, archived: Boolean = false) = WikiPage(id, Category.Character, title, favorite = on, archived = archived)
    private val pages = listOf(p("a", "하늬"), p("b", "무진"), p("c", "가람"), p("d", "끈 별", on = false), p("e", "보관", archived = true))

    @Test fun `옮기지 않았으면 이름순`() = assertEquals(listOf("c", "b", "a"), starPages(pages, emptyList()).map { it.id })

    @Test fun `옮긴 것은 그 차례대로, 새 즐겨찾기는 뒤에`() = assertEquals(listOf("a", "c", "b"), starPages(pages, listOf("a", "d", "e")).map { it.id })
}
