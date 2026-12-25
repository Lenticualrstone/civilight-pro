package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.InfoField
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 속성의 값 · 블록의 전환 · 페이지 종류를 바꿀 때 글을 잃지 않는지. */
class PagePropsTest {
    private val names = mapOf("a" to "라온", "b" to "무진")

    @Test fun `페이지 하나만 가리키면 링크로 적고 글이 섞이면 글로 적는다`() {
        val f = InfoField("고향", "북항")
        val one = f.withRaw("[[page:a]]", names::get)
        assertEquals("a", one.link)
        assertEquals("라온", one.value)
        assertEquals("[[page:a]]", one.raw())
        val more = one.withRaw("[[page:a]]의 배", names::get)
        assertNull(more.link)
        assertEquals("[[page:a]]의 배", more.raw())
    }

    @Test fun `이름표를 붙인 링크 하나는 그 글을 잃지 않는다`() {
        val f = InfoField("가족", "").withRaw("[[page:a|라온 형]]", names::get)
        assertNull(f.link); assertEquals("[[page:a|라온 형]]", f.raw()); assertEquals(listOf("a"), linksOnly(f.raw()))
        // 이름표가 지금 제목과 같으면 제목을 따라가게 링크로.
        assertEquals("a", f.withRaw("[[page:a|라온]]", names::get).link)
    }

    @Test fun `링크만 있는 값은 쉼표로 이은 페이지들`() {
        assertEquals(listOf("a", "b"), linksOnly("[[page:a]], [[page:b]]"))
        assertNull(linksOnly("[[page:a]]와 [[page:b]]"))
        assertNull(linksOnly("견습 항해사"))
        assertNull(linksOnly(""))
    }

    @Test fun `콜아웃의 이름과 인용의 출처는 전환해도 글에 남는다`() {
        val callout = PageBlock("1", PageBlock.Callout, "바꾸지 말 것", kind = PageBlock.Warn, title = "이름")
        assertEquals("이름\n바꾸지 말 것", turned(callout, PageBlock.Paragraph).text)
        val quote = PageBlock("2", PageBlock.Quote, "안개는 기억한다", source = "일지")
        val now = turned(quote, PageBlock.Section)
        assertEquals("안개는 기억한다\n일지", now.text)
        assertNull(now.source)
        assertEquals(PageBlock.Section, now.shownType)
    }

    @Test fun `사건이 되면 때가 생기고 사건을 벗어나면 때와 소속이 빠진다`() {
        val person = WikiPage(id = "p", kind = Category.Character, title = "하늬", affiliation = "f", infobox = listOf(InfoField("나이", "17")))
        val event = retyped(person, Category.Event)
        assertEquals(EventTime(), event.time)
        assertNull(event.affiliation)
        assertEquals(person.infobox, event.infobox)
        val back = retyped(event.copy(affiliation = "e", order = 2), Category.Character)
        assertNull(back.time)
        assertNull(back.affiliation)
        assertNull(back.order)
    }
}
